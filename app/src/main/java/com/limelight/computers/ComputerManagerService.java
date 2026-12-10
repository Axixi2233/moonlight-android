package com.limelight.computers;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import com.limelight.LimeLog;
import com.limelight.binding.PlatformBinding;
import com.limelight.discovery.DiscoveryService;
import com.limelight.discovery.SubnetScanner;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.mdns.MdnsComputer;
import com.limelight.nvstream.mdns.MdnsDiscoveryListener;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.NetHelper;
import com.limelight.utils.ServerHelper;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.preference.PreferenceManager;

import org.xmlpull.v1.XmlPullParserException;

public class ComputerManagerService extends Service {
    private static final int SERVERINFO_POLLING_PERIOD_MS = 1500;
    private static final int APPLIST_POLLING_PERIOD_MS = 30000;
    private static final int APPLIST_FAILED_POLLING_RETRY_MS = 2000;
    private static final int MDNS_QUERY_PERIOD_MS = 1000;
    private static final int OFFLINE_POLL_TRIES = 3;
    private static final int INITIAL_POLL_TRIES = 2;
    private static final int EMPTY_LIST_THRESHOLD = 3;
    private static final int POLL_DATA_TTL_MS = 30000;
    // 离线主机每次轮询最多再探几条扫网段记下的历史路由
    private static final int SAVED_ROUTE_POLL_LIMIT = 4;

    private final ComputerManagerBinder binder = new ComputerManagerBinder();

    private ComputerDatabaseManager dbManager;
    private final AtomicInteger dbRefCount = new AtomicInteger(0);

    private IdentityManager idManager;
    private final LinkedList<PollingTuple> pollingTuples = new LinkedList<>();
    private final ExecutorService subnetScanExecutor =
            Executors.newSingleThreadExecutor(task -> new Thread(task, "Subnet discovery"));
    // The current scan and its refresh callbacks are guarded by pollingTuples.
    private SubnetScan subnetScan;
    private SharedPreferences subnetPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener subnetPreferenceListener =
            (preferences, key) -> {
                if ((key == null || PreferenceConfiguration.HOST_DISCOVERY_ENABLED_PREF_STRING.equals(key))
                        && !isSubnetDiscoveryEnabled()) {
                    synchronized (pollingTuples) {
                        cancelSubnetScan();
                    }
                }
            };
    private ComputerManagerListener listener = null;
    private final AtomicInteger activePolls = new AtomicInteger(0);
    private volatile boolean pollingActive = false;
    private final Lock defaultNetworkLock = new ReentrantLock();

    private ConnectivityManager.NetworkCallback networkCallback;

    private DiscoveryService.DiscoveryBinder discoveryBinder;
    private final ServiceConnection discoveryServiceConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName className, IBinder binder) {
            synchronized (discoveryServiceConnection) {
                DiscoveryService.DiscoveryBinder privateBinder = ((DiscoveryService.DiscoveryBinder)binder);

                // Set us as the event listener
                privateBinder.setListener(createDiscoveryListener());

                // Signal a possible waiter that we're all setup
                discoveryBinder = privateBinder;
                discoveryServiceConnection.notifyAll();
            }
        }

        public void onServiceDisconnected(ComponentName className) {
            discoveryBinder = null;
        }
    };

    // Returns true if the details object was modified
    private boolean runPoll(ComputerDetails details, boolean newPc, int offlineCount) throws InterruptedException {
        if (!getLocalDatabaseReference()) {
            return false;
        }

        final int pollTriesBeforeOffline = details.state == ComputerDetails.State.UNKNOWN ?
                INITIAL_POLL_TRIES : OFFLINE_POLL_TRIES;

        activePolls.incrementAndGet();

        // Poll the machine
        try {
            if (!pollComputer(details)) {
                if (!newPc && offlineCount < pollTriesBeforeOffline) {
                    // Return without calling the listener
                    releaseLocalDatabaseReference();
                    return false;
                }

                details.state = ComputerDetails.State.OFFLINE;
            }
        } catch (InterruptedException e) {
            releaseLocalDatabaseReference();
            throw e;
        } finally {
            activePolls.decrementAndGet();
        }

        // If it's online, update our persistent state
        if (details.state == ComputerDetails.State.ONLINE) {
            ComputerDetails existingComputer = dbManager.getComputerByUUID(details.uuid);

            // Check if it's in the database because it could have been
            // removed after this was issued
            if (!newPc && existingComputer == null) {
                // It's gone
                releaseLocalDatabaseReference();
                return false;
            }

            // If we already have an entry for this computer in the DB, we must
            // combine the existing data with this new data (which may be partially available
            // due to detecting the PC via mDNS) without the saved external address. If we
            // write to the DB without doing this first, we can overwrite our existing data.
            if (existingComputer != null) {
                existingComputer.update(details);
                dbManager.updateComputer(existingComputer);
            }
            else {
                try {
                    // If the active address is a site-local address (RFC 1918),
                    // then use STUN to populate the external address field if
                    // it's not set already.
                    if (details.remoteAddress == null) {
                        InetAddress addr = InetAddress.getByName(details.activeAddress.address);
                        if (addr.isSiteLocalAddress()) {
                            populateExternalAddress(details);
                        }
                    }
                } catch (UnknownHostException ignored) {}

                dbManager.updateComputer(details);
            }
        }

        // Newly added PCs are reported by addTuple() after merging their saved route policy.
        if (!newPc && listener != null) {
            listener.notifyComputerUpdated(details);
        }

        releaseLocalDatabaseReference();
        return true;
    }

    private Thread createPollingThread(final PollingTuple tuple) {
        Thread t = new Thread() {
            @Override
            public void run() {

                int offlineCount = 0;
                try {
                    while (!isInterrupted() && pollingActive) {
                        List<Runnable> refreshCallbacks;
                        synchronized (pollingTuples) {
                            if (tuple.thread != this) {
                                break;
                            }
                            refreshCallbacks = tuple.takeRefreshCallbacks();
                        }
                        try {
                            // Only allow one request to the machine at a time.
                            synchronized (tuple.networkLock) {
                                if (isInterrupted()) {
                                    break;
                                }
                                if (!runPoll(tuple.computer, false, offlineCount)) {
                                    LimeLog.warning(tuple.computer.name + " is offline (try " + offlineCount + ")");
                                    offlineCount++;
                                } else {
                                    tuple.lastSuccessfulPollMs = SystemClock.elapsedRealtime();
                                    offlineCount = 0;
                                }
                            }
                        } catch (InterruptedException e) {
                            break;
                        } finally {
                            for (Runnable callback : refreshCallbacks) {
                                callback.run();
                            }
                        }
                        try {
                            synchronized (tuple.pollEvent) {
                                if (tuple.refreshCallbacks.isEmpty()) {
                                    tuple.pollEvent.wait(SERVERINFO_POLLING_PERIOD_MS);
                                }
                            }
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                } finally {
                    synchronized (pollingTuples) {
                        // A replaced thread must not consume the new thread's requests.
                        if (tuple.thread == this) {
                            tuple.thread = null;
                            tuple.completePendingRefreshes();
                        }
                    }
                }
            }
        };
        t.setName("Polling thread for " + tuple.computer.name);
        return t;
    }

    public class ComputerManagerBinder extends Binder {
        /** Queue one fresh poll per host, without interrupting in-flight network requests. */
        public void refreshComputers(Runnable onComplete) {
            AtomicInteger remaining = new AtomicInteger(1);
            Runnable completed = () -> {
                if (remaining.decrementAndGet() == 0) {
                    onComplete.run();
                }
            };
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (pollingActive && tuple.thread != null) {
                        remaining.incrementAndGet();
                        synchronized (tuple.pollEvent) {
                            tuple.refreshCallbacks.add(completed);
                            tuple.pollEvent.notifyAll();
                        }
                    }
                }
                startSubnetScan(remaining, completed);
            }
            completed.run();
        }

        /** Must run off the UI thread. A failed probe leaves the existing policy intact. */
        public boolean switchAddressBlocking(String uuid, ComputerDetails.AddressTuple address)
                throws InterruptedException {
            PollingTuple target = null;
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (uuid.equals(tuple.computer.uuid)) {
                        target = tuple;
                        break;
                    }
                }
            }
            if (target == null || !getLocalDatabaseReference()) {
                return false;
            }
            try {
                synchronized (target.networkLock) {
                    ComputerDetails candidate = new ComputerDetails(target.computer);
                    candidate.preferredAddress = ComputerDetails.copyAddress(address);
                    // Automatic selection can be restored even when the host is offline.
                    if (address != null) {
                        ComputerDetails polled = pollAddress(candidate, address);
                        if (polled == null) {
                            return false;
                        }
                        candidate.update(polled);
                    }
                    ComputerDetails saved = dbManager.getComputerByUUID(uuid);
                    if (Thread.currentThread().isInterrupted() || saved == null) {
                        return false;
                    }
                    // A concurrent add may have persisted history before updating the live tuple.
                    candidate.mergeAddressHistory(saved);
                    if (!dbManager.updateComputer(candidate)) {
                        return false;
                    }
                    target.computer.update(candidate);
                    target.computer.preferredAddress = ComputerDetails.copyAddress(address);
                    synchronized (target.pollEvent) {
                        target.refreshCallbacks.add(() -> {});
                        target.pollEvent.notifyAll();
                    }
                    if (listener != null) {
                        listener.notifyComputerUpdated(target.computer);
                    }
                    return true;
                }
            } finally {
                releaseLocalDatabaseReference();
            }
        }

        public void startPolling(ComputerManagerListener listener) {
            // Polling is active
            pollingActive = true;

            // Set the listener
            ComputerManagerService.this.listener = listener;

            // Start mDNS autodiscovery too
            discoveryBinder.startDiscovery(MDNS_QUERY_PERIOD_MS);

            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    // Enforce the poll data TTL
                    if (SystemClock.elapsedRealtime() - tuple.lastSuccessfulPollMs > POLL_DATA_TTL_MS) {
                        LimeLog.info("Timing out polled state for "+tuple.computer.name);
                        tuple.computer.state = ComputerDetails.State.UNKNOWN;
                    }

                    // Report this computer initially
                    listener.notifyComputerUpdated(tuple.computer);

                    // This polling thread might already be there
                    if (tuple.thread == null) {
                        tuple.thread = createPollingThread(tuple);
                        tuple.thread.start();
                    }
                }
            }
        }

        public void waitForReady() {
            synchronized (discoveryServiceConnection) {
                try {
                    while (discoveryBinder == null) {
                        // Wait for the bind notification
                        discoveryServiceConnection.wait(1000);
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();

                    // InterruptedException clears the thread's interrupt status. Since we can't
                    // handle that here, we will re-interrupt the thread to set the interrupt
                    // status back to true.
                    Thread.currentThread().interrupt();
                }
            }
        }

        public void waitForPollingStopped() {
            while (activePolls.get() != 0) {
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    e.printStackTrace();

                    // InterruptedException clears the thread's interrupt status. Since we can't
                    // handle that here, we will re-interrupt the thread to set the interrupt
                    // status back to true.
                    Thread.currentThread().interrupt();
                }
            }
        }

        public boolean addComputerBlocking(ComputerDetails fakeDetails) throws InterruptedException {
            return ComputerManagerService.this.addComputerBlocking(fakeDetails);
        }

        /** Save a host confirmed over its pinned GameStream connection after QR pairing. */
        public boolean saveQrPairedComputer(ComputerDetails verified) {
            return savePairedComputer(verified, false);
        }

        /** Update the selected host after verifying its PIN pairing over HTTPS. */
        public boolean saveExistingPairedComputer(String expectedUuid, ComputerDetails verified) {
            return verified != null && expectedUuid != null && expectedUuid.equals(verified.uuid)
                    && savePairedComputer(verified, true);
        }

        public void removeComputer(ComputerDetails computer) {
            ComputerManagerService.this.removeComputer(computer);
        }

        public void stopPolling() {
            // Just call the unbind handler to cleanup
            ComputerManagerService.this.onUnbind(null);
        }

        public ApplistPoller createAppListPoller(ComputerDetails computer) {
            return new ApplistPoller(computer);
        }

        public String getUniqueId() {
            return idManager.getUniqueId();
        }

        public ComputerDetails getComputer(String uuid) {
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (uuid.equals(tuple.computer.uuid)) {
                        return tuple.computer;
                    }
                }
            }

            return null;
        }

        public void invalidateStateForComputer(String uuid) {
            PollingTuple tuple;
            synchronized (pollingTuples) {
                tuple = findPollingTuple(uuid);
            }
            if (tuple != null) {
                // Prevent a concurrent poll from wiping this change out.
                synchronized (tuple.networkLock) {
                    tuple.computer.state = ComputerDetails.State.UNKNOWN;
                }
            }
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (discoveryBinder != null) {
            // Stop mDNS autodiscovery
            discoveryBinder.stopDiscovery();
        }

        // Stop polling
        synchronized (pollingTuples) {
            pollingActive = false;
            cancelSubnetScan();
            for (PollingTuple tuple : pollingTuples) {
                if (tuple.thread != null) {
                    // Interrupt and remove the thread
                    tuple.thread.interrupt();
                    tuple.thread = null;
                }
                tuple.completePendingRefreshes();
            }
            listener = null;
        }

        return false;
    }

    private void populateExternalAddress(ComputerDetails details) {
        boolean boundToNetwork = false;
        boolean activeNetworkIsVpn = NetHelper.isActiveNetworkVpn(this);
        ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        // Check if we're currently connected to a VPN which may send our
        // STUN request from an unexpected interface
        if (activeNetworkIsVpn) {
            // Acquire the default network lock since we could be changing global process state
            defaultNetworkLock.lock();

            // On Lollipop or later, we can bind our process to the underlying interface
            // to ensure our STUN request goes out on that interface or not at all (which is
            // preferable to getting a VPN endpoint address back).
            Network[] networks = connMgr.getAllNetworks();
            for (Network net : networks) {
                NetworkCapabilities netCaps = connMgr.getNetworkCapabilities(net);
                if (netCaps != null) {
                    if (!netCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                            !netCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        // This network looks like an underlying multicast-capable transport,
                        // so let's guess that it's probably where our mDNS response came from.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            if (connMgr.bindProcessToNetwork(net)) {
                                boundToNetwork = true;
                                break;
                            }
                        } else if (ConnectivityManager.setProcessDefaultNetwork(net)) {
                            boundToNetwork = true;
                            break;
                        }
                    }
                }
            }
        }

        // Perform the STUN request if we're not on a VPN or if we bound to a network
        if (!activeNetworkIsVpn || boundToNetwork) {
            String stunResolvedAddress = NvConnection.findExternalAddressForMdns("stun.moonlight-stream.org", 3478);
            if (stunResolvedAddress != null) {
                // We don't know for sure what the external port is, so we will have to guess.
                // When we contact the PC (if we haven't already), it will update the port.
                details.remoteAddress = new ComputerDetails.AddressTuple(stunResolvedAddress, details.guessExternalPort());
            }
        }

        // Unbind from the network
        if (boundToNetwork) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                connMgr.bindProcessToNetwork(null);
            } else {
                ConnectivityManager.setProcessDefaultNetwork(null);
            }
        }

        // Unlock the network state
        if (activeNetworkIsVpn) {
            defaultNetworkLock.unlock();
        }

    }

    private MdnsDiscoveryListener createDiscoveryListener() {
        return new MdnsDiscoveryListener() {
            @Override
            public void notifyComputerAdded(MdnsComputer computer) {
                ComputerDetails details = new ComputerDetails();

                // Populate the computer template with mDNS info
                if (computer.getLocalAddress() != null) {
                    details.localAddress = new ComputerDetails.AddressTuple(computer.getLocalAddress().getHostAddress(), computer.getPort());

                    // Since we're on the same network, we can use STUN to find
                    // our WAN address, which is also very likely the WAN address
                    // of the PC. We can use this later to connect remotely.
                    if (computer.getLocalAddress() instanceof Inet4Address) {
                        populateExternalAddress(details);
                    }
                }
                if (computer.getIpv6Address() != null) {
                    details.ipv6Address = new ComputerDetails.AddressTuple(computer.getIpv6Address().getHostAddress(), computer.getPort());
                }

                try {
                    // Kick off a blocking serverinfo poll on this machine
                    if (!addComputerBlocking(details)) {
                        LimeLog.warning("Auto-discovered PC failed to respond: "+details);
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();

                    // InterruptedException clears the thread's interrupt status. Since we can't
                    // handle that here, we will re-interrupt the thread to set the interrupt
                    // status back to true.
                    Thread.currentThread().interrupt();
                }
            }

            @Override
            public void notifyDiscoveryFailure(Exception e) {
                LimeLog.severe("mDNS discovery failed");
                e.printStackTrace();
            }
        };
    }

    private boolean isSubnetDiscoveryEnabled() {
        return subnetPreferences.getBoolean(PreferenceConfiguration.HOST_DISCOVERY_ENABLED_PREF_STRING, false);
    }

    // Called with pollingTuples held.
    private void startSubnetScan(AtomicInteger remaining, Runnable completed) {
        if (!pollingActive || !isSubnetDiscoveryEnabled() || subnetScanExecutor.isShutdown()) {
            return;
        }

        if (subnetScan == null) {
            String configuredTargets = PreferenceConfiguration.getHostDiscoverySubnets(this);
            if (configuredTargets.isEmpty()) {
                return;
            }
            SubnetScan scan = new SubnetScan(configuredTargets);
            subnetScan = scan;
            scan.task = subnetScanExecutor.submit(scan);
        }
        remaining.incrementAndGet();
        subnetScan.refreshCallbacks.add(completed);
    }

    // Called with pollingTuples held.
    private void cancelSubnetScan() {
        SubnetScan scan = subnetScan;
        if (scan != null) {
            subnetScan = null;
            scan.task.cancel(true);
            scan.completeRefreshes();
        }
    }

    private final class SubnetScan implements Runnable {
        private final String configuredTargets;
        private final List<Runnable> refreshCallbacks = new ArrayList<>();
        private Future<?> task;

        private SubnetScan(String configuredTargets) {
            this.configuredTargets = configuredTargets;
        }

        @Override
        public void run() {
            try {
                List<String> targets = SubnetScanner.resolveTargets(configuredTargets);
                List<SubnetScanner.Probe> found = SubnetScanner.scan(targets);
                LimeLog.info("Subnet scan probed " + targets.size() + " address(es), found " + found.size());
                for (SubnetScanner.Probe probe : found) {
                    if (Thread.currentThread().isInterrupted()) {
                        break;
                    }
                    registerSubnetHost(this, probe);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                synchronized (pollingTuples) {
                    if (subnetScan == this) {
                        subnetScan = null;
                        completeRefreshes();
                    }
                }
            }
        }

        private void completeRefreshes() {
            for (Runnable callback : refreshCallbacks) {
                callback.run();
            }
            refreshCallbacks.clear();
        }
    }

    // Called with pollingTuples held.
    private PollingTuple findPollingTuple(String uuid) {
        for (PollingTuple tuple : pollingTuples) {
            if (uuid.equals(tuple.computer.uuid)) {
                return tuple;
            }
        }
        return null;
    }

    // Called with pollingTuples held to exclude cancellation while committing results.
    private boolean canApplySubnetResult(SubnetScan scan) {
        return subnetScan == scan && pollingActive && isSubnetDiscoveryEnabled()
                && !Thread.currentThread().isInterrupted();
    }

    private void registerSubnetHost(SubnetScan scan, SubnetScanner.Probe probe) {
        ComputerDetails.AddressTuple address = new ComputerDetails.AddressTuple(probe.address, probe.port);
        PollingTuple known;
        synchronized (pollingTuples) {
            if (!canApplySubnetResult(scan)) {
                return;
            }
            // A DHCP address can now belong to a different host.
            known = findPollingTuple(probe.uuid);
        }
        if (known != null) {
            saveSubnetAddress(scan, known, address);
            return;
        }

        ComputerDetails expected = new ComputerDetails();
        expected.uuid = probe.uuid;
        ComputerDetails details = pollAddress(expected, address);
        if (details == null) {
            return;
        }
        // Preserve the endpoint we reached, even if serverinfo advertises another interface.
        details.localAddress = address;
        details.rememberManualAddress(address);
        synchronized (pollingTuples) {
            if (!canApplySubnetResult(scan)) {
                return;
            }
            known = findPollingTuple(probe.uuid);
            if (known == null && dbManager.getComputerByUUID(probe.uuid) == null) {
                if (dbManager.updateComputer(details)) {
                    addTuple(details);
                }
                return;
            }
        }
        if (known != null) {
            saveSubnetAddress(scan, known, address);
        }
    }

    private void saveSubnetAddress(SubnetScan scan, PollingTuple tuple, ComputerDetails.AddressTuple address) {
        synchronized (tuple.networkLock) {
            synchronized (pollingTuples) {
                if (!canApplySubnetResult(scan) || !pollingTuples.contains(tuple)) {
                    return;
                }
                ComputerDetails saved = dbManager.getComputerByUUID(tuple.computer.uuid);
                if (saved == null || saved.getSelectableAddresses().contains(address)) {
                    return;
                }
                saved.rememberManualAddress(address);
                if (dbManager.updateComputer(saved)) {
                    tuple.computer.rememberManualAddress(address);
                    if (listener != null) {
                        listener.notifyComputerUpdated(tuple.computer);
                    }
                }
            }
        }
    }

    private void addTuple(ComputerDetails details) {
        PollingTuple existing = null;
        synchronized (pollingTuples) {
            for (PollingTuple tuple : pollingTuples) {
                if (tuple.computer.uuid.equals(details.uuid)) {
                    existing = tuple;
                    break;
                }
            }
            if (existing == null) {
                PollingTuple tuple = new PollingTuple(details, null);
                pollingTuples.add(tuple);
                if (listener != null) {
                    listener.notifyComputerUpdated(tuple.computer);
                }
                if (pollingActive) {
                    tuple.thread = createPollingThread(tuple);
                    tuple.thread.start();
                }
                return;
            }
        }

        // Never hold the global list lock while waiting for a host's network request.
        synchronized (existing.networkLock) {
            if (existing.computer.preferredAddress == null) {
                existing.computer.update(details);
            } else {
                // Discovery/re-adding may reach a different route. Keep the user's route.
                existing.computer.mergeAddressHistory(details);
                if (details.manualAddress != null) {
                    existing.computer.manualAddress = ComputerDetails.copyAddress(details.manualAddress);
                }
            }
        }
        synchronized (pollingTuples) {
            if (!pollingTuples.contains(existing)) {
                return;
            }
            if (listener != null) {
                listener.notifyComputerUpdated(existing.computer);
            }
            if (pollingActive && existing.thread == null) {
                existing.thread = createPollingThread(existing);
                existing.thread.start();
            }
        }
    }

    private boolean savePairedComputer(ComputerDetails verified, boolean existingOnly) {
        if (verified.serverCert == null || verified.uuid == null ||
                verified.pairState != PairingManager.PairState.PAIRED || !getLocalDatabaseReference()) {
            return false;
        }
        try {
            PollingTuple current = null;
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (verified.uuid.equals(tuple.computer.uuid)) {
                        current = tuple;
                        break;
                    }
                }
            }
            Object networkLock = current == null ? new Object() : current.networkLock;
            synchronized (networkLock) {
                ComputerDetails saved;
                synchronized (pollingTuples) {
                    if (existingOnly && !pollingTuples.contains(current)) {
                        return false;
                    }
                    saved = dbManager.getComputerByUUID(verified.uuid);
                    if (saved != null) {
                        saved.update(verified);
                    } else if (existingOnly) {
                        return false;
                    } else {
                        saved = verified;
                    }
                    if (!dbManager.updateComputer(saved)) {
                        return false;
                    }
                    if (existingOnly) {
                        // The verified address is the selected route. Keep the saved preference.
                        current.computer.update(saved);
                        if (listener != null) {
                            listener.notifyComputerUpdated(current.computer);
                        }
                        return true;
                    }
                    if (current != null) {
                        current.computer.serverCert = verified.serverCert;
                        current.computer.pairState = verified.pairState;
                    }
                }
                // Passing the saved object keeps the user's preferred route across re-pairing.
                addTuple(saved);
                return true;
            }
        } finally {
            releaseLocalDatabaseReference();
        }
    }

    public boolean addComputerBlocking(ComputerDetails fakeDetails) throws InterruptedException {
        // Block while we try to fill the details

        // We cannot use runPoll() here because it will attempt to persist the state of the machine
        // in the database, which would be bad because we don't have our pinned cert loaded yet.
        if (pollComputer(fakeDetails)) {
            Object existingNetworkLock = new Object();
            // See if we have record of this PC to pull its pinned cert
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (tuple.computer.uuid.equals(fakeDetails.uuid)) {
                        fakeDetails.serverCert = tuple.computer.serverCert;
                        existingNetworkLock = tuple.networkLock;
                        break;
                    }
                }
            }

            // Poll again, possibly with the pinned cert, to get accurate pairing information.
            // This will insert the host into the database too.
            synchronized (existingNetworkLock) {
                runPoll(fakeDetails, true, 0);
            }
        }

        // If the machine is reachable, it was successful
        if (fakeDetails.state == ComputerDetails.State.ONLINE) {
            LimeLog.info("New PC ("+fakeDetails.name+") is UUID "+fakeDetails.uuid);

            // Start a polling thread for this machine
            addTuple(fakeDetails);
            return true;
        }
        else {
            return false;
        }
    }

    public void removeComputer(ComputerDetails computer) {
        if (!getLocalDatabaseReference()) {
            return;
        }

        synchronized (pollingTuples) {
            dbManager.deleteComputer(computer);
            // Remove the computer from the computer list
            for (PollingTuple tuple : pollingTuples) {
                if (tuple.computer.uuid.equals(computer.uuid)) {
                    if (tuple.thread != null) {
                        // Interrupt the thread on this entry
                        tuple.thread.interrupt();
                        tuple.thread = null;
                    }
                    pollingTuples.remove(tuple);
                    tuple.completePendingRefreshes();
                    break;
                }
            }
        }

        releaseLocalDatabaseReference();
    }

    private boolean getLocalDatabaseReference() {
        if (dbRefCount.get() == 0) {
            return false;
        }

        dbRefCount.incrementAndGet();
        return true;
    }

    private void releaseLocalDatabaseReference() {
        if (dbRefCount.decrementAndGet() == 0) {
            dbManager.close();
        }
    }

    private ComputerDetails tryPollIp(ComputerDetails details, ComputerDetails.AddressTuple address) {
        try {
            // If the current address's port number matches the active address's port number, we can also assume
            // the HTTPS port will also match. This assumption is currently safe because Sunshine sets all ports
            // as offsets from the base HTTP port and doesn't allow custom HttpsPort responses for WAN vs LAN.
            boolean portMatchesActiveAddress = details.state == ComputerDetails.State.ONLINE &&
                    details.activeAddress != null && address.port == details.activeAddress.port;

            NvHTTP http = new NvHTTP(address, portMatchesActiveAddress ? details.httpsPort : 0, idManager.getUniqueId(), details.serverCert,
                    PlatformBinding.getCryptoProvider(ComputerManagerService.this));

            // If this PC is currently online at this address, extend the timeouts to allow more time for the PC to respond.
            boolean isLikelyOnline = details.state == ComputerDetails.State.ONLINE && address.equals(details.activeAddress);

            ComputerDetails newDetails = http.getComputerDetails(isLikelyOnline);

            // Check if this is the PC we expected
            if (newDetails.uuid == null) {
                LimeLog.severe("Polling returned no UUID!");
                return null;
            }
            // details.uuid can be null on initial PC add
            else if (details.uuid != null && !details.uuid.equals(newDetails.uuid)) {
                // We got the wrong PC!
                LimeLog.info("Polling returned the wrong PC!");
                return null;
            }

            return newDetails;
        } catch (XmlPullParserException e) {
            e.printStackTrace();
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    private static class ParallelPollTuple {
        public ComputerDetails.AddressTuple address;
        public ComputerDetails existingDetails;

        public boolean complete;
        public Thread pollingThread;
        public ComputerDetails returnedDetails;

        public ParallelPollTuple(ComputerDetails.AddressTuple address, ComputerDetails existingDetails) {
            this.address = address;
            this.existingDetails = existingDetails;
        }

        public void interrupt() {
            if (pollingThread != null) {
                pollingThread.interrupt();
            }
        }
    }

    private void startParallelPollThread(ParallelPollTuple tuple, HashSet<ComputerDetails.AddressTuple> uniqueAddresses, Object completionEvent) {
        // Don't bother starting a polling thread for an address that doesn't exist
        // or if the address has already been polled with an earlier tuple
        if (tuple.address == null || !uniqueAddresses.add(tuple.address)) {
            tuple.complete = true;
            tuple.returnedDetails = null;
            return;
        }

        tuple.pollingThread = new Thread() {
            @Override
            public void run() {
                ComputerDetails details = tryPollIp(tuple.existingDetails, tuple.address);

                synchronized (completionEvent) {
                    tuple.complete = true; // Done
                    tuple.returnedDetails = details; // Polling result

                    completionEvent.notifyAll();
                }
            }
        };
        tuple.pollingThread.setName("Parallel Poll - "+tuple.address+" - "+tuple.existingDetails.name);
        tuple.pollingThread.start();
    }

    private ComputerDetails parallelPollPc(ComputerDetails details) throws InterruptedException {
        ParallelPollTuple localInfo = new ParallelPollTuple(details.localAddress, details);
        ParallelPollTuple manualInfo = new ParallelPollTuple(details.manualAddress, details);
        ParallelPollTuple remoteInfo = new ParallelPollTuple(details.remoteAddress, details);
        ParallelPollTuple ipv6Info = new ParallelPollTuple(details.ipv6Address, details);
        ParallelPollTuple activeInfo = new ParallelPollTuple(
                details.state == ComputerDetails.State.ONLINE ? details.activeAddress : null, details);

        // These must be started in order of precedence for the deduplication algorithm
        // to result in the correct behavior.
        List<ParallelPollTuple> candidates = new ArrayList<>();
        candidates.add(localInfo);
        candidates.add(activeInfo);
        candidates.add(manualInfo);
        candidates.add(remoteInfo);
        candidates.add(ipv6Info);
        // 主机离线时才补探扫网段记下的历史路由
        if (details.state != ComputerDetails.State.ONLINE && isSubnetDiscoveryEnabled()) {
            List<ComputerDetails.AddressTuple> savedRoutes = details.getManualAddressHistory();
            // 新记下的路由更可能还能用
            for (int i = Math.max(0, savedRoutes.size() - SAVED_ROUTE_POLL_LIMIT);
                 i < savedRoutes.size(); i++) {
                candidates.add(new ParallelPollTuple(savedRoutes.get(i), details));
            }
        }

        HashSet<ComputerDetails.AddressTuple> uniqueAddresses = new HashSet<>();
        Object completionEvent = new Object();
        long localPreferenceDeadline = SystemClock.elapsedRealtime() + 300;
        synchronized (completionEvent) {
            for (ParallelPollTuple candidate : candidates) {
                startParallelPollThread(candidate, uniqueAddresses, completionEvent);
            }
        }

        try {
            synchronized (completionEvent) {
                while (true) {
                    if (localInfo.returnedDetails != null) {
                        localInfo.returnedDetails.activeAddress = localInfo.address;
                        return localInfo.returnedDetails;
                    }
                    // Give LAN a short head start over successful WAN responses, without
                    // waiting for the full LAN connection timeout on cellular networks.
                    if (!localInfo.complete) {
                        if (localInfo.address.equals(activeInfo.address)) {
                            // The established LAN route gets its normal health check.
                            completionEvent.wait();
                            continue;
                        }
                        long remaining = localPreferenceDeadline - SystemClock.elapsedRealtime();
                        if (remaining > 0) {
                            completionEvent.wait(remaining);
                            continue;
                        }
                    }
                    // Keep a healthy route stable across polls. Alternatives are already
                    // being probed, so they are ready if the active route fails.
                    if (!activeInfo.complete) {
                        completionEvent.wait();
                        continue;
                    }
                    boolean allComplete = true;
                    // Prefer earlier routes among completed successes, but never wait for
                    // an unreachable LAN address when a WAN route has already succeeded.
                    for (ParallelPollTuple candidate : candidates) {
                        if (!candidate.complete) {
                            allComplete = false;
                        } else if (candidate.returnedDetails != null) {
                            candidate.returnedDetails.activeAddress = candidate.address;
                            return candidate.returnedDetails;
                        }
                    }
                    if (allComplete) break;
                    completionEvent.wait();
                }
            }
        } finally {
            // Stop any further polling if we've found a working address or we've been
            // interrupted by an attempt to stop polling.
            for (ParallelPollTuple candidate : candidates) {
                candidate.interrupt();
            }
        }

        return null;
    }

    private ComputerDetails pollAddress(ComputerDetails details, ComputerDetails.AddressTuple address) {
        ComputerDetails polled = tryPollIp(details, address);
        if (polled != null) {
            polled.activeAddress = ComputerDetails.copyAddress(address);
        }
        return polled;
    }

    private boolean pollComputer(ComputerDetails details) throws InterruptedException {
        // Poll all addresses in parallel to speed up the process
        LimeLog.info("Starting parallel poll for "+details.name+" ("+details.localAddress +", "+details.remoteAddress +", "+details.manualAddress+", "+details.ipv6Address+")");
        ComputerDetails polledDetails = details.preferredAddress != null
                ? pollAddress(details, details.preferredAddress) : parallelPollPc(details);
        LimeLog.info("Parallel poll for "+details.name+" returned address: "+
                (polledDetails != null ? polledDetails.activeAddress : null));

        if (polledDetails != null) {
            details.update(polledDetails);
            return true;
        }
        else {
            return false;
        }
    }

    @Override
    public void onCreate() {
        subnetPreferences = PreferenceManager.getDefaultSharedPreferences(this);
        subnetPreferences.registerOnSharedPreferenceChangeListener(subnetPreferenceListener);

        // Bind to the discovery service
        bindService(new Intent(this, DiscoveryService.class),
                discoveryServiceConnection, Service.BIND_AUTO_CREATE);

        // Lookup or generate this device's UID
        idManager = new IdentityManager(this);

        // Initialize the DB
        dbManager = new ComputerDatabaseManager(this);
        dbRefCount.set(1);

        // Grab known machines into our computer list
        if (!getLocalDatabaseReference()) {
            return;
        }

        for (ComputerDetails computer : dbManager.getAllComputers()) {
            // Add tuples for each computer
            addTuple(computer);
        }

        releaseLocalDatabaseReference();

        // Monitor for network changes to invalidate our PC state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    LimeLog.info("Resetting PC state for new available network");
                    synchronized (pollingTuples) {
                        for (PollingTuple tuple : pollingTuples) {
                            tuple.computer.state = ComputerDetails.State.UNKNOWN;
                            if (listener != null) {
                                listener.notifyComputerUpdated(tuple.computer);
                            }
                        }
                    }
                }

                @Override
                public void onLost(Network network) {
                    LimeLog.info("Offlining PCs due to network loss");
                    synchronized (pollingTuples) {
                        for (PollingTuple tuple : pollingTuples) {
                            tuple.computer.state = ComputerDetails.State.OFFLINE;
                            if (listener != null) {
                                listener.notifyComputerUpdated(tuple.computer);
                            }
                        }
                    }
                }
            };

            ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            connMgr.registerDefaultNetworkCallback(networkCallback);
        }
    }

    @Override
    public void onDestroy() {
        subnetPreferences.unregisterOnSharedPreferenceChangeListener(subnetPreferenceListener);
        synchronized (pollingTuples) {
            cancelSubnetScan();
            subnetScanExecutor.shutdownNow();
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            connMgr.unregisterNetworkCallback(networkCallback);
        }

        if (discoveryBinder != null) {
            // Unbind from the discovery service
            unbindService(discoveryServiceConnection);
        }

        // FIXME: Should await termination here but we have timeout issues in HttpURLConnection

        // Remove the initial DB reference
        releaseLocalDatabaseReference();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public class ApplistPoller {
        private Thread thread;
        private final ComputerDetails computer;
        private final Object pollEvent = new Object();
        private boolean receivedAppList = false;

        public ApplistPoller(ComputerDetails computer) {
            this.computer = computer;
        }

        public void pollNow() {
            synchronized (pollEvent) {
                pollEvent.notify();
            }
        }

        private boolean waitPollingDelay() {
            try {
                synchronized (pollEvent) {
                    if (receivedAppList) {
                        // If we've already reported an app list successfully,
                        // wait the full polling period
                        pollEvent.wait(APPLIST_POLLING_PERIOD_MS);
                    }
                    else {
                        // If we've failed to get an app list so far, retry much earlier
                        pollEvent.wait(APPLIST_FAILED_POLLING_RETRY_MS);
                    }
                }
            } catch (InterruptedException e) {
                return false;
            }

            return thread != null && !thread.isInterrupted();
        }

        private PollingTuple getPollingTuple(ComputerDetails details) {
            synchronized (pollingTuples) {
                for (PollingTuple tuple : pollingTuples) {
                    if (details.uuid.equals(tuple.computer.uuid)) {
                        return tuple;
                    }
                }
            }

            return null;
        }

        public void start() {
            thread = new Thread() {
                @Override
                public void run() {
                    int emptyAppListResponses = 0;
                    do {
                        // Can't poll if it's not online or paired
                        if (computer.state != ComputerDetails.State.ONLINE ||
                                computer.pairState != PairingManager.PairState.PAIRED) {
                            if (listener != null) {
                                listener.notifyComputerUpdated(computer);
                            }
                            continue;
                        }

                        // Can't poll if there's no UUID yet
                        if (computer.uuid == null) {
                            continue;
                        }

                        PollingTuple tuple = getPollingTuple(computer);

                        try {
                            NvHTTP http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer), computer.httpsPort, idManager.getUniqueId(),
                                    computer.serverCert, PlatformBinding.getCryptoProvider(ComputerManagerService.this));

                            String appList;
                            if (tuple != null) {
                                // If we're polling this machine too, grab the network lock
                                // while doing the app list request to prevent other requests
                                // from being issued in the meantime.
                                synchronized (tuple.networkLock) {
                                    appList = http.getAppListRaw();
                                }
                            }
                            else {
                                // No polling is happening now, so we just call it directly
                                appList = http.getAppListRaw();
                            }

                            List<NvApp> list = NvHTTP.getAppListByReader(new StringReader(appList));
                            if (list.isEmpty()) {
                                LimeLog.warning("Empty app list received from "+computer.uuid);

                                // The app list might actually be empty, so if we get an empty response a few times
                                // in a row, we'll go ahead and believe it.
                                emptyAppListResponses++;
                            }
                            if (!appList.isEmpty() &&
                                    (!list.isEmpty() || emptyAppListResponses >= EMPTY_LIST_THRESHOLD)) {
                                // Open the cache file
                                try (final OutputStream cacheOut = CacheHelper.openCacheFileForOutput(
                                        getCacheDir(), "applist", computer.uuid)
                                ) {
                                    CacheHelper.writeStringToOutputStream(cacheOut, appList);
                                } catch (IOException e) {
                                    e.printStackTrace();
                                }

                                // Reset empty count if it wasn't empty this time
                                if (!list.isEmpty()) {
                                    emptyAppListResponses = 0;
                                }

                                // Update the computer
                                computer.rawAppList = appList;
                                receivedAppList = true;

                                // Notify that the app list has been updated
                                // and ensure that the thread is still active
                                if (listener != null && thread != null) {
                                    listener.notifyComputerUpdated(computer);
                                }
                            }
                            else if (appList.isEmpty()) {
                                LimeLog.warning("Null app list received from "+computer.uuid);
                            }
                        } catch (IOException e) {
                            e.printStackTrace();
                        } catch (XmlPullParserException e) {
                            e.printStackTrace();
                        }
                    } while (waitPollingDelay());
                }
            };
            thread.setName("App list polling thread for " + computer.name);
            thread.start();
        }

        public void stop() {
            if (thread != null) {
                thread.interrupt();

                // Don't join here because we might be blocked on network I/O

                thread = null;
            }
        }
    }
}

class PollingTuple {
    public volatile Thread thread;
    public final ComputerDetails computer;
    public final Object networkLock;
    public long lastSuccessfulPollMs;
    public final Object pollEvent = new Object();
    public final List<Runnable> refreshCallbacks = new LinkedList<>();

    public List<Runnable> takeRefreshCallbacks() {
        synchronized (pollEvent) {
            List<Runnable> callbacks = new LinkedList<>(refreshCallbacks);
            refreshCallbacks.clear();
            return callbacks;
        }
    }

    public void completePendingRefreshes() {
        for (Runnable callback : takeRefreshCallbacks()) {
            callback.run();
        }
    }

    public PollingTuple(ComputerDetails computer, Thread thread) {
        this.computer = computer;
        this.thread = thread;
        this.networkLock = new Object();
    }
}

class ReachabilityTuple {
    public final String reachableAddress;
    public final ComputerDetails computer;

    public ReachabilityTuple(ComputerDetails computer, String reachableAddress) {
        this.computer = computer;
        this.reachableAddress = reachableAddress;
    }
}
