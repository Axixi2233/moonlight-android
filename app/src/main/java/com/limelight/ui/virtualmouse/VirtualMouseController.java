package com.limelight.ui.virtualmouse;

import android.os.Handler;
import android.os.Looper;

/**
 * Owns the virtual mouse state machine and guarantees that remote button/scroll state is released
 * when a gesture, overlay, window, or stream lifecycle is interrupted.
 */
public final class VirtualMouseController {
    interface Listener {
        void onVirtualMouseStateChanged();
    }

    interface Scheduler {
        void postDelayed(Runnable action, long delayMs);

        void removeCallbacks(Runnable action);

        void clearAll();
    }

    private static final class MainLooperScheduler implements Scheduler {
        private final Handler handler = new Handler(Looper.getMainLooper());

        @Override
        public void postDelayed(Runnable action, long delayMs) {
            handler.postDelayed(action, delayMs);
        }

        @Override
        public void removeCallbacks(Runnable action) {
            handler.removeCallbacks(action);
        }

        @Override
        public void clearAll() {
            handler.removeCallbacksAndMessages(null);
        }
    }

    private static final long MIDDLE_CLICK_DURATION_MS = 80L;
    static final long SCROLL_REPEAT_SLOW_MS = 125L;
    static final long SCROLL_REPEAT_FAST_MS = 45L;

    private final VirtualMouseState state = new VirtualMouseState();
    private final RemoteMouseSink sink;
    private final Scheduler scheduler;

    private Listener listener;
    private int middleClickGeneration;
    private Runnable pendingMiddleRelease;
    private long scrollRepeatIntervalMs = SCROLL_REPEAT_SLOW_MS;
    private boolean pendingAbsolutePositionSync;

    private final Runnable scrollRepeater = new Runnable() {
        @Override
        public void run() {
            if (!canSendInput()
                    || state.mode != VirtualMouseState.Mode.DIRECTION_SCROLL
                    || state.activeScrollDirection == VirtualMouseState.ScrollDirection.NONE) {
                return;
            }

            sendScrollTick(state.activeScrollDirection);
            scheduler.postDelayed(this, scrollRepeatIntervalMs);
        }
    };

    public VirtualMouseController(RemoteMouseSink sink) {
        this(sink, new MainLooperScheduler());
    }

    VirtualMouseController(RemoteMouseSink sink, Scheduler scheduler) {
        this.sink = sink;
        this.scheduler = scheduler;
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    boolean isEnabled() {
        return state.enabledForCurrentStream;
    }

    boolean isInputSuppressed() {
        return state.inputSuppressed;
    }

    VirtualMouseState.Mode getMode() {
        return state.mode;
    }

    float getCursorNormalizedX() {
        return state.cursorNormalizedX;
    }

    float getCursorNormalizedY() {
        return state.cursorNormalizedY;
    }

    float getCompactCenterRatioX() {
        return state.compactCenterRatioX;
    }

    float getCompactCenterRatioY() {
        return state.compactCenterRatioY;
    }

    boolean isLeftPressed() {
        return state.leftPressed;
    }

    boolean isRightPressed() {
        return state.rightPressed;
    }

    VirtualMouseState.ScrollDirection getActiveScrollDirection() {
        return state.activeScrollDirection;
    }

    void enable() {
        cancelActiveInteractions();
        state.enabledForCurrentStream = true;
        state.mode = VirtualMouseState.Mode.EXPANDED;
        pendingAbsolutePositionSync = true;
        notifyStateChanged();
    }

    void disable() {
        cancelActiveInteractions();
        state.enabledForCurrentStream = false;
        state.mode = VirtualMouseState.Mode.HIDDEN;
        pendingAbsolutePositionSync = false;
        notifyStateChanged();
    }

    void setInputSuppressed(boolean suppressed) {
        if (state.inputSuppressed == suppressed) {
            if (suppressed) {
                cancelActiveInteractions();
            }
            return;
        }

        if (suppressed) {
            cancelActiveInteractions();
        }
        state.inputSuppressed = suppressed;
        notifyStateChanged();
    }

    void expand() {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.COMPACT) {
            return;
        }
        state.mode = VirtualMouseState.Mode.EXPANDED;
        pendingAbsolutePositionSync = true;
        notifyStateChanged();
    }

    boolean needsAbsolutePositionSync() {
        return pendingAbsolutePositionSync
                && canSendInput()
                && state.mode == VirtualMouseState.Mode.EXPANDED;
    }

    void collapse() {
        if (!state.enabledForCurrentStream) {
            return;
        }
        cancelActiveInteractions();
        state.mode = VirtualMouseState.Mode.COMPACT;
        notifyStateChanged();
    }

    void setCompactCenterRatios(float ratioX, float ratioY) {
        state.compactCenterRatioX = clamp(ratioX, 0f, 1f);
        state.compactCenterRatioY = clamp(ratioY, 0f, 1f);
    }

    void moveCursor(float deltaXPx, float deltaYPx, float videoWidthPx, float videoHeightPx) {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.EXPANDED) {
            return;
        }

        state.cursorNormalizedX = clamp(
                state.cursorNormalizedX + deltaXPx / Math.max(videoWidthPx, 1f), 0f, 1f);
        state.cursorNormalizedY = clamp(
                state.cursorNormalizedY + deltaYPx / Math.max(videoHeightPx, 1f), 0f, 1f);
        sendCurrentAbsolutePosition(videoWidthPx, videoHeightPx);
        notifyStateChanged();
    }

    void resendCurrentAbsolutePosition(float videoWidthPx, float videoHeightPx) {
        if (state.mode == VirtualMouseState.Mode.EXPANDED) {
            sendCurrentAbsolutePosition(videoWidthPx, videoHeightPx);
        }
    }

    void pressButton(RemoteMouseSink.Button button) {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.EXPANDED || isButtonPressed(button)) {
            return;
        }
        setButtonPressed(button, true);
        sink.sendButton(button, true);
        notifyStateChanged();
    }

    void releaseButton(RemoteMouseSink.Button button) {
        if (!isButtonPressed(button)) {
            return;
        }
        setButtonPressed(button, false);
        sink.sendButton(button, false);
        notifyStateChanged();
    }

    void clickMiddleButton() {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.EXPANDED) {
            return;
        }

        cancelPendingMiddleRelease();
        final int generation = ++middleClickGeneration;
        pressButton(RemoteMouseSink.Button.MIDDLE);
        pendingMiddleRelease = new Runnable() {
            @Override
            public void run() {
                if (generation != middleClickGeneration) {
                    return;
                }
                pendingMiddleRelease = null;
                releaseButton(RemoteMouseSink.Button.MIDDLE);
            }
        };
        scheduler.postDelayed(pendingMiddleRelease, MIDDLE_CLICK_DURATION_MS);
    }

    void sendHighResScroll(int verticalAmount, int horizontalAmount) {
        if (!canSendInput()
                || (state.mode != VirtualMouseState.Mode.EXPANDED
                        && state.mode != VirtualMouseState.Mode.DIRECTION_SCROLL)) {
            return;
        }
        if (verticalAmount != 0) {
            sink.sendHighResVerticalScroll(verticalAmount);
        }
        if (horizontalAmount != 0) {
            sink.sendHighResHorizontalScroll(horizontalAmount);
        }
    }

    boolean beginDirectionalScroll() {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.EXPANDED) {
            return false;
        }
        cancelPendingMiddleRelease();
        state.mode = VirtualMouseState.Mode.DIRECTION_SCROLL;
        state.activeScrollDirection = VirtualMouseState.ScrollDirection.NONE;
        scrollRepeatIntervalMs = SCROLL_REPEAT_SLOW_MS;
        notifyStateChanged();
        return true;
    }

    void setScrollDirection(VirtualMouseState.ScrollDirection direction) {
        setScrollDirection(direction, 0.5f);
    }

    void setScrollDirection(VirtualMouseState.ScrollDirection direction, float intensity) {
        if (!canSendInput() || state.mode != VirtualMouseState.Mode.DIRECTION_SCROLL) {
            return;
        }

        long nextIntervalMs = resolveScrollRepeatIntervalMs(intensity);
        if (direction == state.activeScrollDirection) {
            scrollRepeatIntervalMs = nextIntervalMs;
            return;
        }

        scheduler.removeCallbacks(scrollRepeater);
        state.activeScrollDirection = direction;
        scrollRepeatIntervalMs = nextIntervalMs;
        if (direction != VirtualMouseState.ScrollDirection.NONE) {
            sendScrollTick(direction);
            scheduler.postDelayed(scrollRepeater, scrollRepeatIntervalMs);
        }
        notifyStateChanged();
    }

    static long resolveScrollRepeatIntervalMs(float intensity) {
        float clamped = clamp(intensity, 0f, 1f);
        return Math.round(SCROLL_REPEAT_SLOW_MS
                - clamped * (SCROLL_REPEAT_SLOW_MS - SCROLL_REPEAT_FAST_MS));
    }

    void endDirectionalScroll() {
        stopDirectionalScroll();
        if (state.enabledForCurrentStream && state.mode == VirtualMouseState.Mode.DIRECTION_SCROLL) {
            state.mode = VirtualMouseState.Mode.EXPANDED;
        }
        notifyStateChanged();
    }

    void cancelActiveInteractions() {
        cancelPendingMiddleRelease();
        releaseButton(RemoteMouseSink.Button.LEFT);
        releaseButton(RemoteMouseSink.Button.RIGHT);
        releaseButton(RemoteMouseSink.Button.MIDDLE);
        stopDirectionalScroll();
        if (state.mode == VirtualMouseState.Mode.DIRECTION_SCROLL) {
            state.mode = state.enabledForCurrentStream
                    ? VirtualMouseState.Mode.EXPANDED
                    : VirtualMouseState.Mode.HIDDEN;
        }
        notifyStateChanged();
    }

    void destroy() {
        disable();
        scheduler.clearAll();
        listener = null;
    }

    private boolean canSendInput() {
        return state.enabledForCurrentStream && !state.inputSuppressed;
    }

    private void sendCurrentAbsolutePosition(float videoWidthPx, float videoHeightPx) {
        if (!canSendInput()) {
            pendingAbsolutePositionSync = true;
            return;
        }
        float width = Math.max(videoWidthPx, 1f);
        float height = Math.max(videoHeightPx, 1f);
        sink.sendAbsolutePosition(state.cursorNormalizedX * width,
                state.cursorNormalizedY * height, width, height);
        pendingAbsolutePositionSync = false;
    }

    private void sendScrollTick(VirtualMouseState.ScrollDirection direction) {
        switch (direction) {
            case UP:
                sink.sendVerticalScroll(1);
                break;
            case DOWN:
                sink.sendVerticalScroll(-1);
                break;
            case LEFT:
                sink.sendHorizontalScroll(-1);
                break;
            case RIGHT:
                sink.sendHorizontalScroll(1);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void stopDirectionalScroll() {
        scheduler.removeCallbacks(scrollRepeater);
        state.activeScrollDirection = VirtualMouseState.ScrollDirection.NONE;
        scrollRepeatIntervalMs = SCROLL_REPEAT_SLOW_MS;
    }

    private void cancelPendingMiddleRelease() {
        middleClickGeneration++;
        if (pendingMiddleRelease != null) {
            scheduler.removeCallbacks(pendingMiddleRelease);
            pendingMiddleRelease = null;
        }
    }

    private boolean isButtonPressed(RemoteMouseSink.Button button) {
        switch (button) {
            case LEFT:
                return state.leftPressed;
            case RIGHT:
                return state.rightPressed;
            case MIDDLE:
                return state.middlePressed;
            default:
                return false;
        }
    }

    private void setButtonPressed(RemoteMouseSink.Button button, boolean pressed) {
        switch (button) {
            case LEFT:
                state.leftPressed = pressed;
                break;
            case RIGHT:
                state.rightPressed = pressed;
                break;
            case MIDDLE:
                state.middlePressed = pressed;
                break;
            default:
                break;
        }
    }

    private void notifyStateChanged() {
        if (listener != null) {
            listener.onVirtualMouseStateChanged();
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(value, max));
    }
}
