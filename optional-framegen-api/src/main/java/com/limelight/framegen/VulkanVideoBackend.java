package com.limelight.framegen;

import android.view.Surface;

public interface VulkanVideoBackend {
    boolean isAvailable();

    boolean create(Surface displaySurface, VulkanVideoConfig config);

    Surface getInputSurface();

    boolean setDisplaySurface(Surface displaySurface);

    void setDisplayRefreshRate(float hz);

    void setFrameGenerationEnabled(boolean enabled);

    void setHdrMetadata(byte[] metadata);

    VulkanFrameStats getStats();

    void release();
}
