package com.limelight.binding.input;

import android.view.MotionEvent;

/** Tracks middle-button transitions from devices that omit the bit from the button state. */
public final class MouseMiddleButtonState {
    private static final int NO_DEVICE = Integer.MIN_VALUE;

    private int fallbackDeviceId = NO_DEVICE;

    public int normalize(int deviceId, int action, int actionButton, int buttons) {
        if (actionButton == MotionEvent.BUTTON_TERTIARY) {
            if (action == MotionEvent.ACTION_BUTTON_PRESS) {
                if ((buttons & MotionEvent.BUTTON_TERTIARY) == 0) {
                    fallbackDeviceId = deviceId;
                }
                return buttons | MotionEvent.BUTTON_TERTIARY;
            }
            if (action == MotionEvent.ACTION_BUTTON_RELEASE) {
                buttons &= ~MotionEvent.BUTTON_TERTIARY;
                if (fallbackDeviceId == deviceId) {
                    clearFallback();
                }
            }
        }

        if (action == MotionEvent.ACTION_CANCEL && fallbackDeviceId == deviceId) {
            clearFallback();
            buttons &= ~MotionEvent.BUTTON_TERTIARY;
        }
        if (fallbackDeviceId != NO_DEVICE) {
            buttons |= MotionEvent.BUTTON_TERTIARY;
        }
        return buttons;
    }

    public boolean clearFallback() {
        boolean wasPressed = fallbackDeviceId != NO_DEVICE;
        fallbackDeviceId = NO_DEVICE;
        return wasPressed;
    }
}
