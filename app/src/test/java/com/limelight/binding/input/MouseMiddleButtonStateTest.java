package com.limelight.binding.input;

import android.view.MotionEvent;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MouseMiddleButtonStateTest {
    private static final int MOUSE_ID = 7;
    private static final int MIDDLE = MotionEvent.BUTTON_TERTIARY;
    private static final int LEFT = MotionEvent.BUTTON_PRIMARY;
    private final MouseMiddleButtonState state = new MouseMiddleButtonState();

    @Test
    public void actionOnlyMiddleClickStaysDownDuringDrag() {
        assertEquals(MIDDLE, state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_PRESS, MIDDLE, 0));
        assertEquals(MIDDLE, state.normalize(MOUSE_ID, MotionEvent.ACTION_MOVE, 0, 0));
        assertEquals(0, state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_RELEASE, MIDDLE, 0));
        assertEquals(0, state.normalize(MOUSE_ID, MotionEvent.ACTION_HOVER_MOVE, 0, 0));
    }

    @Test
    public void normalButtonStateStillWorksWithoutAnExplicitRelease() {
        assertEquals(MIDDLE, state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_PRESS, MIDDLE, MIDDLE));
        assertEquals(0, state.normalize(MOUSE_ID, MotionEvent.ACTION_UP, 0, 0));
        assertFalse(state.clearFallback());
    }

    @Test
    public void explicitReleaseClearsStaleMiddleBitAndKeepsLeftButton() {
        state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_PRESS, MIDDLE, LEFT);
        assertEquals(LEFT, state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_RELEASE, MIDDLE,
                MIDDLE | LEFT));
    }

    @Test
    public void clearingFallbackEndsTheHold() {
        state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_PRESS, MIDDLE, 0);
        assertTrue(state.clearFallback());
        assertFalse(state.clearFallback());
        assertEquals(0, state.normalize(MOUSE_ID, MotionEvent.ACTION_MOVE, 0, 0));
    }

    @Test
    public void cancelEndsFallbackButAnotherDeviceCannotReleaseIt() {
        state.normalize(MOUSE_ID, MotionEvent.ACTION_BUTTON_PRESS, MIDDLE, 0);
        assertEquals(MIDDLE, state.normalize(MOUSE_ID + 1, MotionEvent.ACTION_BUTTON_RELEASE, MIDDLE, 0));
        assertEquals(0, state.normalize(MOUSE_ID, MotionEvent.ACTION_CANCEL, 0, MIDDLE));
    }
}
