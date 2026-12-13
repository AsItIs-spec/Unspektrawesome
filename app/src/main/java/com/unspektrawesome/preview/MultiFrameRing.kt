package com.unspektrawesome.preview

import android.app.ActivityManager
import android.content.Context
import android.hardware.camera2.CaptureResult
import android.os.SystemClock
import com.unspektrawesome.burst.BurstBufferPool
import com.unspektrawesome.burst.RawFrameCompression
import com.unspektrawesome.camera.RawFormat
import com.unspektrawesome.camera.RawOutput
import com.unspektrawesome.camera.SensorMetadata
import com.unspektrawesome.camera.session.RawCaptureMetadata
import com.unspektrawesome.camera.session.RawHardwareFrame
import com.unspektrawesome.diagnostics.InternalLogRecorder
import com.unspektrawesome.dsp.HexagonDsp
import com.unspektrawesome.settings.RawLevelCalibration
import com.unspektrawesome.vulkan.params.RawShaderParameters
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Keeps copies of the newest RAW preview frames so a photo can merge the frames before the shutter press.
 * Frames of two-byte samples whose white level fits in 10 or 12 bits are kept packed as RAW10 or RAW12, which
 * holds more frames in the same memory.
 */
internal class MultiFrameRing(context: Context) : AutoCloseable {
    /** [sensor] and [levels] give the white level photos use, which decides whether frames can be packed. */
    data class Settings(
        val enabled: Boolean,
        val frames: Int,
        val sensor: SensorMetadata? = null,
        val levels: RawLevelCalibration? = null,
    ) {
        companion object { val DISABLED = Settings(false, 0) }
    }

    /** [source] is the camera's output; [output] the layout the frame is kept in, packed when it differs. */
    class Frame internal constructor(
        private val storage: BurstBufferPool.Lease,
        val metadata: RawCaptureMetadata,
        val source: RawOutput,
        val output: RawOutput,
        val rowBytes: Int,
        val captureResult: CaptureResult?,
    ) {
        /** Highest code the kept layout holds; codes above it were stored as it. */
        val largestCode: Int get() = when (output.format) {
            RawFormat.RAW10 -> 1023
            RawFormat.RAW12 -> 4095
            RawFormat.RAW_SENSOR -> 65535
        }

        val pixels: ByteBuffer get() = storage.pixels
        val receivedAtMs: Long = SystemClock.elapsedRealtime()
        private var references = 1

        @Synchronized internal fun retain(): Boolean {
            if (references == 0) return false
            references++
            return true
        }

        @Synchronized fun release() {
            if (references > 0 && --references == 0) storage.close()
        }

        fun candidate() = MultiFrameSelection.Candidate(
            metadata.sensorTimestampNs, metadata.exposureTimeNs, metadata.sensitivityIso, metadata.focusDistanceDiopters,
            output.size.width, output.size.height, rowBytes, output.format.ordinal,
        )
    }

    private val context = context.applicationContext
    private val copier = Executors.newSingleThreadExecutor { Thread(it, "merge-frames") }
    private val buffers = BurstBufferPool(0, dspShared = true)
    private val lock = Any()
    private val ring = ArrayDeque<Frame>()
    private val pending = AtomicInteger()
    private val droppedFrames = AtomicLong()
    @Volatile private var closed = false
    @Volatile private var generation = 0L
    private var capacity = 0
    private var frameBytes = 0L
    private var requestedFrames = 0
    private var levels: Pair<SensorMetadata?, RawLevelCalibration?>? = null

    val dropped: Long get() = droppedFrames.get()
    val buffered: Int get() = synchronized(lock) { ring.size }

    fun offer(frame: RawHardwareFrame, settings: Settings) {
        if (closed) return
        if (!settings.enabled || settings.frames < MultiFrameSelection.MIN_FRAMES) {
            if (buffered > 0) reset()
            return
        }
        // Packed frames hold codes up to the white level they were kept with, so new levels start a new ring.
        val frameLevels = settings.sensor to settings.levels
        if (levels != frameLevels) {
            if (levels != null) reset()
            levels = frameLevels
        }
        val width = frame.output.size.width
        if (width % 2 != 0 || frame.output.format == RawFormat.RAW10 && width % 4 != 0) return
        if (pending.get() >= 2) { droppedFrames.incrementAndGet(); return }
        val lease = frame.retain() ?: return
        val token = generation
        pending.incrementAndGet()
        try {
            copier.execute {
                try { copy(lease.frame, settings, token) }
                catch (error: Throwable) { InternalLogRecorder.error("MultiFrame", "copy_failed", error) }
                finally { lease.close(); pending.decrementAndGet() }
            }
        } catch (error: RejectedExecutionException) {
            lease.close()
            pending.decrementAndGet()
        }
    }

    private fun copy(frame: RawHardwareFrame, settings: Settings, token: Long) {
        val entry = store(frame, settings) { size ->
            val storage = synchronized(lock) {
                if (closed || token != generation) return
                plan(size.toLong(), settings.frames)
                if (capacity < MultiFrameSelection.MIN_FRAMES) return
                buffers.acquire(size)
            }
            storage ?: run { droppedFrames.incrementAndGet(); return }
        } ?: return
        val output = entry.output
        val rowBytes = entry.rowBytes
        synchronized(lock) {
            if (closed || token != generation) { entry.release(); return }
            val last = ring.lastOrNull()
            if (last != null && (last.output != output || last.rowBytes != rowBytes ||
                    last.metadata.sensorTimestampNs >= entry.metadata.sensorTimestampNs)) clearLocked()
            ring.addLast(entry)
            while (ring.size > capacity) ring.removeFirst().release()
        }
    }

    /** Sizes the ring from the requested frame count and the memory the device can spare. */
    private fun plan(size: Long, frames: Int) {
        val requested = frames.coerceIn(MultiFrameSelection.MIN_FRAMES, MultiFrameSelection.MAX_FRAMES)
        if (size == frameBytes && requested == requestedFrames) return
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val limit = minOf(info.totalMem * 3 / 10, (info.availMem + buffers.allocatedBytes) / 2).coerceAtLeast(0)
        // The pool holds the ring twice over so frames retained by a running merge do not starve new frames.
        val affordable = (limit / (size * 2)).coerceAtMost(requested.toLong()).toInt()
        capacity = if (affordable >= MultiFrameSelection.MIN_FRAMES) affordable else 0
        frameBytes = size
        requestedFrames = requested
        // With memory to spare, a second photo can wait to merge while the ring still takes new frames.
        val rings = if (limit >= size * (capacity * 3 + 2)) 3 else 2
        buffers.resize(size * (capacity * rings + 2))
        while (ring.size > capacity) ring.removeFirst().release()
        InternalLogRecorder.event("MultiFrame", "ring frames=$requested capacity=$capacity rings=$rings frame_bytes=$size limit_bytes=$limit")
    }

    /** Waits briefly for frames that are still being copied, so the newest frame is the one shown at the shutter press. */
    fun awaitPendingCopies(timeoutMs: Long) {
        if (closed || pending.get() == 0) return
        try { copier.submit {}.get(timeoutMs, TimeUnit.MILLISECONDS) } catch (_: Exception) {}
    }

    /** Returns up to [maximum] newest frames, newest first. Each frame must be released by the caller. */
    /** True when the newest frame arrived within [maxAgeMs]. */
    fun hasFreshFrame(maxAgeMs: Long): Boolean = synchronized(lock) {
        ring.lastOrNull()?.let { SystemClock.elapsedRealtime() - it.receivedAtMs <= maxAgeMs } == true
    }

    /**
     * Waits until [count] frames, or as many as the ring holds, arrived after [sinceMs], or [timeoutMs] passed.
     * Returns how many fresh frames there are.
     */
    fun awaitFreshFrames(sinceMs: Long, count: Int, timeoutMs: Long): Int {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            val fresh = synchronized(lock) { ring.count { it.receivedAtMs >= sinceMs } to capacity }
            if (closed || fresh.first >= minOf(count, fresh.second).coerceAtLeast(1) ||
                SystemClock.elapsedRealtime() >= deadline) return fresh.first
            try { Thread.sleep(20) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return fresh.first }
        }
    }

    fun snapshot(maximum: Int): List<Frame> = synchronized(lock) {
        val frames = ring.takeLast(maximum.coerceAtLeast(0)).asReversed()
        frames.filter { it.retain() }
    }

    fun reset() {
        synchronized(lock) {
            generation++
            clearLocked()
            buffers.reset()
        }
    }

    private fun clearLocked() {
        ring.forEach { it.release() }
        ring.clear()
    }

    override fun close() {
        closed = true
        reset()
        copier.shutdown()
        synchronized(lock) { buffers.close() }
    }

    companion object {
        /** Copies [frame] into memory from [acquire], packed when its values allow it. Null when the frame is too large. */
        inline fun store(frame: RawHardwareFrame, settings: Settings, acquire: (Int) -> BurstBufferPool.Lease): Frame? {
            val source = frame.output
            val kept = keptFormat(frame, settings)
            val output = if (kept == source.format) source
                else RawOutput(kept, source.size, source.minimumFrameDurationNs, source.stallDurationNs, source.maximumResolutionMode)
            val rowBytes = packedRowBytes(source.size.width, output.format)
            val size = rowBytes.toLong() * source.size.height
            return if (size > Int.MAX_VALUE) null else copyInto(acquire(size.toInt()), frame, output, rowBytes)
        }

        fun copyInto(storage: BurstBufferPool.Lease, frame: RawHardwareFrame, output: RawOutput, rowBytes: Int): Frame {
            val source = frame.output
            val width = source.size.width
            val height = source.size.height
            try {
                val copied = if (output === source)
                    HexagonDsp.copyRows(frame.hardwareBuffer, frame.packedRawBytes, storage.pixels, rowBytes, height, frame.rowStrideBytes)
                else HexagonDsp.packRows(frame.hardwareBuffer, frame.packedRawBytes, storage.pixels, width, height,
                    frame.rowStrideBytes, output.format.ordinal)
                if (copied == HexagonDsp.ROWS_MEMORY_REFUSED) storage.refusedByDsp()
                if (copied != HexagonDsp.ROWS_COPIED) {
                    if (output === source)
                        RawFrameCompression.copy(frame.packedRawBytes, storage.pixels, width, height, frame.rowStrideBytes, output.format.ordinal)
                    else RawFrameCompression.pack(frame.packedRawBytes, storage.pixels, width, height, frame.rowStrideBytes, output.format.ordinal)
                }
                return Frame(storage, frame.metadata, source, output, rowBytes, frame.captureResult)
            } catch (error: Throwable) {
                storage.close()
                throw error
            }
        }

        /** The layout a frame is kept in: RAW10 or RAW12 for two-byte samples whose white level fits, else the camera's. */
        fun keptFormat(frame: RawHardwareFrame, settings: Settings): RawFormat {
            val format = frame.output.format
            val sensor = settings.sensor ?: return format
            val levels = settings.levels ?: return format
            if (format != RawFormat.RAW_SENSOR) return format
            val white = RawShaderParameters.whiteLevel(sensor, frame.metadata, levels) ?: return format
            val width = frame.output.size.width
            return when {
                white <= 1023 && width % 4 == 0 -> RawFormat.RAW10
                white <= 4095 && width % 2 == 0 -> RawFormat.RAW12
                else -> format
            }
        }

        fun packedRowBytes(width: Int, format: RawFormat): Int = when (format) {
            RawFormat.RAW_SENSOR -> width * 2
            RawFormat.RAW10 -> (width + 3) / 4 * 5
            RawFormat.RAW12 -> (width + 1) / 2 * 3
        }
    }
}
