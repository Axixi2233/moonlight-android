package com.limelight.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertThrows;

public class FileTransferDownloadTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void resumeWritesAfterPreviouslySavedChunks() throws IOException {
        File destination = folder.newFile();
        Files.write(destination.toPath(), new byte[] {1, 2, 3});

        try (FileChannel channel = FileChannel.open(destination.toPath(), StandardOpenOption.WRITE)) {
            FileTransferQueue.seekToDownloadOffset(channel, 3);
            channel.write(ByteBuffer.wrap(new byte[] {4, 5}));
        }

        assertArrayEquals(new byte[] {1, 2, 3, 4, 5}, Files.readAllBytes(destination.toPath()));
    }

    @Test
    public void resumeRejectsPartialFilesWithUnexpectedLength() throws IOException {
        File destination = folder.newFile();
        byte[] original = {1, 2, 3};
        Files.write(destination.toPath(), original);

        try (FileChannel channel = FileChannel.open(destination.toPath(), StandardOpenOption.WRITE)) {
            assertThrows(IOException.class, () -> FileTransferQueue.seekToDownloadOffset(channel, 2));
            assertThrows(IOException.class, () -> FileTransferQueue.seekToDownloadOffset(channel, 4));
        }

        assertArrayEquals(original, Files.readAllBytes(destination.toPath()));
    }
}
