package com.limelight.preferences;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.media.MediaCodecInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.preference.CheckBoxPreference;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.preference.PreferenceScreen;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Range;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.Toast;
import com.google.gson.Gson;
import com.limelight.LimeLog;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.StreamLogFilesActivity;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardControllerConfigurationLoader;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.ui.AppDialog;
import com.limelight.vulkan.OptionalVulkanVideoLoader;
import com.limelight.utils.PairingBackupManager;
import com.limelight.log.StreamLogStore;
import com.limelight.utils.Dialog;
import com.limelight.utils.FileUriUtils;
import com.limelight.utils.UiHelper;
import java.io.File;
import java.util.Arrays;
import java.util.Map;

public class StreamSettings extends Activity {
    private PreferenceConfiguration previousPrefs;
    private int previousDisplayPixelCount;
    private boolean backupOperationRunning;
    private AlertDialog backupProgress;
    private boolean profileOperationRunning;
    private AlertDialog profileProgress;

    void changeSettingsProfile(int target, boolean reset) {
        if (profileOperationRunning || isFinishing()) return;
        if (!reset && target == SettingsProfileStore.active(this)) return;
        profileOperationRunning = true;
        profileProgress = AppDialog.showProgress(this,
                getString(reset ? R.string.settings_profile_reset : R.string.settings_profile_switch),
                getString(R.string.settings_profile_working), null);
        // Remove the old Preference model before replacing live keys, so its pending
        // dependency bindings cannot write values back into the newly selected profile.
        SettingsFragment model = getSettingsModel();
        if (model != null) {
            getFragmentManager().beginTransaction().remove(model).commit();
            getFragmentManager().executePendingTransactions();
        }
        Context context = getApplicationContext();
        new Thread(() -> {
            Exception failure = null;
            try {
                SettingsProfileStore.change(context, target, reset);
            } catch (Exception e) {
                failure = e;
                LimeLog.warning("Settings profile update failed: " + e);
            }
            final Exception result = failure;
            runOnUiThread(() -> {
                profileOperationRunning = false;
                if (profileProgress != null) {
                    profileProgress.dismiss();
                    profileProgress = null;
                }
                if (isFinishing() || isDestroyed()) return;
                UiHelper.setLocale(this);
                reloadSettings();
                if (result != null) {
                    AppDialog.showMessage(this, getString(R.string.settings_profile_switch),
                            getString(R.string.settings_profile_failed), getString(R.string.dialog_action_close), null);
                }
            });
        }, "Settings profiles").start();
    }

    private void runBackupOperation(Uri uri, boolean export) {
        if (backupOperationRunning) {
            return;
        }
        backupOperationRunning = true;
        backupProgress = AppDialog.showProgress(this,
                getString(export ? R.string.pairing_backup_export : R.string.pairing_backup_import),
                getString(R.string.pairing_backup_working), null);
        Context context = getApplicationContext();
        new Thread(() -> {
            Exception failure = null;
            try {
                if (export) {
                    PairingBackupManager.exportBackup(context, uri);
                } else {
                    PairingBackupManager.importBackup(context, uri);
                }
            } catch (Exception e) {
                failure = e;
                LimeLog.warning("Pairing backup " + (export ? "export" : "import") + " failed: " + e);
            }
            final Exception result = failure;
            runOnUiThread(() -> {
                backupOperationRunning = false;
                if (backupProgress != null) {
                    backupProgress.dismiss();
                    backupProgress = null;
                }
                if (!isFinishing() && !isDestroyed()) {
                    AppDialog.showMessage(this,
                            getString(export ? R.string.pairing_backup_export : R.string.pairing_backup_import),
                            getString(result == null
                                    ? (export ? R.string.pairing_backup_export_success : R.string.pairing_backup_import_success)
                                    : (export ? R.string.pairing_backup_export_failed : R.string.pairing_backup_import_failed)),
                            getString(R.string.dialog_action_close), null);
                }
            });
        }, "Pairing backup").start();
    }

    @Override
    protected void onDestroy() {
        if (profileProgress != null) {
            profileProgress.dismiss();
            profileProgress = null;
        }
        if (backupProgress != null) {
            backupProgress.dismiss();
            backupProgress = null;
        }
        super.onDestroy();
    }

    // HACK for Android 9
    static DisplayCutout displayCutoutP;

    void reloadSettings() {
        if (profileOperationRunning) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getWindowManager().getDefaultDisplay().getMode();
            previousDisplayPixelCount = mode.getPhysicalWidth() * mode.getPhysicalHeight();
        }
        getFragmentManager().beginTransaction().replace(
                R.id.stream_settings, new SettingsFragment()
        ).commitAllowingStateLoss();
    }

    SettingsFragment getSettingsModel() {
        android.app.Fragment fragment = getFragmentManager().findFragmentById(R.id.stream_settings);
        return fragment instanceof SettingsFragment ? (SettingsFragment) fragment : null;
    }

    private void showSettingsPanel() {
        if (isFinishing() || isDestroyed()
                || (Build.VERSION.SDK_INT >= 26 && getFragmentManager().isStateSaved())) return;
        SettingsPanelDialog panel = (SettingsPanelDialog) getFragmentManager()
                .findFragmentByTag(SettingsPanelDialog.TAG);
        if (panel == null) {
            new SettingsPanelDialog().show(getFragmentManager(), SettingsPanelDialog.TAG);
        } else {
            panel.refresh();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.SettingsHostTheme);
        super.onCreate(savedInstanceState);

        previousPrefs = PreferenceConfiguration.readPreferences(this);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_stream_settings);

        UiHelper.notifyNewRootView(this);

    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();

        // We have to use this hack on Android 9 because we don't have Display.getCutout()
        // which was added in Android 10.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            // Insets can be null when the activity is recreated on screen rotation
            // https://stackoverflow.com/questions/61241255/windowinsets-getdisplaycutout-is-null-everywhere-except-within-onattachedtowindo
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                displayCutoutP = insets.getDisplayCutout();
            }
        }

        reloadSettings();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getWindowManager().getDefaultDisplay().getMode();

            // If the display's physical pixel count has changed, we consider that it's a new display
            // and we should reload our settings (which include display-dependent values).
            //
            // NB: We aren't using displayId here because that stays the same (DEFAULT_DISPLAY) when
            // switching between screens on a foldable device.
            if (mode.getPhysicalWidth() * mode.getPhysicalHeight() != previousDisplayPixelCount) {
                reloadSettings();
            }
        }
    }

    @Override
    // NOTE: This will NOT be called on Android 13+ with android:enableOnBackInvokedCallback="true"
    public void onBackPressed() {
        finish();

        // Language changes are handled via configuration changes in Android 13+,
        // so manual activity relaunching is no longer required.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            PreferenceConfiguration newPrefs = PreferenceConfiguration.readPreferences(this);
            if (!newPrefs.language.equals(previousPrefs.language)) {
                // Restart the PC view to apply UI changes
                Intent intent = new Intent(this, PcView.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent, null);
            }
        }
    }

    public static class SettingsFragment extends PreferenceFragment {
        private int nativeResolutionStartIndex = Integer.MAX_VALUE;
        private boolean nativeFramerateShown = false;
        private ListPreference stereo3dModePreference;
        private Preference stereo3dDepthPreference;
        private Preference stereo3dConvergencePreference;
        private Preference stereo3dSwapEyesPreference;
        private ListPreference fsrTargetPreference;
        private Preference fsrSharpnessPreference;
        private Preference fsrHdrOutputPreference;
        private ListPreference vulkanFrameGenPreference;
        private ListPreference framePacingPreference;
        private Preference decodeFrameQueuePreference;

        private void setValue(String preferenceKey, String value) {
            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            pref.setValue(value);
        }

        private void appendPreferenceEntry(ListPreference pref, String newEntryName, String newEntryValue) {
            CharSequence[] newEntries = Arrays.copyOf(pref.getEntries(), pref.getEntries().length + 1);
            CharSequence[] newValues = Arrays.copyOf(pref.getEntryValues(), pref.getEntryValues().length + 1);

            // Add the new option
            newEntries[newEntries.length - 1] = newEntryName;
            newValues[newValues.length - 1] = newEntryValue;

            pref.setEntries(newEntries);
            pref.setEntryValues(newValues);
        }

        private void setBasicPreferenceVisible(Preference preference, boolean visible) {
            if (preference == null) {
                return;
            }

            // This screen uses the legacy platform Preference API, which has no
            // visibility property. Detach and reattach the existing object; its
            // inflation order is retained, so it returns to the same position.
            PreferenceCategory category =
                    (PreferenceCategory) findPreference("category_basic_settings");
            if (category == null) {
                return;
            }

            boolean attached = false;
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                if (category.getPreference(i) == preference) {
                    attached = true;
                    break;
                }
            }

            if (visible && !attached) {
                category.addPreference(preference);
            }
            else if (!visible && attached) {
                category.removePreference(preference);
            }
        }

        private void updateVideoRenderPreferenceState(String renderMode,
                                                      String stereo3dMode,
                                                      String fsrTarget) {
            if (stereo3dModePreference == null || stereo3dDepthPreference == null
                    || stereo3dConvergencePreference == null || stereo3dSwapEyesPreference == null
                    || fsrTargetPreference == null || fsrSharpnessPreference == null
                    || fsrHdrOutputPreference == null) {
                return;
            }

            boolean vulkanSupported = OptionalVulkanVideoLoader.isModuleIncluded();
            boolean glesRendering = PreferenceConfiguration.VIDEO_RENDER_MODE_GLES
                    .equalsIgnoreCase(renderMode);
            boolean vulkanRendering = vulkanSupported
                    && PreferenceConfiguration.VIDEO_RENDER_MODE_VULKAN
                    .equalsIgnoreCase(renderMode);
            boolean gpuPipeline = glesRendering || vulkanRendering;

            if (!glesRendering
                    && PreferenceConfiguration.isStereo3dModeEnabled(stereo3dMode)) {
                stereo3dMode = PreferenceConfiguration.STEREO_3D_MODE_OFF;
                stereo3dModePreference.setValue(stereo3dMode);
            }
            if (!gpuPipeline && !"off".equalsIgnoreCase(fsrTarget)) {
                fsrTarget = "off";
                fsrTargetPreference.setValue(fsrTarget);
            }
            if (vulkanFrameGenPreference != null) {
                if (!vulkanRendering
                        && PreferenceConfiguration.isVulkanFrameGenEnabled(vulkanFrameGenPreference.getValue())) {
                    vulkanFrameGenPreference.setValue(PreferenceConfiguration.VULKAN_FRAME_GEN_OFF);
                }
                setBasicPreferenceVisible(vulkanFrameGenPreference, vulkanRendering);
                vulkanFrameGenPreference.setEnabled(vulkanRendering);
            }

            boolean stereo3dEnabled = glesRendering
                    && PreferenceConfiguration.isStereo3dModeEnabled(stereo3dMode);
            setBasicPreferenceVisible(stereo3dModePreference, glesRendering);
            setBasicPreferenceVisible(stereo3dDepthPreference, stereo3dEnabled);
            setBasicPreferenceVisible(stereo3dConvergencePreference, stereo3dEnabled);
            setBasicPreferenceVisible(stereo3dSwapEyesPreference, stereo3dEnabled);
            stereo3dModePreference.setEnabled(glesRendering);
            stereo3dDepthPreference.setEnabled(stereo3dEnabled);
            stereo3dConvergencePreference.setEnabled(stereo3dEnabled);
            stereo3dSwapEyesPreference.setEnabled(stereo3dEnabled);

            boolean fsrEnabled = gpuPipeline && !"off".equalsIgnoreCase(fsrTarget);
            boolean showFsrHdrOutput = glesRendering && fsrEnabled;
            setBasicPreferenceVisible(fsrTargetPreference, gpuPipeline);
            setBasicPreferenceVisible(fsrSharpnessPreference, fsrEnabled);
            setBasicPreferenceVisible(fsrHdrOutputPreference, showFsrHdrOutput);
            fsrTargetPreference.setEnabled(gpuPipeline);
            fsrSharpnessPreference.setEnabled(fsrEnabled);
            fsrHdrOutputPreference.setEnabled(showFsrHdrOutput);
        }

        private void updateFramePacingPreferenceState(String framePacingValue) {
            if (decodeFrameQueuePreference == null) {
                return;
            }
            boolean balanced = PreferenceConfiguration.isBalancedFramePacingValue(framePacingValue);
            setBasicPreferenceVisible(decodeFrameQueuePreference, balanced);
            decodeFrameQueuePreference.setEnabled(balanced);
        }

        private void addNativeResolutionEntry(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean portrait) {
            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);

            String newName;

            if (insetsRemoved) {
                newName = getResources().getString(R.string.resolution_prefix_native_fullscreen);
            }
            else {
                newName = getResources().getString(R.string.resolution_prefix_native);
            }

            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                if (portrait) {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_portrait);
                }
                else {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_landscape);
                }
            }

            newName += " ("+nativeWidth+"x"+nativeHeight+")";

            String newValue = nativeWidth+"x"+nativeHeight;

            // Check if the native resolution is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (newValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    return;
                }
            }

            if (pref.getEntryValues().length < nativeResolutionStartIndex) {
                nativeResolutionStartIndex = pref.getEntryValues().length;
            }
            appendPreferenceEntry(pref, newName, newValue);
        }

        private void addNativeResolutionEntries(int nativeWidth, int nativeHeight, boolean insetsRemoved) {
            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                addNativeResolutionEntry(nativeHeight, nativeWidth, insetsRemoved, true);
            }
            addNativeResolutionEntry(nativeWidth, nativeHeight, insetsRemoved, false);
        }

        private void addNativeFrameRateEntry(float framerate) {
            int frameRateRounded = Math.round(framerate);
            if (frameRateRounded == 0) {
                return;
            }

            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.FPS_PREF_STRING);
            String fpsValue = Integer.toString(frameRateRounded);
            String fpsName = getResources().getString(R.string.resolution_prefix_native) +
                    " (" + fpsValue + " " + getResources().getString(R.string.fps_suffix_fps) + ")";

            // Check if the native frame rate is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (fpsValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    nativeFramerateShown = false;
                    return;
                }
            }

            appendPreferenceEntry(pref, fpsName, fpsValue);
            nativeFramerateShown = true;
        }

        private void removeValue(String preferenceKey, String value, Runnable onMatched) {
            int matchingCount = 0;

            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            // Count the number of matching entries we'll be removing
            for (CharSequence seq : pref.getEntryValues()) {
                if (seq.toString().equalsIgnoreCase(value)) {
                    matchingCount++;
                }
            }

            // Create the new arrays
            CharSequence[] entries = new CharSequence[pref.getEntries().length-matchingCount];
            CharSequence[] entryValues = new CharSequence[pref.getEntryValues().length-matchingCount];
            int outIndex = 0;
            for (int i = 0; i < pref.getEntryValues().length; i++) {
                if (pref.getEntryValues()[i].toString().equalsIgnoreCase(value)) {
                    // Skip matching values
                    continue;
                }

                entries[outIndex] = pref.getEntries()[i];
                entryValues[outIndex] = pref.getEntryValues()[i];
                outIndex++;
            }

            if (pref.getValue().equalsIgnoreCase(value)) {
                onMatched.run();
            }

            // Update the preference with the new list
            pref.setEntries(entries);
            pref.setEntryValues(entryValues);
        }

        private void resetBitrateToDefault(SharedPreferences prefs, String res, String fps) {
            if (res == null) {
                res = prefs.getString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION);
            }
            if (fps == null) {
                fps = prefs.getString(PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS);
            }

            prefs.edit()
                    .putInt(PreferenceConfiguration.BITRATE_PREF_STRING,
                            PreferenceConfiguration.getDefaultBitrate(res, fps))
                    .apply();
        }

        @Override
        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            View view = super.onCreateView(inflater, container, savedInstanceState);
            UiHelper.applyStatusBarPadding(view);
            return view;
        }

        @Override
        public void onResume() {
            super.onResume();
            updateStreamLogSummary();
            // Keep the Preference lifecycle for dependencies and activity results. Only the
            // independent settings sheet is visible; never open native preference dialogs.
            new Handler(Looper.getMainLooper()).post(() -> {
                if (isResumed() && getActivity() instanceof StreamSettings) {
                    ((StreamSettings) getActivity()).showSettingsPanel();
                }
            });
        }

        private void updateStreamLogSummary() {
            Activity activity = getActivity();
            Preference preference = findPreference("manage_stream_session_logs");
            if (activity == null || preference == null) {
                return;
            }
            int count = StreamLogStore.list(activity).size();
            preference.setSummary(count == 0
                    ? "暂无日志；开启采集后，每次串流生成一份"
                    : "已保存 " + count + " 份日志；点击查看、导出或删除");
        }

        private void updateSubnetScanSummary(EditTextPreference preference, String value) {
            String targets = value == null ? "" : value.trim();
            preference.setSummary(targets.isEmpty()
                    ? "未设置：刷新时只刷新已添加的主机"
                    : "刷新时扫描：" + targets);
        }


        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);

            addPreferencesFromResource(R.xml.preferences);
            PreferenceScreen screen = getPreferenceScreen();

            ListPreference videoRenderModePref = (ListPreference) findPreference(
                    PreferenceConfiguration.VIDEO_RENDER_MODE_PREF_STRING);
            stereo3dModePreference = (ListPreference) findPreference(
                    PreferenceConfiguration.STEREO_3D_MODE_PREF_STRING);
            stereo3dDepthPreference =
                    findPreference(PreferenceConfiguration.STEREO_3D_DEPTH_PREF_STRING);
            stereo3dConvergencePreference =
                    findPreference(PreferenceConfiguration.STEREO_3D_CONVERGENCE_PREF_STRING);
            stereo3dSwapEyesPreference =
                    findPreference(PreferenceConfiguration.STEREO_3D_SWAP_EYES_PREF_STRING);
            fsrTargetPreference = (ListPreference) findPreference(
                    PreferenceConfiguration.FSR_TARGET_PREF_STRING);
            fsrSharpnessPreference = findPreference("list_fsr_sharpness");
            fsrHdrOutputPreference = findPreference("list_fsr_hdr_output");
            vulkanFrameGenPreference = (ListPreference) findPreference(
                    PreferenceConfiguration.VULKAN_FRAME_GEN_PREF_STRING);
            if (videoRenderModePref != null && !OptionalVulkanVideoLoader.isModuleIncluded()) {
                removeValue(PreferenceConfiguration.VIDEO_RENDER_MODE_PREF_STRING,
                        PreferenceConfiguration.VIDEO_RENDER_MODE_VULKAN,
                        () -> setValue(PreferenceConfiguration.VIDEO_RENDER_MODE_PREF_STRING,
                                PreferenceConfiguration.VIDEO_RENDER_MODE_SYSTEM));
            }
            if (videoRenderModePref != null
                    && stereo3dModePreference != null
                    && fsrTargetPreference != null) {
                updateVideoRenderPreferenceState(videoRenderModePref.getValue(),
                        stereo3dModePreference.getValue(), fsrTargetPreference.getValue());
                videoRenderModePref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String renderMode = String.valueOf(newValue);
                    String stereo3dMode = stereo3dModePreference.getValue();
                    String fsrTarget = fsrTargetPreference.getValue();
                    boolean isGles = PreferenceConfiguration.VIDEO_RENDER_MODE_GLES.equalsIgnoreCase(renderMode);
                    boolean isVulkan = OptionalVulkanVideoLoader.isModuleIncluded()
                            && PreferenceConfiguration.VIDEO_RENDER_MODE_VULKAN.equalsIgnoreCase(renderMode);
                    if (!isGles) {
                        stereo3dMode = PreferenceConfiguration.STEREO_3D_MODE_OFF;
                        stereo3dModePreference.setValue(stereo3dMode);
                    }
                    if (!isGles && !isVulkan) {
                        fsrTarget = "off";
                        fsrTargetPreference.setValue(fsrTarget);
                    }
                    if (!isVulkan && vulkanFrameGenPreference != null) {
                        vulkanFrameGenPreference.setValue(PreferenceConfiguration.VULKAN_FRAME_GEN_OFF);
                    }
                    updateVideoRenderPreferenceState(renderMode, stereo3dMode, fsrTarget);
                    return true;
                });
                stereo3dModePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    updateVideoRenderPreferenceState(videoRenderModePref.getValue(),
                            String.valueOf(newValue), fsrTargetPreference.getValue());
                    return true;
                });
                fsrTargetPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    updateVideoRenderPreferenceState(videoRenderModePref.getValue(),
                            stereo3dModePreference.getValue(), String.valueOf(newValue));
                    return true;
                });
            }

            framePacingPreference = (ListPreference) findPreference(
                    PreferenceConfiguration.FRAME_PACING_PREF_STRING);
            decodeFrameQueuePreference = findPreference(
                    PreferenceConfiguration.DECODE_FRAME_QUEUE_PREF_STRING);
            if (framePacingPreference != null && decodeFrameQueuePreference != null) {
                updateFramePacingPreferenceState(framePacingPreference.getValue());
                framePacingPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    updateFramePacingPreferenceState(String.valueOf(newValue));
                    return true;
                });
            }

            CheckBoxPreference enforceDisplayModePref = (CheckBoxPreference) findPreference(
                    PreferenceConfiguration.ENFORCE_DISPLAY_MODE_PREF_STRING);
            if (enforceDisplayModePref != null) {
                SharedPreferences defaultPrefs = PreferenceManager.getDefaultSharedPreferences(getActivity());
                if (!defaultPrefs.contains(PreferenceConfiguration.ENFORCE_DISPLAY_MODE_PREF_STRING)) {
                    boolean defaultEnforce = PreferenceConfiguration.getDefaultEnforceDisplayMode(getActivity());
                    boolean wasPersistent = enforceDisplayModePref.isPersistent();
                    enforceDisplayModePref.setPersistent(false);
                    enforceDisplayModePref.setDefaultValue(defaultEnforce);
                    enforceDisplayModePref.setChecked(defaultEnforce);
                    enforceDisplayModePref.setPersistent(wasPersistent);
                }
            }

            Preference streamLogs = findPreference("manage_stream_session_logs");
            if (streamLogs != null) {
                streamLogs.setOnPreferenceClickListener(preference -> {
                    startActivity(new Intent(getActivity(), StreamLogFilesActivity.class));
                    return true;
                });
                updateStreamLogSummary();
            }

            EditTextPreference subnetScanPref = (EditTextPreference) findPreference(
                    PreferenceConfiguration.HOST_DISCOVERY_SUBNETS_PREF_STRING);
            if (subnetScanPref != null) {
                updateSubnetScanSummary(subnetScanPref, subnetScanPref.getText());
                subnetScanPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    updateSubnetScanSummary((EditTextPreference) preference, String.valueOf(newValue));
                    return true;
                });
            }

            if (!MediaCodecHelper.isXiaomiXringO1Device()) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_basic_settings");
                if (category != null) {
                    category.removePreference(findPreference(
                            PreferenceConfiguration.ENABLE_XIAOMI_XRING_O1_OPTIMIZATION_PREF_STRING));
                }
            }

            // hide on-screen controls category on non touch screen devices
            if (!getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_onscreen_controls");
                screen.removePreference(category);
            }

            // Hide remote desktop mouse mode on pre-Oreo (which doesn't have pointer capture)
            // and NVIDIA SHIELD devices (which support raw mouse input in pointer capture mode)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    getActivity().getPackageManager().hasSystemFeature("com.nvidia.feature.shield")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_input_settings");
                category.removePreference(findPreference("checkbox_absolute_mouse_mode"));
            }

            // Hide gamepad motion sensor option when running on OSes before Android 12.
            // Support for motion, LED, battery, and other extensions were introduced in S.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_gamepad_motion_sensors"));
            }

            // Hide gamepad motion sensor fallback option if the device has no gyro or accelerometer
            if (!getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER) &&
                    !getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_GYROSCOPE)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_gamepad_motion_fallback"));
            }

            // Hide USB driver options on devices without USB host support
            if (!getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_usb_bind_all"));
                category.removePreference(findPreference("checkbox_usb_driver"));
            }

            // Remove PiP mode on devices pre-Oreo, where the feature is not available (some low RAM devices),
            // and on Fire OS where it violates the Amazon App Store guidelines for some reason.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !getActivity().getPackageManager().hasSystemFeature("android.software.picture_in_picture") ||
                    getActivity().getPackageManager().hasSystemFeature("com.amazon.software.fireos")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_ui_settings");
                category.removePreference(findPreference("checkbox_enable_pip"));
            }

            // Fire TV apps are not allowed to use WebViews or browsers, so hide the Help category
            /*if (getActivity().getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_help");
                screen.removePreference(category);
            }*/
            PreferenceCategory category_gamepad_settings =
                    (PreferenceCategory) findPreference("category_gamepad_settings");
            // Remove the vibration options if the device can't vibrate
            if (!((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasVibrator()) {
                category_gamepad_settings.removePreference(findPreference("checkbox_vibrate_fallback"));
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
                // Audio haptics also supports external controllers without a phone vibrator.
                // The entire OSC category may have already been removed by the touchscreen check above
                PreferenceCategory category = (PreferenceCategory) findPreference("category_onscreen_controls");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_vibrate_osc"));
                }
            }
            else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasAmplitudeControl() ) {
                // Remove the vibration strength selector of the device doesn't have amplitude control
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
            }

            String diy=PreferenceManager.getDefaultSharedPreferences(this.getActivity()).getString("edit_diy_w_h","");
            if(!TextUtils.isEmpty(diy)){
                String[] diys=diy.split("x");
                if(diys.length==2){
                    try{
                        addNativeResolutionEntries(Integer.parseInt(diys[0]), Integer.parseInt(diys[1]), false);
                    }catch (Exception e){
                        e.printStackTrace();
                    }
                }
            }

            Display display = getActivity().getWindowManager().getDefaultDisplay();
            float maxSupportedFps = display.getRefreshRate();

            // Hide non-supported resolution/FPS combinations
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int maxSupportedResW = 0;

                // Add a native resolution with any insets included for users that don't want content
                // behind the notch of their display
                boolean hasInsets = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout;

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Use the much nicer Display.getCutout() API on Android 10+
                        cutout = display.getCutout();
                    }
                    else {
                        // Android 9 only
                        cutout = displayCutoutP;
                    }

                    if (cutout != null) {
                        int widthInsets = cutout.getSafeInsetLeft() + cutout.getSafeInsetRight();
                        int heightInsets = cutout.getSafeInsetBottom() + cutout.getSafeInsetTop();

                        if (widthInsets != 0 || heightInsets != 0) {
                            DisplayMetrics metrics = new DisplayMetrics();
                            display.getRealMetrics(metrics);

                            int width = Math.max(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);
                            int height = Math.min(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);

                            addNativeResolutionEntries(width, height, false);
                            hasInsets = true;
                        }
                    }
                }

                // Always allow resolutions that are smaller or equal to the active
                // display resolution because decoders can report total non-sense to us.
                // For example, a p201 device reports:
                // AVC Decoder: OMX.amlogic.avc.decoder.awesome
                // HEVC Decoder: OMX.amlogic.hevc.decoder.awesome
                // AVC supported width range: 64 - 384
                // HEVC supported width range: 64 - 544
                for (Display.Mode candidate : display.getSupportedModes()) {
                    // Some devices report their dimensions in the portrait orientation
                    // where height > width. Normalize these to the conventional width > height
                    // arrangement before we process them.

                    int width = Math.max(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());
                    int height = Math.min(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());

                    // Some TVs report strange values here, so let's avoid native resolutions on a TV
                    // unless they report greater than 4K resolutions.
                    if (!getActivity().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                            (width > 3840 || height > 2160)) {
                        addNativeResolutionEntries(width, height, hasInsets);
                    }

                    if ((width >= 3840 || height >= 2160) && maxSupportedResW < 3840) {
                        maxSupportedResW = 3840;
                    }
                    else if ((width >= 2560 || height >= 1440) && maxSupportedResW < 2560) {
                        maxSupportedResW = 2560;
                    }
                    else if ((width >= 1920 || height >= 1080) && maxSupportedResW < 1920) {
                        maxSupportedResW = 1920;
                    }

                    if (candidate.getRefreshRate() > maxSupportedFps) {
                        maxSupportedFps = candidate.getRefreshRate();
                    }
                }

                // This must be called to do runtime initialization before calling functions that evaluate
                // decoder lists.
                MediaCodecHelper.initialize(getContext(), GlPreferences.readPreferences(getContext()).glRenderer);

                MediaCodecInfo avcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/avc", -1);
                MediaCodecInfo hevcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/hevc", -1);

                if (avcDecoder != null) {
                    Range<Integer> avcWidthRange = avcDecoder.getCapabilitiesForType("video/avc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("AVC supported width range: "+avcWidthRange.getLower()+" - "+avcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (avcWidthRange.contains(1280)) {
                        if (avcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (avcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                if (hevcDecoder != null) {
                    Range<Integer> hevcWidthRange = hevcDecoder.getCapabilitiesForType("video/hevc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("HEVC supported width range: "+hevcWidthRange.getLower()+" - "+hevcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (hevcWidthRange.contains(1280)) {
                        if (hevcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (hevcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                LimeLog.info("Maximum resolution slot: "+maxSupportedResW);

                if (maxSupportedResW != 0) {
                    if (maxSupportedResW < 3840) {
                        // 4K is unsupported
                        removeValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_4K, new Runnable() {
                            @Override
                            public void run() {
                                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                                setValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1440P);
                                resetBitrateToDefault(prefs, null, null);
                            }
                        });
                    }
                    if (maxSupportedResW < 2560) {
                        // 1440p is unsupported
                        removeValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1440P, new Runnable() {
                            @Override
                            public void run() {
                                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                                setValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1080P);
                                resetBitrateToDefault(prefs, null, null);
                            }
                        });
                    }
                    if (maxSupportedResW < 1920) {
                        // 1080p is unsupported
                        removeValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1080P, new Runnable() {
                            @Override
                            public void run() {
                                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                                setValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_720P);
                                resetBitrateToDefault(prefs, null, null);
                            }
                        });
                    }
                    // Never remove 720p
                }
            }
            else {
                // We can get the true metrics via the getRealMetrics() function (unlike the lies
                // that getWidth() and getHeight() tell to us).
                DisplayMetrics metrics = new DisplayMetrics();
                display.getRealMetrics(metrics);
                int width = Math.max(metrics.widthPixels, metrics.heightPixels);
                int height = Math.min(metrics.widthPixels, metrics.heightPixels);
                addNativeResolutionEntries(width, height, false);
            }

            if (!PreferenceConfiguration.readPreferences(this.getActivity()).unlockFps) {
                // We give some extra room in case the FPS is rounded down
                if (maxSupportedFps < 118) {
                    removeValue(PreferenceConfiguration.FPS_PREF_STRING, "120", new Runnable() {
                        @Override
                        public void run() {
                            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                            setValue(PreferenceConfiguration.FPS_PREF_STRING, "90");
                            resetBitrateToDefault(prefs, null, null);
                        }
                    });
                }
                if (maxSupportedFps < 88) {
                    // 1080p is unsupported
                    removeValue(PreferenceConfiguration.FPS_PREF_STRING, "90", new Runnable() {
                        @Override
                        public void run() {
                            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                            setValue(PreferenceConfiguration.FPS_PREF_STRING, "60");
                            resetBitrateToDefault(prefs, null, null);
                        }
                    });
                }
                // Never remove 30 FPS or 60 FPS
            }
            addNativeFrameRateEntry(maxSupportedFps);

            // Android L introduces the drop duplicate behavior of releaseOutputBuffer()
            // that the unlock FPS option relies on to not massively increase latency.
            findPreference(PreferenceConfiguration.UNLOCK_FPS_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    // HACK: We need to let the preference change succeed before reinitializing to ensure
                    // it's reflected in the new layout.
                    final Handler h = new Handler(Looper.getMainLooper());
                    h.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            // Ensure the activity is still open when this timeout expires
                            StreamSettings settingsActivity = (StreamSettings) SettingsFragment.this.getActivity();
                            if (settingsActivity != null) {
                                settingsActivity.reloadSettings();
                            }
                        }
                    }, 500);

                    // Allow the original preference change to take place
                    return true;
                }
            });

            // Remove HDR preference for devices below Nougat
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                LimeLog.info("Excluding HDR toggle based on OS");
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_advanced_settings");
                category.removePreference(findPreference("checkbox_enable_hdr"));
            }
            else {
                Display.HdrCapabilities hdrCaps = display.getHdrCapabilities();

                // We must now ensure our display is compatible with HDR10
                boolean foundHdr10 = false;
                if (hdrCaps != null) {
                    // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                    for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                        if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                            foundHdr10 = true;
                            break;
                        }
                    }
                }

                if (!foundHdr10) {
                    LimeLog.info("Excluding HDR toggle based on display capabilities");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_advanced_settings");
                    category.removePreference(findPreference("checkbox_enable_hdr"));
                }
                else if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) {
                    LimeLog.info("Disabling HDR toggle on old broken SHIELD TV firmware");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_advanced_settings");
                    CheckBoxPreference hdrPref = (CheckBoxPreference) category.findPreference("checkbox_enable_hdr");
                    hdrPref.setEnabled(false);
                    hdrPref.setChecked(false);
                    hdrPref.setSummary("Update the firmware on your NVIDIA SHIELD Android TV to enable HDR");
                }
            }

            // Add a listener to the FPS and resolution preference
            // so the bitrate can be auto-adjusted
            findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                    String valueStr = (String) newValue;

                    // Detect if this value is the native resolution option
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    boolean isNativeRes = true;
                    for (int i = 0; i < values.length; i++) {
                        // Look for a match prior to the start of the native resolution entries
                        if (valueStr.equals(values[i].toString()) && i < nativeResolutionStartIndex) {
                            isNativeRes = false;
                            break;
                        }
                    }

                    // If this is native resolution, show the warning dialog
                    if (isNativeRes) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_res_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, valueStr, null);

                    // Allow the original preference change to take place
                    return true;
                }
            });
            findPreference(PreferenceConfiguration.FPS_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                    String valueStr = (String) newValue;

                    // If this is native frame rate, show the warning dialog
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    if (nativeFramerateShown && values[values.length - 1].toString().equals(newValue.toString())) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_fps_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, null, valueStr);

                    // Allow the original preference change to take place
                    return true;
                }
            });

            findPreference("import_keyboard_file").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("text/plain");
                    startActivityForResult(intent, READ_REQUEST_CODE);
                    return false;
                }
            });
            Preference gamepad_import =findPreference("import_gamepad_file");
            if(gamepad_import!=null){
                gamepad_import.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("text/plain");
                        startActivityForResult(intent, GAMEPAD_READ_REQUEST_CODE);
                        return false;
                    }
                });
            }
            findPreference("import_pairing_backup").setOnPreferenceClickListener(preference -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                        "application/zip", "application/x-zip-compressed", "application/octet-stream" });
                startActivityForResult(intent, READ_BACKUP_REQUEST_CODE);
                return true;
            });
            findPreference("import_switch_button_file").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    startActivityForResult(intent, READ_REQUEST_SWITCH_BUTTON_CODE);
                    return false;
                }
            });
            findPreference("import_image_file_key").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("image/*");
                    startActivityForResult(intent, READ_REQUEST_SCREEN_IMAGE_CODE);
                    return false;
                }
            });

            findPreference("export_keyboard_file").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    String name = PreferenceManager.getDefaultSharedPreferences(getActivity()).getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
                    Uri uri=FileUriUtils.getKeyBoardFile(getActivity(),"axi_"+name+".txt");
                    if(uri==null){
                        return false;
                    }
                    Intent intent = new Intent(Intent.ACTION_SEND);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.putExtra(Intent.EXTRA_STREAM, uri);
                    intent.setType("text/plain");
                    startActivity(Intent.createChooser(intent,"保存配置文件"));
                    return false;
                }
            });

            Preference gamepad_export =findPreference("export_gamepad_file");
            if(gamepad_export!=null){
                gamepad_export.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        String name = PreferenceManager.getDefaultSharedPreferences(getActivity()).getString(KeyBoardControllerConfigurationLoader.OSC_GAMEPAD_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_GAMEPAD_PREFERENCE_VALUE);
                        Uri uri=FileUriUtils.getKeyBoardFile(getActivity(),"axi_"+name+".txt");
                        if(uri==null){
                            return false;
                        }
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.setType("text/plain");
                        startActivity(Intent.createChooser(intent,"保存配置文件"));
                        return false;
                    }
                });
            }

            findPreference("export_pairing_backup").setOnPreferenceClickListener(preference -> {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/zip");
                intent.putExtra(Intent.EXTRA_TITLE, "moonlight-backup-"
                        + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
                                .format(new java.util.Date()) + ".zip");
                startActivityForResult(intent, WRITE_BACKUP_REQUEST_CODE);
                return true;
            });
            EditTextPreference bitrateEditPre= (EditTextPreference) findPreference("edit_diy_bitrate");
            EditText editText=bitrateEditPre.getEditText();

            editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL);

//            editText.setKeyListener(new NumberKeyListener() {
//                @Override
//                public int getInputType() {
//                    return InputType.TYPE_MASK_VARIATION;
//                }
//                @Override
//                protected char[] getAcceptedChars() {/*这里实现字符串过滤，把你允许输入的字母添加到下面的数组即可！*/
//                    return new char[]{'0', '1', '2', '3', '4', '5','6','7', '8', '9', '.'};
//                }
//            });
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)/*这里限制输入的长度为5个字母*/});

            bitrateEditPre.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    String value= (String) newValue;
                    if(TextUtils.isEmpty(value)){
                        Toast.makeText(getActivity(),"请输入0-9999的数值。",Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    float bitrateValue=Float.valueOf(value)*1000;
                    LimeLog.info("axi-bitrateValue:"+bitrateValue);
                    int bitrate= (int) bitrateValue;
                    LimeLog.info("axi-bitrate:"+bitrate);
                    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(SettingsFragment.this.getActivity());
                    prefs.edit().putInt(PreferenceConfiguration.BITRATE_PREF_STRING,bitrate).apply();
                    Toast.makeText(getActivity(),"设置成功！",Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
        }
        int READ_REQUEST_CODE=1001;

        int GAMEPAD_READ_REQUEST_CODE=1002;

        private static final int READ_BACKUP_REQUEST_CODE = 1003;
        private static final int WRITE_BACKUP_REQUEST_CODE = 1004;

        int READ_REQUEST_SWITCH_BUTTON_CODE=1007;

        int READ_REQUEST_SCREEN_IMAGE_CODE=1008;

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
                return;
            }
            if (requestCode == READ_BACKUP_REQUEST_CODE || requestCode == WRITE_BACKUP_REQUEST_CODE) {
                StreamSettings activity = (StreamSettings) getActivity();
                if (activity != null) {
                    activity.runBackupOperation(data.getData(), requestCode == WRITE_BACKUP_REQUEST_CODE);
                }
                return;
            }
            if ((requestCode == READ_REQUEST_CODE || requestCode == GAMEPAD_READ_REQUEST_CODE) && resultCode == Activity.RESULT_OK &&data.getData()!=null) {
                try {
                    Uri uri = data.getData();
                    String json=FileUriUtils.openUriForRead(getActivity(),uri);
                    if(TextUtils.isEmpty(json)){
                        Toast.makeText(getActivity(),"空文件~",Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = PreferenceManager.getDefaultSharedPreferences(getActivity()).getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
                    if(requestCode == GAMEPAD_READ_REQUEST_CODE){
                        name = PreferenceManager.getDefaultSharedPreferences(getActivity()).getString(KeyBoardControllerConfigurationLoader.OSC_GAMEPAD_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_GAMEPAD_PREFERENCE_VALUE);
                    }
                    boolean result=FileUriUtils.saveKeyBoardJson(getActivity(),"axi_"+name+".txt",json);
                    if(result){
                        Toast.makeText(getActivity(),"导入成功！",Toast.LENGTH_SHORT).show();
                    }else{
                        Toast.makeText(getActivity(),"导入失败！",Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(),"出错啦~"+e.getMessage(),Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (requestCode == READ_REQUEST_SWITCH_BUTTON_CODE && resultCode == Activity.RESULT_OK &&data.getData()!=null) {
                try {
                    Uri uri = data.getData();
                    File dataBaseFile= null;
                    String displayName = "axi_switch_keyboard.json";
                    dataBaseFile=new File(getActivity().getFilesDir().getAbsolutePath(), displayName);
                    FileUriUtils.copyUriToInternalStorage(getActivity(),uri,dataBaseFile);
                    Toast.makeText(getActivity(),"导入成功!",Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(),"出错啦~"+e.getMessage(),Toast.LENGTH_SHORT).show();
                }
                return;

            }
            if (requestCode == READ_REQUEST_SCREEN_IMAGE_CODE && resultCode == Activity.RESULT_OK &&data.getData()!=null) {
                try {
                    Uri uri = data.getData();
                    File dataBaseFile= null;
                    String displayName = "axi_screen_bg_"+System.currentTimeMillis()+".png";
                    dataBaseFile=new File(getActivity().getFilesDir().getAbsolutePath(), displayName);
                    FileUriUtils.copyUriToInternalStorage(getActivity(),uri,dataBaseFile);
                    PreferenceManager.getDefaultSharedPreferences(getActivity())
                            .edit()
                            .putString("screen_bg_file_name",displayName)
                            .apply();
                    Toast.makeText(getActivity(),"设置成功!",Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(),"出错啦~"+e.getMessage(),Toast.LENGTH_SHORT).show();
                }
                return;

            }


        }
    }

}
