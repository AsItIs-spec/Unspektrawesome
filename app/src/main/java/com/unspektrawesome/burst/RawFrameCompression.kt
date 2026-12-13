package com.unspektrawesome.burst

import android.os.SharedMemory
import com.unspektrawesome.dsp.HexagonDsp
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.Inflater

internal object RawFrameCompression {
    init {
        System.loadLibrary("unspektra_archive")
        HexagonDsp.burstCoder.takeIf { it != 0L }?.let(::useDspCoder)
    }
    external fun encode(source: ByteBuffer, width: Int, height: Int, stride: Int, format: Int, block: Int): Long
    external fun copy(source: ByteBuffer, destination: ByteBuffer, width: Int, height: Int, stride: Int, format: Int)
    /** Packs a plane of two-byte samples as RAW10 or RAW12 rows ([format] is the RawFormat ordinal). */
    external fun pack(source: ByteBuffer, destination: ByteBuffer, width: Int, height: Int, stride: Int, format: Int)
    /** A 16-bit RAW graphics buffer like the camera's own, writable by the CPU. */
    @JvmStatic external fun rawBuffer(width: Int, height: Int): android.hardware.HardwareBuffer
    /**
     * Expands packed 14-bit rows, four samples in seven bytes, into [destination]. [stride] is the source row size.
     * The returned samples stay readable until [endRead].
     */
    @JvmStatic external fun unpack14(source: ByteBuffer, destination: android.hardware.HardwareBuffer, width: Int, height: Int,
        stride: Int): ByteBuffer
    @JvmStatic external fun endRead(buffer: android.hardware.HardwareBuffer)
    external fun payload(handle: Long, preview: Boolean): ByteBuffer
    external fun release(handle: Long)
    /** Frees the tile buffers kept between frames for compressing RAW frames. */
    external fun releaseScratch()
    external fun decode(encoded: ByteArray, destination: ByteBuffer)

    /**
     * Runs [use] with memory for the [bytes] of a decoded frame. The DSP writes and reads it without copies when
     * it is available.
     */
    inline fun <T> withPixels(name: String, bytes: Int, use: (ByteBuffer) -> T): T {
        val shared = HexagonDsp.allocateShared(bytes)
        if (shared != null) try { return use(shared) } finally { HexagonDsp.releaseShared(shared) }
        val memory = SharedMemory.create(name, bytes)
        try {
            val pixels = memory.mapReadWrite().order(ByteOrder.nativeOrder())
            try { return use(pixels) } finally { SharedMemory.unmap(pixels) }
        } finally { memory.close() }
    }
    external fun preview(encoded: ByteArray): ByteArray
    private external fun useDspCoder(coder: Long)

    fun compressMetadata(bytes: ByteArray): ByteArray {
        require(bytes.isNotEmpty())
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        try {
            deflater.setInput(bytes)
            deflater.finish()
            val output = ByteArrayOutputStream(bytes.size / 4 + 64)
            val chunk = ByteArray(64 * 1024)
            while (!deflater.finished()) output.write(chunk, 0, deflater.deflate(chunk))
            return output.toByteArray()
        } finally { deflater.end() }
    }

    fun decompressMetadata(bytes: ByteArray, maximum: Int): ByteArray {
        require(bytes.isNotEmpty() && maximum > 0)
        val inflater = Inflater()
        try {
            inflater.setInput(bytes)
            val output = ByteArrayOutputStream(minOf(maximum, bytes.size * 4 + 64))
            val chunk = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(chunk)
                require(count > 0 || !inflater.needsInput() && !inflater.needsDictionary())
                require(output.size() + count <= maximum)
                output.write(chunk, 0, count)
            }
            require(inflater.remaining == 0)
            return output.toByteArray()
        } finally { inflater.end() }
    }
}
