package com.limelight.nvstream.http;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HostPlatformTest {
    @Test
    public void parsesCanonicalAndNormalizedWireValues() {
        assertEquals(HostPlatform.WINDOWS, HostPlatform.fromWireValue("windows"));
        assertEquals(HostPlatform.MACOS, HostPlatform.fromWireValue(" MacOS "));
        assertEquals(HostPlatform.LINUX, HostPlatform.fromWireValue("LINUX"));
        assertEquals(HostPlatform.ANDROID, HostPlatform.fromWireValue("android"));
        assertEquals(HostPlatform.HARMONYOS, HostPlatform.fromWireValue(" HarmonyOS\n"));
        assertEquals(HostPlatform.UNKNOWN, HostPlatform.fromWireValue("unknown"));
        assertEquals(HostPlatform.UNKNOWN, HostPlatform.fromWireValue("freebsd"));
        assertEquals(HostPlatform.UNKNOWN, HostPlatform.fromWireValue(""));
        assertEquals(HostPlatform.UNKNOWN, HostPlatform.fromWireValue(null));
    }

    @Test
    public void classifiesDesktopMacAndMobileGroups() {
        assertTrue(HostPlatform.MACOS.isMacOs());
        assertTrue(HostPlatform.MACOS.isDesktop());
        assertFalse(HostPlatform.MACOS.isMobile());

        assertTrue(HostPlatform.ANDROID.isMobile());
        assertTrue(HostPlatform.HARMONYOS.isMobile());
        assertFalse(HostPlatform.ANDROID.isDesktop());

        assertTrue(HostPlatform.WINDOWS.isDesktop());
        assertTrue(HostPlatform.LINUX.isDesktop());
        assertTrue(HostPlatform.UNKNOWN.isDesktop());
    }

    @Test
    public void parsesStarCoreIdentityFromServerInfoXml() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<root status_code=\"200\">"
                + "<hostname>MacBook-Pro</hostname>"
                + "<uniqueid>1111-2222</uniqueid>"
                + "<StarCoreVersion>1.4.0</StarCoreVersion>"
                + "<StarCorePlatform>macos</StarCorePlatform>"
                + "<StarCoreTouchFeedbackVersion>0</StarCoreTouchFeedbackVersion>"
                + "</root>";

        ComputerDetails details = new ComputerDetails();
        NvHTTP.parseStarCoreIdentity(xml, details);

        assertEquals(HostPlatform.MACOS, details.getHostPlatform());
        assertEquals("1.4.0", details.starCoreVersion);
        assertTrue(details.isStarCoreHost());
        assertEquals(0, details.starCoreTouchFeedbackVersion);
        assertTrue(details.hasServerInfoIdentity);
    }

    @Test
    public void handlesLegacyServerInfoWithoutStarCoreTags() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<root status_code=\"200\">"
                + "<hostname>GamingPC</hostname>"
                + "<uniqueid>3333-4444</uniqueid>"
                + "</root>";

        ComputerDetails details = new ComputerDetails();
        NvHTTP.parseStarCoreIdentity(xml, details);

        assertEquals(HostPlatform.UNKNOWN, details.getHostPlatform());
        assertNull(details.starCoreVersion);
        assertFalse(details.isStarCoreHost());
        assertEquals(0, details.starCoreTouchFeedbackVersion);
        assertTrue(details.hasServerInfoIdentity);
    }

    @Test
    public void sanitizesInvalidTouchFeedbackVersions() {
        assertEquals(0, NvHTTP.parseTouchFeedbackVersion(null));
        assertEquals(0, NvHTTP.parseTouchFeedbackVersion(""));
        assertEquals(0, NvHTTP.parseTouchFeedbackVersion("0"));
        assertEquals(0, NvHTTP.parseTouchFeedbackVersion("-2"));
        assertEquals(0, NvHTTP.parseTouchFeedbackVersion("invalid"));
        assertEquals(1, NvHTTP.parseTouchFeedbackVersion(" 1 "));
    }

    @Test
    public void updatePreservesPersistedPlatformOfflineAndOverwritesOnFreshServerInfo() throws Exception {
        ComputerDetails saved = new ComputerDetails();
        saved.uuid = "host-1";
        saved.name = "My Mac";
        saved.hostPlatform = HostPlatform.MACOS;
        saved.starCoreVersion = "1.4.0";

        // Copy preserves persisted metadata without marking it fresh.
        ComputerDetails copy = new ComputerDetails(saved);
        assertEquals(HostPlatform.MACOS, copy.getHostPlatform());
        assertEquals("1.4.0", copy.starCoreVersion);
        assertFalse(copy.hasServerInfoIdentity);

        // Offline or mDNS stub update must not wipe persisted platform/version.
        ComputerDetails offlineStub = new ComputerDetails();
        offlineStub.uuid = "host-1";
        offlineStub.name = "My Mac";
        offlineStub.state = ComputerDetails.State.OFFLINE;
        saved.update(offlineStub);
        assertEquals(HostPlatform.MACOS, saved.getHostPlatform());
        assertEquals("1.4.0", saved.starCoreVersion);

        // Fresh /serverinfo without StarCore tags overwrites stale metadata.
        ComputerDetails freshPlainSunshine = new ComputerDetails();
        NvHTTP.parseStarCoreIdentity("<root status_code=\"200\"><hostname>My Mac</hostname></root>",
                freshPlainSunshine);
        saved.update(freshPlainSunshine);
        assertEquals(HostPlatform.UNKNOWN, saved.getHostPlatform());
        assertNull(saved.starCoreVersion);
        assertFalse(saved.isStarCoreHost());
    }
}
