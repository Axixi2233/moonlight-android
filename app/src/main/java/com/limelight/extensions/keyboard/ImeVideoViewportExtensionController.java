package com.limelight.extensions.keyboard;

import android.graphics.RectF;

import com.limelight.ui.video.VideoZoomController;

/** Keeps the current handset video size and moves it above a docked keyboard. */
final class ImeVideoViewportExtensionController {
    private final VideoZoomController videoZoomController;
    private final Runnable videoOffsetChanged;
    private final RectF videoRect = new RectF();

    ImeVideoViewportExtensionController(VideoZoomController videoZoomController,
                                        Runnable videoOffsetChanged) {
        this.videoZoomController = videoZoomController;
        this.videoOffsetChanged = videoOffsetChanged;
    }

    void update(int hostWidth, int hostHeight, int keyboardTop) {
        if (!videoZoomController.getHandsetVideoRectBeforeImeOffset(videoRect)
                || videoRect.right <= 0 || videoRect.left >= hostWidth) {
            clear();
            return;
        }
        setOffset(calculateVideoOffset(hostHeight, keyboardTop, videoRect.top, videoRect.bottom));
    }

    static float calculateVideoOffset(int hostHeight, int keyboardTop, float videoTop,
                                      float videoBottom) {
        float visibleBottom = Math.min(hostHeight, videoBottom);
        float visibleTop = Math.max(0f, videoTop);
        float coveredTop = Math.max(0, keyboardTop);
        if (visibleBottom <= Math.max(visibleTop, coveredTop)) {
            return 0f;
        }
        return coveredTop - visibleBottom;
    }

    void clear() {
        setOffset(0f);
    }

    private void setOffset(float offset) {
        if (videoZoomController.setImeOffsetY(offset)) {
            videoOffsetChanged.run();
        }
    }
}
