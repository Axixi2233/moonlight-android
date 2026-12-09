package com.limelight.extensions.keyboard;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.http.HostPlatform;
import com.limelight.ui.video.VideoZoomController;

import java.util.List;

/**
 * EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [ADDED]
 *
 * <p>Adds PC shortcut keys immediately above a docked Android IME.</p>
 *
 * <p>This controller is intentionally self-contained. It mounts its own view at runtime, observes
 * IME visibility, delegates video positioning to a companion extension, and reports
 * Android key codes through a small callback into the existing input pipeline.</p>
 */
public final class ImeKeyboardExtensionController {
    public interface KeyDispatcher {
        void dispatchKey(int keyCode, boolean down);
    }

    private static final int MIN_DOCKED_IME_HEIGHT_DP = 100;
    private static final long KEYBOARD_FOCUS_SETTLE_MS = 80;
    private static final long KEYBOARD_SHOW_RETRY_MS = 300;

    private final Activity activity;
    private final FrameLayout host;
    private final KeyDispatcher keyDispatcher;
    private final View keyboardBar;
    private final Rect visibleDisplayFrame = new Rect();
    private final int[] decorLocation = new int[2];
    private final int[] hostLocation = new int[2];
    private final SparseArray<View> momentaryKeyViews = new SparseArray<>();
    private final SparseBooleanArray momentaryKeyStates = new SparseBooleanArray();
    private final int minimumDockedImeHeightPx;
    private final int originalSoftInputMode;

    private final ImeVideoViewportExtensionController videoViewportController;

    private final SparseArray<View> latchedKeyViews = new SparseArray<>();
    private final SparseBooleanArray latchedKeyStates = new SparseBooleanArray();
    private boolean destroyed;
    private boolean lastVisible;
    private boolean animatingIme;
    private boolean keyboardShowPending;
    private final Runnable showKeyboardAfterFocus = this::showPendingKeyboard;
    private final Runnable retryKeyboardShow = this::retryKeyboardIfHidden;

    private final ViewTreeObserver.OnGlobalLayoutListener globalLayoutListener =
            this::updateKeyboardBarPosition;

    public ImeKeyboardExtensionController(Activity activity, FrameLayout host,
                                          KeyDispatcher keyDispatcher,
                                          VideoZoomController videoZoomController,
                                          Runnable videoOffsetChanged) {
        this.activity = activity;
        this.host = host;
        this.keyDispatcher = keyDispatcher;
        this.minimumDockedImeHeightPx = Math.round(
                MIN_DOCKED_IME_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        this.originalSoftInputMode = activity.getWindow().getAttributes().softInputMode;

        this.videoViewportController = new ImeVideoViewportExtensionController(
                videoZoomController, videoOffsetChanged);

        keyboardBar = LayoutInflater.from(activity).inflate(
                R.layout.extension_ime_keyboard_bar, host, false);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        layoutParams.gravity = Gravity.BOTTOM;
        keyboardBar.setLayoutParams(layoutParams);
        // Keep the bar measured before the first frame of the keyboard animation.
        keyboardBar.setVisibility(View.INVISIBLE);

        bindMomentaryKey(R.id.extension_key_escape, KeyEvent.KEYCODE_ESCAPE);
        bindMomentaryKey(R.id.extension_key_tab, KeyEvent.KEYCODE_TAB);
        bindMomentaryKey(R.id.extension_key_unknown, KeyEvent.KEYCODE_UNKNOWN);
        bindMomentaryKey(R.id.extension_key_home, KeyEvent.KEYCODE_MOVE_HOME);
        bindMomentaryKey(R.id.extension_key_up, KeyEvent.KEYCODE_DPAD_UP);
        bindMomentaryKey(R.id.extension_key_end, KeyEvent.KEYCODE_MOVE_END);
        bindMomentaryKey(R.id.extension_key_page_up, KeyEvent.KEYCODE_PAGE_UP);

        bindLatchedKey(R.id.extension_key_cmd, KeyEvent.KEYCODE_META_LEFT);
        bindLatchedKey(R.id.extension_key_ctrl, KeyEvent.KEYCODE_CTRL_LEFT);
        bindLatchedKey(R.id.extension_key_alt, KeyEvent.KEYCODE_ALT_LEFT);
        bindMomentaryKey(R.id.extension_key_left, KeyEvent.KEYCODE_DPAD_LEFT);
        bindMomentaryKey(R.id.extension_key_down, KeyEvent.KEYCODE_DPAD_DOWN);
        bindMomentaryKey(R.id.extension_key_right, KeyEvent.KEYCODE_DPAD_RIGHT);
        bindMomentaryKey(R.id.extension_key_page_down, KeyEvent.KEYCODE_PAGE_DOWN);

        host.addView(keyboardBar);
        host.getViewTreeObserver().addOnGlobalLayoutListener(globalLayoutListener);

        int adjustment = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                : WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        activity.getWindow().setSoftInputMode((originalSoftInputMode
                & ~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) | adjustment);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            installImeInsetsCallbacks();
        }
        host.requestApplyInsets();
    }

    public void showKeyboard() {
        if (!destroyed) {
            keyboardShowPending = true;
            scheduleKeyboardShow();
        }
    }

    public void setHostPlatform(HostPlatform platform) {
        if (destroyed) {
            return;
        }
        boolean macOs = platform != null && platform.isMacOs();
        Runnable apply = () -> {
            if (destroyed) {
                return;
            }
            applyModifierButton(R.id.extension_key_cmd,
                    macOs ? R.string.extension_ime_key_mac_cmd : R.string.extension_ime_key_cmd,
                    macOs ? R.string.extension_ime_key_mac_cmd_description : R.string.extension_ime_key_cmd_description);
            applyModifierButton(R.id.extension_key_ctrl,
                    macOs ? R.string.extension_ime_key_mac_ctrl : R.string.extension_ime_key_ctrl,
                    macOs ? R.string.extension_ime_key_mac_ctrl_description : R.string.extension_ime_key_ctrl_description);
            applyModifierButton(R.id.extension_key_alt,
                    macOs ? R.string.extension_ime_key_mac_alt : R.string.extension_ime_key_alt,
                    macOs ? R.string.extension_ime_key_mac_alt_description : R.string.extension_ime_key_alt_description);
        };
        if (keyboardBar.getHandler() != null && Thread.currentThread() != keyboardBar.getHandler().getLooper().getThread()) {
            keyboardBar.post(apply);
        } else {
            apply.run();
        }
    }

    private void applyModifierButton(int viewId, int textRes, int contentDescriptionRes) {
        View view = keyboardBar.findViewById(viewId);
        if (view instanceof TextView) {
            ((TextView) view).setText(textRes);
            view.setContentDescription(activity.getString(contentDescriptionRes));
        }
    }

    public void toggleKeyboard() {
        if (keyboardShowPending) {
            cancelKeyboardShow();
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isKeyboardVisible()) {
            cancelKeyboardShow();
            WindowInsetsController controller = host.getWindowInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.ime());
            }
        } else {
            showKeyboard();
        }
    }

    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) {
            scheduleKeyboardShow();
        } else {
            host.removeCallbacks(showKeyboardAfterFocus);
            host.removeCallbacks(retryKeyboardShow);
            releasePressedKeys();
        }
    }

    public void cancelKeyboardShow() {
        keyboardShowPending = false;
        host.removeCallbacks(showKeyboardAfterFocus);
        host.removeCallbacks(retryKeyboardShow);
    }

    private void scheduleKeyboardShow() {
        if (keyboardShowPending && host.hasWindowFocus()) {
            // The framework can still send a hide request while restoring the IME focus.
            host.removeCallbacks(showKeyboardAfterFocus);
            host.postDelayed(showKeyboardAfterFocus, KEYBOARD_FOCUS_SETTLE_MS);
        }
    }

    private void showPendingKeyboard() {
        if (!keyboardShowPending || !host.hasWindowFocus() || activity.isFinishing()) {
            return;
        }
        keyboardShowPending = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!isKeyboardVisible()) {
                host.removeCallbacks(retryKeyboardShow);
                host.postDelayed(retryKeyboardShow, KEYBOARD_SHOW_RETRY_MS);
                requestKeyboardShow();
            }
        } else {
            activity.getSystemService(InputMethodManager.class).toggleSoftInput(0, 0);
        }
    }

    @TargetApi(Build.VERSION_CODES.R)
    private boolean isKeyboardVisible() {
        WindowInsets insets = host.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    @TargetApi(Build.VERSION_CODES.R)
    private void requestKeyboardShow() {
        WindowInsetsController controller = host.getWindowInsetsController();
        if (controller != null) {
            LimeLog.info("Requesting stream keyboard after window focus");
            controller.show(WindowInsets.Type.ime());
        }
    }

    private void retryKeyboardIfHidden() {
        if (!destroyed && !activity.isFinishing() && host.hasWindowFocus()
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !isKeyboardVisible()) {
            LimeLog.info("Retrying stream keyboard because IME is still hidden");
            requestKeyboardShow();
        }
    }

    private void bindMomentaryKey(int viewId, int keyCode) {
        View keyView = keyboardBar.findViewById(viewId);
        momentaryKeyViews.put(keyCode, keyView);
        keyView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (!momentaryKeyStates.get(keyCode)) {
                            momentaryKeyStates.put(keyCode, true);
                            view.setSelected(true);
                            keyDispatcher.dispatchKey(keyCode, true);
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (momentaryKeyStates.get(keyCode)) {
                            momentaryKeyStates.delete(keyCode);
                            view.setSelected(false);
                            keyDispatcher.dispatchKey(keyCode, false);
                        }
                        view.performClick();
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        if (momentaryKeyStates.get(keyCode)) {
                            momentaryKeyStates.delete(keyCode);
                            view.setSelected(false);
                            keyDispatcher.dispatchKey(keyCode, false);
                        }
                        return true;

                    default:
                        return true;
                }
            }
        });
    }

    private void bindLatchedKey(int viewId, int keyCode) {
        View keyView = keyboardBar.findViewById(viewId);
        latchedKeyViews.put(keyCode, keyView);
        keyView.setOnClickListener(view -> {
            boolean latched = !latchedKeyStates.get(keyCode);
            if (latched) {
                latchedKeyStates.put(keyCode, true);
            }
            else {
                latchedKeyStates.delete(keyCode);
            }

            view.setSelected(latched);
            keyDispatcher.dispatchKey(keyCode, latched);
        });
    }

    private void updateKeyboardBarPosition() {
        if (animatingIme || destroyed || !host.isAttachedToWindow()) {
            return;
        }
        int dockedImeHeight = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? getSettledDockedImeHeight(host.getRootWindowInsets()) : 0;
        updateKeyboardBarPosition(dockedImeHeight);
    }

    private void updateKeyboardBarPosition(int dockedImeHeight) {
        if (destroyed || !host.isAttachedToWindow() || host.getHeight() == 0) {
            return;
        }

        View decorView = activity.getWindow().getDecorView();
        decorView.getLocationOnScreen(decorLocation);
        host.getLocationOnScreen(hostLocation);
        int decorBottom = decorLocation[1] + decorView.getHeight();
        int keyboardTop;
        boolean dockedImeVisible;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            dockedImeVisible = dockedImeHeight > 0;
            keyboardTop = decorBottom - dockedImeHeight;
        } else {
            decorView.getWindowVisibleDisplayFrame(visibleDisplayFrame);
            keyboardTop = visibleDisplayFrame.bottom;
            dockedImeVisible = decorBottom - keyboardTop >= minimumDockedImeHeightPx;
        }

        int coveredTop = keyboardTop - hostLocation[1];
        boolean showAccessory = dockedImeVisible && isAccessoryEnabledForOrientation(
                activity.getResources().getConfiguration().orientation);
        setAccessoryVisible(showAccessory);
        if (showAccessory) {
            int accessoryBottom = Math.min(host.getHeight(), coveredTop);
            keyboardBar.setTranslationY(accessoryBottom - keyboardBar.getBottom());
            coveredTop = accessoryBottom - keyboardBar.getHeight();
        }
        if (dockedImeVisible) {
            videoViewportController.update(host.getWidth(), host.getHeight(), coveredTop);
        } else {
            videoViewportController.clear();
        }
    }

    @TargetApi(Build.VERSION_CODES.R)
    private int getSettledDockedImeHeight(WindowInsets insets) {
        int imeHeight = getImeHeight(insets);
        return resolveDockedImeHeight(imeHeight, imeHeight, minimumDockedImeHeightPx);
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static int getImeHeight(WindowInsets insets) {
        return insets == null ? 0 : insets.getInsets(WindowInsets.Type.ime()).bottom;
    }

    static int resolveDockedImeHeight(int currentHeightPx, int shownHeightPx, int minimumHeightPx) {
        // Some keyboards leave a small bottom inset in floating mode.
        return shownHeightPx >= minimumHeightPx ? currentHeightPx : 0;
    }

    @TargetApi(Build.VERSION_CODES.R)
    private void installImeInsetsCallbacks() {
        host.setOnApplyWindowInsetsListener((view, insets) -> {
            if (insets.isVisible(WindowInsets.Type.ime())) {
                host.removeCallbacks(retryKeyboardShow);
            }
            if (!animatingIme) {
                updateKeyboardBarPosition(getSettledDockedImeHeight(insets));
            }
            return view.onApplyWindowInsets(insets);
        });
        host.setWindowInsetsAnimationCallback(
                new WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    private WindowInsetsAnimation imeAnimation;
                    private int shownImeHeight;

                    @Override
                    public void onPrepare(WindowInsetsAnimation animation) {
                        if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                            imeAnimation = animation;
                            shownImeHeight = 0;
                            animatingIme = true;
                        }
                    }

                    @Override
                    public WindowInsetsAnimation.Bounds onStart(WindowInsetsAnimation animation,
                                                               WindowInsetsAnimation.Bounds bounds) {
                        if (animation == imeAnimation) {
                            // Use the full height so the first and last frames of a docked IME can move smoothly.
                            shownImeHeight = bounds.getUpperBound().bottom;
                        }
                        return bounds;
                    }

                    @Override
                    public WindowInsets onProgress(WindowInsets insets,
                                                   List<WindowInsetsAnimation> runningAnimations) {
                        if (imeAnimation != null && runningAnimations.contains(imeAnimation)) {
                            updateKeyboardBarPosition(resolveDockedImeHeight(getImeHeight(insets),
                                    shownImeHeight, minimumDockedImeHeightPx));
                        }
                        return insets;
                    }

                    @Override
                    public void onEnd(WindowInsetsAnimation animation) {
                        if (animation == imeAnimation) {
                            imeAnimation = null;
                            animatingIme = false;
                            updateKeyboardBarPosition();
                        }
                    }
                });
    }

    // EXTENSION DEVELOPMENT [EXT-IME-ACCESSORY-BAR] [ADDED]
    static boolean isAccessoryEnabledForOrientation(int orientation) {
        return orientation != Configuration.ORIENTATION_LANDSCAPE;
    }

    private void setAccessoryVisible(boolean visible) {
        if (visible != lastVisible) {
            lastVisible = visible;
            keyboardBar.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
            if (!visible) {
                releasePressedKeys();
            }
        }
    }

    public void clearVideoOffset() {
        videoViewportController.clear();
    }

    private void releaseLatchedModifiers() {
        for (int index = latchedKeyStates.size() - 1; index >= 0; index--) {
            int keyCode = latchedKeyStates.keyAt(index);
            View keyView = latchedKeyViews.get(keyCode);
            if (keyView != null) {
                keyView.setSelected(false);
            }
            keyDispatcher.dispatchKey(keyCode, false);
        }
        latchedKeyStates.clear();
    }

    public void releasePressedKeys() {
        for (int index = momentaryKeyStates.size() - 1; index >= 0; index--) {
            int keyCode = momentaryKeyStates.keyAt(index);
            View keyView = momentaryKeyViews.get(keyCode);
            if (keyView != null) {
                keyView.setSelected(false);
            }
            keyDispatcher.dispatchKey(keyCode, false);
        }
        momentaryKeyStates.clear();
        releaseLatchedModifiers();
    }

    public void destroy() {
        if (destroyed) {
            return;
        }
        destroyed = true;
        cancelKeyboardShow();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            host.setWindowInsetsAnimationCallback(null);
            host.setOnApplyWindowInsetsListener(null);
        }
        videoViewportController.clear();

        releasePressedKeys();
        ViewTreeObserver observer = host.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(globalLayoutListener);
        }
        host.removeView(keyboardBar);
        activity.getWindow().setSoftInputMode(originalSoftInputMode);
    }
}
