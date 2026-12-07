package com.limelight.discovery;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SubnetScannerTest {
    @Test
    public void cidrExpandsToUsableHosts() {
        List<String> targets = SubnetScanner.resolveTargets("172.20.80.16/28");
        assertEquals(14, targets.size());
        assertEquals("172.20.80.17", targets.get(0));
        assertEquals("172.20.80.30", targets.get(targets.size() - 1));
    }

    @Test
    public void wholeSlash16IsAllowed() {
        List<String> targets = SubnetScanner.resolveTargets("10.160.0.0/16");
        assertEquals(SubnetScanner.MAX_ADDRESSES, targets.size());
        assertEquals("10.160.0.1", targets.get(0));
        assertEquals("10.160.255.254", targets.get(targets.size() - 1));
    }

    @Test
    public void widerThanSlash16IsTruncated() {
        assertEquals(SubnetScanner.MAX_ADDRESSES, SubnetScanner.resolveTargets("10.0.0.0/8").size());
        assertEquals(SubnetScanner.MAX_ADDRESSES, SubnetScanner.resolveTargets("192.168.0.0/15").size());
    }

    @Test
    public void pointToPointAndHostRangesKeepEveryAddress() {
        assertEquals(2, SubnetScanner.resolveTargets("10.0.0.0/31").size());
        assertEquals(1, SubnetScanner.resolveTargets("10.0.0.7/32").size());
        assertEquals("10.0.0.7", SubnetScanner.resolveTargets("10.0.0.7/32").get(0));
    }

    @Test
    public void invalidEntriesOnlyDropThemselves() {
        List<String> targets = SubnetScanner.resolveTargets("bad, 10.0.0.0/33, 10.0.0.300, 172.20.80.5");
        assertEquals(1, targets.size());
        assertEquals("172.20.80.5", targets.get(0));
        assertTrue(SubnetScanner.resolveTargets("").isEmpty());
        assertTrue(SubnetScanner.resolveTargets(null).isEmpty());
    }

    @Test
    public void duplicatesCollapseAcrossTokens() {
        List<String> targets = SubnetScanner.resolveTargets("10.0.0.0/30 10.0.0.1,10.0.0.2");
        assertEquals(2, targets.size());
        assertFalse(targets.contains("10.0.0.0"));
    }

    @Test
    public void scanResultsKeepConfiguredOrder() throws InterruptedException {
        List<String> targets = SubnetScanner.resolveTargets("172.20.80.17, 10.160.32.1");
        CountDownLatch secondResponse = new CountDownLatch(1);
        List<SubnetScanner.Probe> found = SubnetScanner.scan(targets, address -> {
            if (address.equals(targets.get(0))) {
                try {
                    if (!secondResponse.await(2, TimeUnit.SECONDS)) {
                        return null;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            } else {
                secondResponse.countDown();
            }
            return new SubnetScanner.Probe(address, SubnetScanner.NVHTTP_PORT, "same-host");
        }, () -> {});
        assertEquals(2, found.size());
        assertEquals(targets.get(0), found.get(0).address);
        assertEquals(targets.get(1), found.get(1).address);
    }

    @Test
    public void interruptedScanCancelsInFlightProbe() throws InterruptedException {
        CountDownLatch probeStarted = new CountDownLatch(1);
        CountDownLatch probeCancelled = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread scan = new Thread(() -> {
            try {
                SubnetScanner.scan(SubnetScanner.resolveTargets("172.20.80.17"), address -> {
                    probeStarted.countDown();
                    try {
                        probeCancelled.await(2, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return null;
                }, probeCancelled::countDown);
            } catch (InterruptedException e) {
                interrupted.set(true);
            }
        });
        scan.start();
        try {
            assertTrue(probeStarted.await(2, TimeUnit.SECONDS));
            scan.interrupt();
            assertTrue(probeCancelled.await(2, TimeUnit.SECONDS));
        } finally {
            scan.interrupt();
            scan.join(3000);
        }
        assertFalse(scan.isAlive());
        assertTrue(interrupted.get());
    }
}
