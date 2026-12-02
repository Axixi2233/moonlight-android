package com.limelight.extensions.keyboard;

import android.content.res.Configuration;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [ADDED]
 * Coverage for orientation-based accessory availability.
 */
public class ImeKeyboardExtensionControllerTest {
    @Test
    public void landscapeDisablesAccessoryBar() {
        assertFalse(ImeKeyboardExtensionController.isAccessoryEnabledForOrientation(
                Configuration.ORIENTATION_LANDSCAPE));
    }

    @Test
    public void portraitEnablesAccessoryBar() {
        assertTrue(ImeKeyboardExtensionController.isAccessoryEnabledForOrientation(
                Configuration.ORIENTATION_PORTRAIT));
    }

    @Test
    public void undefinedOrientationDoesNotDisableAccessoryBar() {
        assertTrue(ImeKeyboardExtensionController.isAccessoryEnabledForOrientation(
                Configuration.ORIENTATION_UNDEFINED));
    }

    @Test
    public void floatingKeyboardInsetDoesNotMoveVideo() {
        assertEquals(0, ImeKeyboardExtensionController.resolveDockedImeHeight(51, 51, 100));
        assertEquals(0, ImeKeyboardExtensionController.resolveDockedImeHeight(18, 51, 100));
    }

    @Test
    public void dockedKeyboardAnimationUsesCurrentHeightEvenNearTheBottom() {
        assertEquals(540, ImeKeyboardExtensionController.resolveDockedImeHeight(540, 540, 100));
        assertEquals(51, ImeKeyboardExtensionController.resolveDockedImeHeight(51, 540, 100));
        assertEquals(0, ImeKeyboardExtensionController.resolveDockedImeHeight(0, 540, 100));
    }
}
