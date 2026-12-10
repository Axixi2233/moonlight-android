package com.limelight;

import com.limelight.nvstream.http.ComputerDetails;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PcViewPairingUuidTest {
    @Test
    public void rechecksSelectedUuidWhenPairingFinishes() {
        String expectedUuid = "original-host-uuid";
        ComputerDetails beforePin = new ComputerDetails();
        beforePin.uuid = expectedUuid;
        ComputerDetails afterPin = new ComputerDetails();
        afterPin.uuid = "different-host-uuid";

        assertTrue(PcView.isMatchingHostUuid(expectedUuid, beforePin));
        assertFalse(PcView.isMatchingHostUuid(expectedUuid, afterPin));
        afterPin.uuid = expectedUuid;
        assertTrue(PcView.isMatchingHostUuid(expectedUuid, afterPin));
    }

    @Test
    public void rejectsMissingPairingIdentities() {
        ComputerDetails paired = new ComputerDetails();
        assertFalse(PcView.isMatchingHostUuid("mac-host-uuid", paired));
        paired.uuid = "mac-host-uuid";
        assertFalse(PcView.isMatchingHostUuid(null, paired));
        assertFalse(PcView.isMatchingHostUuid("", paired));
        assertFalse(PcView.isMatchingHostUuid("mac-host-uuid", null));
    }
}
