package com.limelight.framegen;

import android.view.Surface;

public final class NoOpVulkanVideoBackend implements VulkanVideoBackend {
    public static final NoOpVulkanVideoBackend INSTANCE = new NoOpVulkanVideoBackend();

    private NoOpVulkanVideoBackend() {
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public boolean create(Surface displaySurface, VulkanVideoConfig config) {
        return false;
    }

    @Override
    public Surface getInputSurface() {
        return null;
    }

    @Override
    public boolean setDisplaySurface(Surface displaySurface) {
        return false;
    }

    @Override
    public void setDisplayRefreshRate(float hz) {
    }

    @Override
    public void setFrameGenerationEnabled(boolean enabled) {
    }

    @Override
    public void setHdrMetadata(byte[] metadata) {
    }

    @Override
    public VulkanFrameStats getStats() {
        return VulkanFrameStats.EMPTY;
    }

    @Override
    public void release() {
    }
}
