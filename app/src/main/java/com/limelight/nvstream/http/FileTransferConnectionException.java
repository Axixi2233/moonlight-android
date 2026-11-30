package com.limelight.nvstream.http;

import java.io.IOException;

/** Separates interrupted network transfers from host and local storage errors. */
public final class FileTransferConnectionException extends IOException {
    private static final long serialVersionUID = 1L;

    FileTransferConnectionException(IOException cause) {
        super("File transfer connection interrupted", cause);
    }
}
