package com.unspektrawesome.preview

import com.unspektrawesome.capture.CaptureMetadata
import com.unspektrawesome.vulkan.params.GeometryShaderParameters
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.UUID
import org.json.JSONObject

internal data class PersistedCapture(
    val width: Int,
    val height: Int,
    val revision: Long,
    val capturedAtMillis: Long,
    val timeSeconds: Double,
    val metadata: CaptureMetadata,
    val raw: ByteBuffer,
    val color: ByteBuffer,
    val geometry: ByteBuffer,
    val film: ByteBuffer,
    val shading: ByteBuffer?,
    val saveOriginalDng: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 8)
        put("saveOriginalDng", saveOriginalDng)
        put("width", width); put("height", height)
        put("revision", revision); put("capturedAt", capturedAtMillis); put("time", timeSeconds)
        put("metadata", metadata.toJson())
        put("raw", encode(raw)); put("color", encode(color))
        put("geometry", encode(geometry)); put("film", encode(film))
        shading?.let { put("shading", encode(it)) }
    }

    fun store(directory: File, pixels: ByteBuffer): File {
        val id = "${capturedAtMillis}-${UUID.randomUUID()}"
        val temporary = File(directory, "$id.tmp")
        val destination = File(directory, "$id.shot")
        val header = toJson().toString().toByteArray(Charsets.UTF_8)
        synchronized(claimLock) { writingFiles.add(temporary) }
        try {
            temporary.outputStream().use { stream ->
                val output = DataOutputStream(stream)
                output.writeInt(header.size)
                output.write(header)
                val bytes = pixels.duplicate().apply { clear() }
                output.writeInt(bytes.remaining())
                while (bytes.hasRemaining()) stream.channel.write(bytes)
                stream.fd.sync()
            }
            check(temporary.renameTo(destination)) { "Unable to persist capture" }
            return destination
        } finally {
            synchronized(claimLock) {
                temporary.delete()
                writingFiles.remove(temporary)
            }
        }
    }

    companion object {
        // Serializes exports across controllers while an activity is being recreated.
        val exportLock = Any()
        val claimLock = Any()
        private val writingFiles = mutableSetOf<File>()

        fun removeInterruptedWrites(directory: File) = synchronized(claimLock) {
            directory.listFiles { file -> file.extension == "tmp" }?.forEach { file ->
                if (file !in writingFiles) file.delete()
            }
        }

        @Volatile var exportingFile: File? = null

        fun read(file: File): Pair<PersistedCapture, ByteBuffer> = file.inputStream().use { stream ->
            val input = DataInputStream(stream)
            val headerSize = input.readInt()
            require(headerSize in 1..32_000_000) { "Invalid capture header" }
            val header = ByteArray(headerSize).also { input.readFully(it) }
            val value = JSONObject(String(header, Charsets.UTF_8))
            require(value.getInt("version") in 1..8) { "Unsupported capture version" }
            val length = input.readInt()
            require(length > 0 && length.toLong() == file.length() - headerSize - 8) { "Incomplete RAW capture" }
            val pixels = stream.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY,
                headerSize.toLong() + 8, length.toLong()).order(ByteOrder.nativeOrder())
            fromJson(value) to pixels
        }

        fun fromJson(value: JSONObject): PersistedCapture {
            require(value.getInt("version") in 1..8) { "Unsupported capture version" }
            val raw = com.unspektrawesome.vulkan.params.RawShaderParameters.upgrade(decode(value.getString("raw")))
            val metadata = CaptureMetadata.fromJson(if (value.getInt("version") == 1) value else value.getJSONObject("metadata"))
            val color = com.unspektrawesome.vulkan.params.RawColorShaderParameters.upgrade(
                decode(value.getString("color")),
            ).normalizeV3ResponseMapMarker()
            // The saved RAW color block is what export actually feeds to Vulkan. Normalize
            // metadata/settings to its shader mode before deciding whether to rebuild the V3 map.
            val alignedMetadata = metadata.withShaderDrControls(color)
            val restoredColor = withChromaNoise(color, alignedMetadata).withV3ResponseMap(alignedMetadata)
            val finalMetadata = alignedMetadata.withShaderDrControls(restoredColor)
            return PersistedCapture(
                value.getInt("width"), value.getInt("height"), value.getLong("revision"),
                value.getLong("capturedAt"), value.getDouble("time"),
                finalMetadata,
                raw, restoredColor,
                GeometryShaderParameters.upgrade(decode(value.getString("geometry")), raw.getInt(0), raw.getInt(4)), decode(value.getString("film")),
                if (value.has("shading")) decode(value.getString("shading")) else null,
                saveOriginalDng = value.optBoolean("saveOriginalDng", false),
            )
        }

        /** Keep saved capture diagnostics and recipe mode aligned with the shader block export uses. */
        private fun CaptureMetadata.withShaderDrControls(color: ByteBuffer): CaptureMetadata {
            val dr = dynamicRange ?: return this
            val offset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET
            val controls = (0..3).map { index -> getFloatFrom(color, offset + index * Float.SIZE_BYTES) }
            val shaderMode = controls[3].toInt()
            if (shaderMode !in setOf(1, 2, 3, 4, 6)) return this
            val alignedSpektra = spektra?.let { shot ->
                runCatching {
                    val params = com.unspektrawesome.spektra.SpektraFilmParams.fromJson(JSONObject(shot.settingsJson))
                    shot.copy(settingsJson = params.copy(dynamicRangeProcessingMode = shaderMode).toJsonObject().toString())
                }.getOrDefault(shot)
            }
            return copy(
                spektra = alignedSpektra,
                dynamicRange = dr.copy(processingMode = shaderMode, drControls = controls),
            )
        }

        private fun getFloatFrom(buffer: ByteBuffer, offset: Int): Float = buffer.getFloat(offset)

        /** Reject V3 maps with legacy/non-placement markers; old capture payloads remain readable. */
        private fun ByteBuffer.normalizeV3ResponseMapMarker(): ByteBuffer {
            val offset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET
            val mode = getFloat(offset + 12).toInt()
            val marker = getFloat(offset + 8)
            if (mode in setOf(com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3.shaderValue,
                com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE.shaderValue) &&
                marker != 0f && marker != 1f) {
                putFloat(offset + 8, 0f)
            }
            return this
        }

        /** Merged photos saved by older versions do not say how much color noise to expect. */
        private fun withChromaNoise(color: ByteBuffer, metadata: CaptureMetadata) = color.apply {
            val offset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.CHROMA_NOISE_SCALE_OFFSET
            val frames = metadata.merge?.averagePerPixel ?: 1f
            if (frames > 1f && capacity() >= offset + 4 && getFloat(offset) == 0f) putFloat(offset, frames)
        }

        private fun ByteBuffer.withV3ResponseMap(metadata: CaptureMetadata): ByteBuffer {
            val settings = metadata.spektra ?: return this
            val params = runCatching { com.unspektrawesome.spektra.SpektraFilmParams.fromJson(JSONObject(settings.settingsJson)) }
                .getOrNull() ?: return this
            val dr = metadata.dynamicRange ?: return this
            if (params.dynamicRangeProcessingMode !in setOf(
                    com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3.shaderValue,
                    com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE.shaderValue) ||
                !params.dynamicRangeEnabled || params.dynamicRangePercent <= com.unspektrawesome.spektra.DynamicRangeMath.MIN_DR ||
                !dr.captureProtectionAvailable || dr.actualRecoveryGain <= 1.0) return this
            val effectiveParams = params.copy(enabled = settings.enabled)
            val offset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET
            val responseOffset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_OFFSET
            val sampleCount = com.unspektrawesome.spektra.DynamicRangeMath.CLASSIC_DR_V3_RESPONSE_SAMPLES
            val currentMapMarker = getFloat(offset + 8)
            val hadPersistedMap = currentMapMarker in 0.5f..1.5f &&
                (0 until sampleCount).all { index -> getFloat(responseOffset + index * Float.SIZE_BYTES).isFinite() }
            val responseMap = com.unspektrawesome.spektra.SpektraCompositeResponseCache.placement(
                effectiveParams, dr.actualRecoveryGain,
            )
            putFloat(offset, dr.actualRecoveryGain.toFloat())
            putFloat(offset + 4, 0.5f)
            putFloat(offset + 12, params.dynamicRangeProcessingMode.toFloat())
            if (responseMap != null) {
                putFloat(offset + 8, 1f)
                responseMap.forEachIndexed { index, value -> putFloat(responseOffset + index * Float.SIZE_BYTES, value) }
            } else {
                // Older V3 maps with an unknown marker are not used as a pre-film placement map.
                putFloat(offset + 8, if (hadPersistedMap) 1f else 0f)
            }
            return this
        }

        private fun encode(buffer: ByteBuffer): String {
            val bytes = buffer.duplicate().apply { position(0) }
            return Base64.getEncoder().encodeToString(ByteArray(bytes.remaining()).also { bytes.get(it) })
        }

        private fun decode(encoded: String): ByteBuffer {
            val bytes = Base64.getDecoder().decode(encoded)
            return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                put(bytes); flip()
            }
        }
    }
}
