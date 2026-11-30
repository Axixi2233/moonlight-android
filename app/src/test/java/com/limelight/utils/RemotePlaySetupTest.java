package com.limelight.utils;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class RemotePlaySetupTest {
    @Test
    public void usesTransientLoopbackWithoutChangingSavedHost() {
        ComputerDetails computer = new ComputerDetails();
        computer.state = ComputerDetails.State.OFFLINE;
        computer.activeAddress = new ComputerDetails.AddressTuple("192.0.2.8", 47989);
        computer.preferredAddress = new ComputerDetails.AddressTuple("direct.example", 47989);

        ComputerDetails endpoint = RemotePlaySetup.endpoint(computer, 55189);

        assertEquals(new ComputerDetails.AddressTuple("127.0.0.1", 55189), endpoint.activeAddress);
        assertEquals(55184, endpoint.httpsPort);
        assertEquals(ComputerDetails.State.ONLINE, endpoint.state);
        assertEquals(new ComputerDetails.AddressTuple("192.0.2.8", 47989), computer.activeAddress);
        assertEquals(new ComputerDetails.AddressTuple("direct.example", 47989), computer.preferredAddress);
        assertEquals(ComputerDetails.State.OFFLINE, computer.state);
    }

    @Test
    public void usesSavedManualPortForOfflineHostWithoutLanAddress() {
        ComputerDetails computer = new ComputerDetails();
        computer.state = ComputerDetails.State.OFFLINE;
        computer.externalPort = NvHTTP.DEFAULT_HTTP_PORT;
        computer.manualAddress = new ComputerDetails.AddressTuple("192.0.2.8", 55189);

        assertEquals(55189, RemotePlaySetup.basePort(new ComputerDetails(computer)));
    }

    @Test
    public void prefersSavedLanPortWhenManualAddressUsesAnotherPort() {
        ComputerDetails computer = new ComputerDetails();
        computer.localAddress = new ComputerDetails.AddressTuple("192.0.2.8", 55189);
        computer.manualAddress = new ComputerDetails.AddressTuple("example.com", 58000);

        assertEquals(55189, RemotePlaySetup.basePort(new ComputerDetails(computer)));
    }

    @Test
    public void fallsBackToExistingPortGuessWithNoLanOrManualAddress() {
        ComputerDetails computer = new ComputerDetails();
        assertEquals(NvHTTP.DEFAULT_HTTP_PORT, RemotePlaySetup.basePort(computer));
    }
}
