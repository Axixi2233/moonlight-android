package com.limelight.nvstream.http;

import java.io.IOException;

/** An HTTP or GameStream error returned by the paired host's file-transfer endpoint. */
public final class HostFileTransferException extends IOException {
    private static final long serialVersionUID = 1L;

    private final int statusCode;
    private final String reason;

    HostFileTransferException(int statusCode, String reason) {
        super(reason + " (HTTP " + statusCode + ")");
        this.statusCode = statusCode;
        this.reason = reason;
    }

    /** Returns the host's HTTP or GameStream status code. */
    public int getStatusCode() {
        return statusCode;
    }

    /** Returns the machine-readable error for this response. */
    public String getReason() {
        return reason;
    }
}
