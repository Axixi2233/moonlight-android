package com.limelight.vulkan;

import com.limelight.framegen.FrameGenTimestamp;
import com.limelight.framegen.VulkanFrameGenState;
import com.limelight.framegen.VulkanFrameStats;

import java.util.Locale;

/**
 * Pure formatting and pacing-target helpers for the optional Vulkan render mode and
 * 2x optical-flow frame generation HUD.
 */
public final class VulkanPerfFormatter {
    private static final int COLOR_RUNNING = 0xFF70E894;
    private static final int COLOR_STANDBY = 0xFFFFC65C;
    private static final int COLOR_UNAVAILABLE = 0xFFFF8686;
    private static final int COLOR_WHITE = 0xFFFFFFFF;

    private VulkanPerfFormatter() {
    }

    public static int computeDesiredDisplayFps(int sourceFps,
                                               boolean vulkanRendering,
                                               boolean frameGenEnabled) {
        if (vulkanRendering && frameGenEnabled && FrameGenTimestamp.isSupportedSourceFps(sourceFps)) {
            return sourceFps * 2;
        }
        return sourceFps;
    }

    public static int computeUpscaleHeight(String fsrTarget) {
        if ("4k".equalsIgnoreCase(fsrTarget)) {
            return 2160;
        }
        if ("2k".equalsIgnoreCase(fsrTarget)) {
            return 1440;
        }
        return 0;
    }

    public static String formatLiteBadge(VulkanFrameStats stats) {
        if (stats == null || !stats.frameGenerationEnabled
                || stats.state != VulkanFrameGenState.RUNNING) {
            return null;
        }
        return "2x";
    }

    public static String formatLiteFps(float sourceFps, float outputFps, VulkanFrameStats stats) {
        if (stats != null && stats.frameGenerationEnabled
                && stats.state == VulkanFrameGenState.RUNNING
                && outputFps > 0.5f) {
            return String.format(Locale.US, "%.0f→%.0f", sourceFps, outputFps);
        }
        return String.format(Locale.US, "%.2f", sourceFps);
    }

    public static String formatFullTargetFps(int targetFps, VulkanFrameStats stats) {
        if (stats != null && stats.frameGenerationEnabled && stats.targetFps > 0) {
            return targetFps + " FPS（插帧目标 " + stats.targetFps + " FPS）";
        }
        return targetFps + " FPS";
    }

    public static String formatFullRealtimeFps(float sourceFps,
                                               float realFps,
                                               float genFps,
                                               VulkanFrameStats stats) {
        if (stats != null && stats.frameGenerationEnabled
                && stats.state == VulkanFrameGenState.RUNNING
                && (realFps + genFps) > 0.5f) {
            float totalOut = realFps + genFps;
            return String.format(Locale.US, "%.1f FPS（源 %.1f + 插 %.1f）",
                    totalOut, realFps, genFps);
        }
        return String.format(Locale.US, "%.1f FPS", sourceFps);
    }

    public static String formatFrameGenStatusText(VulkanFrameStats stats) {
        if (stats == null || !stats.frameGenerationEnabled) {
            return "关闭";
        }
        switch (stats.state) {
            case RUNNING:
                return stats.maxWorkMs > 0.0
                        ? String.format(Locale.US, "运行中（2x · 峰值 %.1f ms）", stats.maxWorkMs)
                        : "运行中（2x）";
            case WAITING_REFRESH_RATE:
                if (stats.targetFps > 0 && stats.displayHz > 0f) {
                    return String.format(Locale.US, "等待刷新率（需 %dHz，当前 %.0fHz）",
                            stats.targetFps, stats.displayHz);
                }
                return "等待高刷显示模式";
            case WARMING_UP:
            case WAITING:
                return "预热中";
            case ORIGINAL_OUTPUT:
                return "原帧直出（负载/跳帧保护）";
            case UNAVAILABLE:
                return "不可用（帧率/分辨率/设备不支持）";
            case DISABLED:
            default:
                return "关闭";
        }
    }

    public static int getFrameGenStatusColor(VulkanFrameStats stats) {
        if (stats == null || !stats.frameGenerationEnabled) {
            return COLOR_WHITE;
        }
        switch (stats.state) {
            case RUNNING:
                return COLOR_RUNNING;
            case WAITING_REFRESH_RATE:
            case WARMING_UP:
            case WAITING:
            case ORIGINAL_OUTPUT:
                return COLOR_STANDBY;
            case UNAVAILABLE:
                return COLOR_UNAVAILABLE;
            default:
                return COLOR_WHITE;
        }
    }

    public static String buildRenderPipelineText(boolean vulkanFallback,
                                                 boolean fsrEnabled,
                                                 String fsrTargetName,
                                                 boolean hdr,
                                                 VulkanFrameStats stats) {
        if (vulkanFallback) {
            return "系统直出（Vulkan降级）";
        }
        StringBuilder sb = new StringBuilder("Vulkan");
        boolean hasStage = false;
        if (stats != null && stats.frameGenerationEnabled) {
            sb.append(stats.state == VulkanFrameGenState.RUNNING ? " → 插帧 2x" : " → 插帧待机");
            hasStage = true;
        }
        if (fsrEnabled) {
            sb.append(" → FSR ").append(fsrTargetName).append(hdr ? " HDR" : " SDR");
            hasStage = true;
        }
        if (!hasStage) {
            sb.append("直通");
        }
        return sb.toString();
    }
}
