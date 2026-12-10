package com.limelight;


import android.Manifest;
import com.limelight.binding.PlatformBinding;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.binding.input.MouseMiddleButtonState;
import com.limelight.binding.input.StylusInputRouter;
import com.limelight.binding.input.TouchpadRotation;
import com.limelight.binding.input.haptics.OptionalPcmHapticsLoader;
import com.limelight.binding.input.capture.InputCaptureManager;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.binding.input.touch.AbsoluteTouchContext;
import com.limelight.binding.input.touch.AbsoluteTouchSwitchContext;
import com.limelight.binding.input.touch.RelativeTouchContext;
import com.limelight.binding.input.driver.UsbDriverService;
import com.limelight.binding.input.evdev.EvdevListener;
import com.limelight.binding.input.touch.RelativeTouchSwitchContext;
import com.limelight.binding.input.touch.TouchContext;
// EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
import com.limelight.extensions.input.touch.MultiGestureTouchpadExtensionController;
// EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
import com.limelight.binding.input.virtual_controller.VirtualController;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardController;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardLayoutController;
import com.limelight.binding.video.CrashListener;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.binding.video.PerfOverlayListener;
import com.limelight.binding.video.PerfOverlayStats;
import com.limelight.fsr.FsrVideoProcessor;
import com.limelight.fsr.VideoProcessingGLSurfaceView;
import com.limelight.framegen.VulkanFrameGenState;
import com.limelight.framegen.VulkanFrameStats;
import com.limelight.framegen.VulkanVideoBackend;
import com.limelight.framegen.VulkanVideoConfig;
import com.limelight.vulkan.OptionalVulkanVideoLoader;
import com.limelight.vulkan.VulkanPerfFormatter;
// EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] BEGIN
import com.limelight.extensions.keyboard.ImeKeyboardExtensionController;
// EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] END
import com.limelight.stereo3d.Stereo3dOutputLayout;
import com.limelight.nvstream.MicUplinkConnection;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.NvConnectionListener;
import com.limelight.nvstream.RemotePlayBridge;
import com.limelight.nvstream.StreamNetworkPath;
import com.limelight.utils.RemotePlaySetup;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.HostFileTransferException;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.input.KeyboardPacket;
// EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
import com.limelight.extensions.input.ImeAsciiInputExtension;
// EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.haptics.PcmHapticsBackend;
import com.limelight.log.HapticsTelemetry;
import com.limelight.log.StreamNetworkMonitor;
import com.limelight.log.StreamSessionLogger;
import com.limelight.log.StreamLogStore;
import com.limelight.log.StreamTelemetryReporter;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.ui.gamemenu.GameFileTransferFragment;
import com.limelight.ui.gamemenu.GameMenuFragment;
import com.limelight.ui.AppDialog;
import com.limelight.nvstream.http.HostPlatform;
import com.limelight.ui.StarCoreFeatureGuide;
import com.limelight.ui.GameGestures;
import com.limelight.ui.BaseFragmentDialog.BaseGameMenuFragmentDialog;
import com.limelight.ui.StreamView;
import com.limelight.ui.StreamLoadingOverlayController;
import com.limelight.ui.virtualcontroller.DsTouchpadView;
import com.limelight.ui.virtualmouse.RemoteMouseSink;
import com.limelight.ui.virtualmouse.VirtualMouseController;
import com.limelight.ui.virtualmouse.VirtualMouseOverlay;
import com.limelight.ui.video.VideoZoomController;
import com.limelight.ui.video.VideoZoomGestureOverlay;
import com.limelight.ui.floatingview.AXFloatingMagnetView;
import com.limelight.ui.floatingview.AXFloatingView;
import com.limelight.ui.floatingview.AXFloatingViewListener;
import com.limelight.utils.Dialog;
import com.limelight.utils.FileTransferQueue;
import com.limelight.utils.HelpLauncher;
import com.limelight.utils.RazerUtils;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.UiHelper;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.PictureInPictureParams;
import android.app.Service;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ClipDescription;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.text.TextUtils;
import android.util.Log;
import android.util.Rational;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.View.OnGenericMotionListener;
import android.view.View.OnSystemUiVisibilityChangeListener;
import android.view.View.OnTouchListener;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;


public class Game extends Activity implements SurfaceHolder.Callback,
        OnGenericMotionListener, OnTouchListener, NvConnectionListener, EvdevListener,
        OnSystemUiVisibilityChangeListener, GameGestures, StreamView.InputCallbacks,
        PerfOverlayListener, UsbDriverService.UsbDriverStateListener, View.OnKeyListener{
    private static final float EXTERNAL_TOUCHPAD_SCROLL_FACTOR = 0.15f;
    private static final int REQUEST_RECORD_AUDIO_PERMISSION = 1001;
    private static final String EXTRA_BACKGROUND_RECONNECT_ATTEMPT = "BackgroundReconnectAttempt";
    private static final int MAX_BACKGROUND_RECONNECT_ATTEMPTS = 3;
    private static final long BACKGROUND_RECONNECT_GRACE_MS = 10_000L;
    private static final long SESSION_TELEMETRY_LOG_INTERVAL_MS = 5_000L;
    private static final int STEREO_FULL_SBS_WIDTH = 3840;
    private static final int STEREO_HALF_SBS_WIDTH = 1920;
    private static final int STEREO_FULL_SBS_HEIGHT_1080 = 1080;
    private static final int STEREO_FULL_SBS_HEIGHT_1200 = 1200;
    private static final int HDR_METADATA_MASTERING_PEAK_OFFSET = 16;
    private static final int HDR_METADATA_MASTERING_PEAK_REQUIRED_LENGTH = 18;
    public static Game instance;

    public static boolean resumeBackgroundStreamIfPresent(Activity launcherActivity) {
        Game game = instance;
        if (game == null || game.activityResumed || game.isFinishing() ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && game.isDestroyed())) {
            return false;
        }

        boolean hasRecoverableSession = game.connected || game.streamSessionBackgrounded ||
                game.pendingBackgroundReconnect || game.restartingForBackgroundReconnect;
        if (!hasRecoverableSession) {
            return false;
        }

        // Some launchers create a new root PcView when the user taps the app icon instead of
        // bringing the stopped Game activity to the front. Reorder the existing stream activity
        // explicitly so onResume() can restore the retained session or run the reconnect fallback.
        Intent restoreIntent = new Intent(game.getIntent());
        restoreIntent.setClass(launcherActivity, Game.class);
        restoreIntent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT |
                Intent.FLAG_ACTIVITY_SINGLE_TOP);
        LimeLog.info("Background stream: launcher entry is returning to the active stream");
        launcherActivity.startActivity(restoreIntent);
        return true;
    }

    private int lastButtonState = 0;
    private final MouseMiddleButtonState mouseMiddleButtonState = new MouseMiddleButtonState();
    private float externalTouchpadScrollRemainderX = 0f;
    private float externalTouchpadScrollRemainderY = 0f;

    // Only 2 touches are supported
    private final TouchContext[] touchContextMap = new TouchContext[2];
    private long threeFingerDownTime = 0;

    private static final int REFERENCE_HORIZ_RES = 1280;
    private static final int REFERENCE_VERT_RES = 720;

    private static final int STYLUS_DOWN_DEAD_ZONE_DELAY = 100;
    private static final int STYLUS_DOWN_DEAD_ZONE_RADIUS = 20;

    private static final int STYLUS_UP_DEAD_ZONE_DELAY = 150;
    private static final int STYLUS_UP_DEAD_ZONE_RADIUS = 50;

    private static final int THREE_FINGER_TAP_THRESHOLD = 300;
    private static final long DS_TOUCHPAD_CLICK_DURATION_MS = 60L;
    private static final long DS_TOUCHPAD_AUTO_HIDE_DELAY_MS = 5_000L;
    private static final long DS_TOUCHPAD_FADE_DURATION_MS = 200L;

    private ControllerHandler controllerHandler;
    private boolean controllerHandlerStopped;
    private KeyboardTranslator keyboardTranslator;
    private KeyBoardController virtualController;

    private KeyBoardController keyBoardController;

    private KeyBoardLayoutController keyBoardLayoutController;

    // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] BEGIN
    private ImeKeyboardExtensionController imeKeyboardExtensionController;
    // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] END

    public PreferenceConfiguration prefConfig;
    private SharedPreferences tombstonePrefs;

    private NvConnection conn;
    private StreamLoadingOverlayController streamLoadingController;
    private boolean displayedFailureDialog = false;
    private boolean connecting = false;
    public volatile boolean connected = false;
    private boolean awaitingRecordAudioPermission = false;
    private boolean autoEnterPip = false;
    private boolean surfaceCreated = false;
    private boolean attemptedConnection = false;
    private int suppressPipRefCount = 0;
    private String pcName;
    private String appName;
    private String streamHost;
    private long streamStartElapsedMs;
    private StreamSessionLogger streamSessionLogger;
    private StreamNetworkMonitor streamNetworkMonitor;
    private HapticsTelemetry hapticsTelemetry;
    private StreamTelemetryReporter streamTelemetryReporter;
    private volatile PerfOverlayStats latestSessionPerfStats;
    private volatile long latestSessionPerfStatsElapsedMs;
    private volatile int currentHdrMasteringPeakLuminanceNits;
    private int lastLoggedConnectionStatus = Integer.MIN_VALUE;
    private NvApp app;
    private float desiredRefreshRate;

    private InputCaptureProvider inputCaptureProvider;
    private int modifierFlags = 0;
    private boolean grabbedInput = true;
    private boolean keyboardEscapeMenuPending;
    private boolean cursorVisible = false;
    private boolean waitingForAllModifiersUp = false;
    private int specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private StreamView streamView;
    private VideoProcessingGLSurfaceView fsrView;
    private FsrVideoProcessor fsrVideoProcessor;
    private VirtualMouseOverlay virtualMouseOverlay;
    private FrameLayout dsTouchpadPanel;
    private FrameLayout dsTouchpadWindow;
    private DsTouchpadView dsTouchpadView;
    private View dsTouchpadDragHandle;
    private boolean dsTouchpadVisible;
    private boolean dsTouchpadSessionPrepared;
    private boolean dsTouchpadTouchActive;
    private boolean dsTouchpadDragging;
    private boolean dsTouchpadDragMoved;
    private boolean dsTouchpadPositionCustomized;
    private float dsTouchpadPositionRatioX = 0.5f;
    private float dsTouchpadPositionRatioY;
    private float dsTouchpadDragStartRawX;
    private float dsTouchpadDragStartRawY;
    private int dsTouchpadDragStartLeft;
    private int dsTouchpadDragStartTop;
    private int dsTouchpadDragTouchSlop;
    private final Runnable dsTouchpadButtonReleaseRunnable = () -> {
        if (controllerHandler != null) {
            controllerHandler.reportVirtualDsTouchpadButton(false);
        }
    };
    private final Runnable dsTouchpadAutoHideRunnable = () -> {
        if (!isDsTouchpadAutoHideEligible() || dsTouchpadTouchActive || dsTouchpadDragging) {
            return;
        }

        dsTouchpadWindow.animate()
                .alpha(0.0f)
                .setDuration(DS_TOUCHPAD_FADE_DURATION_MS)
                .start();
    };
    private VideoZoomController videoZoomController;
    private VideoZoomGestureOverlay videoZoomGestureOverlay;
    // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
    private MultiGestureTouchpadExtensionController multiGestureTouchpadController;
    // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
    private final PointF videoZoomTapPoint = new PointF();
    private final PointF videoZoomInputPoint = new PointF();
    private final RectF videoZoomBaseRect = new RectF();
    private long lastAbsTouchUpTime = 0;
    private long lastAbsTouchDownTime = 0;
    private float lastAbsTouchUpX, lastAbsTouchUpY;
    private float lastAbsTouchDownX, lastAbsTouchDownY;

    private boolean isHidingOverlays;
    private TextView notificationOverlayView;
    private int requestedNotificationOverlayVisibility = View.GONE;
    private View performanceOverlayView;

    private TextView performanceOverlayLite;

    private LinearLayout performanceOverlayBig;
    private LinearLayout performanceOverlayBigContent;

    private MediaCodecDecoderRenderer decoderRenderer;
    private boolean vulkanRenderingEnabled;
    private boolean streamHdrEnabled;
    private boolean vulkanActive;
    private boolean vulkanFallbackToSystem;
    private VulkanVideoBackend vulkanVideoBackend;
    private DisplayManager vulkanDisplayManager;
    private DisplayManager.DisplayListener vulkanDisplayListener;
    private volatile VulkanFrameStats latestVulkanStats = VulkanFrameStats.EMPTY;
    private long lastVulkanStatsElapsedMs;
    private long lastVulkanRealFrames;
    private long lastVulkanGeneratedFrames;
    private volatile float latestVulkanRealFps;
    private volatile float latestVulkanGenFps;
    private AndroidAudioRenderer audioRenderer;
    private boolean reportedCrash;
    private boolean micToggleInFlight;
    private boolean pendingMicToggleAfterPermission;

    private WifiManager.WifiLock highPerfWifiLock;
    private WifiManager.WifiLock lowLatencyWifiLock;

    private boolean connectedToUsbDriverService = false;
    private UsbDriverService.UsbDriverBinder usbDriverBinder;
    private boolean usbIpHandoffActive;
    private ServiceConnection usbDriverServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            UsbDriverService.UsbDriverBinder binder = (UsbDriverService.UsbDriverBinder) iBinder;
            binder.setListener(controllerHandler);
            binder.setStateListener(Game.this);
            usbDriverBinder = binder;
            binder.configureUsbIp(prefConfig.usbIpMode ? getIntent().getStringExtra(EXTRA_HOST) : null, conn != null ? conn.getUsbIpImportHost() : null, conn != null ? conn.getUsbIpTlsToken() : null);
            binder.start();
            binder.setUsbIpSessionActive(connected);
            connectedToUsbDriverService = true;
            logSessionInfo("USB", "USB 手柄服务已连接");
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            connectedToUsbDriverService = false;
            usbDriverBinder = null;
            logSessionWarn("USB", "USB 手柄服务意外断开");
        }
    };

    public static final String EXTRA_HOST = "Host";
    public static final String EXTRA_PORT = "Port";
    public static final String EXTRA_HTTPS_PORT = "HttpsPort";
    public static final String EXTRA_APP_NAME = "AppName";
    public static final String EXTRA_APP_ID = "AppId";
    public static final String EXTRA_UNIQUEID = "UniqueId";
    public static final String EXTRA_PC_UUID = "UUID";
    public static final String EXTRA_PC_NAME = "PcName";
    public static final String EXTRA_APP_HDR = "HDR";
    public static final String EXTRA_SERVER_CERT = "ServerCert";
    public static final String EXTRA_REMOTE_PLAY = "RemotePlayRequest";
    public static final String EXTRA_HOST_PLATFORM = "HostPlatform";
    public static final String EXTRA_STARCORE_VERSION = "StarCoreVersion";
    private volatile HostPlatform hostPlatform = HostPlatform.UNKNOWN;
    private volatile String starCoreVersion;

    public HostPlatform getHostPlatform() {
        return hostPlatform != null ? hostPlatform : HostPlatform.UNKNOWN;
    }

    public String getStarCoreVersion() {
        return starCoreVersion;
    }
    private RemotePlayBridge remotePlayBridge;
    private boolean remoteNativeStopPending;
    private boolean remoteTeardownRequested;
    private volatile boolean tailcatSession;
    private StreamNetworkPath lastLoggedRemotePath;
    private volatile StreamNetworkPath ordinaryNetworkPath = StreamNetworkPath.UNKNOWN;
    private volatile String ordinaryNetworkAddress;

    private ViewParent rootView;

    private StreamReqBean streamReqBean;
    private NvHTTP pairedExtensionHttp;
    private boolean clipboardRequestInProgress;
    private FileTransferQueue fileTransferQueue;
    private static final int FILE_TRANSFER_ACTIVITY_REQUEST = 0x4781;
    private boolean fileTransferExternalActivity;
    private ConnectivityManager connManager;

    private TextView performanceRumble;
    private boolean glesRenderingEnabled;
    private boolean fsrEnabled;
    private boolean stereo3dEnabled;
    private int stereo3dOutputLayout = Stereo3dOutputLayout.FULL_SBS;
    private int stereoOutputWidth = STEREO_FULL_SBS_WIDTH;
    private int stereoOutputHeight = STEREO_FULL_SBS_HEIGHT_1080;
    private boolean fsrInputSurfaceReady;
    private boolean fsrDisplaySurfaceCreated;
    private Surface fsrInputSurface;
    private boolean usbPermissionPromptVisible;
    private boolean fsrViewLifecyclePaused;
    private boolean activityResumed;
    private volatile boolean streamSessionBackgrounded;
    private static final long NATIVE_CONTROLLER_PCM_STATS_INTERVAL_MS = 2000L;
    private long nativeControllerPcmStatsStartedMs;
    private long nativeControllerPcmFrames;
    private long nativeControllerPcmBytes;
    private long nativeControllerPcmSequenceGaps;
    private int nativeControllerPcmLastSequence = -1;
    private final int[] nativeControllerPcmPeaks = new int[4];
    private boolean restoreInputGrabAfterBackground;
    private boolean restartMicAfterBackground;
    private PowerManager.WakeLock backgroundStreamWakeLock;
    private final Handler backgroundReconnectHandler = new Handler(Looper.getMainLooper());
    private final Runnable restoreBackgroundInput = this::restoreBackgroundInputIfReady;
    private final Handler sessionTelemetryHandler = new Handler(Looper.getMainLooper());
    private final Runnable sessionTelemetryRunnable = new Runnable() {
        @Override
        public void run() {
            emitSessionTelemetry();
            if (streamTelemetryReporter != null) {
                sessionTelemetryHandler.postDelayed(this, SESSION_TELEMETRY_LOG_INTERVAL_MS);
            }
        }
    };
    private volatile long backgroundReconnectEligibleUntilElapsedMs;
    private volatile int backgroundReconnectAttempt;
    private volatile boolean pendingBackgroundReconnect;
    private boolean backgroundReconnectCleanupComplete;
    private volatile boolean restartingForBackgroundReconnect;
    private int pendingBackgroundReconnectErrorCode;
    private DisplayManager externalDisplayManager;
    private boolean externalDisplayListenerRegistered;
    private boolean externalDisplayRoutingDestroyed;
    private int activeExternalDisplayId = Display.INVALID_DISPLAY;
    private ViewGroup handsetRenderParent;
    private int handsetRenderIndex = -1;
    private ViewGroup.LayoutParams handsetRenderLayoutParams;
    private SecondaryDisplayPresentation presentation;
    private final Handler externalDisplayHandler = new Handler(Looper.getMainLooper());
    private final Runnable delayedExternalDisplayAttach = new Runnable() {
        @Override
        public void run() {
            if (externalDisplayRoutingDestroyed || prefConfig == null || !prefConfig.enableExDisplay
                    || activeExternalDisplayId != Display.INVALID_DISPLAY) {
                return;
            }
            Display display = findPreferredExternalDisplay();
            if (display != null) {
                routeRenderViewToExternalDisplay(display);
            }
        }
    };
    private final DisplayManager.DisplayListener externalDisplayListener =
            new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {
                    if (displayId == Display.DEFAULT_DISPLAY || externalDisplayRoutingDestroyed) {
                        return;
                    }
                    logSessionInfo("DISPLAY", "检测到外接显示器接入，displayId=" + displayId);
                    scheduleExternalDisplayAttach();
                }

                @Override
                public void onDisplayRemoved(int displayId) {
                    if (displayId == activeExternalDisplayId) {
                        restoreRenderViewToHandset("外接显示器已拔出，displayId=" + displayId);
                        scheduleExternalDisplayAttach();
                    }
                }

                @Override
                public void onDisplayChanged(int displayId) {
                    if (displayId == activeExternalDisplayId) {
                        Display display = externalDisplayManager != null
                                ? externalDisplayManager.getDisplay(displayId) : null;
                        if (display != null) {
                            logSessionInfo("DISPLAY", "外接显示器状态变化："
                                    + describeDisplay(display));
                        }
                    }
                    else if (activeExternalDisplayId == Display.INVALID_DISPLAY) {
                        scheduleExternalDisplayAttach();
                    }
                }
            };

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        instance=this;

        UiHelper.setLocale(this);

        // We don't want a title bar
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Full-screen
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // If we're going to use immersive mode, we want to have
        // the entire screen
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        // Listen for UI visibility events
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(this);

        // Change volume button behavior
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        // Inflate the content
        setContentView(R.layout.activity_game);

        streamLoadingController = new StreamLoadingOverlayController(
                this,
                () -> {
                    if (!usbPermissionPromptVisible) {
                        finish();
                    }
                },
                () -> {
                    HelpLauncher.launchTroubleshooting(this);
                    finish();
                });

        connManager=(ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        // Read the stream preferences
        prefConfig = PreferenceConfiguration.readPreferences(this);
        appName = getIntent().getStringExtra(EXTRA_APP_NAME);
        pcName = getIntent().getStringExtra(EXTRA_PC_NAME);
        hostPlatform = HostPlatform.fromWireValue(getIntent().getStringExtra(EXTRA_HOST_PLATFORM));
        starCoreVersion = getIntent().getStringExtra(EXTRA_STARCORE_VERSION);
        if (streamLoadingController != null) {
            streamLoadingController.setHostPlatform(hostPlatform);
        }
        backgroundReconnectAttempt = getIntent().getIntExtra(EXTRA_BACKGROUND_RECONNECT_ATTEMPT, 0);
        streamSessionLogger = StreamSessionLogger.create(
                this, prefConfig, pcName, appName, hostPlatform, starCoreVersion);
        if (streamSessionLogger != null) {
            hapticsTelemetry = new HapticsTelemetry(streamSessionLogger);
            streamTelemetryReporter = new StreamTelemetryReporter(
                    streamSessionLogger, hapticsTelemetry);
            streamNetworkMonitor = new StreamNetworkMonitor(this,
                    summary -> logSessionInfo("NETWORK_LINK", summary));
            streamNetworkMonitor.start();
            sessionTelemetryHandler.postDelayed(
                    sessionTelemetryRunnable, SESSION_TELEMETRY_LOG_INTERVAL_MS);
        }
        logSessionInfo("LIFECYCLE", "串流页面已创建");
        if (backgroundReconnectAttempt > 0) {
            logSessionInfo("CONNECT", "开始后台回连，第 " + backgroundReconnectAttempt + "/"
                    + MAX_BACKGROUND_RECONNECT_ATTEMPTS + " 次");
            streamLoadingController.showPreparing(getString(
                    R.string.stream_background_reconnecting,
                    backgroundReconnectAttempt,
                    MAX_BACKGROUND_RECONNECT_ATTEMPTS));
        }
        tombstonePrefs = Game.this.getSharedPreferences("DecoderTombstone", 0);

        // Enter landscape unless we're on a square screen
        setPreferredOrientationForCurrentDisplay();

        if (prefConfig.stretchVideo || prefConfig.enableCutoutModeVideo || shouldIgnoreInsetsForResolution(prefConfig.width, prefConfig.height)) {
            // Allow the activity to layout under notches if the fill-screen option
            // was turned on by the user or it's a full-screen native resolution
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }
        // Listen for non-touch events on the game surface
        streamView = findViewById(R.id.surfaceView);
        streamView.setOnGenericMotionListener(this);
        streamView.setOnKeyListener(this);
        streamView.setInputCallbacks(this);

        stereo3dEnabled = isStereo3dEnabled();
        stereo3dOutputLayout = getStereo3dOutputLayout();
        stereoOutputWidth = getStereoTargetWidth();
        glesRenderingEnabled = isGlesRenderingEnabled();
        vulkanRenderingEnabled = isVulkanRenderingEnabled();
        fsrEnabled = isFsrEnabled();
        configureGlesWindowColorMode();

        performanceRumble=findViewById(R.id.performanceRumble);
        switchPerformanceRumbleHUD();

//        //串流画面 顶部居中显示
//        if(prefConfig.enableDisplayTopCenter){
//            FrameLayout.LayoutParams params= (FrameLayout.LayoutParams) streamView.getLayoutParams();
//            params.gravity= Gravity.CENTER_HORIZONTAL|Gravity.TOP;
//        }
        //串流画面 顶部居中显示
        FrameLayout.LayoutParams params= (FrameLayout.LayoutParams) streamView.getLayoutParams();
        int gravityModel=Integer.parseInt(PreferenceManager.getDefaultSharedPreferences(this).getString("screen_gravity_list", "0"));
        switch (gravityModel){
            case 1://顶部居中
                params.gravity= Gravity.CENTER_HORIZONTAL|Gravity.TOP;
                break;
            case 2://顶部居左
                params.gravity= Gravity.LEFT|Gravity.TOP;
                break;
            case 3://顶部居右
                params.gravity= Gravity.RIGHT|Gravity.TOP;
                break;
            case 4://底部居中
                params.gravity= Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM;
                break;
            case 5://底部居左
                params.gravity= Gravity.LEFT|Gravity.BOTTOM;
                break;
            case 6://底部居右
                params.gravity= Gravity.RIGHT|Gravity.BOTTOM;
                break;
        }

        if (glesRenderingEnabled) {
            fsrVideoProcessor = new FsrVideoProcessor(this);
            fsrVideoProcessor.setSharpness(getFsrSharpness());
            fsrVideoProcessor.setFsrEnabled(fsrEnabled);
            fsrVideoProcessor.setStereo3dEnabled(stereo3dEnabled);
            fsrVideoProcessor.setStereo3dOutputLayout(stereo3dOutputLayout);
            fsrVideoProcessor.setStereo3dDepthStrength(getStereo3dDepthStrength());
            fsrVideoProcessor.setStereo3dConvergence(getStereo3dConvergence());
            fsrVideoProcessor.setStereo3dSwapEyes(prefConfig.stereo3dSwapEyes);
            if (stereo3dEnabled) {
                fsrVideoProcessor.setStereoOutputSize(
                        stereoOutputWidth, stereoOutputHeight);
                int[] stereoSceneSize = getStereoSceneSize();
                fsrVideoProcessor.setStereoSceneSize(stereoSceneSize[0], stereoSceneSize[1]);
            }
            fsrView = new VideoProcessingGLSurfaceView(this, false, isGlesNativeHdrOutputEnabled(), fsrVideoProcessor,
                    new VideoProcessingGLSurfaceView.SurfaceListener() {
                        @Override
                        public void onInputSurfaceAvailable(android.graphics.SurfaceTexture surfaceTexture) {
                            if (fsrInputSurface != null) {
                                fsrInputSurface.release();
                            }
                            fsrInputSurface = new Surface(surfaceTexture);
                            fsrInputSurfaceReady = true;
                            if (attemptedConnection) {
                                decoderRenderer.setRenderTarget(fsrInputSurface);
                            }
                            startConnectionIfReady();
                            resumeRetainedStreamIfReady();
                        }

                        @Override
                        public void onInputSurfaceDestroyed() {
                            if (attemptedConnection && connected && !isFinishing()) {
                                suspendStreamForBackground(true);
                            }
                            fsrInputSurfaceReady = false;
                            if (fsrInputSurface != null) {
                                fsrInputSurface.release();
                                fsrInputSurface = null;
                            }
                        }
                    });
            fsrView.setFocusable(false);
            fsrView.setFocusableInTouchMode(false);
            fsrView.setClickable(false);

            FrameLayout.LayoutParams fsrLayoutParams = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT);
            fsrLayoutParams.gravity = params.gravity;
            fsrView.setLayoutParams(fsrLayoutParams);

            ViewGroup parent = (ViewGroup) streamView.getParent();
            int streamIndex = parent.indexOfChild(streamView);
            parent.addView(fsrView, streamIndex + 1);

            streamView.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            streamView.setZOrderMediaOverlay(true);
            fsrView.getHolder().addCallback(this);
            fsrView.setFrameInputSize(prefConfig.width, prefConfig.height);
            if (stereo3dEnabled) {
                // Let the actual display window own the SBS buffer size. A native Full-SBS or
                // Half-SBS AR display will produce its selected surface without forcing the
                // handset preview to allocate an oversized off-screen buffer.
                fsrView.setFixedSurfacePixelSize(0, 0);
                fsrView.setMaxRenderFps(60);
            }
            else if (fsrEnabled) {
                int[] fsrOutputSize = getFsrOutputSize();
                fsrView.setFixedSurfacePixelSize(fsrOutputSize[0], fsrOutputSize[1]);
            }
        }

        // Listen for touch events on the background touch view to enable trackpad mode
        // to work on areas outside of the StreamView itself. We use a separate View
        // for this rather than just handling it at the Activity level, because that
        // allows proper touch splitting, which the OSC relies upon.
        View backgroundTouchView = findViewById(R.id.backgroundTouchView);
        backgroundTouchView.setOnTouchListener(this);

        rootView=streamView.getParent();

        dsTouchpadPanel = findViewById(R.id.dsTouchpadPanel);
        dsTouchpadWindow = findViewById(R.id.dsTouchpadWindow);
        dsTouchpadView = findViewById(R.id.dsTouchpadView);
        dsTouchpadDragHandle = findViewById(R.id.dsTouchpadDragHandle);
        dsTouchpadDragTouchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        bindDsTouchpadDragHandle();
        dsTouchpadPanel.post(this::updateDsTouchpadLayout);

        videoZoomGestureOverlay = findViewById(R.id.videoZoomGestureOverlay);
        videoZoomController = new VideoZoomController((View) rootView, streamView, fsrView);
        videoZoomGestureOverlay.bind(videoZoomController, this::handleVideoZoomTap);

        virtualMouseOverlay = findViewById(R.id.virtualMouseOverlay);
        virtualMouseOverlay.bind(createVirtualMouseController(), new VirtualMouseOverlay.PresentationHost() {
            @Override
            public void getBaseVideoRect(RectF outRect) {
                getVirtualMouseBaseVideoRect(outRect);
            }

            @Override
            public void setVirtualMouseVideoOffset(float offsetXPx, float offsetYPx) {
                applyVirtualMouseVideoOffset(offsetXPx, offsetYPx);
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Request unbuffered input event dispatching for all input classes we handle here.
            // Without this, input events are buffered to be delivered in lock-step with VBlank,
            // artificially increasing input latency while streaming.
            streamView.requestUnbufferedDispatch(
                    InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                    InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                    InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                    InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                    InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
            );
            backgroundTouchView.requestUnbufferedDispatch(
                    InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                    InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                    InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                    InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                    InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
            );
            videoZoomGestureOverlay.requestUnbufferedDispatch(InputDevice.SOURCE_TOUCHSCREEN);
            virtualMouseOverlay.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER);
        }

        notificationOverlayView = findViewById(R.id.notificationOverlay);

        performanceOverlayView = findViewById(R.id.performanceOverlay);

        performanceOverlayLite = findViewById(R.id.performanceOverlayLite);

        performanceOverlayBig = findViewById(R.id.performanceOverlayBig);
        performanceOverlayBigContent = findViewById(R.id.performanceOverlayBigContent);

        inputCaptureProvider = InputCaptureManager.getInputCaptureProvider(this, this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            streamView.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
                @Override
                public boolean onCapturedPointer(View view, MotionEvent motionEvent) {
//                    LimeLog.info("onCapturedPointer="+motionEvent.toString());
//                    LimeLog.info("onCapturedPointer-Device="+motionEvent.getDevice().toString());
                    return handleMotionEvent(view, motionEvent);
                }
            });
        }

        // Warn the user if they're on a metered connection
        ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connMgr.isActiveNetworkMetered()) {
            displayTransientMessage(getResources().getString(R.string.conn_metered));
        }

        // Make sure Wi-Fi is fully powered up
        WifiManager wifiMgr = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            highPerfWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Moonlight High Perf Lock");
            highPerfWifiLock.setReferenceCounted(false);
            highPerfWifiLock.acquire();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                lowLatencyWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Moonlight Low Latency Lock");
                lowLatencyWifiLock.setReferenceCounted(false);
                lowLatencyWifiLock.acquire();
            }
        } catch (SecurityException e) {
            // Some Samsung Galaxy S10+/S10e devices throw a SecurityException from
            // WifiLock.acquire() even though we have android.permission.WAKE_LOCK in our manifest.
            e.printStackTrace();
        }

        String host = Game.this.getIntent().getStringExtra(EXTRA_HOST);
        streamHost = host;
        int port = Game.this.getIntent().getIntExtra(EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT);
        int httpsPort = Game.this.getIntent().getIntExtra(EXTRA_HTTPS_PORT, 0); // 0 is treated as unknown
        int appId = Game.this.getIntent().getIntExtra(EXTRA_APP_ID, StreamConfiguration.INVALID_APP_ID);
        String uniqueId = Game.this.getIntent().getStringExtra(EXTRA_UNIQUEID);
        boolean appSupportsHdr = Game.this.getIntent().getBooleanExtra(EXTRA_APP_HDR, false);
        byte[] derCertData = Game.this.getIntent().getByteArrayExtra(EXTRA_SERVER_CERT);

        app = new NvApp(appName != null ? appName : "app", appId, appSupportsHdr);

        X509Certificate serverCert = null;
        try {
            if (derCertData != null) {
                serverCert = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(derCertData));
            }
        } catch (CertificateException e) {
            e.printStackTrace();
        }

        if (appId == StreamConfiguration.INVALID_APP_ID) {
            finish();
            return;
        }

        String remoteRequest = getIntent().getStringExtra(EXTRA_REMOTE_PLAY);
        boolean remotePlay = remoteRequest != null;
        tailcatSession = remotePlay;
        if (remotePlay) {
            if (serverCert != null && RemotePlayBridge.HOST.equals(host)) {
                remotePlayBridge = RemotePlaySetup.take(remoteRequest);
            }
            if (remotePlayBridge == null) {
                Toast.makeText(this, R.string.remote_play_unavailable, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            LimeLog.info("Tailcat stream adopted the prepared client");
        }

        // Initialize the MediaCodec helper before creating the decoder
        GlPreferences glPrefs = GlPreferences.readPreferences(this);
        MediaCodecHelper.initialize(this, glPrefs.glRenderer);

        // Check if the user has enabled HDR
        boolean willStreamHdr = false;
        if(prefConfig.ignoreCheckHDR){
            willStreamHdr=true;
        }else{
            if (prefConfig.enableHdr) {
                // Start our HDR checklist
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    Display display = getWindowManager().getDefaultDisplay();
                    Display.HdrCapabilities hdrCaps = display.getHdrCapabilities();

                    // We must now ensure our display is compatible with HDR10
                    if (hdrCaps != null) {
                        // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                        for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                            if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                                willStreamHdr = true;
                                break;
                            }
                        }
                    }

                    if (!willStreamHdr) {
                        // Nope, no HDR for us :(
                        Toast.makeText(this, "Display does not support HDR10", Toast.LENGTH_LONG).show();
                    }
                }
                else {
                    Toast.makeText(this, "HDR requires Android 7.0 or later", Toast.LENGTH_LONG).show();
                }
            }
        }

        if (stereo3dEnabled && willStreamHdr) {
            willStreamHdr = false;
            Toast.makeText(this, "3D输出首版使用SDR串流，已临时关闭HDR", Toast.LENGTH_LONG).show();
            logSessionWarn("VIDEO", "SBS 3D 首版禁用 HDR 串流");
        }

        // Check if the user has enabled performance stats overlay
        if (prefConfig.enablePerfOverlay) {
            performanceOverlayView.setVisibility(View.VISIBLE);
            if(prefConfig.enablePerfOverlayLite){
                performanceOverlayLite.setVisibility(View.VISIBLE);
            }else{
                performanceOverlayBig.setVisibility(View.VISIBLE);
            }
        }
        setPerformanceOverlayLiteMagin();
        performanceOverlayLite.setOnClickListener(v -> {
            if(prefConfig.enablePerfOverlayLiteDialog){
                showGameMenu();
            }
        });

        performanceOverlayLite.setClickable(prefConfig.enablePerfOverlayLiteDialog);
        setPerformanceOverlayZoom();

        decoderRenderer = new MediaCodecDecoderRenderer(
                this,
                prefConfig,
                new CrashListener() {
                    @Override
                    public void notifyCrash(Exception e) {
                        // The MediaCodec instance is going down due to a crash
                        // let's tell the user something when they open the app again

                        // We must use commit because the app will crash when we return from this function
                        tombstonePrefs.edit().putInt("CrashCount", tombstonePrefs.getInt("CrashCount", 0) + 1).commit();
                        reportedCrash = true;
                        logSessionError("DECODER", "MediaCodec 解码器异常", e);
                    }
                },
                tombstonePrefs.getInt("CrashCount", 0),
                connMgr.isActiveNetworkMetered(),
                willStreamHdr,
                glPrefs.glRenderer,
                this);
        decoderRenderer.setFirstFrameListener(() -> {
            logSessionInfo("VIDEO", "首帧已显示");
            streamLoadingController.onFirstFrameRendered();
            if (controllerHandler != null) {
                controllerHandler.notifyStreamReady();
            }
        });

        // Don't stream HDR if the decoder can't support it
        if (willStreamHdr && !decoderRenderer.isHevcMain10Hdr10Supported() && !decoderRenderer.isAv1Main10Supported()) {
            willStreamHdr = false;
            Toast.makeText(this, "Decoder does not support HDR10 profile", Toast.LENGTH_LONG).show();
        }
        // Display a message to the user if HEVC was forced on but we still didn't find a decoder
        streamHdrEnabled = willStreamHdr;
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_HEVC && !decoderRenderer.isHevcSupported()) {
            Toast.makeText(this, "No HEVC decoder found", Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if AV1 was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 && !decoderRenderer.isAv1Supported()) {
            Toast.makeText(this, "No AV1 decoder found", Toast.LENGTH_LONG).show();
        }

        // H.264 is always supported
        int supportedVideoFormats = MoonBridge.VIDEO_FORMAT_H264;
        if (decoderRenderer.isHevcSupported()) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265;
            if (willStreamHdr && decoderRenderer.isHevcMain10Hdr10Supported()) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265_MAIN10;
            }
        }
        if (decoderRenderer.isAv1Supported()) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN8;
            if (willStreamHdr && decoderRenderer.isAv1Main10Supported()) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN10;
            }
        }

        int gamepadMask = ControllerHandler.getAttachedControllerMask(this);
        if (!prefConfig.multiController) {
            // Always set gamepad 1 present for when multi-controller is
            // disabled for games that don't properly support detection
            // of gamepads removed and replugged at runtime.
            gamepadMask = 1;
        }
        if (prefConfig.onscreenController) {
            // If we're using OSC, always set at least gamepad 1.
            gamepadMask |= 1;
        }

        // Set to the optimal mode for streaming
        float displayRefreshRate = prepareDisplayForRendering();
        LimeLog.info("Display refresh rate: "+displayRefreshRate);

        // If the user requested frame pacing using a capped FPS, we will need to change our
        // desired FPS setting here in accordance with the active display refresh rate.
        int roundedRefreshRate = Math.round(displayRefreshRate);
        int chosenFrameRate = prefConfig.fps;
        if (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS) {
            if (prefConfig.fps >= roundedRefreshRate) {
                if (prefConfig.fps > roundedRefreshRate + 3) {
                    // Use frame drops when rendering above the screen frame rate
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Using drop mode for FPS > Hz");
                } else if (roundedRefreshRate <= 49) {
                    // Let's avoid clearly bogus refresh rates and fall back to legacy rendering
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Bogus refresh rate: " + roundedRefreshRate);
                }
                else {
                    chosenFrameRate = roundedRefreshRate - 1;
                    LimeLog.info("Adjusting FPS target for screen to " + chosenFrameRate);
                }
            }
        }

        StreamConfiguration config = new StreamConfiguration.Builder()
                .setResolution(prefConfig.width, prefConfig.height)
                .setLaunchRefreshRate(prefConfig.fps)
                .setRefreshRate(chosenFrameRate)
                .setApp(app)
                .setBitrate(prefConfig.bitrate)
                .setEnableSops(prefConfig.enableSops)
                .enableLocalAudioPlayback(prefConfig.playHostAudio)
                .setMaxPacketSize(remotePlay ? 1024 : 1392)
                .setRemoteConfiguration(remotePlay ? StreamConfiguration.STREAM_CFG_REMOTE
                        : StreamConfiguration.STREAM_CFG_AUTO)
                .setSupportedVideoFormats(supportedVideoFormats)
                .setAttachedGamepadMask(gamepadMask)
                .setClientRefreshRateX100((int)(displayRefreshRate * 100))
                .setAudioConfiguration(prefConfig.audioConfiguration)
                .setColorSpace(decoderRenderer.getPreferredColorSpace())
                .setColorRange(decoderRenderer.getPreferredColorRange())
                .setPPI(RazerUtils.getPPI(this))
                .setRazerVD(prefConfig.razerVD)
                .setControlStreamRttToleranceMs(prefConfig.touchStutterCompatibility ? 10 : 0)
                .setUsbIpMode(!remotePlay && prefConfig.usbIpMode)
                .setPersistGamepadsAfterDisconnect(!prefConfig.multiController)
                .setHostPlatform(hostPlatform)
                .build();

        streamReqBean=new StreamReqBean();
        streamReqBean.setAppName(appName);
        streamReqBean.setServerCert(serverCert);
        streamReqBean.setHttpsPort(httpsPort);
        streamReqBean.setUniqueId(uniqueId);
        streamReqBean.setActiveAddress(new ComputerDetails.AddressTuple(host, port));
        streamReqBean.setCryptoProvider(PlatformBinding.getCryptoProvider(this));
        // Initialize the connection
        conn = new NvConnection(getApplicationContext(),
                new ComputerDetails.AddressTuple(host, port),
                httpsPort, uniqueId, config,
                PlatformBinding.getCryptoProvider(this), serverCert);
        startConnectionIfReady();
        PcmHapticsBackend optionalPcmHapticsBackend = OptionalPcmHapticsLoader.load(this,
                new PcmHapticsBackend.Callback() {
                    @Override
                    public void onUsbPermissionPromptStarting() {
                        Game.this.onUsbPermissionPromptStarting();
                    }

                    @Override
                    public void onUsbPermissionPromptCompleted() {
                        Game.this.onUsbPermissionPromptCompleted();
                    }

                    @Override
                    public void onAvailabilityChanged(boolean active) {
                        LimeLog.info("Kishi PCM haptics " + (active ? "active" : "inactive"));
                        logSessionInfo("HAPTICS", "Kishi 原生触觉通道" + (active ? "已启用" : "已停用"));
                    }

                    @Override
                    public void onSessionLogEvent(String level, String category, String message) {
                        if ("ERROR".equalsIgnoreCase(level)) {
                            logSessionError(category, message, null);
                        }
                        else if ("WARN".equalsIgnoreCase(level)) {
                            logSessionWarn(category, message);
                        }
                        else {
                            logSessionInfo(category, message);
                        }
                    }
                });
        controllerHandler = new ControllerHandler(this, conn, this, prefConfig,
                optionalPcmHapticsBackend);
        bindDsTouchpadView();
        keyboardTranslator = new KeyboardTranslator();

        InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        inputManager.registerInputDeviceListener(keyboardTranslator, null);

        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] BEGIN
        imeKeyboardExtensionController = new ImeKeyboardExtensionController(
                this,
                (FrameLayout) rootView,
                (keyCode, down) -> keyboardEvent(down, (short) keyCode),
                videoZoomController,
                () -> virtualMouseOverlay.setImeVideoOffsetY(videoZoomController.getImeOffsetY())
        );
        imeKeyboardExtensionController.setHostPlatform(hostPlatform);
        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] END

        // Initialize touch contexts
//        for (int i = 0; i < touchContextMap.length; i++) {
//            if (!prefConfig.touchscreenTrackpad) {
//                touchContextMap[i] = new AbsoluteTouchContext(conn, i, streamView);
//            }
//            else {
//                touchContextMap[i] = new RelativeTouchContext(conn, i,
//                        REFERENCE_HORIZ_RES, REFERENCE_VERT_RES,
//                        streamView, prefConfig);
//            }
//        }
        //鼠标触控模式
        String mouseModel=PreferenceManager.getDefaultSharedPreferences(this).getString("mouse_model_list_axi", "0");
        switchMouseModel(Integer.parseInt(mouseModel));

        if (prefConfig.onscreenController) {
            // create virtual onscreen controller
            initVirtualController();
        }

        //特殊按键屏幕布局
        if(prefConfig.enableKeyboard){
            initKeyboardController();
        }

        if (prefConfig.usbDriver || prefConfig.usbIpMode) {
            // Start the USB driver
            bindService(new Intent(this, UsbDriverService.class),
                    usbDriverServiceConnection, Service.BIND_AUTO_CREATE);
        }

        //悬浮球
        if(prefConfig.enableAXFloating){
            initFloatingView();
        }

        if (!decoderRenderer.isAvcSupported()) {
            // If we can't find an AVC decoder, we can't proceed
            streamLoadingController.showFailure(
                    "This device or ROM doesn't support hardware accelerated H.264 playback.");
            return;
        }

        // The connection will be started when the surface gets created
        if (!glesRenderingEnabled) {
            streamView.getHolder().addCallback(this);
        }

        //外接显示器模式
        if(prefConfig.enableExDisplay){
            showSecondScreen();
        }

        //强制体感
        setMotionForceGyro();

        setPerformanceOverlayLiteMagin();

        addPerformanceOverlayLiteLeftIcon();

        //光标是否显示
        if(!cursorVisible&&prefConfig.enableMouseLocalCursor){
            switchMouseLocalCursor();
        }
//        cursorVisible=prefConfig.enableMouseLocalCursor;
//        initFloatingView();

    }

    private void addPerformanceOverlayLiteLeftIcon(){
        NetworkInfo networkInfo=connManager.getActiveNetworkInfo();
        if(networkInfo==null){
            return;
        }
        Drawable drawable = getResources().getDrawable(R.drawable.icon_axi_wifi);
        if(networkInfo.getType() == ConnectivityManager.TYPE_MOBILE){
            drawable = getResources().getDrawable(R.drawable.icon_axi_mobile);
        }
        int textSize = (int) performanceOverlayLite.getTextSize();
        // 设置 Drawable 的宽和高与文字大小一致（或者按比例，如 0.8f）
        drawable.setBounds(0, 0, textSize, textSize);
        performanceOverlayLite.setCompoundDrawables(drawable, null,null, null);
    }

    private void initKeyboardController(){
        keyBoardController=new KeyBoardController(controllerHandler, (FrameLayout) rootView, this,prefConfig,false);
//        keyBoardController.refreshLayout();
        keyBoardController.show();
        bringDsTouchpadToFront();
    }


    private void initVirtualController(){
        virtualController = new KeyBoardController(controllerHandler,(FrameLayout) rootView, this,prefConfig,true);
//        virtualController.refreshLayout();
        virtualController.show();
        bringDsTouchpadToFront();
    }

    private void initkeyBoardLayoutController(){
        keyBoardLayoutController=new KeyBoardLayoutController(controllerHandler,(FrameLayout)rootView, this,prefConfig);
        keyBoardLayoutController.setHostPlatform(hostPlatform);
        keyBoardLayoutController.refreshLayout();
        keyBoardLayoutController.show();
        bringDsTouchpadToFront();
    }

    //显示隐藏虚拟特殊按键
    public void showHideKeyboardController(){
        if(keyBoardController==null){
            initKeyboardController();
            prefConfig.enableKeyboard=true;
            return;
        }
        prefConfig.enableKeyboard=keyBoardController.switchShowHide() != 0;
    }

    public void showHidekeyBoardLayoutController(){
        if(keyBoardLayoutController==null){
            initkeyBoardLayoutController();
            setVirtualMouseInputSuppressed(true);
            setVideoZoomInputSuppressed(true);
            return;
        }
        keyBoardLayoutController.switchShowHide();
        setVirtualMouseInputSuppressed(keyBoardLayoutController.isVisible());
        setVideoZoomInputSuppressed(keyBoardLayoutController.isVisible());
    }

    //显示隐藏虚拟手柄控制器
    public void showHideVirtualController(){
        if (usbIpHandoffActive) {
            return;
        }
        if(virtualController==null){
            initVirtualController();
            prefConfig.onscreenController=true;
            return;
        }
        prefConfig.onscreenController= virtualController.switchShowHide() != 0;
        bringDsTouchpadToFront();
    }

    public boolean isDsTouchpadVisible() {
        return dsTouchpadVisible;
    }

    public boolean isDsTouchpadSupported() {
        return prefConfig != null && !usbIpHandoffActive &&
                ControllerHandler.isDsGamepadEmulation(prefConfig.gamepadEmulation);
    }

    public boolean toggleDsTouchpad() {
        if (usbIpHandoffActive) {
            return false;
        }
        boolean show = !dsTouchpadVisible;
        if (show && (controllerHandler == null ||
                !controllerHandler.prepareVirtualDsTouchpad())) {
            return false;
        }
        if (show) {
            dsTouchpadSessionPrepared = true;
        }

        if (!show) {
            cancelDsTouchpadDrag();
            releaseDsTouchpadInput();
        }
        dsTouchpadVisible = show;
        updateDsTouchpadVisibility();
        Toast.makeText(this, show ? R.string.game_menu_ds_touchpad_shown :
                R.string.game_menu_ds_touchpad_hidden,
                show ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        return dsTouchpadVisible;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindDsTouchpadView() {
        if (dsTouchpadView == null) {
            return;
        }

        dsTouchpadView.setOnTouchListener((view, event) -> {
            if (event == null) {
                return false;
            }

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dsTouchpadTouchActive = true;
                    revealDsTouchpad();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (dsTouchpadTouchActive) {
                        revealDsTouchpad();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dsTouchpadTouchActive = false;
                    scheduleDsTouchpadAutoHide();
                    break;
                default:
                    break;
            }
            // Observe the gesture without consuming it. DsTouchpadView still owns DS input.
            return false;
        });

        dsTouchpadView.setListener(new DsTouchpadView.Listener() {
            @Override
            public void onTouchBegin(int pointerId, float normalizedX, float normalizedY) {
                reportDsTouchpadEvent(MoonBridge.LI_TOUCH_EVENT_DOWN, pointerId,
                        normalizedX, normalizedY, 1.0f);
            }

            @Override
            public void onTouchMove(int pointerId, float normalizedX, float normalizedY) {
                reportDsTouchpadEvent(MoonBridge.LI_TOUCH_EVENT_MOVE, pointerId,
                        normalizedX, normalizedY, 1.0f);
            }

            @Override
            public void onTouchEnd(int pointerId, float normalizedX, float normalizedY) {
                reportDsTouchpadEvent(MoonBridge.LI_TOUCH_EVENT_UP, pointerId,
                        normalizedX, normalizedY, 0.0f);
            }

            @Override
            public void onCancelAll() {
                reportDsTouchpadEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL,
                        0, 0.0f, 0.0f, 0.0f);
            }

            @Override
            public void onTap() {
                if (controllerHandler == null ||
                        !controllerHandler.reportVirtualDsTouchpadButton(true)) {
                    return;
                }
                dsTouchpadView.removeCallbacks(dsTouchpadButtonReleaseRunnable);
                dsTouchpadView.postDelayed(dsTouchpadButtonReleaseRunnable,
                        DS_TOUCHPAD_CLICK_DURATION_MS);
            }

            @Override
            public void onLongPressStart() {
                dsTouchpadView.removeCallbacks(dsTouchpadButtonReleaseRunnable);
                if (controllerHandler != null) {
                    controllerHandler.reportVirtualDsTouchpadButton(true);
                }
            }

            @Override
            public void onLongPressEnd() {
                dsTouchpadView.removeCallbacks(dsTouchpadButtonReleaseRunnable);
                if (controllerHandler != null) {
                    controllerHandler.reportVirtualDsTouchpadButton(false);
                }
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindDsTouchpadDragHandle() {
        if (dsTouchpadDragHandle == null) {
            return;
        }

        dsTouchpadDragHandle.setOnTouchListener((view, event) -> {
            if (event == null || isStylusMotionEvent(event)) {
                return false;
            }

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    if (!dsTouchpadVisible || dsTouchpadWindow == null ||
                            dsTouchpadPanel == null ||
                            dsTouchpadPanel.getVisibility() != View.VISIBLE) {
                        return false;
                    }

                    releaseDsTouchpadInput();
                    dsTouchpadDragging = true;
                    dsTouchpadDragMoved = false;
                    dsTouchpadDragStartRawX = event.getRawX();
                    dsTouchpadDragStartRawY = event.getRawY();
                    FrameLayout.LayoutParams params =
                            (FrameLayout.LayoutParams) dsTouchpadWindow.getLayoutParams();
                    dsTouchpadDragStartLeft = params.leftMargin;
                    dsTouchpadDragStartTop = params.topMargin;
                    ViewParent parent = view.getParent();
                    if (parent != null) {
                        parent.requestDisallowInterceptTouchEvent(true);
                    }
                    revealDsTouchpad();
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (dsTouchpadDragging) {
                        updateDsTouchpadDragPosition(event.getRawX(), event.getRawY());
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    finishDsTouchpadDrag(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    finishDsTouchpadDrag(true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    finishDsTouchpadDrag(true);
                    return true;
                default:
                    return dsTouchpadDragging;
            }
        });
    }

    private static boolean isStylusMotionEvent(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_STYLUS)) {
            return true;
        }
        for (int i = 0; i < event.getPointerCount(); i++) {
            int toolType = event.getToolType(i);
            if (toolType == MotionEvent.TOOL_TYPE_STYLUS ||
                    toolType == MotionEvent.TOOL_TYPE_ERASER) {
                return true;
            }
        }
        return false;
    }

    private void reportDsTouchpadEvent(byte eventType, int pointerId,
                                       float x, float y, float pressure) {
        if (controllerHandler != null) {
            controllerHandler.reportVirtualDsTouchpadEvent(
                    eventType, pointerId, x, y, pressure);
        }
    }

    private void releaseDsTouchpadInput() {
        dsTouchpadTouchActive = false;
        cancelDsTouchpadAutoHide();
        if (dsTouchpadView != null) {
            dsTouchpadView.removeCallbacks(dsTouchpadButtonReleaseRunnable);
            dsTouchpadView.releaseTouches();
        }
        if (dsTouchpadSessionPrepared && controllerHandler != null && isDsTouchpadSupported()) {
            controllerHandler.reportVirtualDsTouchpadButton(false);
            controllerHandler.reportVirtualDsTouchpadEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL,
                    0, 0.0f, 0.0f, 0.0f);
        }
    }

    private void updateDsTouchpadVisibility() {
        if (dsTouchpadPanel == null) {
            return;
        }

        boolean show = dsTouchpadVisible && isDsTouchpadSupported() && !isHidingOverlays;
        dsTouchpadPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            dsTouchpadPanel.post(() -> {
                updateDsTouchpadLayout();
                revealDsTouchpadAndScheduleAutoHide();
            });
            dsTouchpadPanel.bringToFront();
        }
        else {
            cancelDsTouchpadAutoHide();
            if (dsTouchpadWindow != null) {
                dsTouchpadWindow.setAlpha(1.0f);
            }
        }
    }

    private void bringDsTouchpadToFront() {
        if (dsTouchpadPanel != null && dsTouchpadPanel.getVisibility() == View.VISIBLE) {
            dsTouchpadPanel.bringToFront();
        }
    }

    private void updateDsTouchpadLayout() {
        if (dsTouchpadWindow == null || dsTouchpadPanel == null) {
            return;
        }

        boolean portrait = getResources().getConfiguration().orientation ==
                Configuration.ORIENTATION_PORTRAIT;
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int width = Math.min(Math.round(metrics.widthPixels * (portrait ? 0.52f : 0.28f)),
                UiHelper.dpToPx(this, 300));
        int height = Math.max(UiHelper.dpToPx(this, 118), Math.round(width * 0.56f));
        int panelWidth = dsTouchpadPanel.getWidth() > 0 ?
                dsTouchpadPanel.getWidth() : metrics.widthPixels;
        int panelHeight = dsTouchpadPanel.getHeight() > 0 ?
                dsTouchpadPanel.getHeight() : metrics.heightPixels;
        int maxLeft = Math.max(0, panelWidth - width);
        int maxTop = Math.max(0, panelHeight - height);
        int left;
        int top;
        if (dsTouchpadPositionCustomized) {
            left = Math.round(maxLeft * clampUnit(dsTouchpadPositionRatioX));
            top = Math.round(maxTop * clampUnit(dsTouchpadPositionRatioY));
        }
        else {
            left = maxLeft / 2;
            top = Math.min(maxTop, UiHelper.dpToPx(this, portrait ? 100 : 48));
        }

        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) dsTouchpadWindow.getLayoutParams();
        params.width = width;
        params.height = height;
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.leftMargin = left;
        params.topMargin = top;
        params.rightMargin = 0;
        params.bottomMargin = 0;
        dsTouchpadWindow.setLayoutParams(params);
    }

    private void updateDsTouchpadDragPosition(float rawX, float rawY) {
        if (!dsTouchpadDragging || dsTouchpadWindow == null || dsTouchpadPanel == null) {
            return;
        }

        float deltaX = rawX - dsTouchpadDragStartRawX;
        float deltaY = rawY - dsTouchpadDragStartRawY;
        if (!dsTouchpadDragMoved && Math.hypot(deltaX, deltaY) < dsTouchpadDragTouchSlop) {
            return;
        }
        dsTouchpadDragMoved = true;
        if (dsTouchpadDragHandle != null) {
            dsTouchpadDragHandle.setPressed(true);
        }

        int maxLeft = Math.max(0, dsTouchpadPanel.getWidth() - dsTouchpadWindow.getWidth());
        int maxTop = Math.max(0, dsTouchpadPanel.getHeight() - dsTouchpadWindow.getHeight());
        int left = clampInt(dsTouchpadDragStartLeft + Math.round(deltaX), 0, maxLeft);
        int top = clampInt(dsTouchpadDragStartTop + Math.round(deltaY), 0, maxTop);
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) dsTouchpadWindow.getLayoutParams();
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.leftMargin = left;
        params.topMargin = top;
        dsTouchpadWindow.setLayoutParams(params);
        rememberDsTouchpadPosition(left, top, maxLeft, maxTop);
    }

    private void rememberDsTouchpadPosition(int left, int top, int maxLeft, int maxTop) {
        dsTouchpadPositionCustomized = true;
        dsTouchpadPositionRatioX = maxLeft > 0 ? clampUnit((float) left / maxLeft) : 0.5f;
        dsTouchpadPositionRatioY = maxTop > 0 ? clampUnit((float) top / maxTop) : 0.0f;
    }

    private void finishDsTouchpadDrag(boolean scheduleAutoHide) {
        if (dsTouchpadDragHandle != null) {
            dsTouchpadDragHandle.setPressed(false);
        }
        dsTouchpadDragging = false;
        dsTouchpadDragMoved = false;
        if (scheduleAutoHide) {
            scheduleDsTouchpadAutoHide();
        }
    }

    private void cancelDsTouchpadDrag() {
        finishDsTouchpadDrag(false);
    }

    private void revealDsTouchpad() {
        if (dsTouchpadWindow == null) {
            return;
        }
        dsTouchpadWindow.removeCallbacks(dsTouchpadAutoHideRunnable);
        dsTouchpadWindow.animate().cancel();
        dsTouchpadWindow.setAlpha(1.0f);
    }

    private void revealDsTouchpadAndScheduleAutoHide() {
        revealDsTouchpad();
        scheduleDsTouchpadAutoHide();
    }

    private void scheduleDsTouchpadAutoHide() {
        if (dsTouchpadWindow == null) {
            return;
        }
        dsTouchpadWindow.removeCallbacks(dsTouchpadAutoHideRunnable);
        if (isDsTouchpadAutoHideEligible() && !dsTouchpadTouchActive && !dsTouchpadDragging) {
            dsTouchpadWindow.postDelayed(dsTouchpadAutoHideRunnable,
                    DS_TOUCHPAD_AUTO_HIDE_DELAY_MS);
        }
    }

    private void cancelDsTouchpadAutoHide() {
        if (dsTouchpadWindow == null) {
            return;
        }
        dsTouchpadWindow.removeCallbacks(dsTouchpadAutoHideRunnable);
        dsTouchpadWindow.animate().cancel();
    }

    private boolean isDsTouchpadAutoHideEligible() {
        boolean gameMenuShowing = dialogGameMenu != null &&
                dialogGameMenu.getDialog() != null && dialogGameMenu.getDialog().isShowing();
        return dsTouchpadWindow != null && dsTouchpadPanel != null && dsTouchpadVisible &&
                isDsTouchpadSupported() && !isHidingOverlays && activityResumed &&
                hasWindowFocus() && !gameMenuShowing &&
                dsTouchpadPanel.getVisibility() == View.VISIBLE;
    }

    private static float clampUnit(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void setPreferredOrientationForCurrentDisplay() {
        Display display = getWindowManager().getDefaultDisplay();

        // For semi-square displays, we use more complex logic to determine which orientation to use (if any)
        if (PreferenceConfiguration.isSquarishScreen(display)) {
            int desiredOrientation = Configuration.ORIENTATION_UNDEFINED;

            // OSC doesn't properly support portrait displays, so don't use it in portrait mode by default
            if (prefConfig.onscreenController) {
                desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
            }

            // For native resolution, we will lock the orientation to the one that matches the specified resolution
            if (PreferenceConfiguration.isNativeResolution(prefConfig.width, prefConfig.height)) {
                if (prefConfig.width > prefConfig.height) {
                    desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
                }
                else {
                    desiredOrientation = Configuration.ORIENTATION_PORTRAIT;
                }
            }

            if (desiredOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
            }
            else if (desiredOrientation == Configuration.ORIENTATION_PORTRAIT) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
            }
            else {
                // If we don't have a reason to lock to portrait or landscape, allow any orientation
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
            }
        }
        else {
            //强制竖屏模式
            if(prefConfig.enablePortrait|| isPortrait){
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
                return;
            }
            //解锁横竖屏切换
            if(prefConfig.autoScreenOrientation){
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER);
                return;
            }
            // For regular displays, we always request landscape
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        cancelDsTouchpadDrag();
        releaseDsTouchpadInput();
        if (virtualMouseOverlay != null) {
            virtualMouseOverlay.cancelActiveInteractions();
        }
        if (videoZoomGestureOverlay != null) {
            videoZoomGestureOverlay.resetTransform();
        }
        super.onConfigurationChanged(newConfig);


        // Set requested orientation for possible new screen size
        setPreferredOrientationForCurrentDisplay();

        if (virtualController != null) {
            // Refresh layout of OSC for possible new screen size
            virtualController.refreshLayout();
        }

        if(keyBoardController !=null){
            keyBoardController.refreshLayout();
        }

        if(keyBoardLayoutController!=null){
            keyBoardLayoutController.refreshLayout();
        }

        // Hide on-screen overlays in PiP mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (isInPictureInPictureMode()) {
                isHidingOverlays = true;
                updateDsTouchpadVisibility();

                if (virtualController != null) {
                    virtualController.hide();
                    prefConfig.onscreenController=false;
                }

                if (keyBoardController != null) {
                    keyBoardController.hide();
                    prefConfig.enableKeyboard=false;
                }

                if(keyBoardLayoutController!=null){
                    keyBoardLayoutController.hide();
                }

                performanceOverlayView.setVisibility(View.GONE);
                notificationOverlayView.setVisibility(View.GONE);

                // Disable sensors while in PiP mode
                controllerHandler.disableSensors();

                // Update GameManager state to indicate we're in PiP (still gaming, but interruptible)
                UiHelper.notifyStreamEnteringPiP(this);
            }
            else {
                isHidingOverlays = false;
                updateDsTouchpadVisibility();

                // Restore overlays to previous state when leaving PiP
//                if (virtualController != null) {
//                    if(!prefConfig.onscreenController){
//                        virtualController.hide();
//                    }
//                }
//
//                if (keyBoardController != null) {
//                    if(!prefConfig.enableKeyboard){
//                        keyBoardController.hide();
//                    }
//                }
                if (prefConfig.enablePerfOverlay) {
                    performanceOverlayView.setVisibility(View.VISIBLE);
                }

                notificationOverlayView.setVisibility(requestedNotificationOverlayVisibility);

                // Enable sensors again after exiting PiP
                controllerHandler.enableSensors();

                // Update GameManager state to indicate we're out of PiP (gaming, non-interruptible)
                UiHelper.notifyStreamExitingPiP(this);
            }
        }

        updateDsTouchpadLayout();
        revealDsTouchpadAndScheduleAutoHide();

        if (virtualMouseOverlay != null) {
            setVirtualMouseInputSuppressed(isHidingOverlays);
            virtualMouseOverlay.post(new Runnable() {
                @Override
                public void run() {
                    virtualMouseOverlay.refreshAfterHostSizeChanged();
                }
            });
        }
        if (videoZoomGestureOverlay != null) {
            setVideoZoomInputSuppressed(isHidingOverlays);
            videoZoomGestureOverlay.post(videoZoomGestureOverlay::refreshAfterHostSizeChanged);
        }
    }

    @TargetApi(Build.VERSION_CODES.O)
    private PictureInPictureParams getPictureInPictureParams(boolean autoEnter) {
        PictureInPictureParams.Builder builder =
                new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(prefConfig.width, prefConfig.height))
                        .setSourceRectHint(new Rect(
                                streamView.getLeft(), streamView.getTop(),
                                streamView.getRight(), streamView.getBottom()));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter);
            builder.setSeamlessResizeEnabled(true);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (appName != null) {
                builder.setTitle(appName);
                if (pcName != null) {
                    builder.setSubtitle(pcName);
                }
            }
            else if (pcName != null) {
                builder.setTitle(pcName);
            }
        }

        return builder.build();
    }

    private void updatePipAutoEnter() {
        if (!prefConfig.enablePip) {
            return;
        }

        boolean autoEnter = connected && suppressPipRefCount == 0;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setPictureInPictureParams(getPictureInPictureParams(autoEnter));
        }
        else {
            autoEnterPip = autoEnter;
        }
    }

    public void setMetaKeyCaptureState(boolean enabled) {
        // This uses custom APIs present on some Samsung devices to allow capture of
        // meta key events while streaming.
        try {
            Class<?> semWindowManager = Class.forName("com.samsung.android.view.SemWindowManager");
            Method getInstanceMethod = semWindowManager.getMethod("getInstance");
            Object manager = getInstanceMethod.invoke(null);

            if (manager != null) {
                Class<?>[] parameterTypes = new Class<?>[2];
                parameterTypes[0] = ComponentName.class;
                parameterTypes[1] = boolean.class;
                Method requestMetaKeyEventMethod = semWindowManager.getDeclaredMethod("requestMetaKeyEvent", parameterTypes);
                requestMetaKeyEventMethod.invoke(manager, this.getComponentName(), enabled);
            }
            else {
                LimeLog.warning("SemWindowManager.getInstance() returned null");
            }
        } catch (ClassNotFoundException e) {
            e.printStackTrace();
        } catch (NoSuchMethodException e) {
            e.printStackTrace();
        } catch (InvocationTargetException e) {
            e.printStackTrace();
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();

        // PiP is only supported on Oreo and later, and we don't need to manually enter PiP on
        // Android S and later. On Android R, we will use onPictureInPictureRequested() instead.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (autoEnterPip) {
                try {
                    // This has thrown all sorts of weird exceptions on Samsung devices
                    // running Oreo. Just eat them and close gracefully on leave, rather
                    // than crashing.
                    enterPictureInPictureMode(getPictureInPictureParams(false));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.R)
    public boolean onPictureInPictureRequested() {
        // Enter PiP when requested unless we're on Android 12 which supports auto-enter.
        if (autoEnterPip && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            enterPictureInPictureMode(getPictureInPictureParams(false));
        }
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            cancelStylusInput();
            cancelMouseMiddleButtonFallback();
        }

        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] BEGIN
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.onWindowFocusChanged(hasFocus);
        }
        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] END

        // We can't guarantee the state of modifiers keys which may have
        // lifted while focus was not on us. Clear the modifier state.
        this.modifierFlags = 0;

        // With Android native pointer capture, capture is lost when focus is lost,
        // so it must be requested again when focus is regained.
        inputCaptureProvider.onWindowFocusChanged(hasFocus);
        if (virtualMouseOverlay != null) {
            setVirtualMouseInputSuppressed(!hasFocus);
        }
        if (videoZoomGestureOverlay != null) {
            setVideoZoomInputSuppressed(!hasFocus);
        }
        if (hasFocus) {
            scheduleBackgroundInputRestore();
            revealDsTouchpadAndScheduleAutoHide();
        }
        else {
            cancelDsTouchpadDrag();
            releaseDsTouchpadInput();
        }
    }

    private int getDesiredDisplayTargetFps() {
        return VulkanPerfFormatter.computeDesiredDisplayFps(
                prefConfig.fps,
                vulkanRenderingEnabled && !vulkanFallbackToSystem,
                isVulkanFrameGenRequested());
    }

    private boolean isRefreshRateEqualMatch(float refreshRate) {
        int targetFps = getDesiredDisplayTargetFps();
        return refreshRate >= targetFps &&
                refreshRate <= targetFps + 3;
    }

    private boolean isRefreshRateGoodMatch(float refreshRate) {
        int targetFps = getDesiredDisplayTargetFps();
        return refreshRate >= targetFps &&
                Math.round(refreshRate) % targetFps <= 3;
    }

    private boolean shouldIgnoreInsetsForResolution(int width, int height) {
        // Never ignore insets for non-native resolutions
        if (!PreferenceConfiguration.isNativeResolution(width, height)) {
            return false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display display = getWindowManager().getDefaultDisplay();
            for (Display.Mode candidate : display.getSupportedModes()) {
                // Ignore insets if this is an exact match for the display resolution
                if ((width == candidate.getPhysicalWidth() && height == candidate.getPhysicalHeight()) ||
                        (height == candidate.getPhysicalWidth() && width == candidate.getPhysicalHeight())) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean mayReduceRefreshRate() {
        return prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS ||
                prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_MAX_SMOOTHNESS ||
                (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_BALANCED && prefConfig.reduceRefreshRate);
    }

    private float prepareDisplayForRendering() {
        Display display = getWindowManager().getDefaultDisplay();
        WindowManager.LayoutParams windowLayoutParams = getWindow().getAttributes();
        float displayRefreshRate;

        // On M, we can explicitly set the optimal display mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode bestMode = display.getMode();
            boolean isNativeResolutionStream = PreferenceConfiguration.isNativeResolution(prefConfig.width, prefConfig.height);
            boolean refreshRateIsGood = isRefreshRateGoodMatch(bestMode.getRefreshRate());
            boolean refreshRateIsEqual = isRefreshRateEqualMatch(bestMode.getRefreshRate());

            LimeLog.info("Current display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            for (Display.Mode candidate : display.getSupportedModes()) {
                boolean refreshRateReduced = candidate.getRefreshRate() < bestMode.getRefreshRate();
                boolean resolutionReduced = candidate.getPhysicalWidth() < bestMode.getPhysicalWidth() ||
                        candidate.getPhysicalHeight() < bestMode.getPhysicalHeight();
                boolean resolutionFitsStream = candidate.getPhysicalWidth() >= prefConfig.width &&
                        candidate.getPhysicalHeight() >= prefConfig.height;

                LimeLog.info("Examining display mode: "+candidate.getPhysicalWidth()+"x"+
                        candidate.getPhysicalHeight()+"x"+candidate.getRefreshRate());

                if (candidate.getPhysicalWidth() > 4096 && prefConfig.width <= 4096) {
                    // Avoid resolutions options above 4K to be safe
                    continue;
                }

                // On non-4K streams, we force the resolution to never change unless it's above
                // 60 FPS, which may require a resolution reduction due to HDMI bandwidth limitations,
                // or it's a native resolution stream.
                if (prefConfig.width < 3840 && prefConfig.fps <= 60 && !isNativeResolutionStream) {
                    if (display.getMode().getPhysicalWidth() != candidate.getPhysicalWidth() ||
                            display.getMode().getPhysicalHeight() != candidate.getPhysicalHeight()) {
                        continue;
                    }
                }

                // Make sure the resolution doesn't regress unless if it's over 60 FPS
                // where we may need to reduce resolution to achieve the desired refresh rate.
                if (resolutionReduced && !(prefConfig.fps > 60 && resolutionFitsStream)) {
                    continue;
                }

                if (mayReduceRefreshRate() && refreshRateIsEqual && !isRefreshRateEqualMatch(candidate.getRefreshRate())) {
                    // If we had an equal refresh rate and this one is not, skip it. In min latency
                    // mode, we want to always prefer the highest frame rate even though it may cause
                    // microstuttering.
                    continue;
                }
                else if (refreshRateIsGood) {
                    // We've already got a good match, so if this one isn't also good, it's not
                    // worth considering at all.
                    if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                        continue;
                    }

                    if (mayReduceRefreshRate()) {
                        // User asked for the lowest possible refresh rate, so don't raise it if we
                        // have a good match already
                        if (candidate.getRefreshRate() > bestMode.getRefreshRate()) {
                            continue;
                        }
                    }
                    else {
                        // User asked for the highest possible refresh rate, so don't reduce it if we
                        // have a good match already
                        if (refreshRateReduced) {
                            continue;
                        }
                    }
                }
                else if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                    // We didn't have a good match and this match isn't good either, so just don't
                    // reduce the refresh rate.
                    if (refreshRateReduced) {
                        continue;
                    }
                } else {
                    // We didn't have a good match and this match is good. Prefer this refresh rate
                    // even if it reduces the refresh rate. Lowering the refresh rate can be beneficial
                    // when streaming a 60 FPS stream on a 90 Hz device. We want to select 60 Hz to
                    // match the frame rate even if the active display mode is 90 Hz.
                }

                bestMode = candidate;
                refreshRateIsGood = isRefreshRateGoodMatch(candidate.getRefreshRate());
                refreshRateIsEqual = isRefreshRateEqualMatch(candidate.getRefreshRate());
            }

            LimeLog.info("Best display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            // Only apply new window layout parameters if we've actually changed the display mode,
            // or if the user explicitly enabled enforceDisplayMode (so dynamic refresh-rate
            // controllers receive an explicit mode pin instead of preferredDisplayModeId=0).
            if (prefConfig.enforceDisplayMode || display.getMode().getModeId() != bestMode.getModeId()) {
                // If we only changed refresh rate and we're on an OS that supports Surface.setFrameRate()
                // use that instead of using preferredDisplayModeId to avoid the possibility of triggering
                // bugs that can cause the system to switch from 4K60 to 4K24 on Chromecast 4K.
                if (prefConfig.enforceDisplayMode || Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        display.getMode().getPhysicalWidth() != bestMode.getPhysicalWidth() ||
                        display.getMode().getPhysicalHeight() != bestMode.getPhysicalHeight()) {
                    // Apply the display mode change
                    windowLayoutParams.preferredDisplayModeId = bestMode.getModeId();
                    windowLayoutParams.preferredRefreshRate = bestMode.getRefreshRate();
                    getWindow().setAttributes(windowLayoutParams);
                    LimeLog.info("Applied preferredDisplayModeId=" + bestMode.getModeId()
                            + ", preferredRefreshRate=" + bestMode.getRefreshRate()
                            + ", enforceDisplayMode=" + prefConfig.enforceDisplayMode);
                    logSessionInfo("DISPLAY", String.format(Locale.US,
                            "窗口已请求显示模式: modeId=%d (%dx%d@%.2fHz), enforce=%s",
                            bestMode.getModeId(), bestMode.getPhysicalWidth(),
                            bestMode.getPhysicalHeight(), bestMode.getRefreshRate(),
                            prefConfig.enforceDisplayMode ? "开" : "关"));
                }
                else {
                    LimeLog.info("Using setFrameRate() instead of preferredDisplayModeId due to matching resolution");
                }
            }
            else {
                LimeLog.info("Current display mode is already the best display mode");
            }

            displayRefreshRate = bestMode.getRefreshRate();
        }
        // On L, we can at least tell the OS that we want a refresh rate
        else {
            float bestRefreshRate = display.getRefreshRate();
            for (float candidate : display.getSupportedRefreshRates()) {
                LimeLog.info("Examining refresh rate: "+candidate);

                if (candidate > bestRefreshRate) {
                    // Ensure the frame rate stays around 60 Hz for <= 60 FPS streams
                    if (prefConfig.fps <= 60) {
                        if (candidate >= 63) {
                            continue;
                        }
                    }

                    bestRefreshRate = candidate;
                }
            }

            LimeLog.info("Selected refresh rate: "+bestRefreshRate);
            windowLayoutParams.preferredRefreshRate = bestRefreshRate;
            displayRefreshRate = bestRefreshRate;

            // Apply the refresh rate change
            getWindow().setAttributes(windowLayoutParams);
        }

        // Until Marshmallow, we can't ask for a 4K display mode, so we'll
        // need to hint the OS to provide one.
        boolean aspectRatioMatch = false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // We'll calculate whether we need to scale by aspect ratio. If not, we'll use
            // setFixedSize so we can handle 4K properly. The only known devices that have
            // >= 4K screens have exactly 4K screens, so we'll be able to hit this good path
            // on these devices. On Marshmallow, we can start changing to 4K manually but no
            // 4K devices run 6.0 at the moment.
            Point screenSize = new Point(0, 0);
            display.getSize(screenSize);

            double screenAspectRatio = ((double)screenSize.y) / screenSize.x;
            double streamAspectRatio = ((double)prefConfig.height) / prefConfig.width;
            if (Math.abs(screenAspectRatio - streamAspectRatio) < 0.001) {
                LimeLog.info("Stream has compatible aspect ratio with output display");
                aspectRatioMatch = true;
            }
        }

        if (prefConfig.stretchVideo || aspectRatioMatch) {
            // Set the surface to the size of the video
            streamView.getHolder().setFixedSize(prefConfig.width, prefConfig.height);
            if (fsrView != null) {
                fsrView.setDesiredAspectRatio(0.0);
            }
        }
        else {
            // Set the surface to scale based on the aspect ratio of the stream
            streamView.setDesiredAspectRatio((double)prefConfig.width / (double)prefConfig.height);
            if (fsrView != null) {
                fsrView.setDesiredAspectRatio((double)prefConfig.width / (double)prefConfig.height);
            }
            LimeLog.info("surfaceChanged-->"+(double)prefConfig.width / (double)prefConfig.height);
        }

        if (stereo3dEnabled && fsrView != null) {
            fsrView.setDesiredAspectRatio(getStereoOutputAspectRatio());
        }

        // Set the desired refresh rate that will get passed into setFrameRate() later
        desiredRefreshRate = displayRefreshRate;

        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            // TVs may take a few moments to switch refresh rates, and we can probably assume
            // it will be eventually activated.
            // TODO: Improve this
            return displayRefreshRate;
        }
        else {
            // Use the lower of the current refresh rate and the selected refresh rate.
            // The preferred refresh rate may not actually be applied (ex: Battery Saver mode).
            return Math.min(getWindowManager().getDefaultDisplay().getRefreshRate(), displayRefreshRate);
        }
    }

    @SuppressLint("InlinedApi")
    private final Runnable hideSystemUi = new Runnable() {
            @Override
            public void run() {
                // TODO: Do we want to use WindowInsetsController here on R+ instead of
                // SYSTEM_UI_FLAG_IMMERSIVE_STICKY? They seem to do the same thing as of S...

                // In multi-window mode on N+, we need to drop our layout flags or we'll
                // be drawing underneath the system UI.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode()) {
                    Game.this.getWindow().getDecorView().setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                }
                else {
                    // Use immersive mode
                    Game.this.getWindow().getDecorView().setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                            View.SYSTEM_UI_FLAG_FULLSCREEN |
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
            }
    };

    private void hideSystemUi(int delay) {
        Handler h = getWindow().getDecorView().getHandler();
        if (h != null) {
            h.removeCallbacks(hideSystemUi);
            h.postDelayed(hideSystemUi, delay);
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.N)
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        super.onMultiWindowModeChanged(isInMultiWindowMode);

        // In multi-window, we don't want to use the full-screen layout
        // flag. It will cause us to collide with the system UI.
        // This function will also be called for PiP so we can cover
        // that case here too.
        if (isInMultiWindowMode) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }

        // Multi-window and PiP are still visible rendering states. If a Surface replacement
        // temporarily suspended the stream, resume it as soon as the new target is ready.
        resumeRetainedStreamIfReady();

        // Correct the system UI visibility flags
        hideSystemUi(50);
    }

    @Override
    protected void onDestroy() {
        closeFileTransferQueue();
        logSessionInfo("LIFECYCLE", "串流页面正在销毁");
        backgroundReconnectHandler.removeCallbacksAndMessages(null);
        sessionTelemetryHandler.removeCallbacksAndMessages(null);
        emitSessionTelemetry();
        releaseExternalDisplayRouting();
        cancelDsTouchpadDrag();
        releaseDsTouchpadInput();

        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] BEGIN
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.destroy();
            imeKeyboardExtensionController = null;
        }
        // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [MODIFIED] END

        if (virtualMouseOverlay != null) {
            virtualMouseOverlay.destroy();
            virtualMouseOverlay = null;
        }
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
        if (multiGestureTouchpadController != null) {
            multiGestureTouchpadController.destroy();
            multiGestureTouchpadController = null;
        }
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
        if (videoZoomGestureOverlay != null) {
            videoZoomGestureOverlay.destroy();
            videoZoomGestureOverlay = null;
        }
        if (videoZoomController != null) {
            videoZoomController.destroy();
            videoZoomController = null;
        }

        if (instance == this) {
            instance = null;
        }
        UiHelper.notifyHdrWindowStatus(this, false);

        releaseBackgroundStreamWakeLock();
        if (connecting || connected) {
            decoderRenderer.prepareForStop();
        }
        if (tailcatSession) {
            finishRemotePlay();
        } else if (connecting || connected) {
            stopConnection();
        }

        String finalSessionState = buildSessionStateText();
        if (controllerHandler != null) {
            stopControllerHandler("activity-destroy");
        }
        if (streamTelemetryReporter != null) {
            streamTelemetryReporter.finish(reportedCrash
                            ? "decoder-error" : "activity-destroy",
                    finalSessionState);
        }
        if (controllerHandler != null) {
            controllerHandler.destroy();
        }
        if (keyboardTranslator != null) {
            InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
            inputManager.unregisterInputDeviceListener(keyboardTranslator);
        }

        if (lowLatencyWifiLock != null) {
            lowLatencyWifiLock.release();
        }
        if (highPerfWifiLock != null) {
            highPerfWifiLock.release();
        }

        if (connectedToUsbDriverService) {
            // Unbind from the discovery service
            unbindService(usbDriverServiceConnection);
            usbDriverBinder = null;
        }

        if (fsrInputSurface != null) {
            fsrInputSurface.release();
            fsrInputSurface = null;
        }

        releaseVulkanVideoBackend();

        if (streamLoadingController != null) {
            streamLoadingController.destroy();
        }

        // Destroy the capture provider
        inputCaptureProvider.destroy();

        if (streamNetworkMonitor != null) {
            streamNetworkMonitor.stop();
            streamNetworkMonitor = null;
        }
        if (streamSessionLogger != null) {
            streamSessionLogger.close(reportedCrash ? "解码器异常后结束" : "串流页面已关闭");
            streamSessionLogger = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        revealDsTouchpadAndScheduleAutoHide();

        if (virtualMouseOverlay != null) {
            setVirtualMouseInputSuppressed(false);
        }
        if (videoZoomGestureOverlay != null) {
            setVideoZoomInputSuppressed(false);
        }

        if (fsrView != null && fsrViewLifecyclePaused) {
            fsrView.onResume();
            fsrViewLifecyclePaused = false;
        }

        if (streamSessionBackgrounded) {
            resumeRetainedStreamIfReady();
        } else {
            scheduleBackgroundInputRestore();
        }
        maybeStartBackgroundReconnect();
    }

    @Override
    protected void onPause() {
        cancelStylusInput();
        activityResumed = false;
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.cancelKeyboardShow();
        }
        cancelDsTouchpadDrag();
        releaseDsTouchpadInput();

        if (!isFinishing()) {
            suspendStreamForBackground();
        }

        if (virtualMouseOverlay != null) {
            virtualMouseOverlay.setInputSuppressed(true);
        }
        if (videoZoomGestureOverlay != null) {
            videoZoomGestureOverlay.setInputSuppressed(true);
        }

        if (fsrView != null && !(usbPermissionPromptVisible && !isFinishing())) {
            fsrView.onPause();
            fsrViewLifecyclePaused = true;
        }

        if (isFinishing()) {
            // Stop any further input device notifications before we lose focus (and pointer capture)
            if (controllerHandler != null) {
                stopControllerHandler("activity-finishing");
            }

            // Ungrab input to prevent further input device notifications
            setInputGrabState(false);
        }

        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();

        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.clearVideoOffset();
        }

        if (virtualMouseOverlay != null) {
            virtualMouseOverlay.setInputSuppressed(true);
        }
        if (videoZoomGestureOverlay != null) {
            videoZoomGestureOverlay.setInputSuppressed(true);
        }

        logSessionInfo("LIFECYCLE", "串流页面进入后台/停止");

        Dialog.closeDialogs();

        if (virtualController != null) {
            virtualController.hide();
        }
        if (keyBoardController != null) {
            keyBoardController.hide();
        }

        if(keyBoardLayoutController!=null){
            keyBoardLayoutController.hide();
        }

        if (dialogGameMenu != null && !fileTransferExternalActivity) {
            android.app.Fragment transferPanel = getFragmentManager()
                    .findFragmentByTag(GameFileTransferFragment.TAG);
            if (transferPanel instanceof GameFileTransferFragment) {
                ((GameFileTransferFragment) transferPanel).dismissWithBrowser();
            }
            if (dialogGameMenu.isVisible()) dialogGameMenu.dismiss();
        }

        if (restartingForBackgroundReconnect || isChangingConfigurations()) {
            logSessionInfo("LIFECYCLE", "串流页面为后台回连而重建");
            return;
        }

        if (!isFinishing() && connected) {
            suspendStreamForBackground();
            if (streamSessionBackgrounded || isStreamVisibleWhilePaused()) {
                return;
            }
        }

        if (conn != null) {
            int videoFormat = decoderRenderer.getActiveVideoFormat();

            displayedFailureDialog = true;
            if (tailcatSession) {
                finishRemotePlay();
            } else {
                stopConnection();
                if (isQuitSteamingFlag) {
                    new Handler(Looper.getMainLooper()).postDelayed(this::quitSteaming, 200);
                }
            }
            if (prefConfig.enableLatencyToast) {
                int averageEndToEndLat = decoderRenderer.getAverageEndToEndLatency();
                int averageDecoderLat = decoderRenderer.getAverageDecoderLatency();
                String message = null;
                if (averageEndToEndLat > 0) {
                    message = getResources().getString(R.string.conn_client_latency)+" "+averageEndToEndLat+" ms";
                    if (averageDecoderLat > 0) {
                        message += " ("+getResources().getString(R.string.conn_client_latency_hw)+" "+averageDecoderLat+" ms)";
                    }
                }
                else if (averageDecoderLat > 0) {
                    message = getResources().getString(R.string.conn_hardware_latency)+" "+averageDecoderLat+" ms";
                }

                // Add the video codec to the post-stream toast
                if (message != null) {
                    message += " [";

                    if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H264) != 0) {
                        message += "H.264";
                    }
                    else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H265) != 0) {
                        message += "HEVC";
                    }
                    else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_AV1) != 0) {
                        message += "AV1";
                    }
                    else {
                        message += "UNKNOWN";
                    }

                    if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_10BIT) != 0) {
                        message += " HDR";
                    }

                    message += "]";
                }

                if (message != null) {
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
            }

            // Clear the tombstone count if we terminated normally
            if (!reportedCrash && tombstonePrefs.getInt("CrashCount", 0) != 0) {
                tombstonePrefs.edit()
                        .putInt("CrashCount", 0)
                        .putInt("LastNotifiedCrashCount", 0)
                        .apply();
            }
        }
        finish();
    }

    private void setInputGrabState(boolean grab) {
        if (!grab) {
            cancelStylusInput();
            cancelMouseMiddleButtonFallback();
        }
        // Grab/ungrab the mouse cursor
        if (grab) {
            inputCaptureProvider.enableCapture();

            // Enabling capture may hide the cursor again, so
            // we will need to show it again.
            if (cursorVisible) {
                inputCaptureProvider.showCursor();
            }
        }
        else {
            inputCaptureProvider.disableCapture();
        }

        // Grab/ungrab system keyboard shortcuts
        setMetaKeyCaptureState(grab);

        grabbedInput = grab;
    }

    private final Runnable toggleGrab = new Runnable() {
        @Override
        public void run() {
            setInputGrabState(!grabbedInput);
        }
    };

    // Returns true if the key stroke was consumed
    private boolean handleSpecialKeys(int androidKeyCode, boolean down) {
        int modifierMask = 0;
        int nonModifierKeyCode = KeyEvent.KEYCODE_UNKNOWN;

        if (androidKeyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            androidKeyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_CTRL;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_SHIFT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_ALT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_META_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_META_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_META;
        }
        else {
            nonModifierKeyCode = androidKeyCode;
        }

        if (down) {
            this.modifierFlags |= modifierMask;
        }
        else {
            this.modifierFlags &= ~modifierMask;
        }

        // Handle the special combos on the key up
        if (waitingForAllModifiersUp || specialKeyCode != KeyEvent.KEYCODE_UNKNOWN) {
            if (specialKeyCode == androidKeyCode) {
                // If this is a key up for the special key itself, eat that because the host never saw the original key down
                return true;
            }
            else if (modifierFlags != 0) {
                // While we're waiting for modifiers to come up, eat all key downs and allow all key ups to pass
                return down;
            }
            else {
                // When all modifiers are up, perform the special action
                switch (specialKeyCode) {
                    // Toggle input grab
                    case KeyEvent.KEYCODE_Z:
                        Handler h = getWindow().getDecorView().getHandler();
                        if (h != null) {
                            h.postDelayed(toggleGrab, 250);
                        }
                        break;

                    // Quit
                    case KeyEvent.KEYCODE_Q:
                        finish();
                        break;

                    // Toggle cursor visibility
                    case KeyEvent.KEYCODE_C:
                        if (!grabbedInput) {
                            inputCaptureProvider.enableCapture();
                            grabbedInput = true;
                        }
                        cursorVisible = !cursorVisible;
                        if (cursorVisible) {
                            inputCaptureProvider.showCursor();
                        } else {
                            inputCaptureProvider.hideCursor();
                        }
                        break;

                    default:
                        break;
                }

                // Reset special key state
                specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                waitingForAllModifiersUp = false;
            }
        }
        // Check if Ctrl+Alt+Shift is down when a non-modifier key is pressed
        else if ((modifierFlags & (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT)) ==
                (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT) &&
                (down && nonModifierKeyCode != KeyEvent.KEYCODE_UNKNOWN)) {
            switch (androidKeyCode) {
                case KeyEvent.KEYCODE_Z:
                case KeyEvent.KEYCODE_Q:
                case KeyEvent.KEYCODE_C:
                    // Remember that a special key combo was activated, so we can consume all key
                    // events until the modifiers come up
                    specialKeyCode = androidKeyCode;
                    waitingForAllModifiersUp = true;
                    return true;

                default:
                    // This isn't a special combo that we consume on the client side
                    return false;
            }
        }

        // Not a special combo
        return false;
    }

    // We cannot simply use modifierFlags for all key event processing, because
    // some IMEs will not generate real key events for pressing Shift. Instead
    // they will simply send key events with isShiftPressed() returning true,
    // and we will need to send the modifier flag ourselves.
    private byte getModifierState(KeyEvent event) {
        // Start with the global modifier state to ensure we cover the case
        // detailed in https://github.com/moonlight-stream/moonlight-android/issues/840
        byte modifier = getModifierState();
        if (event.isShiftPressed()) {
            modifier |= KeyboardPacket.MODIFIER_SHIFT;
        }
        if (event.isCtrlPressed()) {
            modifier |= KeyboardPacket.MODIFIER_CTRL;
        }
        if (event.isAltPressed()) {
            modifier |= KeyboardPacket.MODIFIER_ALT;
        }
        if (event.isMetaPressed()) {
            modifier |= KeyboardPacket.MODIFIER_META;
        }
        return modifier;
    }

    private byte getModifierState() {
        return (byte) modifierFlags;
    }

    // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
    private void sendImeCommittedText(String text) {
        ImeAsciiInputExtension.KeyStroke[] keyStrokes = ImeAsciiInputExtension.mapText(text);
        if (keyStrokes == null || !dispatchImeAsciiKeyStrokes(keyStrokes)) {
            conn.sendUtf8Text(text);
        }
    }

    private String getPrintableAsciiImeKeyEventText(KeyEvent event) {
        if (event.getDeviceId() != KeyCharacterMap.VIRTUAL_KEYBOARD) {
            return null;
        }

        int unicodeCharacter = event.getUnicodeChar();
        if (!ImeAsciiInputExtension.isPrintableAscii(unicodeCharacter)) {
            return null;
        }

        return String.valueOf((char) unicodeCharacter);
    }

    private boolean dispatchImeAsciiKeyStrokes(ImeAsciiInputExtension.KeyStroke[] keyStrokes) {
        short[] keyMaps = new short[keyStrokes.length];
        for (int i = 0; i < keyStrokes.length; i++) {
            keyMaps[i] = keyboardTranslator.translate(keyStrokes[i].getAndroidKeyCode(), -1);
            if (keyMaps[i] == 0) {
                return false;
            }
        }

        for (int i = 0; i < keyStrokes.length; i++) {
            byte modifiers = (byte) ((getModifierState() & ~KeyboardPacket.MODIFIER_SHIFT)
                    | keyStrokes[i].getRequiredModifiers());
            conn.sendKeyboardInput(keyMaps[i], KeyboardPacket.KEY_DOWN, modifiers, (byte) 0);
            conn.sendKeyboardInput(keyMaps[i], KeyboardPacket.KEY_UP, modifiers, (byte) 0);
        }
        return true;
    }
    // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END

    private boolean isPhysicalKeyboardEscapeMenuEvent(KeyEvent event) {
        if (!prefConfig.keyboardEscOpensGameMenu || !connected
                || event.getKeyCode() != KeyEvent.KEYCODE_ESCAPE
                || getModifierState(event) != 0) {
            return false;
        }

        if (event.getDeviceId() == KeyCharacterMap.VIRTUAL_KEYBOARD) {
            return false;
        }

        InputDevice device = event.getDevice();
        if (device == null) {
            return false;
        }

        boolean keyboardSource = (event.getSource() & InputDevice.SOURCE_KEYBOARD)
                == InputDevice.SOURCE_KEYBOARD
                || (device.getSources() & InputDevice.SOURCE_KEYBOARD)
                == InputDevice.SOURCE_KEYBOARD;
        if (!keyboardSource) {
            return false;
        }

        return !ControllerHandler.isGameControllerDevice(device)
                || device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC;
    }

    void logKeyboardEscapeEvent(KeyEvent event, String route) {
        int keyCode = event.getKeyCode();
        int scanCode = event.getScanCode();
        if (streamSessionLogger == null || event.getRepeatCount() != 0
                || (keyCode != KeyEvent.KEYCODE_ESCAPE && keyCode != KeyEvent.KEYCODE_BACK
                && scanCode != 1)) {
            return;
        }
        InputDevice device = event.getDevice();
        int source = event.getSource();
        if (device == null || device.isVirtual() || source == InputDevice.SOURCE_MOUSE
                || source == InputDevice.SOURCE_MOUSE_RELATIVE
                || (!event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                && !device.supportsSource(InputDevice.SOURCE_KEYBOARD))) {
            return;
        }
        logSessionInfo("INPUT_ESC", "action=" + (event.getAction() == KeyEvent.ACTION_DOWN ? "down" : "up")
                + " route=" + route + " keyCode=" + KeyEvent.keyCodeToString(keyCode)
                + " scanCode=" + scanCode + " source=0x" + Integer.toHexString(source)
                + " vid=" + device.getVendorId() + " pid=" + device.getProductId()
                + " flags=0x" + Integer.toHexString(event.getFlags())
                + " modifiers=0x" + Integer.toHexString(event.getMetaState())
                + " inputGrabbed=" + grabbedInput + " escMenu=" + prefConfig.keyboardEscOpensGameMenu);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return handleKeyDown(event) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean handleKeyDown(KeyEvent event) {
        logKeyboardEscapeEvent(event, "received");
        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click. This event WILL repeat if
        // the right mouse button is held down, so we ignore those.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons) {
                conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        if (isPhysicalKeyboardEscapeMenuEvent(event)) {
            keyboardEscapeMenuPending = true;
            logKeyboardEscapeEvent(event, "game-menu");
            return true;
        }

        boolean handled = false;

        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonDown(event);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            // Let this method take duplicate key down events
            if (handleSpecialKeys(event.getKeyCode(), true)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
            // Some IMEs emit printable symbols as mapped key codes without their required Shift
            // state. For example, KEYCODE_PLUS otherwise takes the raw '=' mapping below.
            String imeAsciiText = getPrintableAsciiImeKeyEventText(event);
            if (imeAsciiText != null) {
                sendImeCommittedText(imeAsciiText);
                return true;
            }
            // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END

            // We'll send it as a raw key event if we have a key mapping, otherwise we'll send it
            // as UTF-8 text (if it's a printable character).
            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getDeviceId());
            if (translated == 0) {
                logKeyboardEscapeEvent(event, "unmapped");
                // Make sure it has a valid Unicode representation and it's not a dead character
                // (which we don't support). If those are true, we can send it as UTF-8 text.
                //
                // NB: We need to be sure this happens before the getRepeatCount() check because
                // UTF-8 events don't auto-repeat on the host side.
                int unicodeChar = event.getUnicodeChar();
                if ((unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0) {
                    // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
                    sendImeCommittedText(""+(char)unicodeChar);
                    // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END
                    return true;
                }

                return false;
            }

            // Eat repeat down events
            if (event.getRepeatCount() > 0) {
                return true;
            }

            conn.sendKeyboardInput(translated, KeyboardPacket.KEY_DOWN, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
            logKeyboardEscapeEvent(event, "host");
        } else {
            logKeyboardEscapeEvent(event, "controller");
        }

        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return handleKeyUp(event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean handleKeyUp(KeyEvent event) {
        logKeyboardEscapeEvent(event, "received");
        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons) {
                conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        if (event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE && keyboardEscapeMenuPending) {
            keyboardEscapeMenuPending = false;
            logKeyboardEscapeEvent(event, "game-menu");
            if (prefConfig.keyboardEscOpensGameMenu && connected) {
                runOnUiThread(this::showGameMenu);
            }
            return true;
        }

        boolean handled = false;
        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonUp(event);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            if (handleSpecialKeys(event.getKeyCode(), false)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
            // Key down was emitted as a complete normalized stroke by the ASCII extension.
            if (getPrintableAsciiImeKeyEventText(event) != null) {
                return true;
            }
            // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END

            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getDeviceId());
            if (translated == 0) {
                logKeyboardEscapeEvent(event, "unmapped");
                // If we sent this event as UTF-8 on key down, also report that it was handled
                // when we get the key up event for it.
                int unicodeChar = event.getUnicodeChar();
                return (unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0;
            }

            conn.sendKeyboardInput(translated, KeyboardPacket.KEY_UP, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
            logKeyboardEscapeEvent(event, "host");
        } else {
            logKeyboardEscapeEvent(event, "controller");
        }

        return true;
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
        return handleKeyMultiple(event) || super.onKeyMultiple(keyCode, repeatCount, event);
    }

    private boolean handleKeyMultiple(KeyEvent event) {
        // We can receive keys from a software keyboard that don't correspond to any existing
        // KEYCODE value. Android will give those to us as an ACTION_MULTIPLE KeyEvent.
        //
        // Despite the fact that the Android docs say this is unused since API level 29, these
        // events are still sent as of Android 13 for the above case.
        //
        // For other cases of ACTION_MULTIPLE, we will not report those as handled so hopefully
        // they will be passed to us again as regular singular key events.
        if (event.getKeyCode() != KeyEvent.KEYCODE_UNKNOWN || event.getCharacters() == null) {
            return false;
        }

        // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] BEGIN
        sendImeCommittedText(event.getCharacters());
        // EXTENSION DEVELOPMENT [EXT-IME-ASCII-INPUT] [MODIFIED] END
        return true;
    }

    private TouchContext getTouchContext(int actionIndex)
    {
        if (actionIndex < touchContextMap.length) {
            return touchContextMap[actionIndex];
        }
        else {
            return null;
        }
    }

    @Override
    public void toggleKeyboard() {
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.toggleKeyboard();
        }
    }

    public void showKeyboard() {
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.showKeyboard();
        }
    }

    private byte getLiTouchTypeFromEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                return MoonBridge.LI_TOUCH_EVENT_DOWN;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if ((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                    return MoonBridge.LI_TOUCH_EVENT_CANCEL;
                }
                else {
                    return MoonBridge.LI_TOUCH_EVENT_UP;
                }

            case MotionEvent.ACTION_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_MOVE;

            case MotionEvent.ACTION_CANCEL:
                // ACTION_CANCEL applies to *all* pointers in the gesture, so it maps to CANCEL_ALL
                // rather than CANCEL. For a single pointer cancellation, that's indicated via
                // FLAG_CANCELED on a ACTION_POINTER_UP.
                // https://developer.android.com/develop/ui/views/touch-and-input/gestures/multi
                return MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL;

            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_HOVER;

            case MotionEvent.ACTION_HOVER_EXIT:
                return MoonBridge.LI_TOUCH_EVENT_HOVER_LEAVE;

            case MotionEvent.ACTION_BUTTON_PRESS:
            case MotionEvent.ACTION_BUTTON_RELEASE:
                return MoonBridge.LI_TOUCH_EVENT_BUTTON_ONLY;

            default:
               return -1;
        }
    }

    //灵敏度保存到集合 适配多个手指
    private Map<String,SensitivityBean> sensitivityMap=new HashMap<>();

    //修改移动的触控灵敏度（通过修改移动的距离实现） 默认使用右半边屏幕的时候开启
    private float[] getStreamViewRelativeSensitivityXY(MotionEvent event,float normalizedX,float normalizedY,int pointerIndex){
        float[] normalized=new float[2];
        normalized[0]=normalizedX;
        normalized[1]=normalizedY;
        //记录按下的坐标
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN ||event.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN) {
            SensitivityBean bean=new SensitivityBean();
            bean.setStartDownX(normalizedX);
            sensitivityMap.put(String.valueOf(event.getPointerId(pointerIndex)),bean);
        }
        //抬起的时候，恢复初始化状态
        if (event.getActionMasked() == MotionEvent.ACTION_UP||event.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
            sensitivityMap.remove(String.valueOf(event.getPointerId(pointerIndex)));
        }
        //移动
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            SensitivityBean bean=sensitivityMap.get(String.valueOf(event.getPointerId(pointerIndex)));
            //不是全局模式 或者 按下时坐标 不在右边 则返回
            if(!prefConfig.touchSensitivityGlobal&&(bean==null||bean.getStartDownX()<streamView.getWidth()/2f)){
                return normalized;
            }
            float dx = 0;
            float dy = 0;
            if(bean.getLastAbsoluteX() !=-1){
                dx=normalizedX- bean.getLastAbsoluteX();
                dy=normalizedY- bean.getLastAbsoluteY();
                dx*=0.01f*prefConfig.touchSensitivityX;//灵敏度
                dy*=0.01f*prefConfig.touchSensitivityY;
                normalizedX= bean.getLastRelativelyX() +dx;
                normalizedY= bean.getLastRelativelyY() +dy;
            }
            if(prefConfig.touchSensitivityRotationAuto){
                int w = streamView.getWidth();
                int h = streamView.getHeight();
                if (normalizedX > w || normalizedX < 0 || normalizedY > h || normalizedY < 0) {
                    normalizedX -= dx;
                    normalizedY -= dy;
                    conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_UP, event.getPointerId(pointerIndex),
                            normalizedX / w, normalizedY / h,
                            0.5f, 0.5f, 0.5f, (short) 0);
                    conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_DOWN, event.getPointerId(pointerIndex),
                            0.5f, 0.5f,
                            0.5f, 0.5f, 0.5f, (short) 0);
                    normalizedX = w / 2f + dx;
                    normalizedY = h / 2f + dy;

                }
            }
            bean.setLastAbsoluteX(event.getX(pointerIndex));
            bean.setLastAbsoluteY(event.getY(pointerIndex));
            bean.setLastRelativelyX(normalizedX);
            bean.setLastRelativelyY(normalizedY);
            sensitivityMap.put(String.valueOf(event.getPointerId(pointerIndex)),bean);
        }
        normalized[0]=normalizedX;
        normalized[1]=normalizedY;
        return normalized;
    }


    private boolean mapPointThroughVideoZoom(View sourceView, float x, float y, PointF outPoint) {
        if (sourceView == null || sourceView == streamView || videoZoomController == null
                || !videoZoomController.hasVideoTransform()) {
            return false;
        }
        return videoZoomController.mapPointToNormalizedVideo(x, y, outPoint);
    }

    private boolean mapPointThroughVideoZoomToStreamPixels(View sourceView, float x, float y,
                                                            PointF outPoint) {
        if (!mapPointThroughVideoZoom(sourceView, x, y, outPoint)) {
            return false;
        }
        outPoint.set(outPoint.x * Math.max(streamView.getWidth(), 1),
                outPoint.y * Math.max(streamView.getHeight(), 1));
        return true;
    }

    private void getTouchContextCoordinates(View sourceView, float x, float y,
                                            float xOffset, float yOffset, PointF outPoint) {
        if (!prefConfig.touchscreenTrackpad
                && mapPointThroughVideoZoomToStreamPixels(sourceView, x, y, outPoint)) {
            return;
        }
        outPoint.set(x + xOffset, y + yOffset);
    }

    private float[] getStreamViewRelativeNormalizedXY(View view, MotionEvent event, int pointerIndex,boolean isTouch) {
        float normalizedX = event.getX(pointerIndex);
        float normalizedY = event.getY(pointerIndex);
        //开启自定义修改触控灵敏度 并且 数值不为100
        if(isTouch&&prefConfig.enableTouchSensitivity&&(prefConfig.touchSensitivityX !=100||prefConfig.touchSensitivityY!=100)){
            float[] normalized=getStreamViewRelativeSensitivityXY(event,normalizedX,normalizedY,pointerIndex);
            normalizedX=normalized[0];
            normalizedY=normalized[1];
        }
        if (mapPointThroughVideoZoom(view, normalizedX, normalizedY, videoZoomInputPoint)) {
            return new float[] { videoZoomInputPoint.x, videoZoomInputPoint.y };
        }
        // For the containing background view, we must subtract the origin
        // of the StreamView to get video-relative coordinates.
        if (view != streamView) {
            normalizedX -= streamView.getX();
            normalizedY -= streamView.getY();
        }

        normalizedX = Math.max(normalizedX, 0.0f);
        normalizedY = Math.max(normalizedY, 0.0f);

        normalizedX = Math.min(normalizedX, streamView.getWidth());
        normalizedY = Math.min(normalizedY, streamView.getHeight());

        normalizedX /= streamView.getWidth();
        normalizedY /= streamView.getHeight();

        return new float[] { normalizedX, normalizedY };
    }

    private static float normalizeValueInRange(float value, InputDevice.MotionRange range) {
        return (value - range.getMin()) / range.getRange();
    }

    private static float getPressureOrDistance(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                // Hover events report distance
                if (dev != null) {
                    InputDevice.MotionRange distanceRange = dev.getMotionRange(MotionEvent.AXIS_DISTANCE, event.getSource());
                    if (distanceRange != null) {
                        return normalizeValueInRange(event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex), distanceRange);
                    }
                }
                return 0.0f;

            default:
                // Other events report pressure
                return event.getPressure(pointerIndex);
        }
    }

    private static short getRotationDegrees(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) != null) {
                short rotationDegrees = (short) Math.toDegrees(event.getOrientation(pointerIndex));
                if (rotationDegrees < 0) {
                    rotationDegrees += 360;
                }
                return rotationDegrees;
            }
        }
        return MoonBridge.LI_ROT_UNKNOWN;
    }

    private static float[] polarToCartesian(float r, float theta) {
        return new float[] { (float)(r * Math.cos(theta)), (float)(r * Math.sin(theta)) };
    }

    private static float cartesianToR(float[] point) {
        return (float)Math.sqrt(Math.pow(point[0], 2) + Math.pow(point[1], 2));
    }

    private float[] getStreamViewNormalizedContactArea(MotionEvent event, int pointerIndex) {
        float orientation;

        // If the orientation is unknown, we'll just assume it's at a 45 degree angle and scale it by
        // X and Y scaling factors evenly.
        if (event.getDevice() == null || event.getDevice().getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) == null) {
            orientation = (float)(Math.PI / 4);
        }
        else {
            orientation = event.getOrientation(pointerIndex);
        }

        float contactAreaMajor, contactAreaMinor;
        switch (event.getActionMasked()) {
            // Hover events report the tool size
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                contactAreaMajor = event.getToolMajor(pointerIndex);
                contactAreaMinor = event.getToolMinor(pointerIndex);
                break;

            // Other events report contact area
            default:
                contactAreaMajor = event.getTouchMajor(pointerIndex);
                contactAreaMinor = event.getTouchMinor(pointerIndex);
                break;
        }

        // The contact area major axis is parallel to the orientation, so we simply convert
        // polar to cartesian coordinates using the orientation as theta.
        float[] contactAreaMajorCartesian = polarToCartesian(contactAreaMajor, orientation);

        // The contact area minor axis is perpendicular to the contact area major axis (and thus
        // the orientation), so rotate the orientation angle by 90 degrees.
        float[] contactAreaMinorCartesian = polarToCartesian(contactAreaMinor, (float)(orientation + (Math.PI / 2)));

        // 获取视图的缩放因子
        float scaleX = streamView.getScaleX();
        float scaleY = streamView.getScaleY();

        // Normalize the contact area to the stream view size
        contactAreaMajorCartesian[0] = Math.min(Math.abs(contactAreaMajorCartesian[0]) / scaleX, streamView.getWidth()) / streamView.getWidth();
        contactAreaMinorCartesian[0] = Math.min(Math.abs(contactAreaMinorCartesian[0]) /scaleX, streamView.getWidth()) / streamView.getWidth();
        contactAreaMajorCartesian[1] = Math.min(Math.abs(contactAreaMajorCartesian[1]) /scaleY, streamView.getHeight()) / streamView.getHeight();
        contactAreaMinorCartesian[1] = Math.min(Math.abs(contactAreaMinorCartesian[1]) /scaleY, streamView.getHeight()) / streamView.getHeight();

        // Convert the normalized values back into polar coordinates
        return new float[] { cartesianToR(contactAreaMajorCartesian), cartesianToR(contactAreaMinorCartesian) };
    }



    private boolean sendPenEventForPointer(View view, MotionEvent event, byte eventType, byte toolType, int pointerIndex) {
        byte penButtons = 0;
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_PRIMARY;
        }
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_SECONDARY;
        }

        byte tiltDegrees = MoonBridge.LI_TILT_UNKNOWN;
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_TILT, event.getSource()) != null) {
                tiltDegrees = (byte)Math.toDegrees(event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex));
            }
        }

        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex,false);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendPenEvent(eventType, toolType, penButtons,
                normalizedCoords[0], normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex), tiltDegrees) != MoonBridge.LI_ERR_UNSUPPORTED;
    }

    private static byte convertToolTypeToStylusToolType(MotionEvent event, int pointerIndex) {
        switch (event.getToolType(pointerIndex)) {
            case MotionEvent.TOOL_TYPE_ERASER:
                return MoonBridge.LI_TOOL_TYPE_ERASER;
            case MotionEvent.TOOL_TYPE_STYLUS:
                return MoonBridge.LI_TOOL_TYPE_PEN;
            default:
                return MoonBridge.LI_TOOL_TYPE_UNKNOWN;
        }
    }

    private final StylusInputRouter stylusRouter = new StylusInputRouter();
    private TouchContext stylusTouchContext;
    private int currentMouseMode;
    private int stylusMouseButtons;
    private int stylusTipButton;
    private int stylusPointerId;
    private float stylusX, stylusY;

    public void setStylusMode(int mode) {
        cancelStylusInput();
        prefConfig.stylusMode = StylusInputRouter.normalizeMode(mode);
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(PreferenceConfiguration.STYLUS_MODE_PREF_STRING, prefConfig.stylusMode).apply();
    }

    public void setTouchpadRotation(int rotation) {
        prefConfig.touchpadRotation = TouchpadRotation.normalize(rotation);
        externalTouchpadScrollRemainderX = 0f;
        externalTouchpadScrollRemainderY = 0f;
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(PreferenceConfiguration.TOUCHPAD_ROTATION_PREF, prefConfig.touchpadRotation).apply();
    }

    public void setMouseRotation(int rotation) {
        prefConfig.mouseRotation = TouchpadRotation.normalize(rotation);
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(PreferenceConfiguration.MOUSE_ROTATION_PREF, prefConfig.mouseRotation).apply();
    }

    private void cancelStylusInput() {
        if (conn != null) {
            stylusRouter.cancel((transport, action) -> sendStylusTransport(transport, action, null, null, 0));
        }
        if (stylusTouchContext != null) {
            stylusTouchContext.cancelTouch();
            stylusTouchContext = null;
        }
    }

    private StylusInputRouter.TouchMode stylusFollowMode() {
        if (disableMouseModel) return StylusInputRouter.TouchMode.DISABLED;
        if (prefConfig.touchscreenTrackpad) return StylusInputRouter.TouchMode.TRACKPAD;
        return prefConfig.enableMultiTouchScreen ? StylusInputRouter.TouchMode.MULTITOUCH
                : StylusInputRouter.TouchMode.ABSOLUTE;
    }

    private byte stylusEventType(StylusInputRouter.Action action) {
        switch (action) {
            case DOWN: return MoonBridge.LI_TOUCH_EVENT_DOWN;
            case UP: return MoonBridge.LI_TOUCH_EVENT_UP;
            case CANCEL: return MoonBridge.LI_TOUCH_EVENT_CANCEL;
            case HOVER: return MoonBridge.LI_TOUCH_EVENT_HOVER;
            case LEAVE: return MoonBridge.LI_TOUCH_EVENT_HOVER_LEAVE;
            case BUTTON: return MoonBridge.LI_TOUCH_EVENT_BUTTON_ONLY;
            default: return MoonBridge.LI_TOUCH_EVENT_MOVE;
        }
    }

    private void setStylusMouseButtons(int buttons) {
        int changed = stylusMouseButtons ^ buttons;
        byte[] ids = {MouseButtonPacket.BUTTON_LEFT, MouseButtonPacket.BUTTON_RIGHT, MouseButtonPacket.BUTTON_MIDDLE};
        for (int i = 0; i < ids.length; i++) {
            if ((changed & (1 << i)) != 0) {
                if ((buttons & (1 << i)) != 0) conn.sendMouseButtonDown(ids[i]);
                else conn.sendMouseButtonUp(ids[i]);
            }
        }
        stylusMouseButtons = buttons;
    }

    private boolean sendStylusTransport(StylusInputRouter.Transport transport, StylusInputRouter.Action action,
                                        View view, MotionEvent event, int index) {
        byte type = stylusEventType(action);
        if (transport == StylusInputRouter.Transport.PEN) {
            if (action == StylusInputRouter.Action.CANCEL || action == StylusInputRouter.Action.LEAVE) {
                return conn.sendPenEvent(action == StylusInputRouter.Action.CANCEL
                                ? MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL : type,
                        MoonBridge.LI_TOOL_TYPE_PEN, (byte) 0, stylusX, stylusY, 0, 0, 0,
                        MoonBridge.LI_ROT_UNKNOWN, MoonBridge.LI_TILT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
            }
            return sendPenEventForPointer(view, event, type, convertToolTypeToStylusToolType(event, index), index);
        }
        if (transport == StylusInputRouter.Transport.TOUCH_SCREEN) {
            if (event != null && action != StylusInputRouter.Action.CANCEL) {
                float[] xy = getStreamViewRelativeNormalizedXY(view, event, index, true);
                stylusX = xy[0];
                stylusY = xy[1];
            }
            return conn.sendTouchEvent(type, stylusPointerId, stylusX, stylusY,
                    event == null ? 0 : getPressureOrDistance(event, index), 0, 0,
                    MoonBridge.LI_ROT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
        }
        if (transport == StylusInputRouter.Transport.MOUSE) {
            if (action == StylusInputRouter.Action.CANCEL || action == StylusInputRouter.Action.LEAVE) {
                stylusTipButton = 0;
                setStylusMouseButtons(0);
                return true;
            }
            conn.sendMousePosition((short) (stylusX * 32767), (short) (stylusY * 32767),
                    (short) 32767, (short) 32767);
            if (action == StylusInputRouter.Action.DOWN) {
                stylusTipButton = event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER ? 2 : 1;
            }
            if (action == StylusInputRouter.Action.UP) stylusTipButton = 0;
            int buttons = stylusTipButton;
            if (action == StylusInputRouter.Action.UP) buttons = 0;
            else {
                if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) buttons |= 2;
                if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) buttons |= 4;
            }
            setStylusMouseButtons(buttons);
            return true;
        }
        if (action == StylusInputRouter.Action.CANCEL) {
            if (stylusTouchContext != null) stylusTouchContext.cancelTouch();
            stylusTouchContext = null;
            return true;
        }
        if (action == StylusInputRouter.Action.DOWN && stylusTouchContext == null) {
            if (prefConfig.touchscreenTrackpad) {
                stylusTouchContext = currentMouseMode == 5 || currentMouseMode == 6
                        ? new RelativeTouchSwitchContext(conn, 0, REFERENCE_HORIZ_RES, REFERENCE_VERT_RES,
                                streamView, prefConfig, currentMouseMode == 6)
                        : new RelativeTouchContext(conn, 0, REFERENCE_HORIZ_RES, REFERENCE_VERT_RES, streamView, prefConfig);
            } else {
                stylusTouchContext = currentMouseMode == 4 ? new AbsoluteTouchSwitchContext(conn, 0, streamView)
                        : new AbsoluteTouchContext(conn, 0, streamView);
            }
        }
        if (stylusTouchContext != null && event != null) {
            int x = prefConfig.touchscreenTrackpad ? (int) event.getX(index) : (int) (stylusX * streamView.getWidth());
            int y = prefConfig.touchscreenTrackpad ? (int) event.getY(index) : (int) (stylusY * streamView.getHeight());
            if (action == StylusInputRouter.Action.DOWN) {
                stylusTouchContext.setPointerCount(1);
                stylusTouchContext.touchDownEvent(x, y, event.getEventTime(), true);
            } else if (action == StylusInputRouter.Action.MOVE) {
                stylusTouchContext.touchMoveEvent(x, y, event.getEventTime());
            } else if (action == StylusInputRouter.Action.UP) {
                stylusTouchContext.touchUpEvent(x, y, event.getEventTime());
            }
        }
        return true;
    }

    // MotionEvent.split() is hidden from the public Android SDK.
    private static MotionEvent copyMotionPointers(MotionEvent event, int idBits) {
        int count = Integer.bitCount(idBits);
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        int actionIndex = -1;
        for (int i = 0, j = 0; i < event.getPointerCount(); i++) {
            if ((idBits & (1 << event.getPointerId(i))) == 0) continue;
            properties[j] = new MotionEvent.PointerProperties();
            coords[j] = new MotionEvent.PointerCoords();
            event.getPointerProperties(i, properties[j]);
            event.getPointerCoords(i, coords[j]);
            if (i == event.getActionIndex()) actionIndex = j;
            j++;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) {
            if (actionIndex < 0) action = MotionEvent.ACTION_MOVE;
            else if (count == 1) action = action == MotionEvent.ACTION_POINTER_DOWN
                    ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP;
            else action |= actionIndex << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        }
        return MotionEvent.obtain(event.getDownTime(), event.getEventTime(), action, count, properties, coords,
                event.getMetaState(), event.getButtonState(), event.getXPrecision(), event.getYPrecision(),
                event.getDeviceId(), event.getEdgeFlags(), event.getSource(), event.getFlags());
    }

    private boolean handleStylusMotion(View view, MotionEvent event) {
        int remainingBits = 0;
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (convertToolTypeToStylusToolType(event, i) == MoonBridge.LI_TOOL_TYPE_UNKNOWN) {
                remainingBits |= 1 << event.getPointerId(i);
                continue;
            }
            if (view == null || conn == null || !hasWindowFocus()
                    || !inputCaptureProvider.isCapturingActive()) {
                cancelStylusInput();
                continue;
            }
            int masked = event.getActionMasked();
            if (masked != MotionEvent.ACTION_MOVE && masked != MotionEvent.ACTION_CANCEL
                    && i != event.getActionIndex()) continue;
            StylusInputRouter.Action action;
            switch (masked) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: action = StylusInputRouter.Action.DOWN; break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    action = (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0
                            ? StylusInputRouter.Action.CANCEL : StylusInputRouter.Action.UP; break;
                case MotionEvent.ACTION_MOVE: action = StylusInputRouter.Action.MOVE; break;
                case MotionEvent.ACTION_CANCEL: action = StylusInputRouter.Action.CANCEL; break;
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_MOVE: action = StylusInputRouter.Action.HOVER; break;
                case MotionEvent.ACTION_HOVER_EXIT: action = StylusInputRouter.Action.LEAVE; break;
                case MotionEvent.ACTION_BUTTON_PRESS:
                case MotionEvent.ACTION_BUTTON_RELEASE: action = StylusInputRouter.Action.BUTTON; break;
                default: continue;
            }
            float[] xy = getStreamViewRelativeNormalizedXY(view, event, i, false);
            stylusX = xy[0];
            stylusY = xy[1];
            stylusPointerId = event.getPointerId(i);
            final int index = i;
            stylusRouter.handle(action, prefConfig.stylusMode, stylusFollowMode(),
                    (transport, routedAction) -> sendStylusTransport(transport, routedAction, view, event, index));
        }
        if (remainingBits != 0) {
            MotionEvent remaining = copyMotionPointers(event, remainingBits);
            try { handleMotionEventWithoutStylus(view, remaining); }
            finally { remaining.recycle(); }
        }
        return true;
    }

    private boolean sendTouchEventForPointer(View view, MotionEvent event, byte eventType, int pointerIndex) {
        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex,true);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendTouchEvent(eventType, event.getPointerId(pointerIndex),
                normalizedCoords[0], normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex)) != MoonBridge.LI_ERR_UNSUPPORTED;
    }

    private boolean trySendTouchEvent(View view, MotionEvent event) {
        byte eventType = getLiTouchTypeFromEvent(event);
        if (eventType < 0) {
            return false;
        }

        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // Move events may impact all active pointers
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (!sendTouchEventForPointer(view, event, eventType, i)) {
                    return false;
                }
            }
            return true;
        }
        else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // Cancel impacts all active pointers
            return conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0,
                    0, 0, 0, 0, 0,
                    MoonBridge.LI_ROT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
        }
        else {
            // Up, Down, and Hover events are specific to the action index
            return sendTouchEventForPointer(view, event, eventType, event.getActionIndex());
        }
    }

    // Returns true if the event was consumed
    // NB: View is only present if called from a view callback
    private boolean handleMotionEvent(View view, MotionEvent event) {
        if (grabbedInput && isStylusMotionEvent(event)) return handleStylusMotion(view, event);
        return handleMotionEventWithoutStylus(view, event);
    }

    private void cancelMouseMiddleButtonFallback() {
        if (mouseMiddleButtonState.clearFallback()) {
            lastButtonState &= ~MotionEvent.BUTTON_TERTIARY;
            if (connected && (lastButtonState & MotionEvent.BUTTON_STYLUS_SECONDARY) == 0) {
                conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_MIDDLE);
            }
        }
    }

    private boolean handleMotionEventWithoutStylus(View view, MotionEvent event) {
        // Pass through mouse/touch/joystick input if we're not grabbing
        if (!grabbedInput) {
            return false;
        }
        int eventSource = event.getSource();
        int deviceSources = event.getDevice() != null ? event.getDevice().getSources() : 0;
        if ((eventSource & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) {
            if (controllerHandler.handleMotionEvent(event)) {
                return true;
            }
        }
        else if ((deviceSources & InputDevice.SOURCE_CLASS_JOYSTICK) != 0 && controllerHandler.tryHandleTouchpadEvent(event)) {
            return true;
        }
        else if ((eventSource & InputDevice.SOURCE_CLASS_POINTER) != 0 ||
                 (eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 ||
                 eventSource == InputDevice.SOURCE_MOUSE_RELATIVE)
        {
            // This case is for mice and non-finger touch devices
            if (eventSource == InputDevice.SOURCE_MOUSE ||
                    (eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 || // SOURCE_TOUCHPAD
                    eventSource == InputDevice.SOURCE_MOUSE_RELATIVE ||
                    (event.getPointerCount() >= 1 &&
                            (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE ||
                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER)) ||
                    eventSource == 12290) // 12290 = Samsung DeX mode desktop mouse
            {
                // Ignore mouse input if we're not capturing from our input source
                if (!inputCaptureProvider.isCapturingActive()) {
                    // We return true here because otherwise the events may end up causing
                    // Android to synthesize d-pad events.
                    return true;
                }

                int action = event.getActionMasked();
                int actionButton = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        && (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE)
                        ? event.getActionButton() : 0;
                int buttonState = event.getButtonState();

                // The DeX touchpad on the Fold 4 sends proper right click events using BUTTON_SECONDARY,
                // but doesn't send BUTTON_PRIMARY for a regular click. Instead it sends ACTION_DOWN/UP,
                // so we need to fix that up to look like a sane input event to process it correctly.
                if (eventSource == 12290) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        buttonState |= MotionEvent.BUTTON_PRIMARY;
                    }
                    else if (event.getAction() == MotionEvent.ACTION_UP) {
                        buttonState &= ~MotionEvent.BUTTON_PRIMARY;
                    }
                    else {
                        // We may be faking the primary button down from a previous event,
                        // so be sure to add that bit back into the button state.
                        buttonState |= (lastButtonState & MotionEvent.BUTTON_PRIMARY);
                    }
                }

                // Some external touchpads report a 2-finger tap as a primary action button press
                // while keeping the pointer source as SOURCE_TOUCHPAD. Promote that gesture to
                // a secondary click so it behaves like a desktop touchpad right-click.
                if (eventSource == InputDevice.SOURCE_TOUCHPAD &&
                        event.getPointerCount() == 2 &&
                        actionButton == MotionEvent.BUTTON_PRIMARY) {
                    if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS) {
                        buttonState |= MotionEvent.BUTTON_SECONDARY;
                    }
                    else if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_RELEASE) {
                        buttonState &= ~MotionEvent.BUTTON_SECONDARY;
                    }

                    // Keep any previously faked primary state, but don't let this gesture look
                    // like a left click in addition to the synthesized right click.
                    buttonState &= ~MotionEvent.BUTTON_PRIMARY;
                    buttonState |= (lastButtonState & MotionEvent.BUTTON_PRIMARY);
                }

                buttonState = mouseMiddleButtonState.normalize(event.getDeviceId(), action,
                        actionButton, buttonState);
                int changedButtons = buttonState ^ lastButtonState;

                // Always update the position before sending any button events. If we're
                // dealing with a stylus without hover support, our position might be
                // significantly different than before.
                boolean mouseSource = eventSource == InputDevice.SOURCE_MOUSE ||
                        eventSource == InputDevice.SOURCE_MOUSE_RELATIVE;
                int mouseRotation = mouseSource ? prefConfig.mouseRotation : 0;
                if (inputCaptureProvider.eventHasRelativeMouseAxes(event)) {
                    // Send the deltas straight from the motion event
                    float rawDeltaX = inputCaptureProvider.getRelativeAxisX(event);
                    float rawDeltaY = inputCaptureProvider.getRelativeAxisY(event);
                    int rotation = eventSource == InputDevice.SOURCE_TOUCHPAD
                            ? prefConfig.touchpadRotation : mouseRotation;
                    if (rotation != 0) {
                        float originalX = rawDeltaX;
                        rawDeltaX = TouchpadRotation.x(originalX, rawDeltaY, rotation);
                        rawDeltaY = TouchpadRotation.y(originalX, rawDeltaY, rotation);
                    }
                    short deltaX = (short)(rawDeltaX * prefConfig.externalTouchPadSensitityX * 0.01f);
                    short deltaY = (short)(rawDeltaY * prefConfig.externalTouchPadSensitityY * 0.01f);

                    if (deltaX != 0 || deltaY != 0) {
                        boolean isTwoFingerTouchpadScroll =
                                eventSource == InputDevice.SOURCE_TOUCHPAD &&
                                        event.getPointerCount() == 2 &&
                                        event.getActionMasked() == MotionEvent.ACTION_MOVE;

                        if (isTwoFingerTouchpadScroll) {
                            float scrollFactor = prefConfig.externalTouchPadScrollAmount * EXTERNAL_TOUCHPAD_SCROLL_FACTOR;
                            externalTouchpadScrollRemainderX += -rawDeltaX * scrollFactor;
                            externalTouchpadScrollRemainderY += -rawDeltaY * scrollFactor;

                            short hScroll = 0;
                            short vScroll = 0;

                            if (Math.abs(externalTouchpadScrollRemainderX) >= 1f) {
                                hScroll = (short) externalTouchpadScrollRemainderX;
                                externalTouchpadScrollRemainderX -= hScroll;
                            }
                            if (Math.abs(externalTouchpadScrollRemainderY) >= 1f) {
                                vScroll = (short) externalTouchpadScrollRemainderY;
                                externalTouchpadScrollRemainderY -= vScroll;
                            }

                            if (vScroll != 0) {
                                conn.sendMouseHighResScroll(vScroll);
                            }
                            if (hScroll != 0) {
                                conn.sendMouseHighResHScroll(hScroll);
                            }
                        }
                        else {
                            externalTouchpadScrollRemainderX = 0f;
                            externalTouchpadScrollRemainderY = 0f;

                            if (prefConfig.absoluteMouseMode) {
                                // NB: view may be null, but we can unconditionally use streamView because we don't need to adjust
                                // relative axis deltas for the position of the streamView within the parent's coordinate system.
                                conn.sendMouseMoveAsMousePosition(deltaX, deltaY, (short)streamView.getWidth(), (short)streamView.getHeight());
                            }
                            else {
                                conn.sendMouseMove(deltaX, deltaY);
                            }
                        }
                    }
                }
                else if ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0) {
                    // If this input device is not associated with the view itself (like a trackpad),
                    // we'll convert the device-specific coordinates to use to send the cursor position.
                    // This really isn't ideal but it's probably better than nothing.
                    //
                    // Trackpad on newer versions of Android (Oreo and later) should be caught by the
                    // relative axes case above. If we get here, we're on an older version that doesn't
                    // support pointer capture.
                    InputDevice device = event.getDevice();
                    if (device != null) {
                        InputDevice.MotionRange xRange = device.getMotionRange(MotionEvent.AXIS_X, eventSource);
                        InputDevice.MotionRange yRange = device.getMotionRange(MotionEvent.AXIS_Y, eventSource);

                        // All touchpads coordinate planes should start at (0, 0)
                        if (xRange != null && yRange != null && xRange.getMin() == 0 && yRange.getMin() == 0) {
                            int xMax = (int)xRange.getMax();
                            int yMax = (int)yRange.getMax();

                            // Touchpads must be smaller than (65535, 65535)
                            if (xMax <= Short.MAX_VALUE && yMax <= Short.MAX_VALUE) {
                                conn.sendMousePosition((short)event.getX(), (short)event.getY(),
                                                       (short)xMax, (short)yMax);
                            }
                        }
                    }
                }
                else if (view != null) {
                    // Otherwise send absolute position based on the view for SOURCE_CLASS_POINTER
                    updateMousePosition(view, event, mouseRotation);
                }

                if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
                    // Send the vertical scroll packet
                    conn.sendMouseHighResScroll((short)(event.getAxisValue(MotionEvent.AXIS_VSCROLL) * 120));
                    conn.sendMouseHighResHScroll((short)(event.getAxisValue(MotionEvent.AXIS_HSCROLL) * 120));
                }

                if (eventSource == InputDevice.SOURCE_TOUCHPAD &&
                        event.getActionMasked() != MotionEvent.ACTION_MOVE) {
                    externalTouchpadScrollRemainderX = 0f;
                    externalTouchpadScrollRemainderY = 0f;
                }

                if ((changedButtons & MotionEvent.BUTTON_PRIMARY) != 0) {
                    if ((buttonState & MotionEvent.BUTTON_PRIMARY) != 0) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                    }
                }

                // Mouse secondary or stylus primary is right click (stylus down is left click)
                if ((changedButtons & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                    if ((buttonState & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
                    }
                }

                // Mouse tertiary or stylus secondary is middle click
                int middleButtonMask = MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY;
                boolean middlePressed = (buttonState & middleButtonMask) != 0;
                if (middlePressed != ((lastButtonState & middleButtonMask) != 0)) {
                    if (middlePressed) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_MIDDLE);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_MIDDLE);
                    }
                }

                if (prefConfig.mouseNavButtons) {
                    if ((changedButtons & MotionEvent.BUTTON_BACK) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_BACK) != 0) {
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_X1);
                        }
                        else {
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_X1);
                        }
                    }

                    if ((changedButtons & MotionEvent.BUTTON_FORWARD) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_FORWARD) != 0) {
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_X2);
                        }
                        else {
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_X2);
                        }
                    }
                }

                // Handle stylus presses
                if (event.getPointerCount() == 1 && event.getActionIndex() == 0) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Stylus is left click
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Eraser is right click
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
                        }
                    }
                    else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Stylus is left click
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Eraser is right click
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
                        }
                    }
                }

                lastButtonState = buttonState;
            }
            // This case is for fingers
            else
            {
                if (virtualController != null &&
                        (virtualController.getControllerMode() == KeyBoardController.ControllerMode.MoveButtons ||
                         virtualController.getControllerMode() == KeyBoardController.ControllerMode.ResizeButtons||
                         virtualController.getControllerMode() == KeyBoardController.ControllerMode.DisableEnableButtons)) {
                    // Ignore presses when the virtual controller is being configured
                    return true;
                }

                if (keyBoardController != null &&
                        (keyBoardController.getControllerMode() == KeyBoardController.ControllerMode.MoveButtons ||
                                keyBoardController.getControllerMode() == KeyBoardController.ControllerMode.ResizeButtons||
                                keyBoardController.getControllerMode() == KeyBoardController.ControllerMode.DisableEnableButtons)) {
                    // Ignore presses when the virtual controller is being configured
                    return true;
                }
                //禁用鼠标
                if(disableMouseModel){
                    return true;
                }

                // If this is the parent view, we'll offset our coordinates to appear as if they
                // are relative to the StreamView like our StreamView touch events are.
                float xOffset, yOffset;
                if (view != streamView && !prefConfig.touchscreenTrackpad) {
                    xOffset = -streamView.getX();
                    yOffset = -streamView.getY();
                }
                else {
                    xOffset = 0.f;
                    yOffset = 0.f;
                }

                //五指打开输入法
                if(prefConfig.quickSoftKeyboardFingers>0){
                    switch (event.getActionMasked()){
                        case MotionEvent.ACTION_POINTER_DOWN:
                            if(event.getPointerCount() == prefConfig.quickSoftKeyboardFingers){
                                threeFingerDownTime = event.getEventTime();
                                // Cancel the first and second touches to avoid
                                // erroneous events
                                for (TouchContext aTouchContext : touchContextMap) {
                                    aTouchContext.cancelTouch();
                                }
                                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
                                if (multiGestureTouchpadController != null) {
                                    multiGestureTouchpadController.cancelUntilNextGesture();
                                }
                                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
                                return true;
                            }
                            break;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_POINTER_UP:
                            if (event.getPointerCount() == 1 &&
                                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (event.getFlags() & MotionEvent.FLAG_CANCELED) == 0)) {
                                // All fingers up
                                if (event.getEventTime() - threeFingerDownTime < THREE_FINGER_TAP_THRESHOLD) {
                                    // This is a 3 finger tap to bring up the keyboard
                                    conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0,
                                            0, 0, 0, 0, 0,
                                            MoonBridge.LI_ROT_UNKNOWN);
                                    toggleKeyboard();
                                    return true;
                                }
                            }
                    }
                }

                // TODO: Re-enable native touch when have a better solution for handling
                // cancelled touches from Android gestures and 3 finger taps to activate the software keyboard.
                if(prefConfig.enableMultiTouchScreen){
                    if (!prefConfig.touchscreenTrackpad && trySendTouchEvent(view, event)) {
                        // If this host supports touch events and absolute touch is enabled,
                        // send it directly as a touch event.
                        return true;
                    }
                }

                int actionIndex = event.getActionIndex();

                getTouchContextCoordinates(view, event.getX(actionIndex), event.getY(actionIndex),
                        xOffset, yOffset, videoZoomInputPoint);
                int eventX = (int) videoZoomInputPoint.x;
                int eventY = (int) videoZoomInputPoint.y;

                // Special handling for 3 finger gesture
                if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN &&
                        event.getPointerCount() == 3) {
                    // Three fingers down
                    threeFingerDownTime = event.getEventTime();

                    // Cancel the first and second touches to avoid
                    // erroneous events
                    for (TouchContext aTouchContext : touchContextMap) {
                        aTouchContext.cancelTouch();
                    }

                    // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
                    if (multiGestureTouchpadController != null) {
                        multiGestureTouchpadController.cancelUntilNextGesture();
                    }
                    // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END

                    return true;
                }

                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
                // This mode needs the complete MotionEvent to classify scroll and pinch before
                // the legacy path splits it into independent per-pointer contexts.
                if (multiGestureTouchpadController != null
                        && multiGestureTouchpadController.onTouchEvent(view, event)) {
                    return true;
                }
                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END

                TouchContext context = getTouchContext(actionIndex);
                if (context == null) {
                    return false;
                }

                switch (event.getActionMasked())
                {
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_DOWN:
                    for (TouchContext touchContext : touchContextMap) {
                        touchContext.setPointerCount(event.getPointerCount());
                    }
                    context.touchDownEvent(eventX, eventY, event.getEventTime(), true);
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                    //是触控板模式 三点呼出软键盘
                    if(prefConfig.touchscreenTrackpad){
                        if (event.getPointerCount() == 1 &&
                                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (event.getFlags() & MotionEvent.FLAG_CANCELED) == 0)) {
                            // All fingers up
                            if (event.getEventTime() - threeFingerDownTime < THREE_FINGER_TAP_THRESHOLD) {
                                // This is a 3 finger tap to bring up the keyboard
                                toggleKeyboard();
                                return true;
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                        context.cancelTouch();
                    }
                    else {
                        context.touchUpEvent(eventX, eventY, event.getEventTime());
                    }

                    for (TouchContext touchContext : touchContextMap) {
                        touchContext.setPointerCount(event.getPointerCount() - 1);
                    }
                    if (actionIndex == 0 && event.getPointerCount() > 1 && !context.isCancelled()) {
                        // The original secondary touch now becomes primary
                        getTouchContextCoordinates(view, event.getX(1), event.getY(1),
                                xOffset, yOffset, videoZoomInputPoint);
                        context.touchDownEvent(
                                (int) videoZoomInputPoint.x,
                                (int) videoZoomInputPoint.y,
                                event.getEventTime(), false);
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    // ACTION_MOVE is special because it always has actionIndex == 0
                    // We'll call the move handlers for all indexes manually

                    // First process the historical events
                    for (int i = 0; i < event.getHistorySize(); i++) {
                        for (TouchContext aTouchContextMap : touchContextMap) {
                            if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                            {
                                getTouchContextCoordinates(view,
                                        event.getHistoricalX(aTouchContextMap.getActionIndex(), i),
                                        event.getHistoricalY(aTouchContextMap.getActionIndex(), i),
                                        xOffset, yOffset, videoZoomInputPoint);
                                aTouchContextMap.touchMoveEvent(
                                        (int) videoZoomInputPoint.x,
                                        (int) videoZoomInputPoint.y,
                                        event.getHistoricalEventTime(i));
                            }
                        }
                    }

                    // Now process the current values
                    for (TouchContext aTouchContextMap : touchContextMap) {
                        if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                        {
                            getTouchContextCoordinates(view,
                                    event.getX(aTouchContextMap.getActionIndex()),
                                    event.getY(aTouchContextMap.getActionIndex()),
                                    xOffset, yOffset, videoZoomInputPoint);
                            aTouchContextMap.touchMoveEvent(
                                    (int) videoZoomInputPoint.x,
                                    (int) videoZoomInputPoint.y,
                                    event.getEventTime());
                        }
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    for (TouchContext aTouchContext : touchContextMap) {
                        aTouchContext.cancelTouch();
                        aTouchContext.setPointerCount(0);
                    }
                    break;
                default:
                    return false;
                }
            }

            // Handled a known source
            return true;
        }

        // Unknown class
        return false;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        return handleMotionEvent(null, event) || super.onGenericMotionEvent(event);

    }

    private void updateMousePosition(View touchedView, MotionEvent event, int rotation) {
        // X and Y are already relative to the provided view object
        float eventX, eventY;

        if (mapPointThroughVideoZoomToStreamPixels(touchedView, event.getX(0), event.getY(0),
                videoZoomInputPoint)) {
            eventX = videoZoomInputPoint.x;
            eventY = videoZoomInputPoint.y;
        }
        // For our StreamView itself, we can use the coordinates unmodified.
        else if (touchedView == streamView) {
            eventX = event.getX(0);
            eventY = event.getY(0);
        }
        else {
            // For the containing background view, we must subtract the origin
            // of the StreamView to get video-relative coordinates.
            eventX = event.getX(0) - streamView.getX();
            eventY = event.getY(0) - streamView.getY();
        }

        if (event.getPointerCount() == 1 && event.getActionIndex() == 0 &&
                (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER ||
                event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS))
        {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_EXIT:
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (event.getEventTime() - lastAbsTouchUpTime <= STYLUS_UP_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchUpX, 2) + Math.pow(eventY - lastAbsTouchUpY, 2)) <= STYLUS_UP_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch up and hover or touch down to allow more precise double-clicking
                        return;
                    }
                    break;

                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (event.getEventTime() - lastAbsTouchDownTime <= STYLUS_DOWN_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchDownX, 2) + Math.pow(eventY - lastAbsTouchDownY, 2)) <= STYLUS_DOWN_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch down and move or touch up to allow more precise double-clicking
                        return;
                    }
                    break;
            }
        }

        // We may get values slightly outside our view region on ACTION_HOVER_ENTER and ACTION_HOVER_EXIT.
        // Normalize these to the view size. We can't just drop them because we won't always get an event
        // right at the boundary of the view, so dropping them would result in our cursor never really
        // reaching the sides of the screen.
        eventX = Math.min(Math.max(eventX, 0), streamView.getWidth());
        eventY = Math.min(Math.max(eventY, 0), streamView.getHeight());

        int width = streamView.getWidth();
        int height = streamView.getHeight();
        if (rotation != 0 && width > 0 && height > 0) {
            // Rotate in normalized coordinates so a quarter turn still spans the full viewport.
            float x = eventX / width - 0.5f;
            float y = eventY / height - 0.5f;
            eventX = (TouchpadRotation.x(x, y, rotation) + 0.5f) * width;
            eventY = (TouchpadRotation.y(x, y, rotation) + 0.5f) * height;
        }
        conn.sendMousePosition((short)eventX, (short)eventY, (short)width, (short)height);
    }

    @Override
    public boolean onGenericMotion(View view, MotionEvent event) {
        return handleMotionEvent(view, event);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            // Tell the OS not to buffer input events for us
            //
            // NB: This is still needed even when we call the newer requestUnbufferedDispatch()!
            view.requestUnbufferedDispatch(event);
        }

        return handleMotionEvent(view, event);
    }

    @Override
    public void stageStarting(final String stage) {
        logSessionInfo("CONNECT", "开始阶段: " + stage);
        streamLoadingController.onStageStarting(stage);
    }

    @Override
    public void stageComplete(String stage) {
        logSessionInfo("CONNECT", "完成阶段: " + stage);
    }

    private void finishRemotePlay() {
        if (remotePlayBridge == null || remoteTeardownRequested) {
            return;
        }
        remoteTeardownRequested = true;
        stopConnection();
        if (!remoteNativeStopPending) {
            finishRemotePlayAfterNativeStop();
        }
    }

    private void finishRemotePlayAfterNativeStop() {
        if (isQuitSteamingFlag && streamReqBean != null) {
            LimeLog.info("Remote Play native stream stopped; asking host to close the session");
            ServerHelper.doQuit(this, streamReqBean, true,
                    () -> runOnUiThread(this::closeRemotePlayBridge));
        } else {
            closeRemotePlayBridge();
        }
    }

    private void closeRemotePlayBridge() {
        RemotePlayBridge bridge = remotePlayBridge;
        remotePlayBridge = null;
        if (bridge != null) {
            LimeLog.info("Remote Play releasing stream bridge");
            bridge.closeAsync();
        }
    }

    private void stopConnection() {
        stopConnection(null);
    }

    private void stopConnection(final Runnable afterStop) {
        streamSessionBackgrounded = false;
        restoreInputGrabAfterBackground = false;
        restartMicAfterBackground = false;
        releaseBackgroundStreamWakeLock();

        if (connecting || connected) {
            logSessionInfo("CONNECT", "请求停止串流连接");
            connecting = connected = false;
            closeFileTransferQueue();
            UiHelper.notifyHdrWindowStatus(this, false);
            updatePipAutoEnter();
            audioRenderer = null;

            stopControllerHandler("connection-stop");

            // Update GameManager state to indicate we're no longer in game
            UiHelper.notifyStreamEnded(this);

            // Stop may take a few hundred ms to do some network I/O to tell
            // the server we're going away and clean up. Let it run in a separate
            // thread to keep things smooth for the UI. Inside moonlight-common,
            // we prevent another thread from starting a connection before and
            // during the process of stopping this one.
            final NvConnection connectionToStop = conn;
            final boolean stoppingRemoteStream = remotePlayBridge != null;
            if (stoppingRemoteStream) {
                remoteNativeStopPending = true;
            }
            new Thread(() -> {
                try {
                    connectionToStop.stop();
                } finally {
                    if (stoppingRemoteStream || afterStop != null) {
                        runOnUiThread(() -> {
                            if (stoppingRemoteStream) {
                                remoteNativeStopPending = false;
                                if (remoteTeardownRequested) {
                                    finishRemotePlayAfterNativeStop();
                                }
                            }
                            if (afterStop != null) {
                                afterStop.run();
                            }
                        });
                    }
                }
            }, "Moonlight stream teardown").start();
        }
        else if (afterStop != null) {
            runOnUiThread(afterStop);
        }
    }

    @Override
    public void stageFailed(final String stage, final int portFlags, final int errorCode) {
        logSessionWarn("CONNECT", "连接阶段失败: " + stage + ", error=" + errorCode
                + (portFlags != 0 ? ", ports=" + portFlags : ""));

        if (restartingForBackgroundReconnect) {
            return;
        }
        if (backgroundReconnectAttempt > 0 &&
                backgroundReconnectAttempt < MAX_BACKGROUND_RECONNECT_ATTEMPTS) {
            runOnUiThread(() -> handleBackgroundReconnectAttemptFailed(errorCode));
            return;
        }

        // Perform a connection test if the failure could be due to a blocked port
        // This does network I/O, so don't do it on the main thread.
        final int portTestResult = tailcatSession ? MoonBridge.ML_TEST_RESULT_INCONCLUSIVE :
                MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443, portFlags);

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!displayedFailureDialog) {
                    displayedFailureDialog = true;
                    LimeLog.severe(stage + " failed: " + errorCode);

                    // If video initialization failed and the surface is still valid, display extra information for the user
                    if (stage.contains("video") && streamView.getHolder().getSurface().isValid()) {
                        Toast.makeText(Game.this, getResources().getText(R.string.video_decoder_init_failed), Toast.LENGTH_LONG).show();
                    }

                    String dialogText = getResources().getString(R.string.conn_error_msg) + " " + stage +" (error "+errorCode+")";

                    if (!tailcatSession && portFlags != 0) {
                        dialogText += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                                MoonBridge.stringifyPortFlags(portFlags, "\n");
                    }

                    if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0)  {
                        dialogText += "\n\n" + getResources().getString(R.string.nettest_text_blocked);
                    }

                    streamLoadingController.showFailure(dialogText);
                }
            }
        });
    }

    @Override
    public void connectionTerminated(final int errorCode) {
        if (errorCode == MoonBridge.ML_ERROR_GRACEFUL_TERMINATION) {
            logSessionInfo("CONNECT", "连接正常结束, code=" + errorCode);
        }
        else {
            logSessionWarn("CONNECT", "连接异常中断, code=" + errorCode);
        }

        if (pendingBackgroundReconnect || restartingForBackgroundReconnect) {
            logSessionInfo("CONNECT", "后台回连清理期间忽略重复的终止回调, code=" + errorCode);
            return;
        }
        boolean backgroundReconnectCandidate = isBackgroundReconnectCandidate(errorCode);
        LimeLog.info("Background recovery decision: code=" + errorCode +
                ", candidate=" + backgroundReconnectCandidate +
                ", backgrounded=" + streamSessionBackgrounded +
                ", resumed=" + activityResumed +
                ", attempt=" + backgroundReconnectAttempt);
        if (backgroundReconnectCandidate) {
            runOnUiThread(() -> prepareBackgroundReconnect(errorCode));
            return;
        }

        // Perform a connection test if the failure could be due to a blocked port
        // This does network I/O, so don't do it on the main thread.
        final int portFlags = MoonBridge.getPortFlagsFromTerminationErrorCode(errorCode);
        final int portTestResult = tailcatSession ? MoonBridge.ML_TEST_RESULT_INCONCLUSIVE :
                MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER,443, portFlags);

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // Let the display go to sleep now
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Stop processing controller input
                stopControllerHandler("connection-terminated-" + errorCode);

                // Ungrab input
                setInputGrabState(false);

                if (!displayedFailureDialog) {
                    displayedFailureDialog = true;
                    LimeLog.severe("Connection terminated: " + errorCode);
                    stopConnection();

                    // Display the error dialog if it was an unexpected termination.
                    // Otherwise, just finish the activity immediately.
                    if (errorCode != MoonBridge.ML_ERROR_GRACEFUL_TERMINATION) {
                        String message;

                        if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0) {
                            // If we got a blocked result, that supersedes any other error message
                            message = getResources().getString(R.string.nettest_text_blocked);
                        }
                        else {
                            switch (errorCode) {
                                case MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC:
                                    message = getResources().getString(R.string.no_video_received_error);
                                    break;

                                case MoonBridge.ML_ERROR_NO_VIDEO_FRAME:
                                    message = getResources().getString(R.string.no_frame_received_error);
                                    break;

                                case MoonBridge.ML_ERROR_UNEXPECTED_EARLY_TERMINATION:
                                case MoonBridge.ML_ERROR_PROTECTED_CONTENT:
                                    message = getResources().getString(R.string.early_termination_error);
                                    break;

                                case MoonBridge.ML_ERROR_FRAME_CONVERSION:
                                    message = getResources().getString(R.string.frame_conversion_error);
                                    break;

                                default:
                                    String errorCodeString;
                                    // We'll assume large errors are hex values
                                    if (Math.abs(errorCode) > 1000) {
                                        errorCodeString = Integer.toHexString(errorCode);
                                    }
                                    else {
                                        errorCodeString = Integer.toString(errorCode);
                                    }
                                    message = getResources().getString(R.string.conn_terminated_msg) + "\n\n" +
                                            getResources().getString(R.string.error_code_prefix) + " " + errorCodeString;
                                    break;
                            }
                        }

                        if (!tailcatSession && portFlags != 0) {
                            message += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                                    MoonBridge.stringifyPortFlags(portFlags, "\n");
                        }

                        AppDialog.showMessage(
                                Game.this,
                                getResources().getString(R.string.conn_terminated_title),
                                message,
                                getResources().getString(R.string.dialog_action_close),
                                Game.this::finish,
                                getResources().getString(R.string.help),
                                () -> {
                                    HelpLauncher.launchTroubleshooting(Game.this);
                                    finish();
                                },
                                false);
                    }
                    else {
                        finish();
                    }
                }
            }
        });
    }

    @Override
    public void connectionStatusUpdate(final int connectionStatus) {
        if (connectionStatus != lastLoggedConnectionStatus) {
            lastLoggedConnectionStatus = connectionStatus;
            logSessionInfo("NETWORK", connectionStatus == MoonBridge.CONN_STATUS_POOR
                    ? "连接质量变差" : connectionStatus == MoonBridge.CONN_STATUS_OKAY
                    ? "连接质量恢复" : "连接状态=" + connectionStatus);
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (prefConfig.disableWarnings) {
                    return;
                }

                if (connectionStatus == MoonBridge.CONN_STATUS_POOR) {
                    if (prefConfig.bitrate > 5000) {
                        notificationOverlayView.setText(getResources().getString(R.string.slow_connection_msg));
                    }
                    else {
                        notificationOverlayView.setText(getResources().getString(R.string.poor_connection_msg));
                    }

                    requestedNotificationOverlayVisibility = View.VISIBLE;
                }
                else if (connectionStatus == MoonBridge.CONN_STATUS_OKAY) {
                    requestedNotificationOverlayVisibility = View.GONE;
                }

                if (!isHidingOverlays) {
                    notificationOverlayView.setVisibility(requestedNotificationOverlayVisibility);
                }
            }
        });
    }

    @Override
    public void connectionStarted() {
        if (!tailcatSession) {
            InetAddress peer = StreamNetworkPath.decodeEndpoint(MoonBridge.getStreamPeerAddress());
            ordinaryNetworkAddress = peer == null ? streamHost : peer.getHostAddress();
            ordinaryNetworkPath = StreamNetworkPath.forEndpoint(this, peer);
        }
        logSessionInfo("CONNECT", "串流连接已建立");
        if (conn != null) {
            hostPlatform = conn.getHostPlatform();
            starCoreVersion = conn.getStarCoreVersion();
            getIntent().putExtra(EXTRA_HOST_PLATFORM, hostPlatform.getWireValue());
            if (starCoreVersion != null && !starCoreVersion.trim().isEmpty()) {
                getIntent().putExtra(EXTRA_STARCORE_VERSION, starCoreVersion.trim());
            } else {
                getIntent().removeExtra(EXTRA_STARCORE_VERSION);
            }
            if (streamLoadingController != null) {
                streamLoadingController.setHostPlatform(hostPlatform);
            }
            if (imeKeyboardExtensionController != null) {
                imeKeyboardExtensionController.setHostPlatform(hostPlatform);
            }
            if (keyBoardLayoutController != null) {
                final HostPlatform updatedPlatform = hostPlatform;
                runOnUiThread(() -> {
                    if (keyBoardLayoutController != null) {
                        keyBoardLayoutController.setHostPlatform(updatedPlatform);
                    }
                });
            }
            logSessionInfo("HOST", "平台=" + hostPlatform.getWireValue()
                    + (starCoreVersion != null && !starCoreVersion.trim().isEmpty()
                            ? ", StarCore=" + starCoreVersion.trim() : "")
                    + ", touchFeedback=" + conn.getStarCoreTouchFeedbackVersion());
        }
        if (streamSessionLogger != null) {
            int appliedToleranceMs = MoonBridge.getControlStreamRttToleranceMs();
            logSessionInfo("CONTROL", appliedToleranceMs >= 0
                    ? "transport=ENet, rttToleranceMs=" + appliedToleranceMs
                    : "rttToleranceMs=unavailable_or_not_applicable");
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                connected = true;
                connecting = false;
                if (usbDriverBinder != null) {
                    usbDriverBinder.configureUsbIp(prefConfig.usbIpMode ? getIntent().getStringExtra(EXTRA_HOST) : null, conn != null ? conn.getUsbIpImportHost() : null, conn != null ? conn.getUsbIpTlsToken() : null);
                    usbDriverBinder.setUsbIpSessionActive(true);
                }
                streamStartElapsedMs = SystemClock.elapsedRealtime();
                if (backgroundReconnectAttempt > 0) {
                    final int completedAttempt = backgroundReconnectAttempt;
                    backgroundReconnectEligibleUntilElapsedMs = SystemClock.elapsedRealtime()
                            + BACKGROUND_RECONNECT_GRACE_MS;
                    logSessionInfo("CONNECT", "后台回连已建立，等待连接稳定");
                    backgroundReconnectHandler.postDelayed(() -> {
                        if (connected && !streamSessionBackgrounded &&
                                backgroundReconnectAttempt == completedAttempt) {
                            backgroundReconnectAttempt = 0;
                            backgroundReconnectEligibleUntilElapsedMs = 0L;
                            getIntent().removeExtra(EXTRA_BACKGROUND_RECONNECT_ATTEMPT);
                            logSessionInfo("CONNECT", "后台回连已稳定");
                        }
                    }, BACKGROUND_RECONNECT_GRACE_MS);
                }
                updatePipAutoEnter();
                streamLoadingController.onConnectionStarted();

                // Hide the mouse cursor after a short delay so pointer capture
                // isn't disturbed while the startup overlay is transitioning out.
                Handler h = new Handler(Looper.getMainLooper());
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        setInputGrabState(true);
                    }
                }, 500);

                // Keep the display on
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Update GameManager state to indicate we're in game
                UiHelper.notifyStreamConnected(Game.this);

                hideSystemUi(1000);
            }
        });

        // Report this shortcut being used (off the main thread to prevent ANRs)
        ComputerDetails computer = new ComputerDetails();
        computer.name = pcName;
        computer.uuid = Game.this.getIntent().getStringExtra(EXTRA_PC_UUID);
        ShortcutHelper shortcutHelper = new ShortcutHelper(this);
        shortcutHelper.reportComputerShortcutUsed(computer);
        if (appName != null) {
            // This may be null if launched from the "Resume Session" PC context menu item
            shortcutHelper.reportGameLaunched(computer, app);
        }
    }

    @Override
    public void displayMessage(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void displayTransientMessage(final String message) {
        if (!prefConfig.disableWarnings) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    public void rumble(short controllerNumber, short lowFreqMotor, short highFreqMotor) {
        if (streamSessionBackgrounded) {
            if (hapticsTelemetry != null) {
                hapticsTelemetry.recordRumble(controllerNumber, lowFreqMotor, highFreqMotor,
                        controllerHandler != null
                                ? controllerHandler.getNativeGameHapticsOutputRouteDisplayName() : "",
                        true);
            }
            return;
        }
        LimeLog.info(String.format((Locale)null, "Rumble on gamepad %d: %04x %04x", controllerNumber, lowFreqMotor, highFreqMotor));
        controllerHandler.handleRumble(controllerNumber, lowFreqMotor, highFreqMotor);
        if (hapticsTelemetry != null) {
            hapticsTelemetry.recordRumble(controllerNumber, lowFreqMotor, highFreqMotor,
                    controllerHandler.getNativeGameHapticsOutputRouteDisplayName(), false);
        }
        //联动扳机震动
        if(prefConfig.gameTriggerRumbleLink){
            rumbleTriggers(controllerNumber,lowFreqMotor,highFreqMotor);
        }
        if(!prefConfig.showRumbleHUD){
            return;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                performanceRumble.setText(String.format((Locale)null, "手柄%d 震动信号 高%d 低%d", controllerNumber,  (short)((highFreqMotor >> 8) & 0xFF),  (short)((lowFreqMotor >> 8) & 0xFF)));
            }
        });
    }

    @Override
    public void rumbleTriggers(short controllerNumber, short leftTrigger, short rightTrigger) {
        if (streamSessionBackgrounded) {
            return;
        }
        LimeLog.info(String.format((Locale)null, "Rumble on gamepad triggers %d: %04x %04x", controllerNumber, leftTrigger, rightTrigger));

        controllerHandler.handleRumbleTriggers(controllerNumber, leftTrigger, rightTrigger);
    }

    @Override
    public void setHdrMode(boolean enabled, byte[] hdrMetadata) {
        LimeLog.info("Display HDR mode: " + (enabled ? "enabled" : "disabled"));
        currentHdrMasteringPeakLuminanceNits = enabled
                ? parseHdrMasteringPeakLuminance(hdrMetadata) : 0;
        decoderRenderer.setHdrMode(enabled, hdrMetadata);
        if (fsrVideoProcessor != null) {
            fsrVideoProcessor.setHdrToneMappingEnabled(enabled);
        }
        boolean windowHdrActive = enabled && (!glesRenderingEnabled || isGlesNativeHdrOutputEnabled());
        if (fsrView != null) {
            fsrView.setHdrMetadata(windowHdrActive, windowHdrActive ? hdrMetadata : null);
        }
        if (vulkanActive && vulkanVideoBackend != null && enabled && hdrMetadata != null) {
            vulkanVideoBackend.setHdrMetadata(hdrMetadata);
        }
        UiHelper.notifyHdrWindowStatus(this, windowHdrActive);
    }

    @Override
    public void setMotionEventState(short controllerNumber, byte motionType, short reportRateHz) {
        LimeLog.info("axi-->: controllerNumber" + controllerNumber+"-motionType:"+motionType+"-reportRateHz:"+reportRateHz);
        controllerHandler.handleSetMotionEventState(controllerNumber, motionType, reportRateHz);
    }

    @Override
    public void setControllerLED(short controllerNumber, byte r, byte g, byte b) {
        controllerHandler.handleSetControllerLED(controllerNumber, r, g, b);
    }

    @Override
    public void setAdaptiveTriggers(short controllerNumber, byte eventFlags,
                                    byte typeLeft, byte typeRight,
                                    byte[] left, byte[] right) {
        if (streamSessionBackgrounded) {
            return;
        }
        LimeLog.info(String.format((Locale)null,
                "Adaptive triggers on gamepad %d: flags=%02x left=%02x right=%02x",
                controllerNumber, eventFlags, typeLeft, typeRight));
        controllerHandler.handleSetAdaptiveTriggers(controllerNumber, eventFlags,
                typeLeft, typeRight, left, right);
    }

    @Override
    public void setPlayerIndicator(short controllerNumber, byte playerIndicator) {
        LimeLog.info(String.format((Locale)null,
                "Player indicator on gamepad %d: %02x", controllerNumber, playerIndicator));
        controllerHandler.handleSetPlayerIndicator(controllerNumber, playerIndicator);
    }

    @Override
    public void controllerPcm(short controllerNumber, short sequence, int sampleRate,
                              byte channels, byte bitsPerSample, byte[] pcm) {
        if (streamSessionBackgrounded) {
            return;
        }
        if (controllerHandler.handleControllerNativePcm(controllerNumber, sampleRate,
                channels, bitsPerSample, pcm)) {
            recordNativeControllerPcmStats(controllerNumber, sequence, sampleRate,
                    channels, bitsPerSample, pcm);
        }
    }

    /**
     * Records low-rate transport and channel-level diagnostics for native controller PCM.
     *
     * @param controllerNumber Controller slot receiving the PCM.
     * @param sequence Rolling unsigned 16-bit window sequence.
     * @param sampleRate PCM sample rate in Hz.
     * @param channels Interleaved channel count.
     * @param bitsPerSample Bits stored for each sample.
     * @param pcm Interleaved little-endian PCM bytes.
     */
    private void recordNativeControllerPcmStats(short controllerNumber, short sequence,
                                                int sampleRate, byte channels,
                                                byte bitsPerSample, byte[] pcm) {
        int unsignedSequence = sequence & 0xFFFF;
        if (nativeControllerPcmLastSequence >= 0) {
            int expectedSequence = (nativeControllerPcmLastSequence + 1) & 0xFFFF;
            nativeControllerPcmSequenceGaps += (unsignedSequence - expectedSequence) & 0xFFFF;
        }
        nativeControllerPcmLastSequence = unsignedSequence;
        nativeControllerPcmFrames++;
        nativeControllerPcmBytes += pcm != null ? pcm.length : 0;

        if ((channels & 0xFF) == 4 && (bitsPerSample & 0xFF) == 16 && pcm != null) {
            for (int offset = 0; offset + 8 <= pcm.length; offset += 8) {
                for (int channel = 0; channel < 4; channel++) {
                    int sampleOffset = offset + channel * 2;
                    int sample = (short) ((pcm[sampleOffset] & 0xFF) |
                            (pcm[sampleOffset + 1] << 8));
                    nativeControllerPcmPeaks[channel] = Math.max(
                            nativeControllerPcmPeaks[channel], Math.abs(sample));
                }
            }
        }

        long nowMs = SystemClock.uptimeMillis();
        if (nativeControllerPcmStatsStartedMs == 0L) {
            nativeControllerPcmStatsStartedMs = nowMs;
            LimeLog.info(String.format((Locale)null,
                    "Native controller PCM started on gamepad %d: %d Hz %dch %dbit bytes=%d",
                    controllerNumber, sampleRate, channels & 0xFF, bitsPerSample & 0xFF,
                    pcm != null ? pcm.length : 0));
            logSessionInfo("HAPTICS_PCM", String.format(Locale.US,
                    "state=start, pad=%d, sampleRate=%d, channels=%d, bits=%d, bytes=%d, route=%s",
                    controllerNumber & 0xFFFF, sampleRate, channels & 0xFF,
                    bitsPerSample & 0xFF, pcm != null ? pcm.length : 0,
                    controllerHandler != null
                            ? nonEmpty(controllerHandler.getNativeGameHapticsOutputRouteDisplayName(), "none")
                            : "none"));
        }
        else if (nowMs - nativeControllerPcmStatsStartedMs >=
                NATIVE_CONTROLLER_PCM_STATS_INTERVAL_MS) {
            LimeLog.info(String.format((Locale)null,
                    "Native controller PCM stats gamepad %d: windows=%d bytes=%d seq=%d gaps=%d peak=[%d,%d,%d,%d]",
                    controllerNumber, nativeControllerPcmFrames, nativeControllerPcmBytes,
                    unsignedSequence, nativeControllerPcmSequenceGaps,
                    nativeControllerPcmPeaks[0], nativeControllerPcmPeaks[1],
                    nativeControllerPcmPeaks[2], nativeControllerPcmPeaks[3]));
            logSessionInfo("HAPTICS_PCM", String.format(Locale.US,
                    "state=periodic, pad=%d, windows=%d, bytes=%d, sequence=%d, gaps=%d, "
                            + "peak=%d/%d/%d/%d, route=%s",
                    controllerNumber & 0xFFFF, nativeControllerPcmFrames,
                    nativeControllerPcmBytes, unsignedSequence, nativeControllerPcmSequenceGaps,
                    nativeControllerPcmPeaks[0], nativeControllerPcmPeaks[1],
                    nativeControllerPcmPeaks[2], nativeControllerPcmPeaks[3],
                    controllerHandler != null
                            ? nonEmpty(controllerHandler.getNativeGameHapticsOutputRouteDisplayName(), "none")
                            : "none"));
            nativeControllerPcmStatsStartedMs = nowMs;
            nativeControllerPcmFrames = 0;
            nativeControllerPcmBytes = 0;
            nativeControllerPcmSequenceGaps = 0;
            java.util.Arrays.fill(nativeControllerPcmPeaks, 0);
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (glesRenderingEnabled && (fsrView == null || holder != fsrView.getHolder())) {
            return;
        }

        if (!surfaceCreated) {
            throw new IllegalStateException("Surface changed before creation!");
        }

        LimeLog.info("surfaceChanged-->"+width+" x "+height + "----"+prefConfig.width+" x "+prefConfig.height);
        if (glesRenderingEnabled) {
            return;
        }
        if (!attemptedConnection) {
            attemptedConnection = true;
            Surface initialRenderTarget = prepareVulkanRenderTargetIfEnabled(holder.getSurface());
            logSessionInfo("CONNECT", "渲染表面就绪，开始连接；渲染路径=" + buildRenderPipelineText());

            // Update GameManager state to indicate we're "loading" while connecting
            UiHelper.notifyStreamConnecting(Game.this);

            decoderRenderer.setRenderTarget(initialRenderTarget);
            audioRenderer = new AndroidAudioRenderer(Game.this, controllerHandler, prefConfig.enableAudioFx,
                    prefConfig.enableAudioHaptics, prefConfig.audioHapticsStrength,
                    prefConfig.audioHapticsVoiceFilter, prefConfig.audioHapticsOutputTarget);
            streamLoadingController.showPreparing(null);
            conn.start(audioRenderer,
                    decoderRenderer, Game.this);
        }
        else {
            resumeRetainedStreamIfReady();
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        logSessionInfo("VIDEO", glesRenderingEnabled && fsrView != null && holder == fsrView.getHolder()
                ? "GLES 显示表面已创建" : "视频表面已创建");
        float desiredFrameRate;

        if (glesRenderingEnabled) {
            if (fsrView == null || holder != fsrView.getHolder()) {
                return;
            }
            fsrDisplaySurfaceCreated = true;
        }

        surfaceCreated = true;

        if (glesRenderingEnabled) {
            startConnectionIfReady();
        }
        resumeRetainedStreamIfReady();

        // Android will pick the lowest matching refresh rate for a given frame rate value, so we want
        // to report the true FPS value if refresh rate reduction is enabled. We also report the true
        // FPS value if there's no suitable matching refresh rate. In that case, Android could try to
        // select a lower refresh rate that avoids uneven pull-down (ex: 30 Hz for a 60 FPS stream on
        // a display that maxes out at 50 Hz).
        if (stereo3dEnabled) {
            desiredFrameRate = Math.min(prefConfig.fps, 60.0f);
        }
        else if (mayReduceRefreshRate() || desiredRefreshRate < getDesiredDisplayTargetFps()) {
            desiredFrameRate = getDesiredDisplayTargetFps();
        }
        else {
            // Otherwise, we will pretend that our frame rate matches the refresh rate we picked in
            // prepareDisplayForRendering(). This will usually be the highest refresh rate that our
            // frame rate evenly divides into, which ensures the lowest possible display latency.
            desiredFrameRate = desiredRefreshRate;
        }

        // Tell the OS about our frame rate to allow it to adapt the display refresh rate appropriately
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // We want to change frame rate even if it's not seamless, since prepareDisplayForRendering()
            // will not set the display mode on S+ if it only differs by the refresh rate. It depends
            // on us to trigger the frame rate switch here.
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ALWAYS);
        }
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        logSessionInfo("VIDEO", "视频表面已销毁");
        if (glesRenderingEnabled) {
            if (fsrView == null || holder != fsrView.getHolder()) {
                return;
            }
            fsrDisplaySurfaceCreated = false;
        }

        if (!surfaceCreated) {
            throw new IllegalStateException("Surface destroyed before creation!");
        }

        surfaceCreated = false;
        if (vulkanActive && vulkanVideoBackend != null) {
            vulkanVideoBackend.setDisplaySurface(null);
        }

        if (attemptedConnection) {
            if (connected && !isFinishing()) {
                suspendStreamForBackground(true);
                return;
            }

            // Let the decoder know immediately that the surface is gone
            decoderRenderer.prepareForStop();

            if (connected) {
                stopConnection();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode != REQUEST_RECORD_AUDIO_PERMISSION) {
            return;
        }

        awaitingRecordAudioPermission = false;

        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (pendingMicToggleAfterPermission) {
                pendingMicToggleAfterPermission = false;
                switchMic();
            }
            return;
        }

        pendingMicToggleAfterPermission = false;

        Toast.makeText(this, getResources().getString(R.string.mic_uplink_permission_denied), Toast.LENGTH_LONG).show();
    }

    @Override
    public void evdevMouseMove(int deltaX, int deltaY) {
        int rotation = prefConfig.mouseRotation;
        mouseMove((int) TouchpadRotation.x(deltaX, deltaY, rotation),
                (int) TouchpadRotation.y(deltaX, deltaY, rotation));
    }

    public void mouseMove(int deltaX, int deltaY) {
        conn.sendMouseMove((short) deltaX, (short) deltaY);
    }

    @Override
    public void mouseButtonEvent(int buttonId, boolean down) {
        byte buttonIndex;

        switch (buttonId)
        {
        case EvdevListener.BUTTON_LEFT:
            buttonIndex = MouseButtonPacket.BUTTON_LEFT;
            break;
        case EvdevListener.BUTTON_MIDDLE:
            buttonIndex = MouseButtonPacket.BUTTON_MIDDLE;
            break;
        case EvdevListener.BUTTON_RIGHT:
            buttonIndex = MouseButtonPacket.BUTTON_RIGHT;
            break;
        case EvdevListener.BUTTON_X1:
            buttonIndex = MouseButtonPacket.BUTTON_X1;
            break;
        case EvdevListener.BUTTON_X2:
            buttonIndex = MouseButtonPacket.BUTTON_X2;
            break;
        default:
            LimeLog.warning("Unhandled button: "+buttonId);
            return;
        }

        if (down) {
            conn.sendMouseButtonDown(buttonIndex);
        }
        else {
            conn.sendMouseButtonUp(buttonIndex);
        }
    }

    @Override
    public void mouseVScroll(byte amount) {
        conn.sendMouseScroll(amount);
    }

    @Override
    public void mouseHScroll(byte amount) {
        conn.sendMouseHScroll(amount);
    }

    public void mouseHighResScroll(boolean up){
        conn.sendMouseHighResScroll((short) (up?prefConfig.mouseSCAmount*50:-50*prefConfig.mouseSCAmount));
    }

    @Override
    public void keyboardEvent(boolean buttonDown, short keyCode) {
        // App-owned keys use the fixed Android/QWERTY mapping and retain their real
        // down/up lifetime. Do not route them through onKey(): synthetic KeyEvents
        // are also VIRTUAL_KEYBOARD events and can be mistaken for IME text strokes.
        short keyMap = keyboardTranslator.translate(keyCode, -1);
        if (keyMap != 0) {
            // handleSpecialKeys() takes the Android keycode
            if (handleSpecialKeys(keyCode, buttonDown)) {
                return;
            }

            if (buttonDown) {
                conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_DOWN, getModifierState(), (byte)0);
            }
            else {
                conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getModifierState(), (byte)0);
            }
        }
    }

    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        // Don't do anything if we're not connected
        if (!connected) {
            return;
        }

        // This flag is set for all devices
        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
            hideSystemUi(2000);
        }
        else if ((visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
            hideSystemUi(2000);
        }
    }

    @Override
    public void onPerfUpdate(final PerfOverlayStats stats) {
        if (streamTelemetryReporter != null && stats != null) {
            latestSessionPerfStatsElapsedMs = SystemClock.elapsedRealtime();
            latestSessionPerfStats = stats;
        }
        sampleVulkanPerfStats();
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(prefConfig.enablePerfOverlayLite){
                    String displayText = buildLitePerfInfo(stats);
                    performanceOverlayLite.setText(buildLitePerfDisplay(displayText));
                }else{
                    renderFullPerfInfo(stats);
                }
            }
        });
    }

    private StreamNetworkPath.Observation getRemoteNetworkObservation() {
        RemotePlayBridge bridge = remotePlayBridge;
        return bridge == null ? StreamNetworkPath.Observation.UNAVAILABLE : bridge.getNetworkPath();
    }

    private int getNetworkPathLabel(StreamNetworkPath path) {
        switch (path) {
            case LAN: return R.string.perf_network_lan;
            case PUBLIC: return R.string.perf_network_public;
            case PRIVATE: return R.string.perf_network_private;
            case VPN: return R.string.perf_network_vpn;
            case P2P: return R.string.perf_network_p2p;
            case RELAY: return R.string.perf_network_relay;
            default: return tailcatSession ? R.string.perf_network_remote_pending : R.string.perf_network_unknown;
        }
    }

    private int getNetworkPathColor(StreamNetworkPath path) {
        switch (path) {
            case PUBLIC: return Color.rgb(146, 178, 255);
            case P2P: return Color.rgb(111, 224, 238);
            case RELAY: return Color.rgb(255, 180, 84);
            default: return tailcatSession ? Color.rgb(194, 173, 250) : Color.WHITE;
        }
    }

    private CharSequence buildLitePerfDisplay(String stats) {
        CharSequence metrics = applyPerfOverlayColors(stats);
        StreamNetworkPath path = tailcatSession ? getRemoteNetworkObservation().path
                : connected ? ordinaryNetworkPath : StreamNetworkPath.UNKNOWN;
        if (!tailcatSession && path != StreamNetworkPath.PUBLIC) {
            performanceOverlayLite.setEllipsize(null);
            return metrics;
        }
        int label;
        switch (path) {
            case PUBLIC: label = R.string.perf_network_public_short; break;
            case P2P: label = R.string.perf_network_p2p_short; break;
            case RELAY: label = R.string.perf_network_relay_short; break;
            default: label = R.string.perf_network_remote_short; break;
        }
        SpannableString marker = new SpannableString(getString(label));
        marker.setSpan(new ForegroundColorSpan(getNetworkPathColor(path)), 0, marker.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        // Keep the trailing badge visible when a narrow HUD cannot fit all metrics.
        performanceOverlayLite.setEllipsize(TextUtils.TruncateAt.START);
        return TextUtils.concat(metrics, "  ", marker);
    }

    private String buildLitePerfInfo(PerfOverlayStats stats) {
        if (stats == null) {
            return "--";
        }

        StringBuilder builder = new StringBuilder();
        if (stats.networkRateKbps > 0) {
            builder.append("带宽：").append(formatThroughput(stats.networkRateKbps)).append("  ");
        }
        if (prefConfig.enablePerfOverlayLiteExt) {
            builder.append(stats.width > 0 && stats.height > 0
                    ? stats.width + "x" + stats.height
                    : prefConfig.width + "x" + prefConfig.height);
            builder.append(" ");
            builder.append(nonEmpty(stats.codecName, "--"));
            builder.append("  ");
        }
        String liteRenderModeBadge = buildLiteRenderModeBadge();
        if (liteRenderModeBadge != null) {
            builder.append(liteRenderModeBadge).append("  ");
        }
        if (fsrEnabled) {
            builder.append(buildFsrPerfLabel()).append("  ");
        }
        if (stereo3dEnabled) {
            builder.append(buildStereo3dPerfLabel()).append("  ");
        }
        String vulkanFgBadge = vulkanActive ? VulkanPerfFormatter.formatLiteBadge(latestVulkanStats) : null;
        if (vulkanFgBadge != null) {
            builder.append(vulkanFgBadge).append("  ");
        }
        builder.append("延迟/解码：");
        builder.append(stats.networkLatencyMs).append(" ms / ");
        builder.append(stats.decodeTimeMs >= 0 ? String.format(Locale.US, "%.2f ms", stats.decodeTimeMs) : "--");
        builder.append("  丢包率：").append(String.format(Locale.US, "%.2f%%", stats.packetLossPercent));
        builder.append("  FPS：").append(vulkanActive
                ? VulkanPerfFormatter.formatLiteFps(
                        stats.totalFps, latestVulkanRealFps + latestVulkanGenFps, latestVulkanStats)
                : String.format(Locale.US, "%.2f", stats.totalFps));
        if (micStatus == 1) {
            builder.append(" Mic");
        }
        return builder.toString();
    }

    private String buildLiteRenderModeBadge() {
        if (vulkanActive) {
            return "VK";
        }
        if (glesRenderingEnabled) {
            return "GX";
        }
        return null;
    }

    private String buildFsrPerfLabel() {
        String target = getFsrTargetDisplayName();
        if(prefConfig.enablePerfOverlayLite){
            return "FSR " + target;
        }
        return "FSR " + target + " / 锐化 " + getFsrSharpnessDisplayName();
    }

    private void renderFullPerfInfo(PerfOverlayStats stats) {
        if (performanceOverlayBigContent == null) {
            return;
        }
        performanceOverlayBigContent.removeAllViews();

        if (stats == null) {
            addPerfRow("状态", "--");
            addNetworkPerfRows();
            addPerfRow("USB/IP", buildUsbIpStatusText());
            addPerfRow("USB/IP地址", buildUsbIpAddressText(), true);
            return;
        }

        addPerfRow("分辨率", stats.width > 0 && stats.height > 0
                ? stats.width + "x" + stats.height + (stats.hdr ? " HDR" : "")
                : prefConfig.width + "x" + prefConfig.height
                + (prefConfig.enableHdr && !stereo3dEnabled ? " HDR" : ""));
        if (stats.hdr) {
            Display hdrDisplay = getActiveRenderDisplay();
            addPerfRow("系统HDR峰值亮度", buildHdrTargetPeakLuminanceText(hdrDisplay));
            String hdrSdrRatioText = buildHdrSdrRatioText(hdrDisplay);
            if (hdrSdrRatioText != null) {
                addPerfRow("HDR/SDR比率", hdrSdrRatioText);
            }
            addPerfRow("主机HDR母版峰值",
                    formatHdrMetadataLuminance(currentHdrMasteringPeakLuminanceNits));
        }
        addPerfRow("编码", nonEmpty(stats.codecName, "--"));
        addPerfRow("目标码率", formatMbps(stats.targetBitrateKbps > 0 ? stats.targetBitrateKbps : prefConfig.bitrate));
        int targetFpsVal = stats.targetFps > 0 ? stats.targetFps : prefConfig.fps;
        addPerfRow("目标帧率", vulkanActive
                ? VulkanPerfFormatter.formatFullTargetFps(targetFpsVal, latestVulkanStats)
                : targetFpsVal + " FPS");
        addPerfRow("实时帧率", vulkanActive
                ? VulkanPerfFormatter.formatFullRealtimeFps(
                        stats.totalFps, latestVulkanRealFps, latestVulkanGenFps, latestVulkanStats)
                : formatFps(stats.totalFps));
        addPerfRow("视频码率", formatRate(stats.videoRateKbps));
        addPerfRow("音频码率", formatRate(stats.audioRateKbps));
        addPerfRow("累计视频流量", formatBytes(stats.videoBytes));
        addPerfRow("累计音频流量", formatBytes(stats.audioBytes));
        String renderModeLabel = vulkanActive
                ? "Vulkan渲染"
                : (vulkanFallbackToSystem ? "系统渲染（Vulkan降级）"
                        : (glesRenderingEnabled ? "GLES渲染" : "系统渲染"));
        addPerfRow("渲染方式", renderModeLabel);
        if (vulkanActive && latestVulkanStats.frameGenerationEnabled) {
            addPerfRow("插帧状态",
                    VulkanPerfFormatter.formatFrameGenStatusText(latestVulkanStats),
                    true,
                    VulkanPerfFormatter.getFrameGenStatusColor(latestVulkanStats));
        }
        addPerfRow("3D输出", stereo3dEnabled
                ? getStereo3dPackingDisplayName() + " "
                + getStereoOutputSizeLabel() + getStereo3dAiSuffix()
                + " / 景深" + getStereo3dDepthDisplayName()
                : "关闭");
        addPerfRow("超分状态", buildUpscaleStatusText());
        addPerfRow("实际渲染链", buildRenderPipelineText());
        addNetworkPerfRows();
        addPerfRow("本地时长", buildSessionDurationText());
        addPerfRow("网络延迟", stats.networkLatencyMs > 0
                ? stats.networkLatencyMs + " ms / 抖动 " + stats.networkLatencyVarianceMs + " ms"
                : "--");
        addPerfRow("丢包率", String.format(Locale.US, "%.2f%%", stats.packetLossPercent));
        addPerfRow("解码延迟", stats.decodeTimeMs >= 0 ? String.format(Locale.US, "%.2f ms", stats.decodeTimeMs) : "--");
        addPerfRow("主机延迟", stats.hostProcessingLatencyMs > 0 ? String.format(Locale.US, "%.1f ms", stats.hostProcessingLatencyMs) : "--");
        addPerfRow("麦克风", micStatus == 1 ? "开启" : "关闭");
        addPerfRow("游戏震动", buildNativeGameHapticsStatusText());
        addPerfRow("音频震动", buildAudioHapticsStatusText());
        addPerfRow("USB手柄", buildUsbControllerStatusText());
        addPerfRow("USB/IP", buildUsbIpStatusText());
        addPerfRow("USB/IP地址", buildUsbIpAddressText(), true);
    }

    private void addNetworkPerfRows() {
        StreamNetworkPath.Observation remote = getRemoteNetworkObservation();
        StreamNetworkPath path = tailcatSession ? remote.path
                : connected ? ordinaryNetworkPath : StreamNetworkPath.UNKNOWN;
        if (path == StreamNetworkPath.RELAY) {
            String region = remote.relayRegionCode.isEmpty()
                    ? getString(R.string.perf_network_derp_id, remote.relayRegionId)
                    : getString(R.string.perf_network_derp_region, remote.relayRegionCode, remote.relayRegionId);
            addPerfRow(getString(R.string.perf_network_relay_server),
                    remote.address.isEmpty() ? region : remote.address + "\n" + region);
        } else {
            String address = tailcatSession ? remote.address : ordinaryNetworkAddress;
            addPerfRow(getString(R.string.perf_network_address), nonEmpty(address, "--"));
        }
        addPerfRow(getString(R.string.perf_network_status), getString(getNetworkPathLabel(path)), true,
                getNetworkPathColor(path));
    }

    /** Read the service-owned USB/IP state without retaining an old handoff state in the UI. */
    private String buildUsbIpStatusText() {
        if (!prefConfig.usbIpMode) {
            return getString(R.string.usbip_disabled);
        }
        return usbDriverBinder != null ? usbDriverBinder.getUsbIpStatus()
                : getString(R.string.usbip_waiting_session);
    }

    /** Show the Android export endpoint used by Windows to import the controller. */
    private String buildUsbIpAddressText() {
        return prefConfig.usbIpMode && usbDriverBinder != null ? usbDriverBinder.getUsbIpAddress() : "--";
    }

    /** Add an ordinary single-line performance metric. */
    private void addPerfRow(String label, String value) {
        addPerfRow(label, value, true);
    }

    /** Wrap overflowing performance values without changing text, font size or the HUD container geometry. */
    private void addPerfRow(String label, String value, boolean wrapValue) {
        addPerfRow(label, value, wrapValue, Color.WHITE);
    }

    private void addPerfRow(String label, String value, boolean wrapValue, int color) {
        boolean multiline = wrapValue;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(multiline ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = performanceOverlayBigContent.getChildCount() == 0 ? 0 : UiHelper.dpToPx(this, 6);
        row.setLayoutParams(rowParams);

        TextView labelView = new TextView(this);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelView.setLayoutParams(labelParams);
        labelView.setText(label);
        labelView.setTextColor(Color.argb(204, 218, 230, 255));
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        labelView.setSingleLine(true);

        TextView valueView = new TextView(this);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f);
        valueView.setLayoutParams(valueParams);
        valueView.setText(applyPerfOverlayColors(nonEmpty(value, "--")));
        valueView.setTextColor(color);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        valueView.setGravity(Gravity.END);
        valueView.setSingleLine(!multiline);
        if (multiline) {
            valueView.setHorizontallyScrolling(false);
            valueView.setEllipsize(null);
            valueView.setTextDirection(View.TEXT_DIRECTION_LTR);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                valueView.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                valueView.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            }
        }

        row.addView(labelView);
        row.addView(valueView);
        performanceOverlayBigContent.addView(row);
    }

    private Display getActiveRenderDisplay() {
        if (activeExternalDisplayId != Display.INVALID_DISPLAY) {
            DisplayManager displayManager = externalDisplayManager;
            if (displayManager == null) {
                displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
            }
            if (displayManager != null) {
                Display externalDisplay = displayManager.getDisplay(activeExternalDisplayId);
                if (externalDisplay != null && externalDisplay.isValid()) {
                    return externalDisplay;
                }
            }
        }
        return getWindowManager().getDefaultDisplay();
    }

    private String buildHdrTargetPeakLuminanceText(Display display) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || display == null) {
            return "系统未报告";
        }

        try {
            Display.HdrCapabilities hdrCapabilities = display.getHdrCapabilities();
            if (hdrCapabilities == null) {
                return "系统未报告";
            }
            float peakLuminance = hdrCapabilities.getDesiredMaxLuminance();
            if (!isValidPositiveDisplayValue(peakLuminance)
                    || peakLuminance == Display.HdrCapabilities.INVALID_LUMINANCE) {
                return "系统未报告";
            }
            return String.format(Locale.US, "%,.0f nit", peakLuminance);
        }
        catch (RuntimeException e) {
            return "系统未报告";
        }
    }

    private String buildHdrSdrRatioText(Display display) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || display == null) {
            return null;
        }

        try {
            if (!display.isHdrSdrRatioAvailable()) {
                return null;
            }
            float hdrSdrRatio = display.getHdrSdrRatio();
            return isValidPositiveDisplayValue(hdrSdrRatio)
                    ? String.format(Locale.US, "%.2f:1", hdrSdrRatio)
                    : null;
        }
        catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean isValidPositiveDisplayValue(float value) {
        return value > 0.0f && !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static int parseHdrMasteringPeakLuminance(byte[] metadata) {
        if (metadata == null || metadata.length < HDR_METADATA_MASTERING_PEAK_REQUIRED_LENGTH) {
            return 0;
        }

        return readUnsignedShortLittleEndian(metadata, HDR_METADATA_MASTERING_PEAK_OFFSET);
    }

    private static int readUnsignedShortLittleEndian(byte[] data, int offset) {
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    private static String formatHdrMetadataLuminance(int luminanceNits) {
        return luminanceNits > 0
                ? String.format(Locale.US, "%,d nit", luminanceNits)
                : "主机未提供";
    }

    private String buildUpscaleStatusText() {
        if (!fsrEnabled) {
            return "关闭";
        }
        return getFsrTargetDisplayName() + " / "
                + getFsrSharpnessDisplayName() + " / "
                + (vulkanActive ? (streamHdrEnabled ? "HDR" : "SDR") : (isFsrNativeHdrOutputEnabled() ? "HDR" : "SDR"));
    }

    private String buildRenderPipelineText() {
        if (vulkanRenderingEnabled) {
            return VulkanPerfFormatter.buildRenderPipelineText(
                    vulkanFallbackToSystem, fsrEnabled, getFsrTargetDisplayName(),
                    streamHdrEnabled, latestVulkanStats);
        }
        if (!glesRenderingEnabled) {
            return "系统直出";
        }
        String stereoSuffix = stereo3dEnabled ? " → " + buildStereo3dPerfLabel() : "";
        if (!fsrEnabled) {
            return "GLES直通" + stereoSuffix;
        }
        return (isFsrNativeHdrOutputEnabled() ? "GLES FSR HDR" : "GLES FSR SDR")
                + stereoSuffix;
    }

    private String buildStereo3dPerfLabel() {
        return getStereo3dPackingDisplayName() + getStereo3dAiSuffix();
    }

    private String getStereo3dAiSuffix() {
        return fsrVideoProcessor != null && fsrVideoProcessor.isOptionalStereo3dRendering()
                ? " AI"
                : "";
    }

    private String buildUsbControllerStatusText() {
        if (controllerHandler != null && controllerHandler.hasActiveUsbController()) {
            String controllerType = controllerHandler.getActiveUsbControllerTypeDisplayName();
            String protocol = controllerHandler.getActiveUsbControllerProtocolDisplayName();
            StringBuilder status = new StringBuilder("已连接");
            if (controllerType != null && !controllerType.isEmpty()) {
                status.append(" / ").append(controllerType);
            }
            if (protocol != null && !protocol.isEmpty()) {
                status.append(" / ").append(protocol);
            }
            return status.toString();
        }
        if (!prefConfig.usbDriver) {
            return "关闭";
        }
        return connectedToUsbDriverService ? "待机" : "未启动";
    }

    private String buildNativeGameHapticsStatusText() {
        return controllerHandler == null
                ? "待触发"
                : controllerHandler.getNativeGameHapticsOutputRouteDisplayName();
    }

    private String buildAudioHapticsStatusText() {
        if (!prefConfig.enableAudioHaptics) {
            return "关闭";
        }

        String outputRoute;
        if ("controller".equals(prefConfig.audioHapticsOutputTarget)) {
            outputRoute = controllerHandler == null
                    ? "待触发"
                    : controllerHandler.getAudioHapticsOutputRouteDisplayName();
            if ("待触发".equals(outputRoute)) {
                outputRoute += " / 手柄";
            }
        }
        else {
            outputRoute = audioRenderer != null && audioRenderer.hasRecentPhoneAudioHapticsOutput()
                    ? "普通震动 / 手机"
                    : "待触发 / 手机";
        }

        return outputRoute
                + " / 滤" + getAudioHapticsVoiceFilterDisplayName()
                + " / " + prefConfig.audioHapticsStrength + "%";
    }

    private String getAudioHapticsVoiceFilterDisplayName() {
        if ("low".equals(prefConfig.audioHapticsVoiceFilter)) {
            return "低";
        }
        if ("medium".equals(prefConfig.audioHapticsVoiceFilter)) {
            return "中";
        }
        if ("high".equals(prefConfig.audioHapticsVoiceFilter)) {
            return "高";
        }
        return "关";
    }

    private String buildSessionDurationText() {
        if (streamStartElapsedMs <= 0) {
            return "--";
        }
        long totalSeconds = Math.max(0, (SystemClock.elapsedRealtime() - streamStartElapsedMs) / 1000);
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    private String formatFps(float fps) {
        return fps > 0 ? String.format(Locale.US, "%.2f FPS", fps) : "--";
    }

    private String formatMbps(int kbps) {
        return kbps > 0 ? String.format(Locale.US, "%.0f Mbps", kbps / 1000f) : "--";
    }

    private String formatRate(float kbps) {
        if (kbps <= 0) {
            return "--";
        }
        if (kbps >= 1000f) {
            return String.format(Locale.US, "%.2f Mbps", kbps / 1000f);
        }
        return String.format(Locale.US, "%.0f Kbps", kbps);
    }

    private String formatThroughput(float kbps) {
        if (kbps <= 0) {
            return "--";
        }
        float kilobytesPerSecond = kbps / 8f;
        if (kilobytesPerSecond >= 1024f) {
            return String.format(Locale.US, "%.2fM/s", kilobytesPerSecond / 1024f);
        }
        return String.format(Locale.US, "%.2fK/s", kilobytesPerSecond);
    }

    private String formatBytes(long bytes) {
        return bytes > 0 ? Formatter.formatShortFileSize(this, bytes) : "--";
    }

    private String nonEmpty(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }

    private CharSequence applyPerfOverlayColors(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }

        SpannableString spannable = new SpannableString(text);
        applyFsrSpan(spannable, text);
        applyMicSpan(spannable, text);
        return spannable;
    }

    private void applyFsrSpan(SpannableString spannable, String text) {
        if (!fsrEnabled) {
            return;
        }
        int start = text.indexOf("FSR ");
        if (start < 0) {
            return;
        }

        int end = text.indexOf('\n', start);
        if (end < 0) {
            end = text.indexOf("  ", start);
        }
        if (end < 0) {
            end = text.length();
        }

        spannable.setSpan(new ForegroundColorSpan(Color.rgb(250, 191, 2)),
                start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void applyMicSpan(SpannableString spannable, String text) {
        int start = text.indexOf("Mic");
        if (start < 0) {
            start = text.indexOf("麦克风");
        }
        if (start < 0) {
            return;
        }
        int end = text.indexOf('\n', start);
        if (end < 0) {
            end = text.length();
        }
        spannable.setSpan(new ForegroundColorSpan(Color.rgb(79, 210, 122)),
                start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    @Override
    public void onUsbPermissionPromptStarting() {
        logSessionInfo("USB", "正在请求 USB 手柄授权");
        usbPermissionPromptVisible = true;
        streamLoadingController.setCancelEnabled(false);
        // Disable PiP auto-enter while the USB permission prompt is on-screen. This prevents
        // us from entering PiP while the user is interacting with the OS permission dialog.
        suppressPipRefCount++;
        updatePipAutoEnter();
    }

    @Override
    public void onUsbPermissionPromptCompleted() {
        logSessionInfo("USB", "USB 手柄授权流程已结束");
        usbPermissionPromptVisible = false;
        streamLoadingController.setCancelEnabled(true);
        suppressPipRefCount--;
        updatePipAutoEnter();
    }

    @Override
    public boolean onKey(View view, int keyCode, KeyEvent keyEvent) {
        switch (keyEvent.getAction()) {
            case KeyEvent.ACTION_DOWN:
                return handleKeyDown(keyEvent);
            case KeyEvent.ACTION_UP:
                return handleKeyUp(keyEvent);
            case KeyEvent.ACTION_MULTIPLE:
                return handleKeyMultiple(keyEvent);
            default:
                return false;
        }
    }

    @Override
    public void onBackPressed() {
        if (streamLoadingController != null && streamLoadingController.isVisible()) {
            if (!usbPermissionPromptVisible) {
                finish();
            }
            return;
        }
        showGameMenu();
    }

    //禁用鼠标
    private boolean disableMouseModel;

    //本地鼠标光标切换
    public void switchMouseLocalCursor(){
        if (!grabbedInput) {
            inputCaptureProvider.enableCapture();
            grabbedInput = true;
        }
        cursorVisible = !cursorVisible;
        if (cursorVisible) {
            inputCaptureProvider.showCursor();
        } else {
            inputCaptureProvider.hideCursor();
        }
    }

    /** Returns the mouse and touch mode currently applied to this stream. */
    public int getCurrentMouseMode() {
        return currentMouseMode;
    }

    public void switchMouseModel(int which){
        cancelStylusInput();
        currentMouseMode = which;
        disableMouseModel=false;
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
        if (multiGestureTouchpadController != null) {
            multiGestureTouchpadController.destroy();
            multiGestureTouchpadController = null;
        }
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
        //多点触控
        if(which==0){
            prefConfig.enableMultiTouchScreen=true;
            prefConfig.touchscreenTrackpad=false;
        }
        //普通鼠标模式
        if(which==1){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=false;
        }
        //触控板模式
        if(which==2){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=true;
        }
        //禁用鼠标
        if(which==3){
            disableMouseModel=true;
            // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
            // Refresh overlay routing after the extension controller was detached above.
            setVirtualMouseInputSuppressed(false);
            setVideoZoomInputSuppressed(false);
            // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
            return;
        }
        //普通鼠标 左右键互换
        if(which==4){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=false;
        }

        //触控板模式 仅移动
        if(which==5){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=true;
        }

        //触控板模式 仅移动&左键点击
        if(which==6){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=true;
        }

        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
        // Dedicated mode for the isolated multi-gesture touchpad extension.
        if(which==MultiGestureTouchpadExtensionController.MODE_ID){
            prefConfig.enableMultiTouchScreen=false;
            prefConfig.touchscreenTrackpad=true;
            multiGestureTouchpadController = new MultiGestureTouchpadExtensionController(
                    this,
                    conn,
                    streamView,
                    (View) rootView,
                    prefConfig,
                    videoZoomController);
        }
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END

        for (int i = 0; i < touchContextMap.length; i++) {
            if (!prefConfig.touchscreenTrackpad) {
                if(which==4){
                    touchContextMap[i] = new AbsoluteTouchSwitchContext(conn, i, streamView);
                }else{
                    touchContextMap[i] = new AbsoluteTouchContext(conn, i, streamView);
                }
            }
            else {
                if(which==5||which==6){
                    touchContextMap[i] = new RelativeTouchSwitchContext(conn, i,
                            REFERENCE_HORIZ_RES, REFERENCE_VERT_RES,
                            streamView, prefConfig, which != 5);
                }else{
                    touchContextMap[i] = new RelativeTouchContext(conn, i,
                            REFERENCE_HORIZ_RES, REFERENCE_VERT_RES,
                            streamView, prefConfig);
                }
            }
        }

        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
        // Hide other full-screen touch layers while this mode owns touchscreen gestures.
        setVirtualMouseInputSuppressed(false);
        setVideoZoomInputSuppressed(false);
        // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
    }

    public void showHUD(){
        prefConfig.enablePerfOverlay=!prefConfig.enablePerfOverlay;
        if(prefConfig.enablePerfOverlay){
            performanceOverlayView.setVisibility(View.VISIBLE);
            if(prefConfig.enablePerfOverlayLite){
                performanceOverlayLite.setVisibility(View.VISIBLE);
            }else{
                performanceOverlayBig.setVisibility(View.VISIBLE);
            }
            return;
        }
        performanceOverlayView.setVisibility(View.GONE);
    }

    public void switchHUD(){
        performanceOverlayView.setVisibility(View.VISIBLE);
        if(performanceOverlayLite.getVisibility()==View.VISIBLE){
            prefConfig.enablePerfOverlayLite=false;
            performanceOverlayBig.setVisibility(View.VISIBLE);
            performanceOverlayLite.setVisibility(View.GONE);
            return;
        }
        prefConfig.enablePerfOverlayLite=true;
        performanceOverlayBig.setVisibility(View.GONE);
        performanceOverlayLite.setVisibility(View.VISIBLE);
    }

    public void setPerformanceOverlayMode(){
        if(prefConfig.enablePerfOverlayLite){
            performanceOverlayBig.setVisibility(View.GONE);
            performanceOverlayLite.setVisibility(View.VISIBLE);
        }else{
            performanceOverlayLite.setVisibility(View.GONE);
            performanceOverlayBig.setVisibility(View.VISIBLE);
        }
        performanceOverlayView.setVisibility(prefConfig.enablePerfOverlay ? View.VISIBLE : View.GONE);
    }

    //切换触控灵敏度开关
    public void switchTouchSensitivity(){
        prefConfig.enableTouchSensitivity=!prefConfig.enableTouchSensitivity;
    }

    //更新虚拟布局视图
    public void updateVirtualView(){
        if (virtualController != null && prefConfig.onscreenController) {
            virtualController.refreshLayout();
        }
        if(keyBoardController !=null && prefConfig.enableKeyboard){
            keyBoardController.refreshLayout();
        }
        if(keyBoardLayoutController!=null){
            keyBoardLayoutController.refreshLayout();
        }
    }

    //切换虚拟手柄模式
    public void switchVirtualController(KeyBoardController.ControllerMode mode){
        if(virtualController==null||!prefConfig.onscreenController){
            Toast.makeText(this,"请先打开虚拟手柄开关！",Toast.LENGTH_SHORT).show();
            return;
        }
        virtualController.switchMode(mode);

    }
    //返回虚拟手柄当前的状态
    public KeyBoardController.ControllerMode getVirtualControllerMode(){
        if(virtualController==null){
            return KeyBoardController.ControllerMode.NONE;
        }
        return virtualController.getControllerMode();
    }

    //切换虚拟手柄模式
    public void switchVirtualKeyController(KeyBoardController.ControllerMode mode){
        if(keyBoardController==null||!prefConfig.enableKeyboard){
            Toast.makeText(this,"请先打开虚拟按键开关！",Toast.LENGTH_SHORT).show();
            return;
        }
        keyBoardController.switchMode(mode);

    }
    //返回虚拟手柄当前的状态
    public KeyBoardController.ControllerMode getVirtualKeyControllerMode(){
        if(keyBoardController==null){
            return KeyBoardController.ControllerMode.NONE;
        }
        return keyBoardController.getControllerMode();
    }


    public boolean isPortrait;

    //横竖屏切换
    public void switchLandscapePortraitScreen(){
        if(getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE){
            isPortrait =true;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        }else{
            isPortrait =false;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        }
    }

    // 会话内画面查看模式：手势缩放/平移，轻点发送鼠标左键。
    public void screenMoveZoom(){
        if (videoZoomGestureOverlay == null) {
            return;
        }

        boolean enabled = !videoZoomGestureOverlay.isModeEnabled();
        boolean keepCurrentTransform = !enabled && prefConfig.keepVideoZoomOnDisable;
        videoZoomGestureOverlay.setModeEnabled(enabled, !keepCurrentTransform);
        setVideoZoomInputSuppressed(false);
        setVirtualMouseInputSuppressed(false);
        if (enabled) {
            refreshVideoZoomOverlayZOrder();
        }
        Toast.makeText(this, enabled ? R.string.video_zoom_enabled_hint
                : keepCurrentTransform ? R.string.video_zoom_disabled_retained
                : R.string.video_zoom_disabled, Toast.LENGTH_SHORT).show();
    }

    public boolean getScreenMoveZoom(){
        return videoZoomGestureOverlay != null && videoZoomGestureOverlay.isModeEnabled();
    }

    public boolean isVirtualMouseEnabled() {
        return virtualMouseOverlay != null && virtualMouseOverlay.isEnabledForCurrentStream();
    }

    public void toggleVirtualMouse() {
        if (virtualMouseOverlay == null) {
            return;
        }
        if (!virtualMouseOverlay.isEnabledForCurrentStream()) {
            if (multiGestureTouchpadController != null) {
                Toast.makeText(this, R.string.virtual_mouse_blocked_multi_gesture_touchpad, Toast.LENGTH_SHORT).show();
                return;
            }
            if (disableMouseModel) {
                Toast.makeText(this, R.string.virtual_mouse_blocked_mouse_disabled, Toast.LENGTH_SHORT).show();
                return;
            }
            if (getScreenMoveZoom()) {
                Toast.makeText(this, R.string.virtual_mouse_blocked_screen_zoom, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        virtualMouseOverlay.toggleEnabledForCurrentStream();
    }

    private boolean isBackgroundReconnectCandidate(int errorCode) {
        if (tailcatSession || errorCode == MoonBridge.ML_ERROR_GRACEFUL_TERMINATION ||
                errorCode == MoonBridge.ML_ERROR_PROTECTED_CONTENT ||
                errorCode == MoonBridge.ML_ERROR_FRAME_CONVERSION ||
                isQuitSteamingFlag || isFinishing()) {
            return false;
        }
        if (backgroundReconnectAttempt >= MAX_BACKGROUND_RECONNECT_ATTEMPTS) {
            return false;
        }

        long now = SystemClock.elapsedRealtime();
        return streamSessionBackgrounded ||
                backgroundReconnectAttempt > 0 ||
                now <= backgroundReconnectEligibleUntilElapsedMs;
    }

    private void prepareBackgroundReconnect(int errorCode) {
        if (!isBackgroundReconnectCandidate(errorCode) || pendingBackgroundReconnect ||
                restartingForBackgroundReconnect) {
            return;
        }

        pendingBackgroundReconnect = true;
        backgroundReconnectCleanupComplete = false;
        pendingBackgroundReconnectErrorCode = errorCode;
        backgroundReconnectEligibleUntilElapsedMs = 0L;
        displayedFailureDialog = false;
        logSessionWarn("CONNECT", "后台期间连接中断，等待回到前台自动恢复, code=" + errorCode);
        LimeLog.warning("Background stream interrupted; reconnect will start when Game resumes. code="
                + errorCode);

        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (controllerHandler != null) {
            stopControllerHandler("background-reconnect-" + errorCode);
        }
        if (grabbedInput) {
            setInputGrabState(false);
        }

        int nextAttempt = Math.min(backgroundReconnectAttempt + 1,
                MAX_BACKGROUND_RECONNECT_ATTEMPTS);
        streamLoadingController.showPreparing(getString(
                R.string.stream_background_reconnecting,
                nextAttempt,
                MAX_BACKGROUND_RECONNECT_ATTEMPTS));
        stopConnection(() -> {
            backgroundReconnectCleanupComplete = true;
            maybeStartBackgroundReconnect();
        });
    }

    private void handleBackgroundReconnectAttemptFailed(int errorCode) {
        if (isFinishing() || isQuitSteamingFlag || restartingForBackgroundReconnect ||
                backgroundReconnectAttempt <= 0 ||
                backgroundReconnectAttempt >= MAX_BACKGROUND_RECONNECT_ATTEMPTS) {
            return;
        }

        pendingBackgroundReconnect = true;
        backgroundReconnectCleanupComplete = true;
        pendingBackgroundReconnectErrorCode = errorCode;
        displayedFailureDialog = false;
        connecting = false;
        logSessionWarn("CONNECT", "后台回连失败，准备重试, attempt="
                + backgroundReconnectAttempt + ", code=" + errorCode);
        maybeStartBackgroundReconnect();
    }

    private void maybeStartBackgroundReconnect() {
        if (!pendingBackgroundReconnect || !backgroundReconnectCleanupComplete ||
                restartingForBackgroundReconnect || !activityResumed ||
                isFinishing() || isQuitSteamingFlag) {
            return;
        }

        final int nextAttempt = backgroundReconnectAttempt + 1;
        if (nextAttempt > MAX_BACKGROUND_RECONNECT_ATTEMPTS) {
            pendingBackgroundReconnect = false;
            displayedFailureDialog = true;
            streamLoadingController.showFailure(getString(R.string.conn_terminated_msg)
                    + "\n\n" + getString(R.string.error_code_prefix) + " "
                    + pendingBackgroundReconnectErrorCode);
            return;
        }

        pendingBackgroundReconnect = false;
        restartingForBackgroundReconnect = true;
        getIntent().putExtra(EXTRA_BACKGROUND_RECONNECT_ATTEMPT, nextAttempt);
        streamLoadingController.showPreparing(getString(
                R.string.stream_background_reconnecting,
                nextAttempt,
                MAX_BACKGROUND_RECONNECT_ATTEMPTS));
        logSessionInfo("CONNECT", "准备重建串流页面并回连，第 " + nextAttempt + "/"
                + MAX_BACKGROUND_RECONNECT_ATTEMPTS + " 次");
        LimeLog.info("Background stream reconnect: scheduling attempt " + nextAttempt + "/"
                + MAX_BACKGROUND_RECONNECT_ATTEMPTS);

        long retryDelayMs = nextAttempt == 1 ? 250L : nextAttempt == 2 ? 1_250L : 2_500L;
        backgroundReconnectHandler.postDelayed(() -> {
            if (isFinishing() || isQuitSteamingFlag) {
                restartingForBackgroundReconnect = false;
                return;
            }
            if (!activityResumed) {
                restartingForBackgroundReconnect = false;
                pendingBackgroundReconnect = true;
                backgroundReconnectCleanupComplete = true;
                return;
            }
            recreate();
        }, retryDelayMs);
    }

    private boolean isStreamVisibleWhilePaused() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode()) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode()) {
            return true;
        }
        return presentation != null && presentation.isShowing();
    }

    private void acquireBackgroundStreamWakeLock() {
        if (backgroundStreamWakeLock == null) {
            PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
            backgroundStreamWakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":background-stream");
            backgroundStreamWakeLock.setReferenceCounted(false);
        }
        if (!backgroundStreamWakeLock.isHeld()) {
            backgroundStreamWakeLock.acquire();
        }
    }

    private void releaseBackgroundStreamWakeLock() {
        if (backgroundStreamWakeLock != null && backgroundStreamWakeLock.isHeld()) {
            backgroundStreamWakeLock.release();
        }
    }

    private void suspendStreamForBackground() {
        suspendStreamForBackground(false);
    }

    private void suspendStreamForBackground(boolean renderSurfaceUnavailable) {
        if (streamSessionBackgrounded || !connected || isFinishing()) {
            return;
        }
        if (!renderSurfaceUnavailable && isStreamVisibleWhilePaused()) {
            return;
        }

        streamSessionBackgrounded = true;
        backgroundReconnectEligibleUntilElapsedMs = Long.MAX_VALUE;
        logSessionInfo("LIFECYCLE", "串流进入后台挂起，保留网络会话");
        LimeLog.info("Background stream: retaining session while activity is stopped");

        decoderRenderer.notifyVideoBackground();
        if (audioRenderer != null) {
            audioRenderer.setBackgrounded(true);
        }

        if (grabbedInput) {
            restoreInputGrabAfterBackground = true;
            setInputGrabState(false);
        }
        if (controllerHandler != null) {
            recordExplicitHapticsStop("background-suspend");
            controllerHandler.stopAllHaptics();
            controllerHandler.disableSensors();
        }

        if (micStatus == 1 && conn != null) {
            restartMicAfterBackground = true;
            conn.stopMicUplink();
            micStatus = 0;
        }

        acquireBackgroundStreamWakeLock();
    }

    private void resumeRetainedStreamIfReady() {
        if (!streamSessionBackgrounded || !connected || isFinishing()) {
            return;
        }
        if (!activityResumed && !isStreamVisibleWhilePaused()) {
            return;
        }

        Surface renderTarget;
        if (glesRenderingEnabled) {
            if (!surfaceCreated || !fsrDisplaySurfaceCreated || !fsrInputSurfaceReady ||
                    fsrInputSurface == null || !fsrInputSurface.isValid()) {
                return;
            }
            renderTarget = fsrInputSurface;
        }
        else if (vulkanActive && vulkanVideoBackend != null) {
            Surface displaySurface = streamView.getHolder().getSurface();
            if (!surfaceCreated || displaySurface == null || !displaySurface.isValid()) {
                return;
            }
            if (vulkanVideoBackend.setDisplaySurface(displaySurface)) {
                vulkanVideoBackend.setDisplayRefreshRate(getCurrentDisplayRefreshRate());
                renderTarget = vulkanVideoBackend.getInputSurface();
                if (renderTarget == null || !renderTarget.isValid()) {
                    fallbackVulkanToSystem("Vulkan 恢复表面失败");
                    renderTarget = displaySurface;
                }
            }
            else {
                fallbackVulkanToSystem("Vulkan 恢复表面失败");
                renderTarget = displaySurface;
            }
        }
        else {
            renderTarget = streamView.getHolder().getSurface();
            if (!surfaceCreated || renderTarget == null || !renderTarget.isValid()) {
                return;
            }
        }

        // SurfaceView may reuse its Java Surface after replacing the native BufferQueue.
        // Rebind direct output on resume even when the Java object is unchanged. GLES and
        // Vulkan own separate input Surfaces, so unchanged targets can remain attached.
        decoderRenderer.setRenderTarget(renderTarget, !glesRenderingEnabled && !vulkanActive);
        decoderRenderer.notifyVideoForeground();
        if (audioRenderer != null) {
            audioRenderer.setBackgrounded(false);
        }
        if (controllerHandler != null) {
            controllerHandler.refreshAudioHapticsState();
            controllerHandler.enableSensors();
        }

        streamSessionBackgrounded = false;
        backgroundReconnectEligibleUntilElapsedMs = SystemClock.elapsedRealtime()
                + BACKGROUND_RECONNECT_GRACE_MS;
        releaseBackgroundStreamWakeLock();
        logSessionInfo("LIFECYCLE", "渲染表面已恢复，继续原串流会话");

        scheduleBackgroundInputRestore();
        restartMicAfterBackgroundIfNeeded();
    }

    private void scheduleBackgroundInputRestore() {
        if (restoreInputGrabAfterBackground) {
            backgroundReconnectHandler.removeCallbacks(restoreBackgroundInput);
            backgroundReconnectHandler.postDelayed(restoreBackgroundInput, 150);
        }
    }

    private void restoreBackgroundInputIfReady() {
        // Keep the restore pending if the window has not regained focus yet.
        if (restoreInputGrabAfterBackground && activityResumed && connected &&
                !streamSessionBackgrounded && !isFinishing() && hasWindowFocus()) {
            setInputGrabState(true);
            restoreInputGrabAfterBackground = false;
            logSessionInfo("LIFECYCLE", "串流页面恢复焦点，已恢复输入");
        }
    }

    private void restartMicAfterBackgroundIfNeeded() {
        if (!restartMicAfterBackground || conn == null || micToggleInFlight) {
            return;
        }

        restartMicAfterBackground = false;
        micToggleInFlight = true;
        final NvConnection currentConn = conn;
        new Thread(() -> {
            boolean started = currentConn.startMicUplink();
            runOnUiThread(() -> {
                micToggleInFlight = false;
                if (currentConn == conn && connected && !streamSessionBackgrounded) {
                    micStatus = started ? 1 : 0;
                }
                else if (started) {
                    currentConn.stopMicUplink();
                }
            });
        }, "MicBackgroundResume").start();
    }

    public void setVirtualMouseInputSuppressed(boolean suppressed) {
        if (virtualMouseOverlay == null) {
            return;
        }

        boolean gameMenuShowing = dialogGameMenu != null
                && dialogGameMenu.getDialog() != null
                && dialogGameMenu.getDialog().isShowing();
        boolean fullKeyboardShowing = keyBoardLayoutController != null
                && keyBoardLayoutController.isVisible();
        virtualMouseOverlay.setInputSuppressed(suppressed
                || disableMouseModel
                || getScreenMoveZoom()
                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
                || multiGestureTouchpadController != null
                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
                || isHidingOverlays
                || gameMenuShowing
                || fullKeyboardShowing
                || !hasWindowFocus());
    }

    public void setVideoZoomInputSuppressed(boolean suppressed) {
        if (videoZoomGestureOverlay == null) {
            return;
        }

        boolean gameMenuShowing = dialogGameMenu != null
                && dialogGameMenu.getDialog() != null
                && dialogGameMenu.getDialog().isShowing();
        boolean fullKeyboardShowing = keyBoardLayoutController != null
                && keyBoardLayoutController.isVisible();
        videoZoomGestureOverlay.setInputSuppressed(suppressed
                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] BEGIN
                || multiGestureTouchpadController != null
                // EXTENSION DEVELOPMENT [EXT-TOUCHPAD-MULTI-GESTURE] [MODIFIED] END
                || isHidingOverlays
                || gameMenuShowing
                || fullKeyboardShowing
                || !hasWindowFocus());
        if (videoZoomGestureOverlay.isModeEnabled()
                && videoZoomGestureOverlay.getVisibility() == View.VISIBLE) {
            refreshVideoZoomOverlayZOrder();
        }
    }

    private void handleVideoZoomTap(float x, float y) {
        if (conn == null || videoZoomController == null
                || !videoZoomController.mapPointToNormalizedVideo(x, y, videoZoomTapPoint)) {
            return;
        }

        videoZoomController.getBaseVideoRect(videoZoomBaseRect);
        int referenceWidth = Math.max(1, Math.min(Short.MAX_VALUE,
                Math.round(videoZoomBaseRect.width())));
        int referenceHeight = Math.max(1, Math.min(Short.MAX_VALUE,
                Math.round(videoZoomBaseRect.height())));
        int positionX = Math.max(0, Math.min(referenceWidth - 1,
                Math.round(videoZoomTapPoint.x * (referenceWidth - 1))));
        int positionY = Math.max(0, Math.min(referenceHeight - 1,
                Math.round(videoZoomTapPoint.y * (referenceHeight - 1))));
        conn.sendMousePosition((short) positionX, (short) positionY,
                (short) referenceWidth, (short) referenceHeight);
        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
    }

    private void refreshVideoZoomOverlayZOrder() {
        if (videoZoomGestureOverlay == null) {
            return;
        }
        videoZoomGestureOverlay.bringToFront();
        if (performanceOverlayView != null) {
            performanceOverlayView.bringToFront();
        }
        if (notificationOverlayView != null) {
            notificationOverlayView.bringToFront();
        }
        View loadingOverlay = findViewById(R.id.stream_loading_overlay);
        if (loadingOverlay != null) {
            loadingOverlay.bringToFront();
        }
        if (virtualMouseOverlay != null) {
            virtualMouseOverlay.bringToFront();
        }
    }

    private VirtualMouseController createVirtualMouseController() {
        return new VirtualMouseController(new RemoteMouseSink() {
            @Override
            public void sendAbsolutePosition(float x, float y,
                                             float referenceWidth, float referenceHeight) {
                if (conn == null) {
                    return;
                }

                int width = Math.max(1, Math.min(Short.MAX_VALUE, Math.round(referenceWidth)));
                int height = Math.max(1, Math.min(Short.MAX_VALUE, Math.round(referenceHeight)));
                float normalizedX = x / Math.max(referenceWidth, 1f);
                float normalizedY = y / Math.max(referenceHeight, 1f);
                int positionX = Math.max(0, Math.min(width - 1,
                        Math.round(normalizedX * (width - 1))));
                int positionY = Math.max(0, Math.min(height - 1,
                        Math.round(normalizedY * (height - 1))));
                conn.sendMousePosition((short) positionX, (short) positionY,
                        (short) width, (short) height);
            }

            @Override
            public void sendButton(Button button, boolean pressed) {
                if (conn == null) {
                    return;
                }

                byte remoteButton;
                switch (button) {
                    case LEFT:
                        remoteButton = MouseButtonPacket.BUTTON_LEFT;
                        break;
                    case RIGHT:
                        remoteButton = MouseButtonPacket.BUTTON_RIGHT;
                        break;
                    case MIDDLE:
                    default:
                        remoteButton = MouseButtonPacket.BUTTON_MIDDLE;
                        break;
                }

                if (pressed) {
                    conn.sendMouseButtonDown(remoteButton);
                }
                else {
                    conn.sendMouseButtonUp(remoteButton);
                }
            }

            @Override
            public void sendVerticalScroll(int ticks) {
                if (conn != null) {
                    conn.sendMouseScroll((byte) Math.max(Byte.MIN_VALUE,
                            Math.min(Byte.MAX_VALUE, ticks)));
                }
            }

            @Override
            public void sendHorizontalScroll(int ticks) {
                if (conn != null) {
                    conn.sendMouseHScroll((byte) Math.max(Byte.MIN_VALUE,
                            Math.min(Byte.MAX_VALUE, ticks)));
                }
            }

            @Override
            public void sendHighResVerticalScroll(int amount) {
                if (conn != null) {
                    conn.sendMouseHighResScroll((short) Math.max(Short.MIN_VALUE,
                            Math.min(Short.MAX_VALUE, amount)));
                }
            }

            @Override
            public void sendHighResHorizontalScroll(int amount) {
                if (conn != null) {
                    conn.sendMouseHighResHScroll((short) Math.max(Short.MIN_VALUE,
                            Math.min(Short.MAX_VALUE, amount)));
                }
            }
        });
    }

    private void getVirtualMouseBaseVideoRect(RectF outRect) {
        if (videoZoomController != null) {
            videoZoomController.getBaseVideoRect(outRect);
            return;
        }
        if (streamView == null || streamView.getWidth() <= 0 || streamView.getHeight() <= 0) {
            outRect.set(0f, 0f,
                    virtualMouseOverlay != null ? virtualMouseOverlay.getWidth() : 1f,
                    virtualMouseOverlay != null ? virtualMouseOverlay.getHeight() : 1f);
            return;
        }
        outRect.set(streamView.getLeft(), streamView.getTop(),
                streamView.getRight(), streamView.getBottom());
    }

    private void applyVirtualMouseVideoOffset(float offsetXPx, float offsetYPx) {
        if (videoZoomController != null) {
            videoZoomController.setExternalOffset(offsetXPx, offsetYPx);
        }
    }

    public void disconnect() {
        finish();
    }

    private GameMenuFragment dialogGameMenu;

    /** Own transfer work for as long as the current stream remains connected. */
    public FileTransferQueue getFileTransferQueue() {
        if (fileTransferQueue == null && connected) {
            String hostId = getIntent().getStringExtra(EXTRA_PC_UUID);
            fileTransferQueue = new FileTransferQueue(getApplicationContext(), this::requestFileTransfer,
                    () -> getRemoteNetworkObservation().path == StreamNetworkPath.RELAY, hostId);
        }
        return fileTransferQueue;
    }

    private void closeFileTransferQueue() {
        if (fileTransferQueue != null) {
            fileTransferQueue.close();
            fileTransferQueue = null;
        }
    }

    /** Use the same paired endpoint as the active stream, reusing the HTTP instance across chunks. */
    public byte[] requestFileTransfer(String action, Map<String, String> arguments, byte[] postBody)
            throws IOException {
        Map<String, String> query;
        if (arguments != null && arguments.containsKey("trace")) {
            query = arguments;
        } else {
            query = arguments == null ? new HashMap<>() : new HashMap<>(arguments);
            query.put("trace", UUID.randomUUID().toString());
        }
        long started = SystemClock.elapsedRealtime();
        try {
            byte[] result = getPairedExtensionHttp().requestFileTransfer(action, query, postBody,
                    failure -> logFileRequest(action, query, started,
                            "retrying:" + FileTransferQueue.diagnosticError(failure)));
            if ("info".equals(action) || "list".equals(action)) {
                logFileRequest(action, query, started, "ok");
            }
            return result;
        } catch (IOException failure) {
            logFileRequest(action, query, started, FileTransferQueue.diagnosticError(failure));
            throw failure;
        }
    }

    private void logFileRequest(String action, Map<String, String> query, long started, String result) {
        String offset = query.get("offset");
        StreamLogStore.recordFeatureEvent(this, "FILE_TRANSFER", "trace=" + query.get("trace")
                + " stage=" + action + " offset=" + (offset == null ? "0" : offset) + " result=" + result
                + " elapsed_ms=" + (SystemClock.elapsedRealtime() - started));
    }

    private synchronized NvHTTP getPairedExtensionHttp() throws IOException {
        StreamReqBean request = streamReqBean;
        if (!connected || request == null || request.getServerCert() == null) {
            throw new IOException(getString(R.string.file_transfer_unavailable_session));
        }
        if (pairedExtensionHttp == null) {
            pairedExtensionHttp = new NvHTTP(request.getActiveAddress(), request.getHttpsPort(),
                    request.getUniqueId(), request.getServerCert(), request.getCryptoProvider());
        }
        return pairedExtensionHttp;
    }

    /** Retain the game menu while an Android document picker or viewer covers the stream. */
    public boolean startFileTransferActivity(Intent intent) {
        if (fileTransferExternalActivity || isFinishing()) return false;
        try {
            fileTransferExternalActivity = true;
            startActivityForResult(intent, FILE_TRANSFER_ACTIVITY_REQUEST);
            return true;
        } catch (ActivityNotFoundException | SecurityException error) {
            fileTransferExternalActivity = false;
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_TRANSFER_ACTIVITY_REQUEST) return;

        fileTransferExternalActivity = false;
        android.app.Fragment panel = getFragmentManager().findFragmentByTag(GameFileTransferFragment.TAG);
        if (panel instanceof GameFileTransferFragment && connected) {
            ((GameFileTransferFragment) panel).onExternalActivityResult(resultCode, data);
        }
    }
    @Override
    public void showGameMenu() {
        cancelStylusInput();
        if (dialogGameMenu != null && dialogGameMenu.getDialog() != null &&
                dialogGameMenu.getDialog().isShowing()) {
            return;
        }
        cancelDsTouchpadDrag();
        releaseDsTouchpadInput();
        setVirtualMouseInputSuppressed(true);
        setVideoZoomInputSuppressed(true);
        if (controllerHandler != null) {
            controllerHandler.setGameMenuVisible(true);
        }
        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.cancelKeyboardShow();
        }
        dialogGameMenu=new GameMenuFragment();
        dialogGameMenu.setWidth(UiHelper.dpToPx(this,364));
        dialogGameMenu.setConn(conn);
        dialogGameMenu.setGame(this);
        dialogGameMenu.show(getFragmentManager());
    }

    public boolean isGamepadMouseModeEnabled() {
        return controllerHandler != null && controllerHandler.isMouseEmulationActive();
    }

    public void toggleGamepadMouseMode() {
        if (controllerHandler == null) {
            return;
        }

        boolean enable = !controllerHandler.isMouseEmulationActive();
        if (!controllerHandler.setMouseEmulationActive(enable)) {
            Toast.makeText(this, R.string.game_menu_connect_gamepad, Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, enable ? R.string.game_menu_gamepad_mouse_enabled
                : R.string.game_menu_gamepad_mouse_disabled, Toast.LENGTH_SHORT).show();
    }

    public void onGameMenuDismissed() {
        if (controllerHandler != null) {
            controllerHandler.setGameMenuVisible(false);
        }
        dialogGameMenu = null;
        revealDsTouchpadAndScheduleAutoHide();
    }

    @Override
    public void dispatchGameMenuKeyEvent(int keyCode, boolean down) {
        runOnUiThread(() -> {
            if (dialogGameMenu == null) {
                return;
            }

            long eventTime = SystemClock.uptimeMillis();
            KeyEvent event = new KeyEvent(eventTime, eventTime,
                    down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                    keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_GAMEPAD);
            BaseGameMenuFragmentDialog.dispatchKeyEventToTopDialog(event);
        });
    }
    public void showSecondScreen() {
        registerExternalDisplayListener();
        Display display = findPreferredExternalDisplay();
        if (display != null) {
            routeRenderViewToExternalDisplay(display);
        }
        else {
            logSessionInfo("DISPLAY", "当前未检测到可用的外接显示器，等待热插拔事件");
        }
    }

    private void registerExternalDisplayListener() {
        if (externalDisplayListenerRegistered || externalDisplayRoutingDestroyed) {
            return;
        }

        externalDisplayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        if (externalDisplayManager != null) {
            externalDisplayManager.registerDisplayListener(
                    externalDisplayListener, externalDisplayHandler);
            externalDisplayListenerRegistered = true;
        }
    }

    private void unregisterExternalDisplayListener() {
        if (externalDisplayListenerRegistered && externalDisplayManager != null) {
            externalDisplayManager.unregisterDisplayListener(externalDisplayListener);
        }
        externalDisplayListenerRegistered = false;
    }

    private void scheduleExternalDisplayAttach() {
        externalDisplayHandler.removeCallbacks(delayedExternalDisplayAttach);
        externalDisplayHandler.postDelayed(delayedExternalDisplayAttach, 250);
    }

    private Display findPreferredExternalDisplay() {
        if (externalDisplayManager == null) {
            externalDisplayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        }
        if (externalDisplayManager == null) {
            return null;
        }

        Display display = findUsableExternalDisplay(
                externalDisplayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION));
        return display != null
                ? display
                : findUsableExternalDisplay(externalDisplayManager.getDisplays());
    }

    private Display findUsableExternalDisplay(Display[] displays) {
        for (Display display : displays) {
            if (display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY
                    && display.isValid()) {
                return display;
            }
        }
        return null;
    }

    private String describeDisplay(Display display) {
        if (display == null) {
            return "display=null";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = display.getMode();
            return "displayId=" + display.getDisplayId() + ", name=" + display.getName()
                    + ", mode=" + mode.getPhysicalWidth() + "x" + mode.getPhysicalHeight()
                    + "@" + String.format(Locale.US, "%.2f", mode.getRefreshRate());
        }
        Point size = new Point();
        display.getSize(size);
        return "displayId=" + display.getDisplayId() + ", name=" + display.getName()
                + ", size=" + size.x + "x" + size.y;
    }

    private View getDisplayRenderView() {
        return glesRenderingEnabled ? fsrView : streamView;
    }

    private void rememberHandsetRenderHost(View renderView) {
        if (handsetRenderParent != null || renderView == null) {
            return;
        }

        ViewParent parent = renderView.getParent();
        if (parent instanceof ViewGroup) {
            handsetRenderParent = (ViewGroup) parent;
            handsetRenderIndex = handsetRenderParent.indexOfChild(renderView);
            handsetRenderLayoutParams = renderView.getLayoutParams();
        }
    }

    private void routeRenderViewToExternalDisplay(Display display) {
        if (externalDisplayRoutingDestroyed || display == null || !display.isValid()
                || activeExternalDisplayId != Display.INVALID_DISPLAY) {
            return;
        }

        View renderView = getDisplayRenderView();
        if (renderView == null) {
            return;
        }
        rememberHandsetRenderHost(renderView);
        if (handsetRenderParent == null) {
            logSessionInfo("DISPLAY", "外屏切换失败：无法确定手机端渲染容器");
            return;
        }

        final SecondaryDisplayPresentation newPresentation =
                new SecondaryDisplayPresentation(this, display);
        newPresentation.setOnDismissListener(dialog -> {
            if (!externalDisplayRoutingDestroyed && presentation == newPresentation) {
                restoreRenderViewToHandset("外接显示窗口已关闭，displayId="
                        + display.getDisplayId());
                scheduleExternalDisplayAttach();
            }
        });

        try {
            newPresentation.show();
        }
        catch (RuntimeException e) {
            newPresentation.setOnDismissListener(null);
            if (newPresentation.isShowing()) {
                newPresentation.dismiss();
            }
            logSessionInfo("DISPLAY", "外屏切换失败：" + e.getMessage());
            return;
        }

        presentation = newPresentation;
        activeExternalDisplayId = display.getDisplayId();
        logSessionInfo("DISPLAY", "渲染画面正在迁移到外接显示器：" + describeDisplay(display));

        if (imeKeyboardExtensionController != null) {
            imeKeyboardExtensionController.clearVideoOffset();
        }
        configureExternalRenderView(renderView, display, newPresentation);
        ViewParent parent = renderView.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(renderView);
        }
        newPresentation.addView(renderView);

        if (stereo3dEnabled && renderView == fsrView) {
            fsrView.post(() -> LimeLog.info(
                    "SBS external presentation measuredLayout="
                            + fsrView.getWidth() + "x" + fsrView.getHeight()
                            + ", fixedSurface=" + getStereoOutputSizeLabel()));
        }
    }

    private void configureExternalRenderView(View renderView, Display display,
                                             SecondaryDisplayPresentation targetPresentation) {
        if (!stereo3dEnabled || renderView != fsrView) {
            return;
        }

        int preferredHeight = getPreferredStereoOutputHeight(display);
        int alternateHeight = preferredHeight == STEREO_FULL_SBS_HEIGHT_1200
                ? STEREO_FULL_SBS_HEIGHT_1080
                : STEREO_FULL_SBS_HEIGHT_1200;
        int targetWidth = getStereoTargetWidth();
        float targetFps = Math.min(prefConfig.fps, 60.0f);
        boolean exactModeSelected = targetPresentation.selectPreferredDisplayMode(
                targetWidth, preferredHeight, targetFps);
        int selectedHeight = preferredHeight;
        if (!exactModeSelected) {
            exactModeSelected = targetPresentation.selectPreferredDisplayMode(
                    targetWidth, alternateHeight, targetFps);
            if (exactModeSelected) {
                selectedHeight = alternateHeight;
            }
        }
        configureStereoOutputSize(targetWidth, selectedHeight);
        logSessionInfo("DISPLAY", exactModeSelected
                ? "外接显示器已请求 " + getStereoOutputSizeLabel() + " "
                + getStereo3dPackingDisplayName() + "模式"
                : "外接显示器未暴露 " + targetWidth
                + "x1080/1200 模式，" + getStereo3dPackingDisplayName()
                + "将适配实际显示尺寸");

        // Some Android vendors expose the physical SBS mode through Display.Mode, but keep
        // the Presentation layer stack at a different logical size. Fill that logical window
        // and let SurfaceFlinger present the selected native SBS buffer across it.
        fsrView.setDesiredAspectRatio(0.0);
        fsrView.setFixedSurfacePixelSize(stereoOutputWidth, stereoOutputHeight);
        FrameLayout.LayoutParams externalLayoutParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        externalLayoutParams.gravity = Gravity.FILL;
        fsrView.setLayoutParams(externalLayoutParams);
        LimeLog.info("SBS external presentation: layout=fill-parent, fixedSurface="
                + getStereoOutputSizeLabel());
    }

    private void restoreRenderViewToHandset(String reason) {
        if (activeExternalDisplayId == Display.INVALID_DISPLAY && presentation == null) {
            return;
        }

        externalDisplayHandler.removeCallbacks(delayedExternalDisplayAttach);
        SecondaryDisplayPresentation oldPresentation = presentation;
        presentation = null;
        activeExternalDisplayId = Display.INVALID_DISPLAY;

        View renderView = getDisplayRenderView();
        if (renderView != null && renderView.getParent() instanceof ViewGroup) {
            ((ViewGroup) renderView.getParent()).removeView(renderView);
        }
        if (oldPresentation != null) {
            oldPresentation.setOnDismissListener(null);
            if (oldPresentation.isShowing()) {
                oldPresentation.dismiss();
            }
        }

        if (externalDisplayRoutingDestroyed || isFinishing() || renderView == null
                || handsetRenderParent == null) {
            return;
        }

        restoreHandsetRenderConfiguration(renderView);
        if (handsetRenderLayoutParams != null) {
            renderView.setLayoutParams(handsetRenderLayoutParams);
        }
        int insertIndex = handsetRenderIndex < 0
                ? handsetRenderParent.getChildCount()
                : Math.min(handsetRenderIndex, handsetRenderParent.getChildCount());
        handsetRenderParent.addView(renderView, insertIndex);
        logSessionInfo("DISPLAY", reason + "；渲染画面已恢复到手机屏幕");
    }

    private void restoreHandsetRenderConfiguration(View renderView) {
        if (renderView != fsrView) {
            return;
        }

        if (stereo3dEnabled) {
            fsrView.setFixedSurfacePixelSize(0, 0);
            fsrView.setDesiredAspectRatio(getStereoOutputAspectRatio());
            fsrView.setMaxRenderFps(60);
        }
        else {
            if (fsrEnabled) {
                int[] fsrOutputSize = getFsrOutputSize();
                fsrView.setFixedSurfacePixelSize(fsrOutputSize[0], fsrOutputSize[1]);
            }
            else {
                fsrView.setFixedSurfacePixelSize(0, 0);
            }
            fsrView.setDesiredAspectRatio(prefConfig.stretchVideo
                    ? 0.0
                    : (double) prefConfig.width / (double) prefConfig.height);
        }
    }

    private void releaseExternalDisplayRouting() {
        externalDisplayRoutingDestroyed = true;
        externalDisplayHandler.removeCallbacksAndMessages(null);
        unregisterExternalDisplayListener();

        SecondaryDisplayPresentation oldPresentation = presentation;
        presentation = null;
        activeExternalDisplayId = Display.INVALID_DISPLAY;
        if (oldPresentation != null) {
            oldPresentation.setOnDismissListener(null);
            if (oldPresentation.isShowing()) {
                oldPresentation.dismiss();
            }
        }
        handsetRenderParent = null;
        handsetRenderLayoutParams = null;
        handsetRenderIndex = -1;
    }


    // 设置surfaceView的圆角 setSurfaceviewCorner(UiHelper.dpToPx(this,24));
    private void setSurfaceviewCorner(final float radius) {

        streamView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                Rect rect = new Rect();
                view.getGlobalVisibleRect(rect);
                int leftMargin = 0;
                int topMargin = 0;
                Rect selfRect = new Rect(leftMargin, topMargin, rect.right - rect.left - leftMargin, rect.bottom - rect.top - topMargin);
                outline.setRoundRect(selfRect, radius);
            }
        });
        streamView.setClipToOutline(true);
    }

    private boolean isGlesRenderingEnabled() {
        return stereo3dEnabled
                || prefConfig.videoRenderMode == PreferenceConfiguration.VideoRenderMode.GLES;
    }

    private boolean isVulkanRenderingEnabled() {
        return !stereo3dEnabled
                && prefConfig.videoRenderMode == PreferenceConfiguration.VideoRenderMode.VULKAN
                && OptionalVulkanVideoLoader.isModuleIncluded();
    }

    private boolean isVulkanFrameGenRequested() {
        return prefConfig != null
                && PreferenceConfiguration.isVulkanFrameGenEnabled(prefConfig.vulkanFrameGenMode);
    }

    public boolean isVulkanRenderingActive() {
        return vulkanActive && vulkanVideoBackend != null && !vulkanFallbackToSystem;
    }

    public void setVulkanFrameGenerationEnabled(boolean enabled) {
        if (!isVulkanRenderingActive()) {
            return;
        }
        prefConfig.vulkanFrameGenMode = enabled
                ? PreferenceConfiguration.VULKAN_FRAME_GEN_2X
                : PreferenceConfiguration.VULKAN_FRAME_GEN_OFF;
        if (decoderRenderer != null) {
            decoderRenderer.setTagFrameGenTimestamps(enabled);
        }
        vulkanVideoBackend.setFrameGenerationEnabled(enabled);
        desiredRefreshRate = prepareDisplayForRendering();
        if (streamView != null && surfaceCreated) {
            Surface surface = streamView.getHolder().getSurface();
            if (surface != null && surface.isValid()) {
                float targetHz = getDesiredDisplayTargetFps();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    surface.setFrameRate(targetHz,
                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                            Surface.CHANGE_FRAME_RATE_ALWAYS);
                }
                else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    surface.setFrameRate(targetHz,
                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
                }
            }
        }
        vulkanVideoBackend.setDisplayRefreshRate(getCurrentDisplayRefreshRate());
        lastVulkanStatsElapsedMs = 0L;
        latestVulkanRealFps = 0f;
        latestVulkanGenFps = 0f;
        logSessionInfo("VULKAN_FG", "热切换插帧=" + (enabled ? "2x" : "关闭")
                + ", displayHz=" + getCurrentDisplayRefreshRate());
        Toast.makeText(this, enabled ? "Vulkan 2x 插帧已开启" : "Vulkan 插帧已关闭",
                Toast.LENGTH_SHORT).show();
    }

    private float getCurrentDisplayRefreshRate() {
        Display activeDisplay = getActiveRenderDisplay();
        if (activeDisplay != null) {
            float hz = activeDisplay.getRefreshRate();
            if (hz > 0f && !Float.isNaN(hz) && !Float.isInfinite(hz)) {
                return hz;
            }
        }
        return desiredRefreshRate > 0f ? desiredRefreshRate : prefConfig.fps;
    }

    private Surface prepareVulkanRenderTargetIfEnabled(Surface displaySurface) {
        if (!vulkanRenderingEnabled || vulkanFallbackToSystem || displaySurface == null) {
            return displaySurface;
        }
        VulkanVideoBackend backend = OptionalVulkanVideoLoader.load(this);
        if (!backend.isAvailable()) {
            fallbackVulkanToSystem("Vulkan 私有模块不可用");
            return displaySurface;
        }
        int upscaleHeight = VulkanPerfFormatter.computeUpscaleHeight(getFsrTarget());
        VulkanVideoConfig cfg = new VulkanVideoConfig(
                prefConfig.width,
                prefConfig.height,
                streamHdrEnabled,
                upscaleHeight,
                getFsrSharpness(),
                isVulkanFrameGenRequested(),
                prefConfig.fps,
                getCurrentDisplayRefreshRate());
        if (!backend.create(displaySurface, cfg) || backend.getInputSurface() == null) {
            backend.release();
            fallbackVulkanToSystem("Vulkan 初始化失败");
            return displaySurface;
        }
        vulkanVideoBackend = backend;
        vulkanActive = true;
        decoderRenderer.setForceImmediateRendering(true);
        decoderRenderer.setTagFrameGenTimestamps(isVulkanFrameGenRequested());
        registerVulkanDisplayListener();
        latestVulkanStats = backend.getStats();
        return backend.getInputSurface();
    }

    private void fallbackVulkanToSystem(String reason) {
        if (vulkanFallbackToSystem) {
            return;
        }
        vulkanFallbackToSystem = true;
        vulkanActive = false;
        fsrEnabled = false;
        latestVulkanStats = VulkanFrameStats.EMPTY;
        if (decoderRenderer != null) {
            decoderRenderer.setTagFrameGenTimestamps(false);
        }
        releaseVulkanVideoBackend();
        logSessionWarn("VULKAN", reason + "，已回退系统渲染");
        runOnUiThread(() -> Toast.makeText(Game.this,
                "Vulkan 渲染不可用，已自动回退系统渲染", Toast.LENGTH_LONG).show());
    }

    private void registerVulkanDisplayListener() {
        if (vulkanDisplayListener != null) {
            return;
        }
        vulkanDisplayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        if (vulkanDisplayManager == null) {
            return;
        }
        vulkanDisplayListener = new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {}

            @Override
            public void onDisplayRemoved(int displayId) {}

            @Override
            public void onDisplayChanged(int displayId) {
                VulkanVideoBackend backend = vulkanVideoBackend;
                if (vulkanActive && backend != null) {
                    backend.setDisplayRefreshRate(getCurrentDisplayRefreshRate());
                }
            }
        };
        vulkanDisplayManager.registerDisplayListener(vulkanDisplayListener, new Handler(Looper.getMainLooper()));
    }

    private void releaseVulkanVideoBackend() {
        if (vulkanDisplayManager != null && vulkanDisplayListener != null) {
            vulkanDisplayManager.unregisterDisplayListener(vulkanDisplayListener);
            vulkanDisplayListener = null;
        }
        if (vulkanVideoBackend != null) {
            vulkanVideoBackend.release();
            vulkanVideoBackend = null;
        }
        vulkanActive = false;
    }

    private void sampleVulkanPerfStats() {
        VulkanVideoBackend backend = vulkanVideoBackend;
        if (!vulkanActive || backend == null) {
            return;
        }
        VulkanFrameStats snapshot = backend.getStats();
        latestVulkanStats = snapshot;
        if (snapshot.status < 0) {
            runOnUiThread(() -> {
                if (vulkanActive && streamView != null && surfaceCreated) {
                    Surface direct = streamView.getHolder().getSurface();
                    fallbackVulkanToSystem("Vulkan 运行期渲染异常");
                    if (direct != null && direct.isValid() && decoderRenderer != null) {
                        decoderRenderer.setRenderTarget(direct, true);
                    }
                }
            });
            return;
        }
        long nowMs = SystemClock.elapsedRealtime();
        if (lastVulkanStatsElapsedMs > 0L && nowMs > lastVulkanStatsElapsedMs) {
            float dtSec = (nowMs - lastVulkanStatsElapsedMs) / 1000.0f;
            if (dtSec >= 0.25f) {
                long dReal = Math.max(0L, snapshot.realFrames - lastVulkanRealFrames);
                long dGen = Math.max(0L, snapshot.generatedFrames - lastVulkanGeneratedFrames);
                latestVulkanRealFps = dReal / dtSec;
                latestVulkanGenFps = dGen / dtSec;
                lastVulkanStatsElapsedMs = nowMs;
                lastVulkanRealFrames = snapshot.realFrames;
                lastVulkanGeneratedFrames = snapshot.generatedFrames;
            }
        }
        else {
            lastVulkanStatsElapsedMs = nowMs;
            lastVulkanRealFrames = snapshot.realFrames;
            lastVulkanGeneratedFrames = snapshot.generatedFrames;
        }
    }

    private boolean isStereo3dEnabled() {
        return PreferenceConfiguration.isStereo3dModeEnabled(prefConfig.stereo3dMode);
    }

    private int getStereo3dOutputLayout() {
        return PreferenceConfiguration.isStereo3dHalfWidthMode(prefConfig.stereo3dMode)
                ? Stereo3dOutputLayout.HALF_SBS
                : Stereo3dOutputLayout.FULL_SBS;
    }

    private int getStereoTargetWidth() {
        return stereo3dOutputLayout == Stereo3dOutputLayout.HALF_SBS
                ? STEREO_HALF_SBS_WIDTH
                : STEREO_FULL_SBS_WIDTH;
    }

    private String getStereo3dPackingDisplayName() {
        return stereo3dOutputLayout == Stereo3dOutputLayout.HALF_SBS
                ? "SBS 半宽"
                : "SBS 全宽";
    }

    private boolean isFsrEnabled() {
        return (glesRenderingEnabled || (vulkanRenderingEnabled && !vulkanFallbackToSystem))
                && !"off".equalsIgnoreCase(getFsrTarget());
    }

    private float getStereo3dDepthStrength() {
        if ("soft".equalsIgnoreCase(prefConfig.stereo3dDepth)) {
            return 0.003f;
        }
        if ("strong".equalsIgnoreCase(prefConfig.stereo3dDepth)) {
            return 0.009f;
        }
        return 0.006f;
    }

    private float getStereo3dConvergence() {
        if ("near".equalsIgnoreCase(prefConfig.stereo3dConvergence)) {
            return 0.44f;
        }
        if ("far".equalsIgnoreCase(prefConfig.stereo3dConvergence)) {
            return 0.56f;
        }
        return 0.50f;
    }

    private String getStereo3dDepthDisplayName() {
        if ("soft".equalsIgnoreCase(prefConfig.stereo3dDepth)) {
            return "弱";
        }
        if ("strong".equalsIgnoreCase(prefConfig.stereo3dDepth)) {
            return "强";
        }
        return "标准";
    }

    private float getFsrSharpness() {
        String value = PreferenceManager.getDefaultSharedPreferences(this)
                .getString("list_fsr_sharpness", "standard");
        if ("soft".equalsIgnoreCase(value)) {
            return 0.55f;
        }
        if ("strong".equalsIgnoreCase(value)) {
            return 1.45f;
        }
        if ("max".equalsIgnoreCase(value)) {
            return 1.85f;
        }
        return 0.85f;
    }

    private int[] getFsrOutputSize() {
        String target = getFsrTarget();
        int baseWidth = "4k".equalsIgnoreCase(target) ? 3840 : 2560;
        int baseHeight = "4k".equalsIgnoreCase(target) ? 2160 : 1440;
        float aspect = prefConfig.width > 0 && prefConfig.height > 0
                ? (prefConfig.width / (float) prefConfig.height)
                : (16f / 9f);
        int targetWidth;
        int targetHeight;
        if (aspect >= (16f / 9f)) {
            targetHeight = baseHeight;
            targetWidth = Math.round(targetHeight * aspect);
        }
        else {
            targetWidth = baseWidth;
            targetHeight = Math.round(targetWidth / aspect);
        }
        return new int[] {targetWidth, targetHeight};
    }

    private int[] getStereoSceneSize() {
        return fsrEnabled
                ? getFsrOutputSize()
                : new int[] {
                        Stereo3dOutputLayout.calculateViewedEyeWidth(
                                stereoOutputWidth, stereo3dOutputLayout),
                        stereoOutputHeight
                };
    }

    private double getStereoOutputAspectRatio() {
        return stereoOutputWidth / (double) stereoOutputHeight;
    }

    private String getStereoOutputSizeLabel() {
        return stereoOutputWidth + "x" + stereoOutputHeight;
    }

    private void configureStereoOutputSize(int width, int height) {
        int safeWidth = Math.max(2, width);
        if ((safeWidth & 1) != 0) {
            safeWidth--;
        }
        int safeHeight = Math.max(1, height);
        stereoOutputWidth = safeWidth;
        stereoOutputHeight = safeHeight;
        final int configuredWidth = safeWidth;
        final int configuredHeight = safeHeight;

        if (fsrVideoProcessor != null) {
            int[] stereoSceneSize = getStereoSceneSize();
            if (fsrView != null) {
                fsrView.queueEvent(() -> {
                    fsrVideoProcessor.setStereoOutputSize(
                            configuredWidth, configuredHeight);
                    fsrVideoProcessor.setStereoSceneSize(
                            stereoSceneSize[0], stereoSceneSize[1]);
                });
            }
            else {
                fsrVideoProcessor.setStereoOutputSize(
                        configuredWidth, configuredHeight);
                fsrVideoProcessor.setStereoSceneSize(
                        stereoSceneSize[0], stereoSceneSize[1]);
            }
        }
        if (fsrView != null) {
            fsrView.setDesiredAspectRatio(getStereoOutputAspectRatio());
        }
        LimeLog.info("SBS output target=" + getStereoOutputSizeLabel()
                + ", packing=" + getStereo3dPackingDisplayName()
                + ", storedEye=" + (stereoOutputWidth / 2) + "x" + stereoOutputHeight
                + ", viewedEyeAspect="
                + Stereo3dOutputLayout.calculateEyeAspect(
                        stereoOutputWidth, stereoOutputHeight, stereo3dOutputLayout));
    }

    private int getPreferredStereoOutputHeight(Display display) {
        if (display == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return STEREO_FULL_SBS_HEIGHT_1080;
        }
        int currentHeight = display.getMode().getPhysicalHeight();
        int distanceTo1200 = Math.abs(
                currentHeight - STEREO_FULL_SBS_HEIGHT_1200);
        int distanceTo1080 = Math.abs(
                currentHeight - STEREO_FULL_SBS_HEIGHT_1080);
        return distanceTo1200 < distanceTo1080
                ? STEREO_FULL_SBS_HEIGHT_1200
                : STEREO_FULL_SBS_HEIGHT_1080;
    }

    private String getFsrTarget() {
        return PreferenceManager.getDefaultSharedPreferences(this)
                .getString("list_fsr_target", "off");
    }

    private String getFsrTargetDisplayName() {
        String target = getFsrTarget();
        if ("4k".equalsIgnoreCase(target)) {
            return "4K";
        }
        if ("2k".equalsIgnoreCase(target)) {
            return "2K";
        }
        return "关闭";
    }

    private String getFsrSharpnessDisplayName() {
        String value = PreferenceManager.getDefaultSharedPreferences(this)
                .getString("list_fsr_sharpness", "standard");
        if ("soft".equalsIgnoreCase(value)) {
            return "柔和";
        }
        if ("strong".equalsIgnoreCase(value)) {
            return "强";
        }
        if ("max".equalsIgnoreCase(value)) {
            return "极强";
        }
        return "标准";
    }

    private boolean isFsrNativeHdrOutputEnabled() {
        String value = PreferenceManager.getDefaultSharedPreferences(this)
                .getString("list_fsr_hdr_output", "native");
        return prefConfig.enableHdr && "native".equalsIgnoreCase(value);
    }

    private boolean isGlesNativeHdrOutputEnabled() {
        return !stereo3dEnabled
                && prefConfig.enableHdr
                && (!fsrEnabled || isFsrNativeHdrOutputEnabled());
    }

    private void configureGlesWindowColorMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !glesRenderingEnabled) {
            return;
        }
        boolean nativeHdrOutput = isGlesNativeHdrOutputEnabled();
        getWindow().setColorMode(nativeHdrOutput
                ? ActivityInfo.COLOR_MODE_HDR
                : ActivityInfo.COLOR_MODE_DEFAULT);
        LimeLog.info("HDR validation: GLES window color mode="
                + (nativeHdrOutput
                ? "HDR (native output)"
                : (fsrEnabled && prefConfig.enableHdr ? "DEFAULT (software tone-map)" : "DEFAULT")));
    }

    private void startConnectionIfReady() {
        if (!glesRenderingEnabled || attemptedConnection || conn == null || !fsrInputSurfaceReady || !fsrDisplaySurfaceCreated) {
            return;
        }

        attemptedConnection = true;
        logSessionInfo("CONNECT", "渲染表面就绪，开始连接；渲染路径="
                + (fsrEnabled ? "FSR/GLES" : "GLES直通")
                + (stereo3dEnabled
                ? "/SBS3D " + getStereoOutputSizeLabel()
                : ""));
        UiHelper.notifyStreamConnecting(Game.this);
        decoderRenderer.setRenderTarget(fsrInputSurface);
        audioRenderer = new AndroidAudioRenderer(Game.this, controllerHandler, prefConfig.enableAudioFx,
                prefConfig.enableAudioHaptics, prefConfig.audioHapticsStrength,
                prefConfig.audioHapticsVoiceFilter, prefConfig.audioHapticsOutputTarget);
        streamLoadingController.showPreparing(null);
        conn.start(audioRenderer,
                decoderRenderer, Game.this);
    }

    private void logSessionInfo(String category, String message) {
        if (streamSessionLogger != null) {
            streamSessionLogger.info(category, message);
        }
    }

    private void logSessionWarn(String category, String message) {
        if (streamSessionLogger != null) {
            streamSessionLogger.warn(category, message);
        }
    }

    private void logSessionError(String category, String message, Throwable throwable) {
        if (streamSessionLogger != null) {
            streamSessionLogger.error(category, message, throwable);
        }
    }

    private void emitSessionTelemetry() {
        if (tailcatSession && connected && streamSessionLogger != null) {
            StreamNetworkPath path = getRemoteNetworkObservation().path;
            if (lastLoggedRemotePath != path) {
                String fields = "stage=path previous=" + (lastLoggedRemotePath == null ? "none" : lastLoggedRemotePath.name())
                        + " current=" + path.name();
                logSessionInfo("REMOTE_PLAY", fields);
                StreamLogStore.recordFeatureEvent(this, "REMOTE_PLAY", fields);
                lastLoggedRemotePath = path;
            }
        }
        StreamTelemetryReporter reporter = streamTelemetryReporter;
        PerfOverlayStats stats = latestSessionPerfStats;
        if (reporter == null || stats == null) {
            return;
        }

        long nowMs = SystemClock.elapsedRealtime();
        long statsAgeMs = Math.max(0L, nowMs - latestSessionPerfStatsElapsedMs);
        long rttInfo = MoonBridge.getEstimatedRttInfo();
        int rttMs = rttInfo == -1L ? -1 : (int) (rttInfo >> 32);
        int rttVarianceMs = rttInfo == -1L ? -1 : (int) rttInfo;
        logSessionInfo("PERF", String.format(Locale.US,
                "%dx%d %s, FPS %.1f/%.1f, 网络 %.0f Kbps, 视频 %.0f Kbps, 音频 %.0f Kbps, "
                        + "延迟 %d±%d ms, 视频帧丢失 %.2f%%, 解码 %.2f ms, 主机 %.2f ms, "
                        + "统计年龄 %d ms",
                stats.width, stats.height, nonEmpty(stats.codecName, "--"),
                stats.renderedFps, stats.receivedFps, stats.networkRateKbps,
                stats.videoRateKbps, stats.audioRateKbps, rttMs, rttVarianceMs,
                stats.frameLossPercent, stats.decodeTimeMs, stats.hostProcessingLatencyMs,
                statsAgeMs));
        if (vulkanActive) {
            VulkanFrameStats vStats = latestVulkanStats;
            logSessionInfo("VULKAN_FG", String.format(Locale.US,
                    "state=%s enabled=%s ready=%s real=%,d gen=%,d skipped=%,d late=%,d refreshBypass=%,d seqGap=%,d maxWorkMs=%.2f displayHz=%.1f",
                    vStats.state.name(), vStats.frameGenerationEnabled, vStats.frameGenerationReady,
                    vStats.realFrames, vStats.generatedFrames, vStats.skippedMidpoints,
                    vStats.lateMidpoints, vStats.refreshBypasses, vStats.sequenceGaps,
                    vStats.maxWorkMs, vStats.displayHz));
        }
        reporter.record(stats, MoonBridge.getRtpStats(), rttMs, rttVarianceMs, statsAgeMs,
                streamNetworkMonitor != null
                        ? streamNetworkMonitor.getCurrentSummary() : "unavailable",
                buildSessionStateText());
    }

    private String buildSessionStateText() {
        return "渲染=" + buildRenderPipelineText()
                + "；系统手柄=" + (controllerHandler != null
                        ? controllerHandler.getSystemControllerDiagnosticsDisplayName() : "未初始化")
                + "；USB手柄=" + buildUsbControllerStatusText()
                + "；游戏震动=" + buildNativeGameHapticsStatusText()
                + "；音频震动=" + buildAudioHapticsStatusText();
    }

    private void recordExplicitHapticsStop(String reason) {
        if (hapticsTelemetry == null) {
            return;
        }
        hapticsTelemetry.recordExplicitStop(reason,
                controllerHandler != null
                        ? controllerHandler.getNativeGameHapticsOutputRouteDisplayName() : "");
    }

    @Override
    public void onUsbIpHandoffStarted(android.hardware.usb.UsbDevice device) {
        if (controllerHandler != null) {
            controllerHandler.beginUsbIpHandoff(device);
        }
    }

    private boolean hostDisplayApiUnavailable;

    /** Remember an explicitly unsupported display API for this streaming session only. */
    public void markHostDisplayApiUnavailable() {
        hostDisplayApiUnavailable = true;
    }

    /** Skip repeated endpoint probes when this host already selected the legacy operations sheet. */
    public boolean isHostDisplayApiUnavailable() {
        return hostDisplayApiUnavailable;
    }


    /** Query or change PC display settings from a game-menu worker thread. */
    public org.json.JSONObject requestHostDisplays(org.json.JSONObject operation)
            throws java.io.IOException, org.json.JSONException {
        StreamReqBean request = streamReqBean;
        if (!connected || request == null) {
            throw new java.io.IOException("串流已断开");
        }
        NvHTTP http = new NvHTTP(request.getActiveAddress(), request.getHttpsPort(), request.getUniqueId(),
                request.getServerCert(), request.getCryptoProvider());
        return http.requestDisplays(operation);
    }

    @Override
    public void onUsbIpHandoffConfirmed() {
        if (!connected || controllerHandler == null || controllerHandlerStopped) {
            return;
        }
        usbIpHandoffActive = true;
        controllerHandler.confirmUsbIpHandoff();
        if (virtualController != null) {
            virtualController.hide();
        }
        cancelDsTouchpadDrag();
        releaseDsTouchpadInput();
        updateDsTouchpadVisibility();
    }

    @Override
    public void onUsbIpHandoffFinished() {
        boolean wasActive = usbIpHandoffActive;
        usbIpHandoffActive = false;
        if (controllerHandler != null) {
            controllerHandler.finishUsbIpHandoff();
        }
        if (wasActive && connected && !controllerHandlerStopped) {
            if (virtualController != null && prefConfig.onscreenController) {
                virtualController.show();
            }
            updateDsTouchpadVisibility();
        }
    }

    private void stopControllerHandler(String reason) {
        if (usbDriverBinder != null) {
            usbDriverBinder.setUsbIpSessionActive(false);
        }
        if (controllerHandler == null || controllerHandlerStopped) {
            return;
        }
        recordExplicitHapticsStop(reason);
        controllerHandler.stop();
        controllerHandlerStopped = true;
    }

    private boolean isRecordAudioPermissionGranted() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    //是否退出串流
    public boolean isQuitSteamingFlag;

    public void quitSteaming(){
        ServerHelper.doQuit(this,streamReqBean, null);
    }

    private AXFloatingView floatingView;
    private void initFloatingView(){
        floatingView = new AXFloatingView(this);
        floatingView.setIconImage(R.drawable.app_icon_axi);
        floatingView.setLayoutParams(AXFloatingView.getLayParams());
        ViewGroup decorViewGroup= (ViewGroup) getWindow().getDecorView();
        decorViewGroup.addView(floatingView);
        floatingView.setFloatingViewListener(new AXFloatingViewListener() {
            @Override
            public void onClick(AXFloatingMagnetView magnetView) {
                switch (prefConfig.axFloatingOperate){
                    case 0://游戏菜单
                        showGameMenu();
                        break;
                    case 1://软键盘
                        toggleKeyboard();
                        break;
                    case 2://全键盘
                        showHidekeyBoardLayoutController();
                        break;
                }

            }
        });
//        streamView.setZOrderOnTop(true);
//        streamView.setZOrderMediaOverlay(true);
    }

    public void switchFloatView(){
        if(floatingView==null){
            showFloatView();
            return;
        }
        if (floatingView.getVisibility() == View.VISIBLE) {
            hideFloatView();
        } else {
            showFloatView();
        }
    }

    public void showFloatView(){
        if(floatingView==null){
            initFloatingView();
        }
        floatingView.setVisibility(View.VISIBLE);
    }

    public void hideFloatView(){
        if(floatingView!=null){
            floatingView.setVisibility(View.GONE);
        }
    }

    /** Copy plain text once in the selected direction for the current streaming session. */
    public void syncClipboard(boolean toPc) {
        if (!activityResumed || !connected) {
            showClipboardStatus(R.string.clipboard_sync_session_unavailable);
            return;
        }
        if (clipboardRequestInProgress) {
            showClipboardStatus(R.string.clipboard_sync_in_progress);
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            showClipboardStatus(R.string.clipboard_sync_failed);
            return;
        }
        String text = null;
        if (toPc) {
            try {
                ClipData clip = clipboard.getPrimaryClip();
                if (clip == null || clip.getItemCount() == 0 ||
                        !clip.getDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)) {
                    showClipboardStatus(R.string.clipboard_sync_phone_empty);
                    return;
                }
                CharSequence currentText = clip.getItemAt(0).getText();
                if (currentText == null || currentText.length() == 0) {
                    showClipboardStatus(R.string.clipboard_sync_phone_empty);
                    return;
                }
                text = currentText.toString();
            } catch (SecurityException error) {
                showClipboardStatus(R.string.clipboard_sync_failed);
                return;
            }
        }
        String outgoing = text;
        StreamReqBean request = streamReqBean;
        clipboardRequestInProgress = true;
        new Thread(() -> {
            try {
                String incoming = getPairedExtensionHttp().requestClipboard(outgoing);
                runOnUiThread(() -> {
                    clipboardRequestInProgress = false;
                    if (!canApplyClipboardResult(request)) {
                        return;
                    }
                    if (!toPc) {
                        try {
                            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.clipboard_sync_name), incoming));
                        } catch (SecurityException error) {
                            logClipboardResult(false, "clipboard_write_failed");
                            showClipboardStatus(R.string.clipboard_sync_failed);
                            return;
                        }
                    }
                    logClipboardResult(toPc, "ok");
                    showClipboardStatus(toPc ? R.string.clipboard_sync_sent : R.string.clipboard_sync_received);
                });
            } catch (IOException error) {
                String reason = clipboardError(error);
                logClipboardResult(toPc, reason);
                runOnUiThread(() -> {
                    clipboardRequestInProgress = false;
                    if (!canApplyClipboardResult(request)) {
                        return;
                    }
                    switch (reason) {
                        case "unsupported":
                            StarCoreFeatureGuide.show(this, R.string.clipboard_sync_name);
                            break;
                        case "clipboard_empty":
                            showClipboardStatus(R.string.clipboard_sync_pc_empty);
                            break;
                        case "clipboard_too_large":
                            showClipboardStatus(R.string.clipboard_sync_too_large);
                            break;
                        case "clipboard_busy":
                            showClipboardStatus(R.string.clipboard_sync_pc_busy);
                            break;
                        case "clipboard_session_unavailable":
                            showClipboardStatus(R.string.clipboard_sync_session_unavailable);
                            break;
                        default:
                            showClipboardStatus(R.string.clipboard_sync_failed);
                    }
                });
            }
        }, "ClipboardSync").start();
    }

    private boolean canApplyClipboardResult(StreamReqBean request) {
        return request == streamReqBean && connected && activityResumed && !isFinishing() && !isDestroyed();
    }

    private static String clipboardError(IOException error) {
        if (error instanceof HostFileTransferException) {
            HostFileTransferException host = (HostFileTransferException) error;
            switch (host.getReason()) {
                case "unsupported":
                case "clipboard_empty":
                case "clipboard_busy":
                case "clipboard_too_large":
                case "clipboard_invalid_text":
                case "clipboard_session_unavailable":
                case "clipboard_unavailable":
                    return host.getReason();
                default:
                    return "http_" + host.getStatusCode();
            }
        }
        return error.getClass().getSimpleName();
    }

    private void logClipboardResult(boolean toPc, String result) {
        StreamLogStore.recordFeatureEvent(this, "CLIPBOARD",
                "direction=" + (toPc ? "to_pc" : "to_phone") + " result=" + result);
    }

    private void showClipboardStatus(int message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    public void sendClipboardText(){
        if(conn==null){
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            String text=clip.getItemAt(0).coerceToText(this).toString();
            conn.sendUtf8Text(text);
        }
    }

    public void switchPerformanceRumbleHUD(){
        performanceRumble.setVisibility(prefConfig.showRumbleHUD?View.VISIBLE:View.GONE);
    }

    //设置性能信息是否可以点击
    public void switchPerformanceLiteHudclick(){
        performanceOverlayLite.setClickable(prefConfig.enablePerfOverlayLiteDialog);
    }

    public void setPerformanceOverlayZoom(){
        performanceOverlayLite.setTextSize(TypedValue.COMPLEX_UNIT_SP,prefConfig.gameSettingPrefZoom*0.1f);
        addPerformanceOverlayLiteLeftIcon();
    }

    //设置ds5手柄的自适应扳机
    public void setDualSenseTrigger(){
        controllerHandler.setDualSenseTrigger(prefConfig.ds5TriggerMode,
                prefConfig.ds5TriggerStrength,
                prefConfig.ds5TriggerFrequency,prefConfig.ds5TriggerStart,prefConfig.ds5TriggerEnd);
    }

    public void setMotionForceGyro(){
        if(controllerHandler!=null){
            controllerHandler.refreshMotionSettings();
        }
    }

    public KeyBoardController getKeyBoardController(){
        return keyBoardController;
    }

    public void setPerformanceOverlayLiteMagin(){
        boolean atBottom = prefConfig.performanceOverlayLiteAtBottom;
        LinearLayout target = findViewById(atBottom
                ? R.id.performanceOverlayBottom : R.id.performanceOverlayTop);
        if (performanceOverlayLite.getParent() != target) {
            ((ViewGroup) performanceOverlayLite.getParent()).removeView(performanceOverlayLite);
            // Keep the compact bar ahead of the other top overlays when returning to the top.
            target.addView(performanceOverlayLite, atBottom ? 0 : 1);
        }
        int margin = UiHelper.dpToPx(this, prefConfig.performanceOverlayLiteMaginTop);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) performanceOverlayLite.getLayoutParams();
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.setMargins(0, atBottom ? 0 : margin, 0, atBottom ? margin : 0);
        performanceOverlayLite.setLayoutParams(params);
    }

    public void setAudioHapticsSettings() {
        if (audioRenderer != null) {
            audioRenderer.updateAudioHapticsSettings(prefConfig.enableAudioHaptics,
                    prefConfig.audioHapticsStrength, prefConfig.audioHapticsVoiceFilter,
                    prefConfig.audioHapticsOutputTarget);
        }
        if (controllerHandler != null) {
            controllerHandler.refreshAudioHapticsState();
        }
    }

    //麦克风状态 0 关闭 1开启
    public int micStatus=0;

    //开启关闭 麦克风
    public void switchMic(){
        if (conn == null || micToggleInFlight || awaitingRecordAudioPermission) {
            return;
        }

        if (micStatus == 1) {
            conn.stopMicUplink();
            micStatus = 0;
            Toast.makeText(this, "麦克风已关闭", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!MicUplinkConnection.isSupported()) {
            Toast.makeText(this, getResources().getString(R.string.mic_uplink_not_supported), Toast.LENGTH_LONG).show();
            return;
        }

        boolean canRecord = isRecordAudioPermissionGranted();
        micToggleInFlight = true;
        final NvConnection currentConn = conn;
        new Thread(() -> {
            boolean ready = canRecord ? currentConn.startMicUplink() : currentConn.prepareMicUplink();
            boolean unsupported = currentConn.isMicUplinkUnsupported();
            String message = currentConn.getLastMicUplinkMessage();
            runOnUiThread(() -> {
                micToggleInFlight = false;
                if (conn != currentConn || !connected || isFinishing()) {
                    return;
                }
                if (!ready && unsupported) {
                    StarCoreFeatureGuide.show(this, R.string.mic_uplink_feature_name);
                    return;
                }
                if (ready && !canRecord) {
                    pendingMicToggleAfterPermission = true;
                    awaitingRecordAudioPermission = true;
                    requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO_PERMISSION);
                    return;
                }

                micStatus = ready ? 1 : 0;
                if (message != null && !message.isEmpty()) {
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                }
            });
        }, "MicToggle").start();
    }

}
