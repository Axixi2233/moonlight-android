package com.limelight.utils;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.limelight.R;
import com.limelight.nvstream.http.QrPairing;
import com.limelight.ui.AppDialog;
import com.limelight.ui.StreamView;

import java.io.IOException;
import java.util.Collections;

/** In-app QR scanner for Remote Play invitations and StarCore LAN pairing. */
@SuppressWarnings("deprecation")
public final class RemotePlayScanner extends DialogFragment implements SurfaceHolder.Callback {
    private Camera camera;
    private SurfaceHolder surface;
    private View previewViewport;
    private StreamView preview;
    private int cameraDisplayRotation;
    public interface Result {
        void accept(String invitation);
    }

    private Result result;
    private boolean pairing;
    private boolean permissionRequested;
    private View cancel;

    void setResult(Result result) {
        this.result = result;
    }

    public void setPairingResult(Result result) {
        pairing = true;
        setResult(result);
    }

    @Override
    public Dialog onCreateDialog(Bundle state) {
        View content = getActivity().getLayoutInflater().inflate(R.layout.dialog_remote_play_scan, null);
        if (pairing) {
            android.widget.TextView title = content.findViewById(R.id.remotePlayScanTitle);
            title.setText(R.string.qr_pair_scan);
        }
        previewViewport = content.findViewById(R.id.remotePlayScanViewport);
        preview = content.findViewById(R.id.remotePlayScanPreview);
        updatePreviewViewportHeight();
        preview.getHolder().addCallback(this);
        cancel = content.findViewById(R.id.remotePlayScanCancel);
        cancel.setOnClickListener(v -> dismiss());
        return AppDialog.createCustomDialog(getActivity(), content, true);
    }

    @Override
    public void onStart() {
        super.onStart();
        AppDialog.showCustomDialog(getActivity(), (AlertDialog) getDialog(), 0.85f, 440, cancel, cancel, cancel);
    }

    @Override
    public void onDestroyView() {
        cancel = null;
        previewViewport = null;
        preview = null;
        super.onDestroyView();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (previewViewport != null) {
            updatePreviewViewportHeight();
        }
        if (camera != null && getActivity().getWindowManager().getDefaultDisplay().getRotation()
                != cameraDisplayRotation) {
            closeCamera();
            openCamera();
        }
    }

    private void updatePreviewViewportHeight() {
        int height = Math.min(UiHelper.dpToPx(getActivity(), 300),
                getResources().getDisplayMetrics().heightPixels / 2);
        ViewGroup.LayoutParams params = previewViewport.getLayoutParams();
        if (params.height != height) {
            params.height = height;
            previewViewport.setLayoutParams(params);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (result == null) {
            // The invitation form is recreated after a process or configuration restart.
            dismissAllowingStateLoss();
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                getActivity().checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!permissionRequested) {
                permissionRequested = true;
                requestPermissions(new String[] {Manifest.permission.CAMERA}, 1);
            }
        } else {
            openCamera();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == 1) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera();
            } else {
                unavailable();
            }
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surface = holder;
        if (isResumed() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                getActivity().checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)) {
            openCamera();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        closeCamera();
        surface = null;
    }

    @Override
    public void onPause() {
        closeCamera();
        super.onPause();
    }

    private void openCamera() {
        if (surface == null || preview == null || camera != null || getActivity() == null) {
            return;
        }
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            int cameraId = 0;
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                    cameraId = i;
                    break;
                }
            }
            Camera.getCameraInfo(cameraId, info);
            camera = Camera.open(cameraId);
            cameraDisplayRotation = getActivity().getWindowManager().getDefaultDisplay().getRotation();
            int degrees = cameraDisplayRotation == Surface.ROTATION_90 ? 90
                    : cameraDisplayRotation == Surface.ROTATION_180 ? 180
                    : cameraDisplayRotation == Surface.ROTATION_270 ? 270 : 0;
            int orientation = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                    ? (720 - info.orientation - degrees) % 360 : (info.orientation - degrees + 360) % 360;
            camera.setDisplayOrientation(orientation);
            Camera.Parameters parameters = camera.getParameters();
            if (parameters.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                camera.setParameters(parameters);
            }
            Camera.Size size = camera.getParameters().getPreviewSize();
            boolean rotated = orientation == 90 || orientation == 270;
            preview.setDesiredAspectRatio(rotated ? (double) size.height / size.width
                    : (double) size.width / size.height);
            preview.requestLayout();
            camera.setPreviewDisplay(surface);
            camera.startPreview();
            MultiFormatReader reader = new MultiFormatReader();
            reader.setHints(Collections.singletonMap(DecodeHintType.POSSIBLE_FORMATS,
                    Collections.singletonList(BarcodeFormat.QR_CODE)));
            readFrame(camera, reader, size);
        } catch (IOException | RuntimeException failure) {
            unavailable();
        }
    }

    private void readFrame(Camera active, MultiFormatReader reader, Camera.Size size) {
        active.setOneShotPreviewCallback((data, source) -> {
            android.app.Activity activity = getActivity();
            if (camera != source || activity == null) {
                return;
            }
            new Thread(() -> {
                String value = null;
                try {
                    PlanarYUVLuminanceSource luminance = new PlanarYUVLuminanceSource(data,
                            size.width, size.height, 0, 0, size.width, size.height, false);
                    value = reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(luminance))).getText();
                } catch (ReaderException ignored) {
                    // Continue scanning until a Remote Play invitation is found.
                } finally {
                    reader.reset();
                }
                String decoded = value;
                activity.runOnUiThread(() -> {
                    if (camera != source) {
                        return;
                    }
                    if (decoded != null && decoded.startsWith(pairing ? QrPairing.PREFIX : "mpr1:") && result != null) {
                        closeCamera();
                        dismissAllowingStateLoss();
                        result.accept(decoded);
                    } else {
                        readFrame(active, reader, size);
                    }
                });
            }, "Host QR scanner").start();
        });
    }

    private void unavailable() {
        closeCamera();
        if (getActivity() != null) {
            Toast.makeText(getActivity(), pairing ? R.string.qr_pair_camera_unavailable : R.string.remote_play_scan_unavailable, Toast.LENGTH_LONG).show();
        }
        dismissAllowingStateLoss();
    }

    private void closeCamera() {
        if (camera != null) {
            camera.release();
            camera = null;
        }
    }
}
