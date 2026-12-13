package com.unspektrawesome.camera.session;

import android.hardware.HardwareBuffer;
import android.hardware.camera2.CaptureResult;
import android.media.Image;

import com.unspektrawesome.burst.RawFrameCompression;
import com.unspektrawesome.camera.RawOutput;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;

/**
 * Expands viewfinder frames that the camera delivers as packed 14-bit samples inside a 16-bit RAW buffer.
 * The result is the kind of buffer the camera normally delivers, so the GPU reads it without another copy.
 */
final class PackedRawUnpacker implements AutoCloseable {
    // The renderer's queue, the frame being drawn and the frame being expanded.
    private static final int BUFFERS = RawFrameConsumer.MAX_QUEUED_FRAMES + 2;

    private final int width;
    private final int height;
    private final ArrayDeque<HardwareBuffer> free = new ArrayDeque<>();
    private int allocated;
    private boolean closed;

    PackedRawUnpacker(int width, int height) {
        if (width % 4 != 0) throw new IllegalArgumentException("Invalid RAW session options");
        this.width = width;
        this.height = height;
    }

    /**
     * The camera describes these frames with the levels of its 10-bit streams, so the levels are raised to 14 bits too.
     * Returns a frame with its own buffer, or null while every buffer is still in use.
     */
    RawHardwareFrame unpack(Image image, RawCaptureMetadata metadata, RawOutput output, CaptureResult result) {
        HardwareBuffer buffer = take();
        if (buffer == null) return null;
        ByteBuffer samples;
        try {
            samples = RawFrameCompression.unpack14(image.getPlanes()[0].getBuffer(), buffer, width, height, width / 4 * 7);
        } catch (RuntimeException error) {
            recycle(buffer);
            throw error;
        }
        return new RawHardwareFrame(buffer, samples, metadata.withSampleBits(14), output, samples.capacity() / height,
                result, null, () -> {
                    RawFrameCompression.endRead(buffer);
                    recycle(buffer);
                });
    }

    private synchronized HardwareBuffer take() {
        HardwareBuffer buffer = free.pollFirst();
        if (buffer != null || closed || allocated >= BUFFERS) return buffer;
        buffer = RawFrameCompression.rawBuffer(width, height);
        allocated++;
        return buffer;
    }

    private synchronized void recycle(HardwareBuffer buffer) {
        if (closed) buffer.close();
        else free.addFirst(buffer);
    }

    /** Buffers that are still being shown are freed when their frames are released. */
    @Override public synchronized void close() {
        closed = true;
        while (!free.isEmpty()) free.pollFirst().close();
    }
}
