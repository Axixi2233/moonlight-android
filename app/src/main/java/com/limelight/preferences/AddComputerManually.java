package com.limelight.preferences;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import com.limelight.BaseActivity;
import com.limelight.LimeLog;
import com.limelight.SrvResolver;
import com.limelight.computers.ComputerManagerService;
import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.QrPairing;
import com.limelight.binding.PlatformBinding;
import com.limelight.ui.AppDialog;
import com.limelight.ui.StarCoreFeatureGuide;
import com.limelight.utils.RemotePlayScanner;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.utils.Dialog;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import android.app.Activity;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.Toast;

public class AddComputerManually extends Activity {
    private TextView hostText;
    private ComputerManagerService.ComputerManagerBinder managerBinder;
    private final LinkedBlockingQueue<String> computersToAdd = new LinkedBlockingQueue<>();
    private Thread addThread;
    private Thread qrThread;
    private final ServiceConnection serviceConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName className, final IBinder binder) {
            managerBinder = ((ComputerManagerService.ComputerManagerBinder)binder);
            startAddThread();
            findViewById(R.id.scanPairingQr).setEnabled(true);
        }

        public void onServiceDisconnected(ComponentName className) {
            joinAddThread();
            managerBinder = null;
            findViewById(R.id.scanPairingQr).setEnabled(false);
            if (qrThread != null) qrThread.interrupt();
        }
    };

    private boolean isWrongSubnetSiteLocalAddress(String address) {
        try {
            InetAddress targetAddress = InetAddress.getByName(address);
            if (!(targetAddress instanceof Inet4Address) || !targetAddress.isSiteLocalAddress()) {
                return false;
            }

            // We have a site-local address. Look for a matching local interface.
            for (NetworkInterface iface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InterfaceAddress addr : iface.getInterfaceAddresses()) {
                    if (!(addr.getAddress() instanceof Inet4Address) || !addr.getAddress().isSiteLocalAddress()) {
                        // Skip non-site-local or non-IPv4 addresses
                        continue;
                    }

                    byte[] targetAddrBytes = targetAddress.getAddress();
                    byte[] ifaceAddrBytes = addr.getAddress().getAddress();

                    // Compare prefix to ensure it's the same
                    boolean addressMatches = true;
                    for (int i = 0; i < addr.getNetworkPrefixLength(); i++) {
                        if ((ifaceAddrBytes[i / 8] & (1 << (i % 8))) != (targetAddrBytes[i / 8] & (1 << (i % 8)))) {
                            addressMatches = false;
                            break;
                        }
                    }

                    if (addressMatches) {
                        return false;
                    }
                }
            }

            // Couldn't find a matching interface
            return true;
        } catch (Exception e) {
            // Catch all exceptions because some broken Android devices
            // will throw an NPE from inside getNetworkInterfaces().
            e.printStackTrace();
            return false;
        }
    }

    private URI parseRawUserInputToUri(String rawUserInput) {
        try {
            // Try adding a scheme and parsing the remaining input.
            // This handles input like 127.0.0.1:47989, [::1], [::1]:47989, and 127.0.0.1.
            URI uri = new URI("moonlight://" + rawUserInput);
            if (uri.getHost() != null && !uri.getHost().isEmpty()) {
                return uri;
            }
        } catch (URISyntaxException ignored) {}

        try {
            // Attempt to escape the input as an IPv6 literal.
            // This handles input like ::1.
            URI uri = new URI("moonlight://[" + rawUserInput + "]");
            if (uri.getHost() != null && !uri.getHost().isEmpty()) {
                return uri;
            }
        } catch (URISyntaxException ignored) {}

        return null;
    }

    private void doAddPc(String rawUserInput) throws InterruptedException {
        boolean wrongSiteLocal = false;
        boolean invalidInput = false;
        boolean success;
        int portTestResult;

        SpinnerDialog dialog = SpinnerDialog.displayDialog(this, getResources().getString(R.string.title_add_pc),
            getResources().getString(R.string.msg_add_pc), false);

        try {
            ComputerDetails details = new ComputerDetails();

            // Check if we parsed a host address successfully
            URI uri = parseRawUserInputToUri(rawUserInput);
            if (uri != null && uri.getHost() != null && !uri.getHost().isEmpty()) {
                String host = uri.getHost();
                int port = uri.getPort();

                // If a port was not specified, use the default
                if (port == -1) {
                    port = NvHTTP.DEFAULT_HTTP_PORT;
                }

                details.manualAddress = new ComputerDetails.AddressTuple(host, port);
                success = managerBinder.addComputerBlocking(details);
                if (!success){
                    wrongSiteLocal = isWrongSubnetSiteLocalAddress(host);
                }
            } else {
                // Invalid user input
                success = false;
                invalidInput = true;
            }
        } catch (InterruptedException e) {
            // Propagate the InterruptedException to the caller for proper handling
            dialog.dismiss();
            throw e;
        } catch (IllegalArgumentException e) {
            // This can be thrown from OkHttp if the host fails to canonicalize to a valid name.
            // https://github.com/square/okhttp/blob/okhttp_27/okhttp/src/main/java/com/squareup/okhttp/HttpUrl.java#L705
            e.printStackTrace();
            success = false;
            invalidInput = true;
        }

        // Keep the SpinnerDialog open while testing connectivity
        if (!success && !wrongSiteLocal && !invalidInput) {
            // Run the test before dismissing the spinner because it can take a few seconds.
            portTestResult = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443,
                    MoonBridge.ML_PORT_FLAG_TCP_47984 | MoonBridge.ML_PORT_FLAG_TCP_47989);
        } else {
            // Don't bother with the test if we succeeded or the IP address was bogus
            portTestResult = MoonBridge.ML_TEST_RESULT_INCONCLUSIVE;
        }

        dialog.dismiss();

        if (invalidInput) {
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title), getResources().getString(R.string.addpc_unknown_host), false);
        }
        else if (wrongSiteLocal) {
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title), getResources().getString(R.string.addpc_wrong_sitelocal), false);
        }
        else if (!success) {
            String dialogText;
            if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0)  {
                dialogText = getResources().getString(R.string.nettest_text_blocked);
            }
            else {
                dialogText = getResources().getString(R.string.addpc_fail);
            }
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title), dialogText, false);
        }
        else {
            AddComputerManually.this.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                Toast.makeText(AddComputerManually.this, getResources().getString(R.string.addpc_success), Toast.LENGTH_LONG).show();

                if (!isFinishing()) {
                    // Close the activity
                    AddComputerManually.this.finish();
                }
                }
            });
        }

    }

    private void startAddThread() {
        addThread = new Thread() {
            @Override
            public void run() {
                while (!isInterrupted()) {
                    try {
                        String computer = computersToAdd.take();
                        doAddPc(computer);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        };
        addThread.setName("UI - AddComputerManually");
        addThread.start();
    }

    private void joinAddThread() {
        if (addThread != null) {
            addThread.interrupt();

            try {
                addThread.join();
            } catch (InterruptedException e) {
                e.printStackTrace();

                // InterruptedException clears the thread's interrupt status. Since we can't
                // handle that here, we will re-interrupt the thread to set the interrupt
                // status back to true.
                Thread.currentThread().interrupt();
            }

            addThread = null;
        }
    }

    @Override
    protected void onStop() {
        super.onStop();

        Dialog.closeDialogs();
        SpinnerDialog.closeDialogs(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (qrThread != null) qrThread.interrupt();

        if (managerBinder != null) {
            joinAddThread();
            unbindService(serviceConnection);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_add_computer_manually);

        UiHelper.notifyNewRootView(this);
        UiHelper.notifyNewRootViewImmersive(this);

        this.hostText = findViewById(R.id.hostTextView);
        hostText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        hostText.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView textView, int actionId, KeyEvent keyEvent) {
                if (actionId == EditorInfo.IME_ACTION_DONE ||
                        (keyEvent != null &&
                                keyEvent.getAction() == KeyEvent.ACTION_DOWN &&
                                keyEvent.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    return handleDoneEvent();
                }
                else if (actionId == EditorInfo.IME_ACTION_PREVIOUS) {
                    // This is how the Fire TV dismisses the keyboard
                    InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.hideSoftInputFromWindow(hostText.getWindowToken(), 0);
                    return false;
                }

                return false;
            }
        });

        findViewById(R.id.addPcButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                handleDoneEvent();
            }
        });

        View scan = findViewById(R.id.scanPairingQr);
        scan.setEnabled(false);
        scan.setOnClickListener(v -> startQrScanner());
        findViewById(R.id.getStarCoreButton).setOnClickListener(v -> StarCoreFeatureGuide.openProductPage(this));

//        findViewById(R.id.razerPort).setOnClickListener(new View.OnClickListener() {
//            @Override
//            public void onClick(View v) {
//                hostText.setText(hostText.getText().toString()+":51337");
//            }
//        });

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Handler handler = new Handler(Looper.getMainLooper());
        findViewById(R.id.getPcButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String text=hostText.getText().toString().trim();
                if(TextUtils.isEmpty(text)){
                    Toast.makeText(AddComputerManually.this, getResources().getString(R.string.addpc_enter_ip), Toast.LENGTH_LONG).show();
                    return;
                }
                SpinnerDialog dialog = SpinnerDialog.displayDialog(AddComputerManually.this, "提示",
                        "请求中....", false);
                //"wtb.plus"
                executor.execute(() -> {
                    // 在后台线程中执行网络请求
                    SrvResolver.ResultCode result = SrvResolver.resolveSRVRecord(text);
                    // 切换到主线程更新 UI
                    handler.post(() -> {
                        dialog.dismiss();
                        if (result == null) {
                            return;
                        }
                        if(result.getCode()!=0){
                            Toast.makeText(AddComputerManually.this,result.getResult(),Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if(TextUtils.isEmpty(result.getResult())){
                            Toast.makeText(AddComputerManually.this,"没有检索到_limelightax._tcp",Toast.LENGTH_SHORT).show();
                            return;
                        }
                        hostText.setText(result.getResult());
                    });
                });
            }
        });

        // Bind to the ComputerManager service
        bindService(new Intent(AddComputerManually.this,
                    ComputerManagerService.class), serviceConnection, Service.BIND_AUTO_CREATE);
    }

    private void startQrScanner() {
        if (managerBinder == null || qrThread != null ||
                getFragmentManager().findFragmentByTag("host-pairing-qr") != null) {
            return;
        }
        InputMethodManager ime = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (ime != null) {
            ime.hideSoftInputFromWindow(hostText.getWindowToken(), 0);
        }
        RemotePlayScanner scanner = new RemotePlayScanner();
        scanner.setPairingResult(this::pairFromQr);
        scanner.show(getFragmentManager(), "host-pairing-qr");
    }

    private void pairFromQr(String code) {
        ComputerManagerService.ComputerManagerBinder binder = managerBinder;
        if (binder == null || qrThread != null || isFinishing()) {
            return;
        }
        AtomicBoolean canceled = new AtomicBoolean();
        android.app.AlertDialog progress = AppDialog.showProgress(this, getString(R.string.qr_pair_scan),
                getString(R.string.qr_pair_working), () -> {
                    canceled.set(true);
                    if (qrThread != null) qrThread.interrupt();
                });
        qrThread = new Thread(() -> {
            int failure = 0;
            try {
                String name = (Build.MANUFACTURER + " " + Build.MODEL).replaceAll("\\p{Cntrl}", "").trim();
                if (name.isEmpty()) name = "Moonlight Android";
                if (name.length() > 40) name = name.substring(0, 40);
                ComputerDetails verified = QrPairing.parse(code).pair(
                        PlatformBinding.getCryptoProvider(this), binder.getUniqueId(), name);
                if (Thread.currentThread().isInterrupted()) {
                    failure = R.string.qr_pair_connection_failed;
                } else if (!binder.saveQrPairedComputer(verified)) {
                    LimeLog.warning("StarCore QR pairing: could not save host");
                    failure = R.string.qr_pair_save_failed;
                } else {
                    LimeLog.info("StarCore QR pairing: host saved");
                }
            } catch (QrPairing.Rejected error) {
                LimeLog.warning("StarCore QR pairing rejected: " + error.reason);
                switch (error.reason) {
                    case INVALID_CODE:
                        failure = R.string.qr_pair_invalid;
                        break;
                    case CERTIFICATE:
                        failure = R.string.qr_pair_certificate;
                        break;
                    case INVITE_REJECTED:
                        failure = R.string.qr_pair_expired;
                        break;
                    case LOCAL_ONLY:
                        failure = R.string.qr_pair_local_only;
                        break;
                    default:
                        failure = R.string.qr_pair_connection_failed;
                }
            } catch (java.io.IOException | org.xmlpull.v1.XmlPullParserException error) {
                LimeLog.warning("StarCore QR pairing failed: " + error.getClass().getSimpleName());
                failure = R.string.qr_pair_connection_failed;
            }
            int message = failure;
            runOnUiThread(() -> {
                qrThread = null;
                if (progress != null) progress.dismiss();
                if (canceled.get() || isFinishing() || isDestroyed()) return;
                if (message == 0) {
                    Toast.makeText(this, R.string.qr_pair_success, Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    AppDialog.showMessage(this, getString(R.string.qr_pair_scan), getString(message),
                            getString(R.string.dialog_action_close), null);
                }
            });
        }, "StarCore QR pairing");
        qrThread.start();
    }

    // Returns true if the event should be eaten
    private boolean handleDoneEvent() {
        if (qrThread != null) return true;
        String hostAddress = hostText.getText().toString().trim();

        if (hostAddress.length() == 0) {
            Toast.makeText(AddComputerManually.this, getResources().getString(R.string.addpc_enter_ip), Toast.LENGTH_LONG).show();
            return true;
        }

        computersToAdd.add(hostAddress);
        return false;
    }
}
