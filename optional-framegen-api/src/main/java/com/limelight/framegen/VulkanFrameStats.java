package com.limelight.framegen;

public final class VulkanFrameStats {
    public static final VulkanFrameStats EMPTY = new VulkanFrameStats(
            0, false, false, 0, 0L, 0L, 0L, 0L, 0L, 0L, 0.0, 0f, VulkanFrameGenState.DISABLED);

    /** -1: render failure, 0: waiting, 1: presenting, 2: presenting with FSR. */
    public final int status;
    public final boolean frameGenerationReady;
    public final boolean frameGenerationEnabled;
    public final int targetFps;
    public final long realFrames;
    public final long generatedFrames;
    public final long skippedMidpoints;
    public final long lateMidpoints;
    public final long refreshBypasses;
    public final long sequenceGaps;
    public final double maxWorkMs;
    public final float displayHz;
    public final VulkanFrameGenState state;

    public VulkanFrameStats(int status,
                            boolean frameGenerationReady,
                            boolean frameGenerationEnabled,
                            int targetFps,
                            long realFrames,
                            long generatedFrames,
                            long skippedMidpoints,
                            long lateMidpoints,
                            long refreshBypasses,
                            long sequenceGaps,
                            double maxWorkMs,
                            float displayHz,
                            VulkanFrameGenState state) {
        this.status = status;
        this.frameGenerationReady = frameGenerationReady;
        this.frameGenerationEnabled = frameGenerationEnabled;
        this.targetFps = targetFps;
        this.realFrames = realFrames;
        this.generatedFrames = generatedFrames;
        this.skippedMidpoints = skippedMidpoints;
        this.lateMidpoints = lateMidpoints;
        this.refreshBypasses = refreshBypasses;
        this.sequenceGaps = sequenceGaps;
        this.maxWorkMs = maxWorkMs;
        this.displayHz = displayHz;
        this.state = state != null ? state : VulkanFrameGenState.WAITING;
    }
}
