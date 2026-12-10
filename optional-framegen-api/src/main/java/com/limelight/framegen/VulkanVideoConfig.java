package com.limelight.framegen;

public final class VulkanVideoConfig {
    public final int width;
    public final int height;
    public final boolean hdr;
    public final int upscaleHeight;
    public final float sharpness;
    public final boolean frameGenerationEnabled;
    public final int sourceFps;
    public final float displayHz;

    public VulkanVideoConfig(int width,
                             int height,
                             boolean hdr,
                             int upscaleHeight,
                             float sharpness,
                             boolean frameGenerationEnabled,
                             int sourceFps,
                             float displayHz) {
        this.width = width;
        this.height = height;
        this.hdr = hdr;
        this.upscaleHeight = Math.max(0, upscaleHeight);
        this.sharpness = sharpness;
        this.frameGenerationEnabled = frameGenerationEnabled;
        this.sourceFps = Math.max(0, sourceFps);
        this.displayHz = displayHz;
    }
}
