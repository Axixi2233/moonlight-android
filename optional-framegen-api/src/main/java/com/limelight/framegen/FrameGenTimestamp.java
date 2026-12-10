package com.limelight.framegen;

/**
 * Shared frame-generation timestamp tagging and cadence math between the open-source host
 * decoder and the optional private Vulkan frame-generation module.
 */
public final class FrameGenTimestamp {
    public static final long SEQUENCE_MASK = 0xFFFL;
    public static final long TIMESTAMP_TAG_MASK = 0xFF000L;
    public static final long TIMESTAMP_TAG = 0x6A000L;

    public static final int MAX_INPUT_WIDTH = 3840;
    public static final int MAX_INPUT_HEIGHT = 2160;

    private FrameGenTimestamp() {
    }

    /**
     * Keep the Surface timestamp close to CLOCK_MONOTONIC while carrying a 12-bit frame
     * sequence number so the native renderer can detect dropped/skipped decoded frames.
     */
    public static long encodeSurfaceTimestamp(long nowNs, long sequence) {
        return (nowNs & ~(TIMESTAMP_TAG_MASK | SEQUENCE_MASK))
                | TIMESTAMP_TAG
                | (sequence & SEQUENCE_MASK);
    }

    public static boolean hasSequence(long timestamp) {
        return (timestamp & TIMESTAMP_TAG_MASK) == TIMESTAMP_TAG;
    }

    public static long sequenceGap(long current, long previous) {
        return (current - previous) & SEQUENCE_MASK;
    }

    public static boolean isSupportedSourceFps(int sourceFps) {
        return sourceFps == 30 || sourceFps == 45 || sourceFps == 60 || sourceFps == 72;
    }

    public static boolean supportsCadence(float displayHz, int outputFps) {
        if (outputFps <= 0 || displayHz <= 0f || Float.isNaN(displayHz) || Float.isInfinite(displayHz)) {
            return false;
        }
        float multiple = Math.round(displayHz / (float) outputFps);
        return multiple >= 1.0f && Math.abs(displayHz - multiple * outputFps) <= multiple;
    }

    public static boolean isSupportedInputSize(int width, int height) {
        return width > 0 && height > 0
                && Math.max(width, height) <= MAX_INPUT_WIDTH
                && Math.min(width, height) <= MAX_INPUT_HEIGHT;
    }
}
