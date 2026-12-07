package com.limelight.utils;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.view.Surface;
import android.view.TextureView;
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

import java.io.IOException;
import java.util.Collections;

/** In-app QR scanner for Remote Play invitations and StarCore LAN pairing. */
@SuppressWarnings("deprecation")
public final class RemotePlayScanner extends DialogFragment implements TextureView.SurfaceTextureListener {
    private Camera camera;
    private TextureView preview;
    private Camera.Size previewSize;
    private boolean previewAxesSwapped;
    private Rect previewCrop;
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
        preview = content.findViewById(R.id.remotePlayScanPreview);
        updatePreviewViewportHeight();
        preview.setSurfaceTextureListener(this);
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
        closeCamera();
        if (preview != null) {
            preview.setSurfaceTextureListener(null);
        }
        cancel = null;
        preview = null;
        super.onDestroyView();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (preview != null) {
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
        ViewGroup.LayoutParams params = preview.getLayoutParams();
        if (params.height != height) {
            params.height = height;
            preview.setLayoutParams(params);
        }
    }

    private void updatePreviewTransform() {
        if (preview == null || previewSize == null || preview.getWidth() == 0 || preview.getHeight() == 0) {
            return;
        }
        int width = preview.getWidth();
        int height = preview.getHeight();
        int orientedWidth = previewAxesSwapped ? previewSize.height : previewSize.width;
        int orientedHeight = previewAxesSwapped ? previewSize.width : previewSize.height;
        double scale = Math.max((double) width / orientedWidth, (double) height / orientedHeight);
        Matrix transform = new Matrix();
        transform.setScale((float) (scale * orientedWidth / width), (float) (scale * orientedHeight / height),
                width / 2f, height / 2f);
        preview.setTransform(transform);

        // Frame callbacks use sensor coordinates. Use the same centered crop for decoding.
        int cropWidth = Math.max(1, (int) Math.round((previewAxesSwapped ? height : width) / scale));
        int cropHeight = Math.max(1, (int) Math.round((previewAxesSwapped ? width : height) / scale));
        int left = (previewSize.width - cropWidth) / 2;
        int top = (previewSize.height - cropHeight) / 2;
        previewCrop = new Rect(left, top, left + cropWidth, top + cropHeight);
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
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        if (isResumed() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                getActivity().checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)) {
            openCamera();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        updatePreviewTransform();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        closeCamera();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {}

    @Override
    public void onPause() {
        closeCamera();
        super.onPause();
    }

    private void openCamera() {
        if (preview == null || !preview.isAvailable() || camera != null || getActivity() == null) {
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
            previewSize = size;
            previewAxesSwapped = orientation == 90 || orientation == 270;
            updatePreviewTransform();
            camera.setPreviewTexture(preview.getSurfaceTexture());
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
            Rect crop = previewCrop;
            if (crop == null) {
                readFrame(active, reader, size);
                return;
            }
            new Thread(() -> {
                String value = null;
                try {
                    PlanarYUVLuminanceSource luminance = new PlanarYUVLuminanceSource(data,
                            size.width, size.height, crop.left, crop.top, crop.width(), crop.height(), false);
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
        previewSize = null;
        previewCrop = null;
        if (camera != null) {
            camera.release();
            camera = null;
        }
    }
}
