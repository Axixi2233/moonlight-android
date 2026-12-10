package com.limelight.framegen;

public enum VulkanFrameGenState {
    DISABLED(0),
    WAITING(1),
    UNAVAILABLE(2),
    WAITING_REFRESH_RATE(3),
    WARMING_UP(4),
    ORIGINAL_OUTPUT(5),
    RUNNING(6);

    public final int code;

    VulkanFrameGenState(int code) {
        this.code = code;
    }

    public static VulkanFrameGenState fromCode(int code) {
        for (VulkanFrameGenState state : values()) {
            if (state.code == code) {
                return state;
            }
        }
        return WAITING;
    }
}
