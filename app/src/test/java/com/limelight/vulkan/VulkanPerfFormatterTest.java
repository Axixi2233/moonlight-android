package com.limelight.vulkan;

import com.limelight.framegen.VulkanFrameGenState;
import com.limelight.framegen.VulkanFrameStats;
import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VulkanPerfFormatterTest {
    @Test
    public void parsesVideoRenderModesAndFrameGenOptions() {
        assertEquals(PreferenceConfiguration.VideoRenderMode.SYSTEM,
                PreferenceConfiguration.parseVideoRenderMode("system"));
        assertEquals(PreferenceConfiguration.VideoRenderMode.GLES,
                PreferenceConfiguration.parseVideoRenderMode("gles"));
        assertEquals(PreferenceConfiguration.VideoRenderMode.VULKAN,
                PreferenceConfiguration.parseVideoRenderMode("vulkan"));
        assertEquals(PreferenceConfiguration.VideoRenderMode.SYSTEM,
                PreferenceConfiguration.parseVideoRenderMode("unknown"));

        assertEquals("vulkan",
                PreferenceConfiguration.toVideoRenderModePrefValue(PreferenceConfiguration.VideoRenderMode.VULKAN));
        assertTrue(PreferenceConfiguration.isVulkanFrameGenEnabled("2x"));
        assertFalse(PreferenceConfiguration.isVulkanFrameGenEnabled("off"));
        assertEquals("off", PreferenceConfiguration.normalizeVulkanFrameGenMode("invalid"));
    }

    @Test
    public void computesDesiredDisplayRefreshRateForSupportedFpsOnly() {
        assertEquals(60, VulkanPerfFormatter.computeDesiredDisplayFps(30, true, true));
        assertEquals(90, VulkanPerfFormatter.computeDesiredDisplayFps(45, true, true));
        assertEquals(120, VulkanPerfFormatter.computeDesiredDisplayFps(60, true, true));
        assertEquals(144, VulkanPerfFormatter.computeDesiredDisplayFps(72, true, true));
        assertEquals(90, VulkanPerfFormatter.computeDesiredDisplayFps(90, true, true));
        assertEquals(60, VulkanPerfFormatter.computeDesiredDisplayFps(60, true, false));
        assertEquals(60, VulkanPerfFormatter.computeDesiredDisplayFps(60, false, true));

        assertEquals(0, VulkanPerfFormatter.computeUpscaleHeight("off"));
        assertEquals(1440, VulkanPerfFormatter.computeUpscaleHeight("2k"));
        assertEquals(2160, VulkanPerfFormatter.computeUpscaleHeight("4k"));
    }

    @Test
    public void formatsLiteAndFullHudForActiveAndStandbyStates() {
        VulkanFrameStats running = new VulkanFrameStats(
                2, true, true, 120, 600, 600, 0, 0, 0, 0, 2.35, 120f, VulkanFrameGenState.RUNNING);
        assertEquals("2x", VulkanPerfFormatter.formatLiteBadge(running));
        assertEquals("60→120", VulkanPerfFormatter.formatLiteFps(60.0f, 119.8f, running));
        assertEquals("60 FPS（插帧目标 120 FPS）", VulkanPerfFormatter.formatFullTargetFps(60, running));
        assertEquals("119.4 FPS（源 59.8 + 插 59.6）",
                VulkanPerfFormatter.formatFullRealtimeFps(59.8f, 59.8f, 59.6f, running));
        assertEquals("运行中（2x · 峰值 2.4 ms）", VulkanPerfFormatter.formatFrameGenStatusText(running));
        assertEquals("Vulkan → 插帧 2x → FSR 2K HDR",
                VulkanPerfFormatter.buildRenderPipelineText(false, true, "2K", true, running));

        VulkanFrameStats waitingHz = new VulkanFrameStats(
                1, true, true, 120, 300, 0, 0, 0, 10, 0, 0.0, 60f, VulkanFrameGenState.WAITING_REFRESH_RATE);
        assertNull(VulkanPerfFormatter.formatLiteBadge(waitingHz));
        assertEquals("60.00", VulkanPerfFormatter.formatLiteFps(60.0f, 60.0f, waitingHz));
        assertEquals("等待刷新率（需 120Hz，当前 60Hz）",
                VulkanPerfFormatter.formatFrameGenStatusText(waitingHz));

        VulkanFrameStats disabled = new VulkanFrameStats(
                1, true, false, 0, 300, 0, 0, 0, 0, 0, 0.0, 120f, VulkanFrameGenState.DISABLED);
        assertNull(VulkanPerfFormatter.formatLiteBadge(disabled));
        assertEquals("Vulkan直通",
                VulkanPerfFormatter.buildRenderPipelineText(false, false, "关闭", false, disabled));
        assertEquals("系统直出（Vulkan降级）",
                VulkanPerfFormatter.buildRenderPipelineText(true, false, "关闭", false, disabled));
    }
}
