package com.unspektrawesome.preview

import android.app.ActivityManager
import android.content.Context
import com.unspektrawesome.burst.BurstBufferPool
import com.unspektrawesome.camera.RawOutput
import com.unspektrawesome.camera.session.RawHardwareFrame
import com.unspektrawesome.diagnostics.InternalLogRecorder
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * Stores the frames of a photo that the camera takes after the shutter press. Photos from a separate, larger photo
 * stream are merged from these, because the viewfinder frames are too small for them.
 */
internal class PhotoMergeFrames(context: Context) : AutoCloseable {
    private val context = context.applicationContext
    private val copier = Executors.newSingleThreadExecutor { Thread(it, "photo-frames") }
    private val buffers = BurstBufferPool(0, dspShared = true)
    private var limitBytes = 0L
    private var photoBytes = 0L
    /** Size of the last stored frame. Most frames are kept packed and take less than two bytes per sample. */
    private var stored: Pair<RawOutput, Long>? = null

    /** How many of [requested] frames of [output] fit in memory beside the photos that are still merging. */
    @Synchronized fun plan(output: RawOutput, requested: Int): Int {
        val frameBytes = stored?.takeIf { it.first == output }?.second ?: (output.size.area() * 2)
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        limitBytes = minOf(info.totalMem * 3 / 10, (info.availMem + buffers.allocatedBytes) / 2).coerceAtLeast(0)
        val frames = ((limitBytes - buffers.inUseBytes) / frameBytes).coerceIn(0, requested.toLong()).toInt()
        photoBytes = frames * frameBytes
        buffers.resize(limitBytes)
        InternalLogRecorder.event("MultiFrame", "photo_frames requested=$requested planned=$frames " +
            "in_use_bytes=${buffers.inUseBytes} limit_bytes=$limitBytes")
        return frames
    }

    @Synchronized private fun remember(output: RawOutput, bytes: Long) {
        val planned = stored?.takeIf { it.first == output }?.second ?: (output.size.area() * 2)
        if (planned == bytes) return
        photoBytes = photoBytes / planned * bytes
        stored = output to bytes
    }

    /** False while photos that are still merging hold the memory another photo like the last one needs. */
    @Synchronized fun hasRoom(): Boolean = buffers.inUseBytes.let { it == 0L || limitBytes - it >= photoBytes }

    fun begin(settings: MultiFrameRing.Settings) = Photo(settings)

    /** The frames of one photo, oldest first. */
    inner class Photo internal constructor(private val settings: MultiFrameRing.Settings) : AutoCloseable {
        private val frames = mutableListOf<MultiFrameRing.Frame>()
        private var abandoned = false

        /** Copies [frame] in the background. The camera image stays in use until then. */
        fun add(frame: RawHardwareFrame) {
            val lease = frame.retain() ?: return
            try {
                copier.execute {
                    try {
                        if (synchronized(this) { abandoned }) return@execute
                        val copy = MultiFrameRing.store(frame, settings) { size ->
                            remember(frame.output, size.toLong())
                            buffers.acquire(size) ?: run {
                                InternalLogRecorder.warning("MultiFrame", "photo_frame_skipped reason=memory")
                                return@execute
                            }
                        }
                        if (copy != null) synchronized(this) { if (abandoned) copy.release() else frames += copy }
                    } catch (error: Throwable) {
                        InternalLogRecorder.error("MultiFrame", "photo_frame_copy_failed", error)
                    } finally {
                        lease.close()
                    }
                }
            } catch (_: RejectedExecutionException) {
                lease.close()
            }
        }

        /** Waits for the last copy and hands over the frames, which the caller releases. */
        fun take(): List<MultiFrameRing.Frame> {
            runCatching { copier.submit {}.get(COPY_WAIT_SECONDS, TimeUnit.SECONDS) }
            return synchronized(this) {
                abandoned = true
                frames.toList().also { frames.clear() }
            }
        }

        override fun close(): Unit = synchronized(this) {
            abandoned = true
            frames.forEach { it.release() }
            frames.clear()
        }
    }

    /** Gives back the memory that no photo uses. */
    @Synchronized fun trim() = buffers.trimUnused(0)

    @Synchronized override fun close() {
        copier.shutdown()
        buffers.close()
    }

    private companion object { const val COPY_WAIT_SECONDS = 10L }
}
