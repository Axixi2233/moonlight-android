package com.limelight.extensions.keyboard;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ImeVideoViewportExtensionControllerTest {
    @Test
    public void raisesOnlyTheCoveredPartOfTheVideo() {
        assertOffset(-57, 844, 475, 313, 532);
        assertOffset(-92, 844, 440, 313, 532);
    }

    @Test
    public void keepsUncoveredVideoInPlace() {
        assertOffset(0, 844, 475, 24, 243);
        assertOffset(0, 844, 475, 225, 475);
        assertOffset(0, 844, 844, 313, 532);
    }

    @Test
    public void usesVisiblePartOfZoomedLandscapeVideo() {
        assertOffset(-280, 390, 110, -60, 450);
        assertOffset(0, 390, 110, 400, 450);
    }

    @Test
    public void accountsForAccessoryWithoutCountingAlreadyResizedArea() {
        assertOffset(-84, 500, 416, 0, 500);
    }

    private static void assertOffset(float expected, int hostHeight, int keyboardTop,
                                     float videoTop, float videoBottom) {
        assertEquals(expected, ImeVideoViewportExtensionController
                .calculateVideoOffset(hostHeight, keyboardTop, videoTop, videoBottom), 0f);
    }
}
