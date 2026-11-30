package com.limelight.binding.input.virtual_controller.keyboard;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FreeStickPositionTest {
    private final FreeStickPosition position = new FreeStickPosition();

    @Test
    public void maximumDeflectionIgnoresFingerJitterAroundTouchOrigin() {
        for (float jitter : new float[] {0, 0.0001f, 1, 8, 14}) {
            position.update(jitter, -jitter, 100, true);
            assertNeutral();
        }
    }

    @Test
    public void returningToDeadzoneClearsPreviouslyActiveDirection() {
        position.update(60, -80, 100, true);
        assertEquals(0.6f, position.x, 0.00001f);
        assertEquals(0.8f, position.y, 0.00001f);

        position.update(3, -4, 100, true);
        assertNeutral();
        position.update(0, 0, 100, true);
        assertNeutral();
    }

    @Test
    public void maximumDeflectionStartsOnlyOutsideRadialDeadzone() {
        position.update(12, 16, 100, true);
        assertNeutral();

        position.update(15, -20, 100, true);
        assertEquals(0.6f, position.x, 0.00001f);
        assertEquals(0.8f, position.y, 0.00001f);
    }

    @Test
    public void cardinalDirectionsHaveNoPerpendicularDrift() {
        for (float direction : new float[] {-40, 40}) {
            position.update(direction, 0, 100, true);
            assertEquals(Math.signum(direction), position.x, 0);
            assertEquals(0, position.y, 0);
            position.update(0, direction, 100, true);
            assertEquals(0, position.x, 0);
            assertEquals(-Math.signum(direction), position.y, 0);
        }
    }

    @Test
    public void draggingBeyondControlBoundsKeepsDirectionAndClampsVisualTravel() {
        position.update(-300, 400, 100, true);
        assertEquals(-0.6f, position.x, 0.00001f);
        assertEquals(-0.8f, position.y, 0.00001f);
        assertEquals(-60, position.offsetX, 0.00001f);
        assertEquals(80, position.offsetY, 0.00001f);
    }

    @Test
    public void smallControlsStillReachMaximumDeflection() {
        position.update(2, 0, 10, true);
        assertNeutral();
        position.update(6, 0, 10, true);
        assertEquals(1, position.x, 0);
    }

    @Test
    public void proportionalStickPreservesFineMovementAndReturnsToExactZero() {
        position.update(3, -4, 100, false);
        assertEquals(0.03f, position.x, 0.00001f);
        assertEquals(0.04f, position.y, 0.00001f);
        position.update(0, 0, 100, false);
        assertNeutral();
        assertEquals(0, position.offsetX, 0);
        assertEquals(0, position.offsetY, 0);
    }

    @Test
    public void proportionalStickClampsAtCircularBoundary() {
        position.update(300, -400, 100, false);
        assertEquals(0.6f, position.x, 0.00001f);
        assertEquals(0.8f, position.y, 0.00001f);
    }

    @Test
    public void invalidTravelResetsOutputWithoutDivisionByZero() {
        for (float radius : new float[] {0, -2, Float.NaN, Float.POSITIVE_INFINITY}) {
            position.update(50, 0, 100, true);
            position.update(50, 0, radius, true);
            assertNeutral();
            assertEquals(0, position.offsetX, 0);
            assertEquals(0, position.offsetY, 0);
        }
    }

    private void assertNeutral() {
        assertEquals(0, position.x, 0);
        assertEquals(0, position.y, 0);
    }
}
