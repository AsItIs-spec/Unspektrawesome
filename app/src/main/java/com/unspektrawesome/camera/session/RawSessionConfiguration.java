package com.unspektrawesome.camera.session;

import com.unspektrawesome.camera.IntRange;
import com.unspektrawesome.camera.Size2d;
import java.util.Objects;

/** An exact stream combination, without automatic companion fallbacks. */
public final class RawSessionConfiguration {
    public final int companionFormat;
    public final Size2d companionSize;
    public final boolean physicalCompanion;
    public final IntRange fpsRange;
    public final boolean allowUnadvertisedRaw;
    public final long rawReaderUsage;
    public final Size2d auxiliaryJpegSize;
    public final long jpegReaderUsage;
    public final int startupDelayMs;
    public final boolean targetCompanion;
    public final int previewRequestTemplate;
    /** Stream use case of the full-size stream: the photo stream when there is one, otherwise the viewfinder stream. */
    public final long rawStreamUseCase;
    /** Size of a second RAW stream that only photo requests use, or null when photos come from the viewfinder stream. */
    public final Size2d photoSize;
    /** 14 when the camera fills RAW_SENSOR viewfinder frames with packed 14-bit samples, otherwise 0. */
    public final int packedRawBits;

    public RawSessionConfiguration(int companionFormat, Size2d companionSize,
                                   boolean physicalCompanion, IntRange fpsRange) {
        this(companionFormat, companionSize, physicalCompanion, fpsRange,
                false, 3L, null, 3L, 0);
    }

    public RawSessionConfiguration(int companionFormat, Size2d companionSize,
                                   boolean physicalCompanion, IntRange fpsRange,
                                   boolean allowUnadvertisedRaw, long rawReaderUsage,
                                   Size2d auxiliaryJpegSize, long jpegReaderUsage, int startupDelayMs) {
        this(companionFormat, companionSize, physicalCompanion, fpsRange, allowUnadvertisedRaw,
                rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage, startupDelayMs, true, 1);
    }

    public RawSessionConfiguration(int companionFormat, Size2d companionSize,
                                   boolean physicalCompanion, IntRange fpsRange,
                                   boolean allowUnadvertisedRaw, long rawReaderUsage,
                                   Size2d auxiliaryJpegSize, long jpegReaderUsage, int startupDelayMs,
                                   boolean targetCompanion, int previewRequestTemplate) {
        this(companionFormat, companionSize, physicalCompanion, fpsRange, allowUnadvertisedRaw,
                rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage, startupDelayMs,
                targetCompanion, previewRequestTemplate, 0L);
    }

    public RawSessionConfiguration(int companionFormat, Size2d companionSize,
                                   boolean physicalCompanion, IntRange fpsRange,
                                   boolean allowUnadvertisedRaw, long rawReaderUsage,
                                   Size2d auxiliaryJpegSize, long jpegReaderUsage, int startupDelayMs,
                                   boolean targetCompanion, int previewRequestTemplate, long rawStreamUseCase) {
        this(companionFormat, companionSize, physicalCompanion, fpsRange, allowUnadvertisedRaw,
                rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage, startupDelayMs,
                targetCompanion, previewRequestTemplate, rawStreamUseCase, null, 0);
    }

    public RawSessionConfiguration(int companionFormat, Size2d companionSize,
                                   boolean physicalCompanion, IntRange fpsRange,
                                   boolean allowUnadvertisedRaw, long rawReaderUsage,
                                   Size2d auxiliaryJpegSize, long jpegReaderUsage, int startupDelayMs,
                                   boolean targetCompanion, int previewRequestTemplate, long rawStreamUseCase,
                                   Size2d photoSize, int packedRawBits) {
        if (companionFormat != 0 && companionFormat != 34 && companionFormat != 35) {
            throw new IllegalArgumentException("Unsupported companion format");
        }
        if ((companionFormat == 0) != (companionSize == null)) {
            throw new IllegalArgumentException("Companion size and format must agree");
        }
        if (rawReaderUsage < 0 || (rawReaderUsage & 0xfL) != 3L
                || jpegReaderUsage < 0 || startupDelayMs < 0 || startupDelayMs > 5_000
                || (previewRequestTemplate != 1 && previewRequestTemplate != 2)
                || rawStreamUseCase < 0) {
            throw new IllegalArgumentException("Invalid RAW session options");
        }
        if (auxiliaryJpegSize != null && (auxiliaryJpegSize.width > 65_536
                || auxiliaryJpegSize.height > 65_536 || auxiliaryJpegSize.area() > Integer.MAX_VALUE / 2)) {
            throw new IllegalArgumentException("Auxiliary output is too large");
        }
        if (photoSize != null && (photoSize.width > 65_536 || photoSize.height > 65_536
                || photoSize.area() > Integer.MAX_VALUE / 2)) {
            throw new IllegalArgumentException("Invalid RAW session options");
        }
        if (packedRawBits != 0 && packedRawBits != 14) {
            throw new IllegalArgumentException("Invalid RAW session options");
        }
        this.companionFormat = companionFormat;
        this.companionSize = companionSize;
        this.physicalCompanion = physicalCompanion;
        this.fpsRange = Objects.requireNonNull(fpsRange);
        this.allowUnadvertisedRaw = allowUnadvertisedRaw;
        this.rawReaderUsage = rawReaderUsage;
        this.auxiliaryJpegSize = auxiliaryJpegSize;
        this.jpegReaderUsage = jpegReaderUsage;
        this.startupDelayMs = startupDelayMs;
        this.targetCompanion = targetCompanion;
        this.previewRequestTemplate = previewRequestTemplate;
        this.rawStreamUseCase = rawStreamUseCase;
        this.photoSize = photoSize;
        this.packedRawBits = packedRawBits;
    }

    public RawSessionConfiguration withFrameRate(IntRange range) {
        return new RawSessionConfiguration(companionFormat, companionSize, physicalCompanion, range,
                allowUnadvertisedRaw, rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage, startupDelayMs,
                targetCompanion, previewRequestTemplate, rawStreamUseCase,
                photoSize, packedRawBits);
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof RawSessionConfiguration)) return false;
        RawSessionConfiguration value = (RawSessionConfiguration) other;
        return companionFormat == value.companionFormat
                && Objects.equals(companionSize, value.companionSize)
                && physicalCompanion == value.physicalCompanion && fpsRange.equals(value.fpsRange)
                && allowUnadvertisedRaw == value.allowUnadvertisedRaw && rawReaderUsage == value.rawReaderUsage
                && Objects.equals(auxiliaryJpegSize, value.auxiliaryJpegSize)
                && jpegReaderUsage == value.jpegReaderUsage && startupDelayMs == value.startupDelayMs
                && targetCompanion == value.targetCompanion && previewRequestTemplate == value.previewRequestTemplate
                && rawStreamUseCase == value.rawStreamUseCase
                && Objects.equals(photoSize, value.photoSize)
                && packedRawBits == value.packedRawBits;
    }

    @Override public int hashCode() {
        return Objects.hash(companionFormat, companionSize, physicalCompanion, fpsRange,
                allowUnadvertisedRaw, rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage, startupDelayMs,
                targetCompanion, previewRequestTemplate, rawStreamUseCase,
                photoSize, packedRawBits);
    }
}
