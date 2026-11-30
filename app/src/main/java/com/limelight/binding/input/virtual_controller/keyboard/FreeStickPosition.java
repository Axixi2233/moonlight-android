package com.limelight.binding.input.virtual_controller.keyboard;

/** Maps displacement from a floating stick's touch origin to visual and controller positions. */
final class FreeStickPosition {
    // PR #792 uses a 20-pixel deadzone before applying maximum deflection.
    private static final float MAX_DEFLECTION_DEADZONE = 20f;

    float offsetX;
    float offsetY;
    float x;
    float y;

    void update(float dx, float dy, float travelRadius, boolean maximumDeflection) {
        offsetX = offsetY = x = y = 0;
        if (travelRadius <= 0 || !isFinite(travelRadius) || !isFinite(dx) || !isFinite(dy)) {
            return;
        }

        float distance = (float) Math.hypot(dx, dy);
        if (distance == 0) {
            return;
        }

        float visualScale = Math.min(1f, travelRadius / distance);
        offsetX = dx * visualScale;
        offsetY = dy * visualScale;

        // Keep the deadzone on every move, including after an active gesture returns to center.
        // Cap it for small controls so the deadzone cannot consume the whole stick travel.
        if (maximumDeflection && distance <= Math.min(MAX_DEFLECTION_DEADZONE, travelRadius / 2f)) {
            return;
        }

        float scale = 1f / (maximumDeflection ? distance : Math.max(travelRadius, distance));
        x = dx * scale;
        y = -dy * scale;
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
