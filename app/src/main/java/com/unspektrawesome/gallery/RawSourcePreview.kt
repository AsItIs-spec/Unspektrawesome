package com.unspektrawesome.gallery

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Size
import com.unspektrawesome.UnspektrawesomeApplication
import com.unspektrawesome.diagnostics.InternalLogRecorder
import com.unspektrawesome.preview.PersistedCapture
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.vulkan.VulkanRenderer
import com.unspektrawesome.vulkan.params.GeometryShaderParameters
import com.unspektrawesome.vulkan.params.RawShaderParameters
import com.unspektrawesome.vulkan.params.RawColorShaderParameters
import com.unspektrawesome.vulkan.params.RawWhiteBalanceShift
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.floor
import kotlin.math.max

/** A DNG saved by this app, listed for the look editor. [hasRecipe] stays null until the file has been read. */
internal data class RawSourceFile(val uri: Uri, val name: String, val takenAt: Long, val hasRecipe: Boolean? = null)

/** Lists the DNGs this app saved, newest first, and tells which of them carry look settings. */
internal object RawSourceLibrary {
    /** The folder the app writes its original DNGs to, as gallery recovery reads them. */
    private const val RAW_FOLDER = "DCIM/Unspektrawesome/RAW/"

    fun list(context: Context): List<RawSourceFile> {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return context.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED),
            "${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media.MIME_TYPE} = ? AND " +
                "${MediaStore.Images.Media.IS_PENDING} = 0 AND ${MediaStore.Images.Media.IS_TRASHED} = 0",
            arrayOf(RAW_FOLDER, "image/x-adobe-dng"), null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val taken = cursor.getLong(2).takeIf { it > 0 } ?: cursor.getLong(3) * 1000
                    add(RawSourceFile(ContentUris.withAppendedId(collection, cursor.getLong(0)), cursor.getString(1).orEmpty(), taken))
                }
            }.sortedByDescending { it.takenAt }
        }.orEmpty()
    }

    /**
     * Reads the file's saved capture. Returns null when the file was not made by this app or cannot be developed,
     * true when it carries look settings and false when it only has the capture data.
     */
    fun inspect(context: Context, uri: Uri): Boolean? = runCatching {
        openCapture(context, uri)?.let { (capture, _) -> capture.metadata.spektra != null }
    }.getOrNull()

    /**
     * The JPEG preview stored inside the DNG, turned the way the developed photo comes out. The preview keeps the
     * sensor's orientation; the rotation and mirroring saved with the capture say how to turn it. The system's
     * thumbnail for these files is turned inconsistently, so it is only a fallback.
     */
    fun thumbnail(context: Context, uri: Uri, size: Int): Bitmap? = runCatching {
        val (preview, geometry) = ParcelFileDescriptor.AutoCloseInputStream(
            requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))).use { input ->
            val channel = input.channel
            val geometry = runCatching {
                val description = DngRecipe.description(channel) ?: return@runCatching null
                val json = JSONObject(description)
                PersistedCapture.fromJson(json.getJSONObject("capture")).geometry
            }.getOrNull()
            runCatching { embeddedPreview(channel, size) }
                .getOrNull() to geometry
        }
        val image = preview ?: context.contentResolver.loadThumbnail(uri, Size(size, size), null)
        if (preview == null || geometry == null) return@runCatching image
        val transform = GeometryShaderParameters.TRANSFORM_OFFSET
        val turn = android.graphics.Matrix().apply {
            postRotate(geometry.getInt(transform).mod(4) * 90f)
            if (geometry.getInt(transform + 4) != 0) postScale(-1f, 1f)
        }
        if (turn.isIdentity) image else Bitmap.createBitmap(image, 0, 0, image.width, image.height, turn, true)
    }.getOrNull()

    /** Decodes the largest JPEG among the DNG's sub-images, reduced to about [size] pixels. */
    private fun embeddedPreview(channel: java.nio.channels.FileChannel, size: Int): Bitmap? {
        val fileSize = channel.size()
        fun read(at: Long, length: Int, order: ByteOrder): ByteBuffer {
            require(at >= 0 && length >= 0 && at <= fileSize - length)
            return ByteBuffer.allocate(length).order(order).apply {
                while (hasRemaining()) check(channel.read(this, at + position()) > 0)
                flip()
            }
        }
        val order = when (read(0, 2, ByteOrder.BIG_ENDIAN).getShort(0).toInt() and 0xffff) {
            0x4949 -> ByteOrder.LITTLE_ENDIAN
            0x4d4d -> ByteOrder.BIG_ENDIAN
            else -> return null
        }
        fun entries(at: Long): Map<Int, Long> {
            val count = read(at, 2, order).getShort(0).toInt() and 0xffff
            require(count in 1..512)
            val table = read(at + 2, count * 12, order)
            return (0 until count).associate { index ->
                val base = index * 12
                val type = table.getShort(base + 2).toInt() and 0xffff
                val value = if (type == 3) (table.getShort(base + 8).toLong() and 0xffff) else (table.getInt(base + 8).toLong() and 0xffffffffL)
                (table.getShort(base).toInt() and 0xffff) to value
            }
        }
        val first = entries(read(4, 4, order).getInt(0).toLong() and 0xffffffffL)
        val subImages = first[330] ?: return null
        val sub = entries(subImages)
        if (sub[259] != 7L) return null
        val offset = sub[273] ?: return null
        val length = (sub[279] ?: return null).toInt()
        val jpeg = read(offset, length, order).array()
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
        return android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    internal fun openCapture(context: Context, uri: Uri): Pair<PersistedCapture, String?>? =
        ParcelFileDescriptor.AutoCloseInputStream(requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))).use { input ->
            val description = DngRecipe.description(input.channel) ?: return null
            val json = JSONObject(description)
            if (!json.has("unspektrawesomeRecipe") || json.getInt("unspektrawesomeRecipe") != 1) return null
            val capture = PersistedCapture.fromJson(json.getJSONObject("capture"))
            GalleryProcessingService.validate(capture)
            if (!belongsToThisApp(context, json.optString("packageName").takeIf { it.isNotBlank() }, capture)) return null
            capture to json.optString("packageName").takeIf { it.isNotBlank() }
        }

    private fun belongsToThisApp(context: Context, owner: String?, capture: PersistedCapture): Boolean {
        owner?.let { return it == context.packageName }
        val identity = capture.metadata.identity ?: return true
        return identity.appName == "Unspektrawesome" &&
            identity.appVersion.endsWith("-testing") == context.packageName.endsWith(".testing")
    }
}

/** The look settings found in a DNG and how many of them were read. */
internal data class RawSourceRecipe(val params: SpektraFilmParams, val count: Int)

/** A full-size render of part of the photo: [view] is that part as fractions of the photo, for [params]. */
internal class RawSourceHdFrame(val bitmap: Bitmap, val params: SpektraFilmParams, val view: android.graphics.RectF)

/**
 * Develops one saved DNG with the look the editor sets. The RAW result stays on the GPU for ordinary look edits;
 * changing creative WB Shift or its active per-color protection redevelops from the retained original RAW inputs. Edits use a 720p copy; with HD on,
 * a second full-size RAW development renders the requested photo region. The DNG is only read, never changed.
 */
internal class RawSourcePreview(context: Context) : AutoCloseable {
    private val context = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "RawSourcePreview").apply { priority = Thread.NORM_PRIORITY } }
    private val hdWorker = Executors.newSingleThreadExecutor { Thread(it, "RawSourceHd").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val comparisonWorker = Executors.newSingleThreadExecutor { Thread(it, "DrComparisonExport").apply { priority = Thread.NORM_PRIORITY } }
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var renderer: VulkanRenderer? = null
    private var hdRenderer: VulkanRenderer? = null
    private var source: Source? = null
    private var pending: SpektraFilmParams? = null
    private var running = false
    private var generation = 0L
    private var closed = false
    private val bitmaps = ArrayDeque<Bitmap>()
    private var uri: Uri? = null
    private var hdEnabled = false
    private var hdDeveloped = -1L
    private var hdDevelopedWhiteBalance: RawWhiteBalanceKey? = null
    private var hdRequest: HdRequest? = null
    private var hdFilm: SpektraFilmParams? = null
    private val hdBitmaps = ArrayDeque<Bitmap>()
    private val hdTask = Runnable { hdWorker.execute(::drawHd) }

    private data class RawWhiteBalanceKey(val red: Int, val blue: Int, val protection: List<Float>) {
        companion object {
            fun from(params: SpektraFilmParams): RawWhiteBalanceKey {
                val protection = if (params.wbShiftRed == 0 && params.wbShiftBlue == 0) List(6) { 0f }
                    else params.wbShiftProtection.toList()
                return RawWhiteBalanceKey(params.wbShiftRed, params.wbShiftBlue, protection)
            }
        }
    }

    /** What the RAW stage produced: its size and the film time saved with the shot. */
    private class Source(
        val generation: Long,
        val time: Double,
        val width: Int,
        val height: Int,
        val originalPixels: ByteBuffer,
        val rawParameters: ByteBuffer,
        val baseColorParameters: ByteBuffer,
        val geometryParameters: ByteBuffer,
        val shadingParameters: ByteBuffer?,
        var developedWhiteBalance: RawWhiteBalanceKey? = null,
    )

    private class HdRequest(val params: SpektraFilmParams, val view: android.graphics.RectF, val width: Int, val height: Int)

    private val mutableLook = MutableStateFlow<Bitmap?>(null)
    private val mutablePlain = MutableStateFlow<Bitmap?>(null)
    private val mutableRendering = MutableStateFlow(false)
    val look: StateFlow<Bitmap?> = mutableLook
    val plain: StateFlow<Bitmap?> = mutablePlain
    val rendering: StateFlow<Boolean> = mutableRendering
    private val mutableHd = MutableStateFlow<RawSourceHdFrame?>(null)
    private val mutableHdOn = MutableStateFlow(false)
    private val mutableHdRendering = MutableStateFlow(false)
    private val mutableComparisonExporting = MutableStateFlow(false)
    val hd: StateFlow<RawSourceHdFrame?> = mutableHd
    val hdOn: StateFlow<Boolean> = mutableHdOn
    val hdRendering: StateFlow<Boolean> = mutableHdRendering
    val comparisonExporting: StateFlow<Boolean> = mutableComparisonExporting

    /** Reads [uri] off the main thread. [onResult] gets the recipe (null for none) or the failure. */
    fun open(uri: Uri, onResult: (Result<RawSourceRecipe?>) -> Unit) {
        val opened = synchronized(lock) {
            generation++
            source = null
            pending = null
            hdRequest = null
            this.uri = uri
            generation
        }
        main.removeCallbacks(hdTask)
        mutableHd.value = null
        mutableHdRendering.value = false
        mutableLook.value = null
        mutablePlain.value = null
        mutableRendering.value = true
        worker.execute {
            val result = runCatching {
                val (capture, _) = requireNotNull(RawSourceLibrary.openCapture(context, uri))
                val pixels = ParcelFileDescriptor.AutoCloseInputStream(requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))).use {
                    DngPixels.read(it.channel, capture.raw.getInt(0), capture.raw.getInt(4))
                }
                val reduced = reduce(capture, pixels, opened)
                val initialWhiteBalance = RawWhiteBalanceKey.from(SpektraFilmParams())
                val developed = Source(opened, capture.timeSeconds, reduced.width, reduced.height,
                    copy(reduced.pixels), copy(reduced.raw), copy(capture.color), copy(reduced.geometry),
                    capture.shading?.let(::copy), developedWhiteBalance = initialWhiteBalance)
                val engine = engine()
                check(engine.editorDevelop(copy(developed.originalPixels), copy(developed.rawParameters),
                    colorParametersForWhiteBalance(developed.baseColorParameters, initialWhiteBalance), copy(developed.geometryParameters),
                    developed.shadingParameters?.let(::copy))) { engine.diagnostics() }
                val plain = Bitmap.createBitmap(developed.width, developed.height, Bitmap.Config.ARGB_8888)
                grade(engine, developed.time, SpektraFilmParams().copy(enabled = false), plain)
                synchronized(lock) { if (opened == generation && !closed) source = developed }
                main.post { if (synchronized(lock) { opened == generation && !closed }) mutablePlain.value = plain }
                capture.metadata.spektra?.let { shot ->
                    val json = JSONObject(shot.settingsJson)
                    val known = SpektraFilmParams().toJsonObject().keys().asSequence().toSet()
                    val params = SpektraFilmParams.fromJson(json)
                    val actualGain = capture.metadata.dynamicRange?.actualRecoveryGain
                        ?.takeIf { it.isFinite() && it >= 1.0 } ?: params.drRecoveryGain.toDouble()
                    RawSourceRecipe(params.copy(drRecoveryGain = actualGain.toFloat()), json.keys().asSequence().count { it in known })
                }
            }
            result.onFailure { InternalLogRecorder.warning("RawSource", "open_failed reason=${it.javaClass.simpleName} ${it.message}") }
            main.post {
                if (synchronized(lock) { opened != generation || closed }) return@post
                mutableRendering.value = false
                onResult(result)
            }
        }
    }

    /** Exports four independent comparison RAW developments plus comparison-only diagnostic CSVs. */
    fun exportDrComparison(uri: Uri, onResult: (Result<DrComparisonExporter.Result>) -> Unit) {
        val accepted = synchronized(lock) {
            if (closed || mutableComparisonExporting.value) false
            else { mutableComparisonExporting.value = true; true }
        }
        if (!accepted) return
        comparisonWorker.execute {
            val result = runCatching { DrComparisonExporter.export(context, uri) }
            main.post {
                val stillOpen = synchronized(lock) {
                    mutableComparisonExporting.value = false
                    !closed
                }
                if (stillOpen) onResult(result)
            }
        }
    }

    /** Renders the look with [params]. While a render runs, only the newest request is kept. */
    fun render(params: SpektraFilmParams) {
        synchronized(lock) {
            if (closed || source == null) return
            pending = params
            if (running) return
            running = true
        }
        mutableRendering.value = true
        worker.execute(::drain)
    }

    private fun drain() {
        while (true) {
            val (current, params) = synchronized(lock) {
                val next = pending
                val current = source
                if (closed || next == null || current == null) { running = false; null }
                else { pending = null; current to next }
            } ?: break
            val target = synchronized(lock) {
                // Three buffers: one shown, one that may still be on its way to the screen, one to draw into.
                if (bitmaps.size >= 3 && bitmaps.first().width == current.width && bitmaps.first().height == current.height)
                    bitmaps.removeFirst() else Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            }
            val drawn = runCatching {
                val renderer = engine()
                val whiteBalance = RawWhiteBalanceKey.from(params)
                if (current.developedWhiteBalance != whiteBalance) {
                    val color = colorParametersForWhiteBalance(current.baseColorParameters, whiteBalance)
                    check(renderer.editorDevelop(copy(current.originalPixels), copy(current.rawParameters), color,
                        copy(current.geometryParameters), current.shadingParameters?.let(::copy))) { renderer.diagnostics() }
                    current.developedWhiteBalance = whiteBalance
                }
                grade(renderer, current.time, params, target)
            }.onFailure { InternalLogRecorder.warning("RawSource", "render_failed reason=${it.message}") }.getOrNull()
            synchronized(lock) { bitmaps.addLast(target) }
            if (drawn != null) main.post {
                if (synchronized(lock) { current.generation == generation && !closed }) mutableLook.value = drawn
            }
        }
        main.post { if (synchronized(lock) { !running }) mutableRendering.value = false }
    }

    private fun engine(): VulkanRenderer =
        renderer ?: (context as UnspektrawesomeApplication).shaderWarmup.takeRenderer(forExport = true).also { renderer = it }

    private fun colorParametersForWhiteBalance(base: ByteBuffer, key: RawWhiteBalanceKey): ByteBuffer =
        copy(base).apply {
            val multipliers = RawWhiteBalanceShift.normalizedMultipliers(key.red, key.blue)
            val shiftOffset = RawColorShaderParameters.WB_SHIFT_MULTIPLIERS_OFFSET
            multipliers.forEachIndexed { index, value -> putFloat(shiftOffset + index * Float.SIZE_BYTES, value) }
            val protection = RawWhiteBalanceShift.protectionParameters(key.protection)
            val protectionOffset = RawColorShaderParameters.WB_SHIFT_PROTECTION_OFFSET
            protection.forEachIndexed { index, value -> putFloat(protectionOffset + index * Float.SIZE_BYTES, value) }
        }

    private fun grade(engine: VulkanRenderer, time: Double, params: SpektraFilmParams, bitmap: Bitmap,
        view: android.graphics.RectF? = null): Bitmap {
        val renderParams = com.unspektrawesome.spektra.SpektraCompositeResponseCache
            .paramsForRender(params, params.drRecoveryGain.toDouble())
        val film = renderParams.writeTo(ByteBuffer.allocateDirect(SpektraFilmParams.STRUCT_SIZE).order(ByteOrder.nativeOrder()))
        // The quick copy follows the viewfinder's film path; the full-size render matches the saved photo.
        val ok = if (view == null) engine.editorGrade(film, time, bitmap, preview = true)
        else engine.editorGrade(film, time, bitmap, preview = false, view.left, view.top, view.width(), view.height())
        check(ok) { engine.diagnostics() }
        return bitmap
    }

    /** Turns the full-size render on or off. */
    fun setHd(enabled: Boolean) {
        synchronized(lock) {
            if (closed) return
            hdEnabled = enabled
            if (!enabled) hdRequest = null
        }
        mutableHdOn.value = enabled
        if (!enabled) {
            main.removeCallbacks(hdTask)
            mutableHd.value = null
            mutableHdRendering.value = false
            hdWorker.execute(::releaseHd)
        }
    }

    /**
     * Asks for the part [view] of the photo (fractions of its size) at [width] x [height] pixels with [params].
     * A new look waits until the edits pause, so moving a slider stays quick; moving or zooming the photo only
     * reads back the already rendered look and follows quickly.
     */
    fun requestHd(params: SpektraFilmParams, view: android.graphics.RectF, width: Int, height: Int) {
        if (width < 2 || height < 2) return
        val lookChanged = synchronized(lock) {
            if (!hdEnabled || closed || uri == null) return
            hdRequest = HdRequest(params, android.graphics.RectF(view), width, height)
            hdFilm != params
        }
        mutableHdRendering.value = true
        main.removeCallbacks(hdTask)
        main.postDelayed(hdTask, if (lookChanged) HD_LOOK_DELAY_MS else HD_VIEW_DELAY_MS)
    }

    private fun drawHd() {
        val (request, opened, file) = synchronized(lock) {
            val request = hdRequest
            val file = uri
            if (closed || !hdEnabled || request == null || file == null) return
            Triple(request, generation, file)
        }
        val result = runCatching {
            val engine = hdRenderer ?: (context as UnspektrawesomeApplication).shaderWarmup.takeRenderer(forExport = true)
                .also { hdRenderer = it }
            val requestedWhiteBalance = RawWhiteBalanceKey.from(request.params)
            if (hdDeveloped != opened || hdDevelopedWhiteBalance != requestedWhiteBalance) {
                hdDeveloped = -1L
                hdDevelopedWhiteBalance = null
                hdFilm = null
                val (capture, _) = requireNotNull(RawSourceLibrary.openCapture(context, file))
                val pixels = ParcelFileDescriptor.AutoCloseInputStream(requireNotNull(context.contentResolver.openFileDescriptor(file, "r"))).use {
                    DngPixels.read(it.channel, capture.raw.getInt(0), capture.raw.getInt(4))
                }
                val color = colorParametersForWhiteBalance(capture.color, requestedWhiteBalance)
                check(engine.editorDevelop(pixels, copy(capture.raw), color, copy(capture.geometry),
                    capture.shading?.let(::copy))) { engine.diagnostics() }
                hdDeveloped = opened
                hdDevelopedWhiteBalance = requestedWhiteBalance
                hdTime = capture.timeSeconds
            }
            val target = synchronized(lock) {
                if (hdBitmaps.size >= 3 && hdBitmaps.first().width == request.width && hdBitmaps.first().height == request.height)
                    hdBitmaps.removeFirst() else Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }
            try {
                grade(engine, hdTime, request.params, target, request.view)
            } finally { synchronized(lock) { hdBitmaps.addLast(target) } }
            synchronized(lock) { hdFilm = request.params }
            RawSourceHdFrame(target, request.params, request.view)
        }
        result.onFailure { InternalLogRecorder.warning("RawSource", "hd_failed reason=${it.javaClass.simpleName} ${it.message}") }
        main.post {
            val current = synchronized(lock) { opened == generation && !closed && hdEnabled }
            if (!current) return@post
            result.onSuccess { frame ->
                mutableHd.value = frame
                if (synchronized(lock) { hdRequest === request }) mutableHdRendering.value = false
            }.onFailure {
                // Too large for this phone, or the file went away: stay on the quick preview.
                setHd(false)
            }
        }
    }

    private var hdTime = 0.0

    private fun releaseHd() {
        hdRenderer?.let { it.editorRelease(); it.close() }
        hdRenderer = null
        hdDeveloped = -1L
        hdDevelopedWhiteBalance = null
        hdFilm = null
        synchronized(lock) { hdBitmaps.clear() }
    }

    private class Reduced(val pixels: ByteBuffer, val raw: ByteBuffer, val geometry: ByteBuffer, val width: Int, val height: Int)

    /**
     * Averages whole colour-filter tiles so the reduced RAW keeps the sensor's pattern, then rewrites the size fields
     * of the saved processing settings to match. The shorter side ends up at [SHORT_EDGE] pixels or a little more.
     */
    private fun reduce(capture: PersistedCapture, pixels: ByteBuffer, opened: Long): Reduced {
        val width = capture.raw.getInt(RawShaderParameters.DIMENSIONS_OFFSET)
        val height = capture.raw.getInt(RawShaderParameters.DIMENSIONS_OFFSET + 4)
        val block = capture.raw.getInt(RawShaderParameters.REMOSAIC_OFFSET).coerceIn(1, 4)
        val period = block * 2
        val factor = max(1, minOf(width, height) / SHORT_EDGE)
        val span = period * factor
        val tilesX = width / span
        val tilesY = height / span
        require(tilesX > 0 && tilesY > 0)
        val outWidth = tilesX * period
        val outHeight = tilesY * period
        val samples = pixels.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        val reduced = ByteBuffer.allocateDirect(outWidth * outHeight * 2).order(ByteOrder.nativeOrder())
        val target = reduced.asShortBuffer()
        val row = ShortArray(tilesX * span)
        val sums = IntArray(period * outWidth)
        val area = factor * factor
        for (tileY in 0 until tilesY) {
            if (synchronized(lock) { opened != generation || closed }) throw java.util.concurrent.CancellationException()
            sums.fill(0)
            for (line in 0 until span) {
                samples.position((tileY * span + line) * width)
                samples.get(row)
                val base = (line % period) * outWidth
                for (x in row.indices) {
                    val inTile = x % span
                    sums[base + (x / span) * period + inTile % period] += row[x].toInt() and 0xffff
                }
            }
            for (index in sums.indices) target.put(tileY * period * outWidth + index, (sums[index] / area).toShort())
        }
        val scaleX = outWidth.toFloat() / width
        val scaleY = outHeight.toFloat() / height
        val raw = copy(capture.raw).apply {
            putInt(RawShaderParameters.DIMENSIONS_OFFSET, outWidth)
            putInt(RawShaderParameters.DIMENSIONS_OFFSET + 4, outHeight)
            putInt(RawShaderParameters.DIMENSIONS_OFFSET + 8, outWidth)
            putInt(RawShaderParameters.DIMENSIONS_OFFSET + 12, outHeight)
            putInt(RawShaderParameters.LAYOUT_INFO_OFFSET, outWidth * 2)
        }
        val scale = minOf(scaleX, scaleY)
        val geometry = copy(capture.geometry)
        val transform = GeometryShaderParameters.TRANSFORM_OFFSET
        val imageWidth = even(geometry.getInt(transform + 8) * scale)
        val imageHeight = even(geometry.getInt(transform + 12) * scale)
        geometry.putInt(transform + 8, imageWidth)
        geometry.putInt(transform + 12, imageHeight)
        val target2 = GeometryShaderParameters.TARGET_OFFSET
        geometry.putFloat(target2, geometry.getFloat(target2) * scale)
        geometry.putFloat(target2 + 4, geometry.getFloat(target2 + 4) * scale)
        val bounds = GeometryShaderParameters.RAW_BOUNDS_OFFSET
        val left = floor(geometry.getInt(bounds) * scaleX).toInt()
        val top = floor(geometry.getInt(bounds + 4) * scaleY).toInt()
        geometry.putInt(bounds, left)
        geometry.putInt(bounds + 4, top)
        geometry.putInt(bounds + 8, minOf(outWidth - left, floor(geometry.getInt(bounds + 8) * scaleX).toInt()))
        geometry.putInt(bounds + 12, minOf(outHeight - top, floor(geometry.getInt(bounds + 12) * scaleY).toInt()))
        return Reduced(reduced, raw, geometry, imageWidth, imageHeight)
    }

    private fun even(value: Float) = (floor(value).toInt() / 2 * 2).coerceAtLeast(2)

    private fun copy(source: ByteBuffer): ByteBuffer {
        val from = source.duplicate().apply { position(0) }
        return ByteBuffer.allocateDirect(from.remaining()).order(ByteOrder.nativeOrder()).apply { put(from); position(0) }
    }

    /** Forgets the current file and frees the GPU, so the camera can restart. */
    fun clear() {
        synchronized(lock) { generation++; source = null; pending = null; uri = null; hdRequest = null }
        main.removeCallbacks(hdTask)
        mutableHd.value = null
        mutableHdRendering.value = false
        mutableLook.value = null
        mutablePlain.value = null
        mutableRendering.value = false
        worker.execute(::releaseFast)
        hdWorker.execute(::releaseHd)
    }

    private fun releaseFast() {
        renderer?.let { it.editorRelease(); it.close() }
        renderer = null
        synchronized(lock) { bitmaps.clear() }
    }

    override fun close() {
        synchronized(lock) { closed = true; generation++; source = null; pending = null; hdRequest = null }
        main.removeCallbacks(hdTask)
        worker.execute(::releaseFast)
        hdWorker.execute(::releaseHd)
        worker.shutdown()
        hdWorker.shutdown()
        comparisonWorker.shutdown()
    }

    companion object {
        private const val SHORT_EDGE = 720
        private const val HD_LOOK_DELAY_MS = 450L
        private const val HD_VIEW_DELAY_MS = 60L
    }
}
