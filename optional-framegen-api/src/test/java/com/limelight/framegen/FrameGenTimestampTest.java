package com.limelight.framegen;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FrameGenTimestampTest {
    @Test
    public void encodesSequenceTagAndDetectsWraparoundGap() {
        long baseNs = 123_456_789_000_000L;
        long ts1 = FrameGenTimestamp.encodeSurfaceTimestamp(baseNs, 4095);
        long ts2 = FrameGenTimestamp.encodeSurfaceTimestamp(baseNs + 16_666_666L, 4096);
        long ts4 = FrameGenTimestamp.encodeSurfaceTimestamp(baseNs + 50_000_000L, 4098);

        assertTrue(FrameGenTimestamp.hasSequence(ts1));
        assertTrue(FrameGenTimestamp.hasSequence(ts2));
        assertEquals(1L, FrameGenTimestamp.sequenceGap(ts2, ts1));
        assertEquals(2L, FrameGenTimestamp.sequenceGap(ts4, ts2));
        assertFalse(FrameGenTimestamp.hasSequence(baseNs));
    }

    @Test
    public void validatesCadenceAndSupportedSourceFps() {
        assertTrue(FrameGenTimestamp.isSupportedSourceFps(30));
        assertTrue(FrameGenTimestamp.isSupportedSourceFps(45));
        assertTrue(FrameGenTimestamp.isSupportedSourceFps(60));
        assertTrue(FrameGenTimestamp.isSupportedSourceFps(72));
        assertFalse(FrameGenTimestamp.isSupportedSourceFps(90));
        assertFalse(FrameGenTimestamp.isSupportedSourceFps(120));

        assertTrue(FrameGenTimestamp.supportsCadence(120.0f, 120));
        assertTrue(FrameGenTimestamp.supportsCadence(120.0f, 60));
        assertTrue(FrameGenTimestamp.supportsCadence(144.0f, 144));
        assertTrue(FrameGenTimestamp.supportsCadence(90.0f, 90));
        assertFalse(FrameGenTimestamp.supportsCadence(60.0f, 120));
        assertFalse(FrameGenTimestamp.supportsCadence(90.0f, 120));
    }
}
