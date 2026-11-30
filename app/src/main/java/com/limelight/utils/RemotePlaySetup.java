package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.AppView;
import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.log.StreamLogStore;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.ui.AppDialog;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.RemotePlayBridge;
import com.limelight.nvstream.StreamNetworkPath;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.jni.TailcatNative;
import com.limelight.nvstream.jni.TailcatNetwork;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.BindException;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Remote Play enrollment and launch for a paired GameStream host. */
public final class RemotePlaySetup {
    private static final long HANDOFF_TIMEOUT_MS = 30_000;
    private static final long DISCOVERY_BUDGET_MS = 5_000;
    private static final Map<Activity, Runnable> activeSetups = new IdentityHashMap<>();
    private static String pendingId;
    private static RemotePlayBridge pendingBridge;
    private static long pendingExpiry;

    private RemotePlaySetup() {}

    public static boolean available(ComputerDetails computer) {
        return computer != null && computer.uuid != null &&
                computer.serverCert != null && TailcatNative.isAvailable();
    }

    public static boolean supported() {
        return TailcatNative.isAvailable();
    }

    public static boolean hasBinding(Context context, ComputerDetails computer) {
        return available(computer) && RemotePlayBinding.exists(context, computer.uuid);
    }

    public static void connect(Activity parent, ComputerDetails computer,
                               ComputerManagerService.ComputerManagerBinder manager) {
        if (!available(computer) || manager == null || activeSetups.containsKey(parent)) {
            return;
        }
        try {
            RemotePlayBinding binding = RemotePlayBinding.load(parent, computer.uuid);
            if (binding != null && !binding.revoked) {
                prepare(parent, null, new ComputerDetails(computer), manager, binding);
            } else {
                if (parent instanceof AppView) {
                    ((AppView) parent).showRemoteConnectionFailure();
                }
                if (binding != null) {
                    showBinding(parent, null, computer, manager, binding);
                } else {
                    showInvitation(parent, null, computer, manager, null);
                }
            }
        } catch (IOException | JSONException | IllegalArgumentException failure) {
            notifyConnectionFailure(parent);
        }
    }

    private static String stage(Activity parent, RemotePlayBridge bridge) {
        String id = UUID.randomUUID().toString();
        release(pendingBridge);
        pendingId = id;
        pendingBridge = bridge;
        pendingExpiry = SystemClock.elapsedRealtime() + HANDOFF_TIMEOUT_MS;
        new Handler(parent.getMainLooper()).postDelayed(() -> release(take(id)), HANDOFF_TIMEOUT_MS);
        return id;
    }

    /** Transfers the prepared bridge to its destination activity on the main thread. */
    public static RemotePlayBridge take(String id) {
        if (pendingId == null || !pendingId.equals(id)) {
            return null;
        }
        RemotePlayBridge bridge = pendingBridge;
        pendingId = null;
        pendingBridge = null;
        if (SystemClock.elapsedRealtime() > pendingExpiry) {
            release(bridge);
            return null;
        }
        return bridge;
    }

    /** Cancels a preparation when the activity that started it leaves the foreground. */
    public static void cancel(Activity parent) {
        Runnable stop = activeSetups.remove(parent);
        if (stop != null) {
            stop.run();
        }
    }

    private static void release(RemotePlayBridge bridge) {
        if (bridge != null) {
            bridge.closeAsync();
        }
    }

    static int basePort(ComputerDetails computer) {
        if (computer.localAddress != null) {
            return computer.localAddress.port;
        }
        // The saved manual address is still present after an offline restart.
        if (computer.manualAddress != null) {
            return computer.manualAddress.port;
        }
        return computer.guessExternalPort();
    }

    public static void show(Activity parent, NvApp app, ComputerDetails computer,
                            ComputerManagerService.ComputerManagerBinder manager) {
        if (!available(computer) || manager == null) {
            return;
        }
        try {
            RemotePlayBinding binding = RemotePlayBinding.load(parent, computer.uuid);
            if (binding == null) {
                showInvitation(parent, app, computer, manager, null);
            } else {
                showBinding(parent, app, computer, manager, binding);
            }
        } catch (IOException | JSONException | IllegalArgumentException failure) {
            Toast.makeText(parent, R.string.remote_play_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private static void showBinding(Activity parent, NvApp app, ComputerDetails computer,
                                    ComputerManagerService.ComputerManagerBinder manager, RemotePlayBinding binding) {
        View content = parent.getLayoutInflater().inflate(R.layout.dialog_remote_play, null);
        TextView summary = content.findViewById(R.id.remotePlaySummary);
        summary.setText(parent.getString(binding.revoked ? R.string.remote_play_revoked : R.string.remote_play_bound,
                computer.name));
        content.findViewById(R.id.remotePlayEntry).setVisibility(View.GONE);
        content.findViewById(R.id.remotePlayManagement).setVisibility(View.VISIBLE);
        TextView play = content.findViewById(R.id.remotePlayConnect);
        play.setText(R.string.remote_play_start);
        play.setVisibility(binding.revoked ? View.GONE : View.VISIBLE);
        View close = content.findViewById(R.id.remotePlayCancel);
        View rebind = content.findViewById(R.id.remotePlayRebind);
        View unlink = content.findViewById(R.id.remotePlayUnlink);
        AlertDialog dialog = AppDialog.createCustomDialog(parent, content, true);
        if (dialog == null) {
            return;
        }
        close.setOnClickListener(v -> dialog.dismiss());
        play.setOnClickListener(v -> {
            dialog.dismiss();
            prepare(parent, app, new ComputerDetails(computer), manager, binding);
        });
        rebind.setOnClickListener(v -> {
            dialog.dismiss();
            showInvitation(parent, app, computer, manager, binding);
        });
        unlink.setOnClickListener(v -> {
            dialog.dismiss();
            AppDialog.showConfirm(parent, parent.getString(R.string.remote_play_unlink),
                    parent.getString(R.string.remote_play_unlink_confirm), parent.getString(R.string.remote_play_unlink),
                    true, () -> {
                        RemotePlayBinding.delete(parent, computer.uuid);
                        refreshHostShortcuts(parent);
                        showInvitation(parent, app, computer, manager, null);
                    }, () -> showBinding(parent, app, computer, manager, binding));
        });
        showTrackedDialog(parent, dialog, binding.revoked ? rebind : play, close, play, rebind, unlink);
    }

    private static void showInvitation(Activity parent, NvApp app, ComputerDetails computer,
                                       ComputerManagerService.ComputerManagerBinder manager, RemotePlayBinding previous) {
        View content = parent.getLayoutInflater().inflate(R.layout.dialog_remote_play, null);
        EditText address = content.findViewById(R.id.remotePlayAddress);
        View scan = content.findViewById(R.id.remotePlayScan);
        View close = content.findViewById(R.id.remotePlayCancel);
        View connect = content.findViewById(R.id.remotePlayConnect);
        AlertDialog dialog = AppDialog.createCustomDialog(parent, content, true);
        if (dialog == null) {
            return;
        }
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        close.setOnClickListener(v -> dialog.dismiss());
        scan.setOnClickListener(v -> {
            RemotePlayScanner scanner = new RemotePlayScanner();
            scanner.setResult(invite -> {
                if (dialog.isShowing()) {
                    address.setText(invite);
                    connect.performClick();
                }
            });
            scanner.show(parent.getFragmentManager(), "remote-play-qr");
        });
        connect.setOnClickListener(v -> {
            String invite = address.getText().toString().trim();
            if (!invite.startsWith("mpr1:")) {
                StreamLogStore.recordFeatureEvent(parent, "REMOTE_PLAY", "stage=bind result=invalid_invite_format");
                address.setError(parent.getString(R.string.remote_play_invalid_address));
                return;
            }
            dialog.dismiss();
            SpinnerDialog spinner = SpinnerDialog.displayDialog(parent, parent.getString(R.string.remote_play_title),
                    parent.getString(R.string.remote_play_binding), false);
            Runnable loading = spinner::dismiss;
            activeSetups.put(parent, loading);
            new Thread(() -> {
                RemotePlayBinding result = null;
                int error = R.string.remote_play_unavailable;
                String outcome = "bound";
                boolean rebind = previous != null;
                long started = android.os.SystemClock.elapsedRealtime();
                try {
                    result = RemotePlayBinding.redeem(parent, computer.uuid, invite, previous);
                } catch (RemotePlayBinding.Rejected rejected) {
                    outcome = bindingStatus(rejected);
                    error = "wrong_host".equals(rejected.status) ? R.string.remote_play_wrong_host
                            : R.string.remote_play_invalid_address;
                } catch (IOException | JSONException | IllegalArgumentException failure) {
                    outcome = failure.getClass().getSimpleName();
                }
                StreamLogStore.recordFeatureEvent(parent, "REMOTE_PLAY", "stage=" + (rebind ? "rebind" : "bind")
                        + " result=" + outcome + " elapsed_ms=" + (android.os.SystemClock.elapsedRealtime() - started));
                RemotePlayBinding bound = result;
                int message = error;
                parent.runOnUiThread(() -> {
                    if (!activeSetups.remove(parent, loading) || parent.isFinishing() || parent.isDestroyed()) {
                        return;
                    }
                    spinner.dismiss();
                    if (bound == null) {
                        Toast.makeText(parent, message, Toast.LENGTH_LONG).show();
                        showInvitation(parent, app, computer, manager, previous);
                    } else {
                        refreshHostShortcuts(parent);
                        showBinding(parent, app, computer, manager, bound);
                    }
                });
            }, "Remote Play binding").start();
        });
        address.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                connect.performClick();
                return true;
            }
            return false;
        });
        showTrackedDialog(parent, dialog, scan, close, scan, connect);
    }

    private static void showTrackedDialog(Activity parent, AlertDialog dialog, View initial, View close, View... actions) {
        cancel(parent);
        Runnable dismiss = dialog::dismiss;
        activeSetups.put(parent, dismiss);
        dialog.setOnDismissListener(ignored -> activeSetups.remove(parent, dismiss));
        AppDialog.showCustomDialog(parent, dialog, 0.85f, 440, initial, close, actions);
    }

    private static StreamNetworkPath discoverPath(RemotePlayBridge bridge) {
        long deadline = SystemClock.elapsedRealtime() + DISCOVERY_BUDGET_MS;
        StreamNetworkPath path = StreamNetworkPath.UNKNOWN;
        for (int attempt = 0; attempt < 4; attempt++) {
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) {
                break;
            }
            long timeout = Math.min(remaining, attempt == 0 ? 3_000 : 1_000);
            StreamNetworkPath result = bridge.probeNetworkPath(timeout * 1_000_000L);
            if (result == StreamNetworkPath.P2P) {
                return result;
            }
            if (result == StreamNetworkPath.RELAY) {
                path = result;
            }
            if (attempt < 3) {
                SystemClock.sleep(Math.max(0, Math.min(750, deadline - SystemClock.elapsedRealtime())));
            }
        }
        return path;
    }

    public static ComputerDetails endpoint(ComputerDetails computer, int basePort) {
        ComputerDetails endpoint = new ComputerDetails(computer);
        endpoint.activeAddress = new ComputerDetails.AddressTuple(RemotePlayBridge.HOST, basePort);
        endpoint.httpsPort = basePort - 5;
        endpoint.state = ComputerDetails.State.ONLINE;
        return endpoint;
    }

    public static boolean start(Activity parent, NvApp app, ComputerDetails endpoint,
                                ComputerManagerService.ComputerManagerBinder manager, RemotePlayBridge bridge) {
        Intent launch = ServerHelper.createStartIntent(parent, app, endpoint, manager);
        return launchWithBridge(parent, launch, Game.EXTRA_REMOTE_PLAY, bridge);
    }

    private static boolean launchWithBridge(Activity parent, Intent launch, String extra, RemotePlayBridge bridge) {
        String request = stage(parent, bridge);
        launch.putExtra(extra, request);
        try {
            parent.startActivity(launch);
            return true;
        } catch (ActivityNotFoundException | SecurityException failure) {
            release(take(request));
            notifyConnectionFailure(parent);
            return false;
        }
    }

    private static void refreshHostShortcuts(Activity parent) {
        if (parent instanceof PcView) {
            ((PcView) parent).refreshRemotePlayShortcuts();
        }
    }

    private static void notifyConnectionFailure(Activity parent) {
        if (parent instanceof AppView) {
            ((AppView) parent).showRemoteConnectionFailure();
        }
        Toast.makeText(parent, R.string.remote_play_unavailable, Toast.LENGTH_LONG).show();
    }

    private static void openAppList(Activity parent, ComputerDetails computer, int port, RemotePlayBridge bridge) {
        if (parent instanceof AppView && ((AppView) parent).acceptRemoteBridge(port, bridge)) {
            return;
        }
        Intent launch = new Intent(parent, AppView.class);
        launch.putExtra(AppView.NAME_EXTRA, computer.name);
        launch.putExtra(AppView.UUID_EXTRA, computer.uuid);
        launch.putExtra(AppView.REMOTE_PLAY_PORT_EXTRA, port);
        launchWithBridge(parent, launch, AppView.REMOTE_PLAY_BRIDGE_EXTRA, bridge);
    }

    private static RemotePlayBridge openBridge(RemotePlayBinding binding,
                                                     boolean returningToList,
                                                     AtomicBoolean cancelled) throws IOException, JSONException {
        String configuration = binding.config().toString();
        long deadline = SystemClock.elapsedRealtime() + 6_000;
        while (!cancelled.get()) {
            try {
                return new RemotePlayBridge(configuration, binding.port);
            } catch (BindException portsInUse) {
                // Game releases its loopback listeners after the native stream stops.
                if (!returningToList || SystemClock.elapsedRealtime() >= deadline) {
                    throw portsInUse;
                }
                SystemClock.sleep(250);
            }
        }
        return null;
    }

    private static String bindingStatus(RemotePlayBinding.Rejected rejection) {
        switch (rejection.status) {
            case "revoked":
            case "wrong_host":
            case "invalid_invite":
            case "invalid_device":
            case "unavailable":
                return rejection.status;
            default:
                return "rejected";
        }
    }

    private static void prepare(Activity parent, NvApp app, ComputerDetails computer,
                                ComputerManagerService.ComputerManagerBinder manager, RemotePlayBinding binding) {
        cancel(parent);
        SpinnerDialog spinner = SpinnerDialog.displayDialog(parent,
                parent.getString(R.string.remote_play_title), parent.getString(R.string.remote_play_preparing), false);
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicReference<RemotePlayBridge> loadingBridge = new AtomicReference<>();
        Runnable loading = () -> {
            cancelled.set(true);
            spinner.dismiss();
            release(loadingBridge.getAndSet(null));
        };
        activeSetups.put(parent, loading);
        boolean returningToList = app == null && parent instanceof AppView;
        new Thread(() -> {
            boolean revoked = false;
            String stage = "bridge";
            long started = android.os.SystemClock.elapsedRealtime();
            try {
                TailcatNetwork.initialize(parent);
                RemotePlayBridge bridge = openBridge(binding, returningToList, cancelled);
                if (bridge == null) {
                    return;
                }
                loadingBridge.set(bridge);
                if (cancelled.get()) {
                    release(loadingBridge.getAndSet(null));
                    return;
                }
                stage = "authorization";
                RemotePlayBinding.status(bridge.openBindingChannel(), computer.uuid);
                if (!cancelled.get()) {
                    StreamNetworkPath path = discoverPath(bridge);
                    LimeLog.info("Tailcat initial path: " + path);
                    StreamLogStore.recordFeatureEvent(parent, "REMOTE_PLAY", "stage=prepare result=ok path=" + path.name()
                            + " elapsed_ms=" + (android.os.SystemClock.elapsedRealtime() - started));
                }
            } catch (IOException | IllegalArgumentException | JSONException failure) {
                revoked = failure instanceof RemotePlayBinding.Rejected &&
                        "revoked".equals(((RemotePlayBinding.Rejected) failure).status);
                if (!cancelled.get()) {
                    LimeLog.warning("Remote Play setup failed: " + failure.getClass().getSimpleName());
                    String result = failure instanceof RemotePlayBinding.Rejected
                            ? bindingStatus((RemotePlayBinding.Rejected) failure) : failure.getClass().getSimpleName();
                    StreamLogStore.recordFeatureEvent(parent, "REMOTE_PLAY", "stage=" + stage + " result=" + result
                            + " elapsed_ms=" + (android.os.SystemClock.elapsedRealtime() - started));
                }
                release(loadingBridge.getAndSet(null));
            }
            boolean explicitlyRevoked = revoked;
            parent.runOnUiThread(() -> {
                RemotePlayBridge prepared = loadingBridge.getAndSet(null);
                if (!activeSetups.remove(parent, loading) || parent.isFinishing() || parent.isDestroyed()) {
                    release(prepared);
                    return;
                }
                spinner.dismiss();
                if (explicitlyRevoked) {
                    RemotePlayBinding revokedBinding = new RemotePlayBinding(binding.address, binding.key, binding.port, true);
                    try {
                        revokedBinding.save(parent, computer.uuid);
                    } catch (IOException | JSONException ignored) {
                        // Keep the confirmed state visible even if the local write fails.
                    }
                    if (parent instanceof AppView) {
                        ((AppView) parent).showRemoteConnectionFailure();
                    }
                    showBinding(parent, app, computer, manager, revokedBinding);
                    return;
                }
                if (prepared == null) {
                    notifyConnectionFailure(parent);
                    return;
                }
                if (app == null) {
                    openAppList(parent, computer, binding.port, prepared);
                } else {
                    start(parent, app, endpoint(computer, binding.port), manager, prepared);
                }
            });
        }, "Tailcat setup").start();
    }
}
