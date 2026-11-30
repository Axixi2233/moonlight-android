package com.limelight.nvstream.http;

import java.io.IOException;

/** The paired host does not implement the microphone uplink endpoint. */
public final class HostMicUplinkUnavailableException extends IOException {
    private static final long serialVersionUID = 1L;

    HostMicUplinkUnavailableException() {
        super("Host does not support microphone uplink");
    }

    static boolean isMissingStatus(int status) {
        return status == 404 || status == 405 || status == 501;
    }
}
