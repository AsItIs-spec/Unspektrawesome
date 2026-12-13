package com.unspektrawesome.camera.session;

public interface RawStillCaptureCallback {
    default void onStillCaptureRequested(long exposureTimeNs) { }

    default void onStillCaptureStarted(long exposureTimeNs) { }

    default void onStillCaptureCanceled() { }

    /**
     * Called with the full-resolution buffer still owned by its Image. A photo of several frames calls this for each
     * one, and those frames can be retained.
     */
    void onStillFrame(RawHardwareFrame frame);

    /** Called after the last frame of a photo of several frames. Frames the camera failed to deliver are left out. */
    default void onStillFramesFinished() { }

    /** Called after resumePreview has restored the RAW repeating request. */
    void onPreviewResumed();

    /** Reports a recoverable still-capture failure. Preview can still be resumed. */
    void onStillCaptureError(Camera2RawSession.SessionError error);
}
