package com.limelight.binding.video;

import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.LinkedBlockingQueue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DecodeFrameQueueTest {

    @Test
    public void normalizeClampsToSupportedRange() {
        assertEquals(1, PreferenceConfiguration.normalizeDecodeFrameQueue(-3));
        assertEquals(1, PreferenceConfiguration.normalizeDecodeFrameQueue(0));
        assertEquals(1, PreferenceConfiguration.normalizeDecodeFrameQueue(1));
        assertEquals(2, PreferenceConfiguration.normalizeDecodeFrameQueue(2));
        assertEquals(4, PreferenceConfiguration.normalizeDecodeFrameQueue(4));
        assertEquals(5, PreferenceConfiguration.normalizeDecodeFrameQueue(5));
        assertEquals(5, PreferenceConfiguration.normalizeDecodeFrameQueue(6));
        assertEquals(5, PreferenceConfiguration.normalizeDecodeFrameQueue(100));
    }

    @Test
    public void balancedFramePacingCheckMatchesExactValue() {
        assertTrue(PreferenceConfiguration.isBalancedFramePacingValue("balanced"));
        assertFalse(PreferenceConfiguration.isBalancedFramePacingValue("latency"));
        assertFalse(PreferenceConfiguration.isBalancedFramePacingValue("cap-fps"));
        assertFalse(PreferenceConfiguration.isBalancedFramePacingValue("smoothness"));
        assertFalse(PreferenceConfiguration.isBalancedFramePacingValue(null));
    }

    @Test
    public void defaultLimitTwoKeepsTwoFramesAndDropsOldest() {
        LinkedBlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
        List<Integer> dropped = new ArrayList<>();

        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 2, 10, dropped::add);
        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 2, 11, dropped::add);
        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 2, 12, dropped::add);

        assertEquals(Collections.singletonList(10), dropped);
        assertEquals(Arrays.asList(11, 12), new ArrayList<>(queue));
    }

    @Test
    public void limitFourAbsorbsFourFrameBurstWithoutDrops() {
        LinkedBlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
        List<Integer> dropped = new ArrayList<>();

        for (int i = 1; i <= 4; i++) {
            MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 4, i, dropped::add);
        }
        assertTrue(dropped.isEmpty());
        assertEquals(Arrays.asList(1, 2, 3, 4), new ArrayList<>(queue));

        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 4, 5, dropped::add);
        assertEquals(Collections.singletonList(1), dropped);
        assertEquals(Arrays.asList(2, 3, 4, 5), new ArrayList<>(queue));
    }

    @Test
    public void limitOneDropsPreviousFrameWithoutBlocking() {
        LinkedBlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
        List<Integer> dropped = new ArrayList<>();

        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 1, 100, dropped::add);
        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 1, 101, dropped::add);
        MediaCodecDecoderRenderer.enqueueOutputBuffer(queue, 1, 102, dropped::add);

        assertEquals(Arrays.asList(100, 101), dropped);
        assertEquals(Collections.singletonList(102), new ArrayList<>(queue));
    }

    @Test
    public void concurrentConsumerDrainBetweenSizeAndPollDoesNotDeadlock() {
        Queue<Integer> racingQueue = new ArrayDeque<Integer>() {
            private boolean simulatedRace;

            @Override
            public int size() {
                if (!simulatedRace && super.size() == 0) {
                    // Simulate size() observing 1 right before Choreographer polls the only element.
                    simulatedRace = true;
                    return 1;
                }
                return super.size();
            }
        };
        List<Integer> dropped = new ArrayList<>();

        MediaCodecDecoderRenderer.enqueueOutputBuffer(racingQueue, 1, 7, dropped::add);

        assertTrue(dropped.isEmpty());
        assertEquals(Collections.singletonList(7), new ArrayList<>(racingQueue));
    }
}
