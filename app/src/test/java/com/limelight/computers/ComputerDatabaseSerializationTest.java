package com.limelight.computers;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostPlatform;

import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ComputerDatabaseSerializationTest {
    @Test
    public void roundTripsStarCorePlatformAndVersionInAddressesJson() throws Exception {
        ComputerDetails original = new ComputerDetails();
        original.localAddress = new ComputerDetails.AddressTuple("192.168.1.50", 47989);
        original.hostPlatform = HostPlatform.MACOS;
        original.starCoreVersion = "1.4.0";

        JsonObject json = ComputerDatabaseManager.serializeAddressesJson(original);
        assertEquals("macos", json.get("starCorePlatform").getAsString());
        assertEquals("1.4.0", json.get("starCoreVersion").getAsString());

        ComputerDetails restored = new ComputerDetails();
        ComputerDatabaseManager.deserializeAddressesJson(json.toString(), restored);

        assertEquals(HostPlatform.MACOS, restored.getHostPlatform());
        assertEquals("1.4.0", restored.starCoreVersion);
        assertTrue(restored.isStarCoreHost());
        assertEquals("192.168.1.50", restored.localAddress.address);
    }

    @Test
    public void readsLegacyAddressesJsonWithoutStarCoreFields() throws Exception {
        String legacyJson = "{\"local\":{\"address\":\"192.168.1.10\",\"port\":47989}}";

        ComputerDetails restored = new ComputerDetails();
        ComputerDatabaseManager.deserializeAddressesJson(legacyJson, restored);

        assertEquals(HostPlatform.UNKNOWN, restored.getHostPlatform());
        assertNull(restored.starCoreVersion);
        assertFalse(restored.isStarCoreHost());
        assertEquals("192.168.1.10", restored.localAddress.address);
    }

    @Test
    public void fallsBackToUnknownOnUnrecognizedStoredPlatform() throws Exception {
        String json = "{\"starCorePlatform\":\"solaris\",\"starCoreVersion\":\"  \"}";

        ComputerDetails restored = new ComputerDetails();
        ComputerDatabaseManager.deserializeAddressesJson(json, restored);

        assertEquals(HostPlatform.UNKNOWN, restored.getHostPlatform());
        assertNull(restored.starCoreVersion);
    }
}
