package com.limelight.fsr;

import com.limelight.utils.UiHelper;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HdrOutputMetadataTest {

    @Test
    public void parseHdrStaticMetadataScalesMasteringAndContentLightValues() {
        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 35400); // BT.2020 RX (0.708)
        buf.putShort((short) 14600); // RY (0.292)
        buf.putShort((short) 8500);  // GX (0.170)
        buf.putShort((short) 39850); // GY (0.797)
        buf.putShort((short) 6550);  // BX (0.131)
        buf.putShort((short) 2300);  // BY (0.046)
        buf.putShort((short) 15635); // D65 WX (0.3127)
        buf.putShort((short) 16450); // D65 WY (0.3290)
        buf.putShort((short) 1000);  // max mastering 1000 nits
        buf.putShort((short) 50);    // min mastering 0.0050 nits (0.0001 units)
        buf.putShort((short) 1000);  // MaxCLL 1000 nits
        buf.putShort((short) 400);   // MaxFALL 400 nits

        VideoProcessingGLSurfaceView.HdrStaticMetadata parsed =
                VideoProcessingGLSurfaceView.parseHdrStaticMetadata(buf.array());
        assertNotNull(parsed);
        assertTrue(parsed.hasMasteringInfo());
        assertTrue(parsed.hasContentLightInfo());
        assertEquals(35400, parsed.rx);
        assertEquals(14600, parsed.ry);
        assertEquals(8500, parsed.gx);
        assertEquals(39850, parsed.gy);
        assertEquals(6550, parsed.bx);
        assertEquals(2300, parsed.by);
        assertEquals(15635, parsed.wx);
        assertEquals(16450, parsed.wy);
        assertEquals(1000, parsed.maxLuminanceNits);
        assertEquals(50_000_000, parsed.maxLuminanceScaled);
        assertEquals(250, parsed.minLuminanceScaled);
        assertEquals(1000, parsed.maxCllNits);
        assertEquals(50_000_000, parsed.maxCllScaled);
        assertEquals(400, parsed.maxFallNits);
        assertEquals(20_000_000, parsed.maxFallScaled);
    }

    @Test
    public void parseHdrStaticMetadataHandlesInvalidAndOverflowSafely() {
        assertNull(VideoProcessingGLSurfaceView.parseHdrStaticMetadata(null));
        assertNull(VideoProcessingGLSurfaceView.parseHdrStaticMetadata(new byte[18]));

        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 8; i++) {
            buf.putShort((short) 0);
        }
        buf.putShort((short) 50000); // unsigned 50000 nits -> 2.5e9 > Integer.MAX_VALUE
        buf.putShort((short) 0);
        buf.putShort((short) 0);
        buf.putShort((short) 0);

        VideoProcessingGLSurfaceView.HdrStaticMetadata parsed =
                VideoProcessingGLSurfaceView.parseHdrStaticMetadata(buf.array());
        assertNotNull(parsed);
        assertFalse(parsed.hasMasteringInfo());
        assertFalse(parsed.hasContentLightInfo());
        assertEquals(50000, parsed.maxLuminanceNits);
        assertEquals(Integer.MAX_VALUE, parsed.maxLuminanceScaled);
    }

    @Test
    public void computeDesiredHdrHeadroomScalesAndClampsSafely() {
        assertEquals(10.0f, UiHelper.computeDesiredHdrHeadroom(1600.0f), 0.001f);
        assertEquals(1000.0f / 150.0f, UiHelper.computeDesiredHdrHeadroom(1000.0f), 0.001f);
        assertEquals(5.0f, UiHelper.computeDesiredHdrHeadroom(600.0f), 0.001f);
        assertEquals(8.0f, UiHelper.computeDesiredHdrHeadroom(-1.0f), 0.001f);
        assertEquals(8.0f, UiHelper.computeDesiredHdrHeadroom(0.0f), 0.001f);
        assertEquals(8.0f, UiHelper.computeDesiredHdrHeadroom(Float.NaN), 0.001f);
    }

    @Test
    public void reapplyHdrMetadataWhenEglSurfaceChangesEvenWithoutNewMetadata() {
        byte[] metadata = {1};
        assertFalse(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(false, metadata, metadata.clone()));
        assertTrue(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(true, metadata, metadata));
        assertFalse(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(true, metadata, null));
    }

    @Test
    public void comparesNextRequestWithTheSnapshotActuallyApplied() {
        byte[] appliedSnapshot = {1};
        byte[] newerRequest = {2};
        assertTrue(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(false, appliedSnapshot, newerRequest));
        assertFalse(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(false, newerRequest, newerRequest));
        assertTrue(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(false, newerRequest, null));
        assertFalse(VideoProcessingGLSurfaceView.shouldApplyHdrMetadataToSurface(false, null, null));
    }
}
