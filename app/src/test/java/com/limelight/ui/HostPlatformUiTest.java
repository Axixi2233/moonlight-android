package com.limelight.ui;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostPlatform;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class HostPlatformUiTest {
    @Test
    public void mapsHostPlatformsToExpectedIcons() {
        assertEquals(R.drawable.ic_host_macos, HostPlatformUi.getHostIconRes(HostPlatform.MACOS));
        assertEquals(R.drawable.ic_host_mobile, HostPlatformUi.getHostIconRes(HostPlatform.ANDROID));
        assertEquals(R.drawable.ic_host_mobile, HostPlatformUi.getHostIconRes(HostPlatform.HARMONYOS));
        assertEquals(R.drawable.ic_computer, HostPlatformUi.getHostIconRes(HostPlatform.WINDOWS));
        assertEquals(R.drawable.ic_computer, HostPlatformUi.getHostIconRes(HostPlatform.LINUX));
        assertEquals(R.drawable.ic_computer, HostPlatformUi.getHostIconRes(HostPlatform.UNKNOWN));
        assertEquals(R.drawable.ic_computer, HostPlatformUi.getHostIconRes((ComputerDetails) null));
    }

    @Test
    public void prioritizesStarCoreBadgeWhenVersionIsPresent() {
        ComputerDetails starCore = new ComputerDetails();
        starCore.starCoreVersion = "1.4.0";
        starCore.nvidiaServer = false;
        assertEquals(R.string.home_host_source_starcore, HostPlatformUi.getHostSourceLabelRes(starCore));

        ComputerDetails gamestream = new ComputerDetails();
        gamestream.nvidiaServer = true;
        assertEquals(R.string.home_host_source_gamestream, HostPlatformUi.getHostSourceLabelRes(gamestream));

        ComputerDetails sunshine = new ComputerDetails();
        sunshine.nvidiaServer = false;
        assertEquals(R.string.home_host_source_sunshine, HostPlatformUi.getHostSourceLabelRes(sunshine));
    }
}
