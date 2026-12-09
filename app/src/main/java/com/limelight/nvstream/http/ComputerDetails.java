package com.limelight.nvstream.http;

import java.security.cert.X509Certificate;
import java.util.Objects;
import java.util.ArrayList;
import java.util.List;


public class ComputerDetails {
    public enum State {
        ONLINE, OFFLINE, UNKNOWN
    }

    public static class AddressTuple {
        public String address;
        public int port;

        public AddressTuple(String address, int port) {
            if (address == null) {
                throw new IllegalArgumentException("Address cannot be null");
            }
            if (port <= 0) {
                throw new IllegalArgumentException("Invalid port");
            }

            // If this was an escaped IPv6 address, remove the brackets
            if (address.startsWith("[") && address.endsWith("]")) {
                address = address.substring(1, address.length() - 1);
            }

            this.address = address;
            this.port = port;
        }

        @Override
        public int hashCode() {
            return Objects.hash(address, port);
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof AddressTuple)) {
                return false;
            }

            AddressTuple that = (AddressTuple) obj;
            return address.equals(that.address) && port == that.port;
        }

        public String toString() {
            if (address.contains(":")) {
                // IPv6
                return "[" + address + "]:" + port;
            }
            else {
                // IPv4 and hostnames
                return address + ":" + port;
            }
        }
    }

    // Persistent attributes
    public String uuid;
    public String name;
    public AddressTuple localAddress;
    public AddressTuple remoteAddress;
    public AddressTuple manualAddress;
    public AddressTuple ipv6Address;
    // User policy is deliberately not overwritten by serverinfo/update().
    public AddressTuple preferredAddress;
    private final List<AddressTuple> manualAddressHistory = new ArrayList<>();
    public String macAddress;
    public X509Certificate serverCert;
    public HostPlatform hostPlatform = HostPlatform.UNKNOWN;
    public String starCoreVersion;

    // Transient attributes
    public State state;
    public AddressTuple activeAddress;
    public int httpsPort;
    public int externalPort;
    public PairingManager.PairState pairState;
    public int runningGameId;
    public String rawAppList;
    public boolean nvidiaServer;
    public int starCoreTouchFeedbackVersion;
    boolean hasServerInfoIdentity;

    public ComputerDetails() {
        // Use defaults
        state = State.UNKNOWN;
    }

    public ComputerDetails(ComputerDetails details) {
        // Copy details from the other computer
        update(details);
        localAddress = copyAddress(details.localAddress);
        remoteAddress = copyAddress(details.remoteAddress);
        manualAddress = copyAddress(details.manualAddress);
        ipv6Address = copyAddress(details.ipv6Address);
        activeAddress = copyAddress(details.activeAddress);
        preferredAddress = copyAddress(details.preferredAddress);
        hostPlatform = details.getHostPlatform();
        starCoreVersion = details.starCoreVersion;
        starCoreTouchFeedbackVersion = details.starCoreTouchFeedbackVersion;
        hasServerInfoIdentity = details.hasServerInfoIdentity;
    }

    public HostPlatform getHostPlatform() {
        return hostPlatform != null ? hostPlatform : HostPlatform.UNKNOWN;
    }

    public boolean isStarCoreHost() {
        return starCoreVersion != null && !starCoreVersion.trim().isEmpty();
    }

    public static AddressTuple copyAddress(AddressTuple address) {
        return address == null ? null : new AddressTuple(address.address, address.port);
    }

    public synchronized void rememberManualAddress(AddressTuple address) {
        addUniqueAddress(manualAddressHistory, address);
    }

    private static void addUniqueAddress(List<AddressTuple> addresses, AddressTuple address) {
        if (address == null) {
            return;
        }
        for (AddressTuple saved : addresses) {
            if (saved.port == address.port && saved.address.equalsIgnoreCase(address.address)) {
                return;
            }
        }
        addresses.add(copyAddress(address));
    }

    public synchronized List<AddressTuple> getManualAddressHistory() {
        List<AddressTuple> result = new ArrayList<>();
        for (AddressTuple address : manualAddressHistory) {
            result.add(copyAddress(address));
        }
        return result;
    }

    /** Known routes plus saved user input; opening the picker does not alter history. */
    public List<AddressTuple> getSelectableAddresses() {
        List<AddressTuple> addresses = new ArrayList<>();
        addUniqueAddress(addresses, localAddress);
        addUniqueAddress(addresses, manualAddress);
        for (AddressTuple address : getManualAddressHistory()) {
            addUniqueAddress(addresses, address);
        }
        addUniqueAddress(addresses, remoteAddress);
        addUniqueAddress(addresses, ipv6Address);
        addUniqueAddress(addresses, activeAddress);
        // Keep a pinned route selectable even if discovery has since changed its address.
        addUniqueAddress(addresses, preferredAddress);
        return addresses;
    }

    public void mergeAddressHistory(ComputerDetails details) {
        rememberManualAddress(manualAddress);
        for (AddressTuple address : details.getManualAddressHistory()) {
            rememberManualAddress(address);
        }
        rememberManualAddress(details.manualAddress);
    }

    public int guessExternalPort() {
        if (externalPort != 0) {
            return externalPort;
        }
        else if (remoteAddress != null) {
            return remoteAddress.port;
        }
        else if (activeAddress != null) {
            return activeAddress.port;
        }
        else if (ipv6Address != null) {
            return ipv6Address.port;
        }
        else if (localAddress != null) {
            return localAddress.port;
        }
        else {
            return NvHTTP.DEFAULT_HTTP_PORT;
        }
    }

    public void update(ComputerDetails details) {
        mergeAddressHistory(details);
        this.state = details.state;
        this.name = details.name;
        this.uuid = details.uuid;
        if (details.activeAddress != null) {
            this.activeAddress = details.activeAddress;
        }
        // We can get IPv4 loopback addresses with GS IPv6 Forwarder
        if (details.localAddress != null && !details.localAddress.address.startsWith("127.")) {
            this.localAddress = details.localAddress;
        }
        if (details.remoteAddress != null) {
            this.remoteAddress = details.remoteAddress;
        }
        else if (this.remoteAddress != null && details.externalPort != 0) {
            // If we have a remote address already (perhaps via STUN) but our updated details
            // don't have a new one (because GFE doesn't send one), propagate the external
            // port to the current remote address. We may have tried to guess it previously.
            this.remoteAddress.port = details.externalPort;
        }
        if (details.manualAddress != null) {
            this.manualAddress = details.manualAddress;
        }
        if (details.ipv6Address != null) {
            this.ipv6Address = details.ipv6Address;
        }
        if (details.macAddress != null && !details.macAddress.equals("00:00:00:00:00:00")) {
            this.macAddress = details.macAddress;
        }
        if (details.serverCert != null) {
            this.serverCert = details.serverCert;
        }
        this.externalPort = details.externalPort;
        this.httpsPort = details.httpsPort;
        this.pairState = details.pairState;
        this.runningGameId = details.runningGameId;
        this.nvidiaServer = details.nvidiaServer;
        this.rawAppList = details.rawAppList;
        if (details.hasServerInfoIdentity) {
            this.hostPlatform = details.getHostPlatform();
            this.starCoreVersion = details.starCoreVersion;
            this.starCoreTouchFeedbackVersion = details.starCoreTouchFeedbackVersion;
            this.hasServerInfoIdentity = true;
        } else {
            if (this.getHostPlatform() == HostPlatform.UNKNOWN
                    && details.getHostPlatform() != HostPlatform.UNKNOWN) {
                this.hostPlatform = details.getHostPlatform();
            }
            if (!this.isStarCoreHost() && details.isStarCoreHost()) {
                this.starCoreVersion = details.starCoreVersion;
            }
        }
    }

    @Override
    public String toString() {
        StringBuilder str = new StringBuilder();
        str.append("Name: ").append(name).append("\n");
        str.append("State: ").append(state).append("\n");
        str.append("Active Address: ").append(activeAddress).append("\n");
        str.append("UUID: ").append(uuid).append("\n");
        str.append("Local Address: ").append(localAddress).append("\n");
        str.append("Remote Address: ").append(remoteAddress).append("\n");
        str.append("IPv6 Address: ").append(ipv6Address).append("\n");
        str.append("Manual Address: ").append(manualAddress).append("\n");
        str.append("MAC Address: ").append(macAddress).append("\n");
        str.append("Pair State: ").append(pairState).append("\n");
        str.append("Running Game ID: ").append(runningGameId).append("\n");
        str.append("HTTPS Port: ").append(httpsPort).append("\n");
        str.append("Host Platform: ").append(getHostPlatform().getWireValue()).append("\n");
        if (starCoreVersion != null) {
            str.append("StarCore Version: ").append(starCoreVersion).append("\n");
        }
        return str.toString();
    }
}
