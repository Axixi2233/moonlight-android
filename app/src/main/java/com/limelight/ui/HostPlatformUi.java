package com.limelight.ui;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostPlatform;

/** Maps StarCore host metadata to host-list icons and source badges. */
public final class HostPlatformUi {
    private HostPlatformUi() {}

    public static int getHostIconRes(ComputerDetails details) {
        return getHostIconRes(details == null ? HostPlatform.UNKNOWN : details.getHostPlatform());
    }

    public static int getHostIconRes(HostPlatform platform) {
        if (platform == null) {
            return R.drawable.ic_computer;
        }
        if (platform.isMacOs()) {
            return R.drawable.ic_host_macos;
        }
        if (platform.isMobile()) {
            return R.drawable.ic_host_mobile;
        }
        return R.drawable.ic_computer;
    }

    public static int getHostSourceLabelRes(ComputerDetails details) {
        if (details != null && details.isStarCoreHost()) {
            return R.string.home_host_source_starcore;
        }
        if (details != null && details.nvidiaServer) {
            return R.string.home_host_source_gamestream;
        }
        return R.string.home_host_source_sunshine;
    }
}
