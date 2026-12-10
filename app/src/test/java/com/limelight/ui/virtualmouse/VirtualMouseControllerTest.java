package com.limelight.ui.virtualmouse;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VirtualMouseControllerTest {
    private static final class RecordingSink implements RemoteMouseSink {
        final List<Integer> verticalTicks = new ArrayList<>();
        final List<Integer> horizontalTicks = new ArrayList<>();
        final List<Integer> highResVertical = new ArrayList<>();
        final List<Integer> highResHorizontal = new ArrayList<>();
        final List<String> buttonEvents = new ArrayList<>();
        int absolutePositionCalls;

        @Override
        public void sendAbsolutePosition(float x, float y, float referenceWidth, float referenceHeight) {
            absolutePositionCalls++;
        }

        @Override
        public void sendButton(Button button, boolean pressed) {
            buttonEvents.add(button.name() + ":" + (pressed ? "DOWN" : "UP"));
        }

        @Override
        public void sendVerticalScroll(int ticks) {
            verticalTicks.add(ticks);
        }

        @Override
        public void sendHorizontalScroll(int ticks) {
            horizontalTicks.add(ticks);
        }

        @Override
        public void sendHighResVerticalScroll(int amount) {
            highResVertical.add(amount);
        }

        @Override
        public void sendHighResHorizontalScroll(int amount) {
            highResHorizontal.add(amount);
        }
    }

    private static final class FakeScheduler implements VirtualMouseController.Scheduler {
        Runnable lastAction;
        long lastDelayMs;

        @Override
        public void postDelayed(Runnable action, long delayMs) {
            lastAction = action;
            lastDelayMs = delayMs;
        }

        @Override
        public void removeCallbacks(Runnable action) {
            if (lastAction == action) {
                lastAction = null;
            }
        }

        @Override
        public void clearAll() {
            lastAction = null;
        }
    }

    @Test
    public void enableStartsExpandedAndCollapseReturnsToCompact() {
        RecordingSink sink = new RecordingSink();
        VirtualMouseController controller = new VirtualMouseController(sink, new FakeScheduler());

        assertFalse(controller.isEnabled());
        assertEquals(VirtualMouseState.Mode.HIDDEN, controller.getMode());

        controller.enable();
        assertTrue(controller.isEnabled());
        assertEquals(VirtualMouseState.Mode.EXPANDED, controller.getMode());

        controller.collapse();
        assertTrue(controller.isEnabled());
        assertEquals(VirtualMouseState.Mode.COMPACT, controller.getMode());

        controller.expand();
        assertEquals(VirtualMouseState.Mode.EXPANDED, controller.getMode());

        controller.disable();
        assertFalse(controller.isEnabled());
        assertEquals(VirtualMouseState.Mode.HIDDEN, controller.getMode());
    }

    @Test
    public void directionalScrollUsesStandardHorizontalAndVerticalSigns() {
        RecordingSink sink = new RecordingSink();
        FakeScheduler scheduler = new FakeScheduler();
        VirtualMouseController controller = new VirtualMouseController(sink, scheduler);
        controller.enable();

        assertTrue(controller.beginDirectionalScroll());
        controller.setScrollDirection(VirtualMouseState.ScrollDirection.UP, 0f);
        controller.setScrollDirection(VirtualMouseState.ScrollDirection.DOWN, 0.5f);
        controller.setScrollDirection(VirtualMouseState.ScrollDirection.LEFT, 0.5f);
        controller.setScrollDirection(VirtualMouseState.ScrollDirection.RIGHT, 1f);

        assertEquals(Integer.valueOf(1), sink.verticalTicks.get(0));
        assertEquals(Integer.valueOf(-1), sink.verticalTicks.get(1));
        // Standard horizontal wheel convention: negative scrolls left, positive scrolls right.
        assertEquals(Integer.valueOf(-1), sink.horizontalTicks.get(0));
        assertEquals(Integer.valueOf(1), sink.horizontalTicks.get(1));
        assertEquals(VirtualMouseController.SCROLL_REPEAT_FAST_MS, scheduler.lastDelayMs);
    }

    @Test
    public void highResScrollRespectsEnabledAndSuppressedState() {
        RecordingSink sink = new RecordingSink();
        VirtualMouseController controller = new VirtualMouseController(sink, new FakeScheduler());

        controller.sendHighResScroll(60, -30);
        assertTrue(sink.highResVertical.isEmpty());
        assertTrue(sink.highResHorizontal.isEmpty());

        controller.enable();
        controller.sendHighResScroll(60, 0);
        controller.sendHighResScroll(0, -45);
        assertEquals(1, sink.highResVertical.size());
        assertEquals(Integer.valueOf(60), sink.highResVertical.get(0));
        assertEquals(1, sink.highResHorizontal.size());
        assertEquals(Integer.valueOf(-45), sink.highResHorizontal.get(0));

        controller.setInputSuppressed(true);
        controller.sendHighResScroll(120, 120);
        assertEquals(1, sink.highResVertical.size());
        assertEquals(1, sink.highResHorizontal.size());
    }

    @Test
    public void scrollRepeatIntervalScalesWithIntensity() {
        assertEquals(VirtualMouseController.SCROLL_REPEAT_SLOW_MS,
                VirtualMouseController.resolveScrollRepeatIntervalMs(0f));
        assertEquals(VirtualMouseController.SCROLL_REPEAT_FAST_MS,
                VirtualMouseController.resolveScrollRepeatIntervalMs(1f));
        assertTrue(VirtualMouseController.resolveScrollRepeatIntervalMs(0.8f)
                < VirtualMouseController.resolveScrollRepeatIntervalMs(0.2f));
    }

    @Test
    public void suppressReleasesHeldButtonsAndStopsScroll() {
        RecordingSink sink = new RecordingSink();
        FakeScheduler scheduler = new FakeScheduler();
        VirtualMouseController controller = new VirtualMouseController(sink, scheduler);
        controller.enable();

        controller.pressButton(RemoteMouseSink.Button.LEFT);
        controller.setInputSuppressed(true);

        assertFalse(controller.isLeftPressed());
        assertEquals(2, sink.buttonEvents.size());
        assertEquals("LEFT:DOWN", sink.buttonEvents.get(0));
        assertEquals("LEFT:UP", sink.buttonEvents.get(1));
    }

    @Test
    public void enablingWhileSuppressedDefersInitialAbsolutePositionSyncUntilResumed() {
        RecordingSink sink = new RecordingSink();
        VirtualMouseController controller = new VirtualMouseController(sink, new FakeScheduler());

        // Simulates opening virtual mouse from the in-stream GameMenu while menu suppresses input.
        controller.setInputSuppressed(true);
        controller.enable();
        controller.resendCurrentAbsolutePosition(1920f, 1080f);
        assertEquals(0, sink.absolutePositionCalls);
        assertFalse(controller.needsAbsolutePositionSync());

        // Menu dismisses -> input unsuppressed -> overlay queries needsAbsolutePositionSync() and resends.
        controller.setInputSuppressed(false);
        assertTrue(controller.needsAbsolutePositionSync());

        controller.resendCurrentAbsolutePosition(1920f, 1080f);
        assertEquals(1, sink.absolutePositionCalls);
        assertFalse(controller.needsAbsolutePositionSync());
    }
}
