package com.limelight.nvstream;

import org.junit.Test;

import java.net.InetAddress;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StreamNetworkPathTest {
    @Test
    public void recognizesPrivateIpv4UniqueLocalIpv6AndSharedAddressSpace() throws Exception {
        for (String address : new String[] {"192.168.1.2", "10.0.0.2", "172.16.0.2", "fd01::2", "100.64.0.2", "100.127.255.254"}) {
            assertTrue(address, StreamNetworkPath.isPrivateEndpoint(InetAddress.getByName(address)));
        }
    }

    @Test
    public void recognizesPublicIpv4AndIpv6() throws Exception {
        for (String address : new String[] {"100.63.255.254", "100.128.0.2", "1.1.1.1", "2606:4700:4700::1111"}) {
            assertFalse(address, StreamNetworkPath.isPrivateEndpoint(InetAddress.getByName(address)));
        }
    }
}
