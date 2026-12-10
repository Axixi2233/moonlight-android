package com.limelight.fsr;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.SurfaceHolder;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.egl.EGLSurface;
import javax.microedition.khronos.opengles.GL10;

@SuppressLint("ViewConstructor")
public class VideoProcessingGLSurfaceView extends GLSurfaceView {
    private static final String TAG = "VideoProcessingGL";
    public static final int EGL_PROTECTED_CONTENT_EXT = 0x32C0;
    private static final int EGL_EXTENSIONS = 0x3055;
    private static final int EGL_GL_COLORSPACE_KHR = 0x309D;
    private static final int EGL_GL_COLORSPACE_BT2020_PQ_EXT = 0x3340;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_RX_EXT = 0x3341;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_RY_EXT = 0x3342;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_GX_EXT = 0x3343;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_GY_EXT = 0x3344;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_BX_EXT = 0x3345;
    private static final int EGL_SMPTE2086_DISPLAY_PRIMARY_BY_EXT = 0x3346;
    private static final int EGL_SMPTE2086_WHITE_POINT_X_EXT = 0x3347;
    private static final int EGL_SMPTE2086_WHITE_POINT_Y_EXT = 0x3348;
    private static final int EGL_SMPTE2086_MAX_LUMINANCE_EXT = 0x3349;
    private static final int EGL_SMPTE2086_MIN_LUMINANCE_EXT = 0x334A;
    private static final int EGL_CTA861_3_MAX_CONTENT_LIGHT_LEVEL_EXT = 0x3360;
    private static final int EGL_CTA861_3_MAX_FRAME_AVERAGE_LEVEL_EXT = 0x3361;
    static final int EGL_METADATA_SCALING_EXT = 50000;
    private static final int HDR_METADATA_BYTES = 24;

    private final VideoProcessor videoProcessor;
    private final SurfaceListener surfaceListener;
    private final boolean hdrOutputEnabled;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final VideoRenderer renderer = new VideoRenderer();

    private int measuredWidthPx;
    private int measuredHeightPx;
    private float surfacePixelScale = 1.0f;
    private boolean fixedSurfaceSizeEnabled;
    private int fixedSurfaceWidth;
    private int fixedSurfaceHeight;
    private double desiredAspectRatio;
    private volatile int maxRenderFps;

    public VideoProcessingGLSurfaceView(Context context,
                                        boolean requireSecureContext,
                                        VideoProcessor videoProcessor,
                                        SurfaceListener surfaceListener) {
        this(context, requireSecureContext, false, videoProcessor, surfaceListener);
    }

    public VideoProcessingGLSurfaceView(Context context,
                                        boolean requireSecureContext,
                                        boolean hdrOutputEnabled,
                                        VideoProcessor videoProcessor,
                                        SurfaceListener surfaceListener) {
        super(context);
        this.videoProcessor = videoProcessor;
        this.surfaceListener = surfaceListener;
        this.hdrOutputEnabled = hdrOutputEnabled;
        init(requireSecureContext);
    }

    private void init(boolean requireSecureContext) {
        setEGLContextClientVersion(2);
        setPreserveEGLContextOnPause(true);
        HdrEglConfigChooser configChooser = new HdrEglConfigChooser(hdrOutputEnabled);
        setEGLConfigChooser(configChooser);
        setEGLContextFactory(new ContextFactory(requireSecureContext));
        setEGLWindowSurfaceFactory(new WindowSurfaceFactory(requireSecureContext, hdrOutputEnabled, configChooser));
        setRenderer(renderer);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    public void setSurfacePixelScale(float scale) {
        float safeScale = Math.max(1.0f, scale);
        if (Math.abs(surfacePixelScale - safeScale) < 0.01f) {
            return;
        }

        surfacePixelScale = safeScale;
        fixedSurfaceSizeEnabled = false;
        applyPreferredSurfaceSize();
    }

    public void setFixedSurfacePixelSize(int width, int height) {
        if (width > 0 && height > 0) {
            fixedSurfaceSizeEnabled = true;
            fixedSurfaceWidth = width;
            fixedSurfaceHeight = height;
        }
        else {
            fixedSurfaceSizeEnabled = false;
        }

        applyPreferredSurfaceSize();
    }

    public void setFrameInputSize(int width, int height) {
        renderer.setFrameSize(width, height);
    }

    public void setDesiredAspectRatio(double aspectRatio) {
        desiredAspectRatio = aspectRatio;
        requestLayout();
    }

    public void setMaxRenderFps(int fps) {
        maxRenderFps = Math.max(0, fps);
    }

    public void setHdrMetadata(boolean enabled, byte[] hdrMetadata) {
        byte[] copy = enabled && hdrMetadata != null && hdrMetadata.length >= HDR_METADATA_BYTES
                ? Arrays.copyOf(hdrMetadata, HDR_METADATA_BYTES)
                : null;
        renderer.requestedHdrMetadata = copy;
        queueEvent(() -> renderer.applyHdrMetadata(false));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (desiredAspectRatio == 0.0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }

        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);

        int measuredWidth;
        int measuredHeight;
        if (widthSize > heightSize * desiredAspectRatio) {
            measuredHeight = heightSize;
            measuredWidth = (int) (measuredHeight * desiredAspectRatio);
        }
        else {
            measuredWidth = widthSize;
            measuredHeight = (int) (measuredWidth / desiredAspectRatio);
        }

        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        measuredWidthPx = w;
        measuredHeightPx = h;
        applyPreferredSurfaceSize();
    }

    @Override
    protected void onDetachedFromWindow() {
        queueEvent(new Runnable() {
            @Override
            public void run() {
                renderer.release();
                videoProcessor.release();
            }
        });
        super.onDetachedFromWindow();
    }

    private void applyPreferredSurfaceSize() {
        SurfaceHolder holder = getHolder();
        if (holder == null) {
            return;
        }

        if (fixedSurfaceSizeEnabled && fixedSurfaceWidth > 0 && fixedSurfaceHeight > 0) {
            holder.setFixedSize(fixedSurfaceWidth, fixedSurfaceHeight);
            return;
        }

        if (surfacePixelScale > 1.0f && measuredWidthPx > 0 && measuredHeightPx > 0) {
            int scaledWidth = Math.round(measuredWidthPx * surfacePixelScale);
            int scaledHeight = Math.round(measuredHeightPx * surfacePixelScale);
            holder.setFixedSize(scaledWidth, scaledHeight);
        }
        else {
            holder.setSizeFromLayout();
        }
    }

    private final class VideoRenderer implements Renderer {
        private final AtomicBoolean frameAvailable = new AtomicBoolean(false);
        private final AtomicBoolean pendingBufferSizeUpdate = new AtomicBoolean(false);
        private final AtomicBoolean renderRequestScheduled = new AtomicBoolean(false);
        private final float[] transformMatrix = new float[16];
        private final Runnable scheduledFrameRender = new Runnable() {
            @Override
            public void run() {
                renderRequestScheduled.set(false);
                synchronized (VideoRenderer.this) {
                    lastRenderRequestNs = System.nanoTime();
                }
                requestRender();
            }
        };

        private SurfaceTexture inputSurfaceTexture;
        private int textureId;
        private boolean initialized;
        private long frameTimestampUs;
        private int frameWidth = -1;
        private int frameHeight = -1;
        private int surfaceWidth = -1;
        private int surfaceHeight = -1;
        private long lastRenderRequestNs;
        private boolean firstDecodedFrameLogged;
        // Compare immutable snapshots. An update while rendering remains visible on the next draw.
        private volatile byte[] requestedHdrMetadata;
        private byte[] lastAppliedHdrMetadata;
        private android.opengl.EGLSurface lastAppliedMetadataSurface;

        void setFrameSize(int width, int height) {
            frameWidth = width;
            frameHeight = height;
            pendingBufferSizeUpdate.set(true);
            requestRender();
        }

        void applyHdrMetadata(boolean surfaceResized) {
            byte[] metadata = requestedHdrMetadata;
            if (!hdrOutputEnabled || (metadata == null && lastAppliedHdrMetadata == null)) {
                return;
            }

            android.opengl.EGLDisplay display = EGL14.eglGetCurrentDisplay();
            android.opengl.EGLSurface drawSurface = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW);
            if (display == null || display == EGL14.EGL_NO_DISPLAY
                    || drawSurface == null || drawSurface == EGL14.EGL_NO_SURFACE) {
                return;
            }

            boolean surfaceChanged = !drawSurface.equals(lastAppliedMetadataSurface);
            if (!shouldApplyHdrMetadataToSurface(surfaceChanged, lastAppliedHdrMetadata, metadata)
                    && !(surfaceResized && metadata != null)) {
                return;
            }

            String extensions = EGL14.eglQueryString(display, EGL_EXTENSIONS);
            if (extensions == null) {
                return;
            }

            int[] colorspace = new int[1];
            if (!EGL14.eglQuerySurface(display, drawSurface, EGL_GL_COLORSPACE_KHR, colorspace, 0)
                    || colorspace[0] != EGL_GL_COLORSPACE_BT2020_PQ_EXT) {
                return;
            }

            HdrStaticMetadata parsed = parseHdrStaticMetadata(metadata);
            HdrStaticMetadata previous = surfaceChanged ? null : parseHdrStaticMetadata(lastAppliedHdrMetadata);
            boolean hasMasteringInfo = parsed != null && parsed.hasMasteringInfo();
            boolean appliedSmpte = false;
            if (extensions.contains("EGL_EXT_surface_SMPTE2086_metadata")
                    && (hasMasteringInfo || (previous != null && previous.hasMasteringInfo()))) {
                int unset = EGL10.EGL_DONT_CARE;
                appliedSmpte = setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_RX_EXT, hasMasteringInfo ? parsed.rx : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_RY_EXT, hasMasteringInfo ? parsed.ry : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_GX_EXT, hasMasteringInfo ? parsed.gx : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_GY_EXT, hasMasteringInfo ? parsed.gy : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_BX_EXT, hasMasteringInfo ? parsed.bx : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_DISPLAY_PRIMARY_BY_EXT, hasMasteringInfo ? parsed.by : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_WHITE_POINT_X_EXT, hasMasteringInfo ? parsed.wx : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_WHITE_POINT_Y_EXT, hasMasteringInfo ? parsed.wy : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_MAX_LUMINANCE_EXT, hasMasteringInfo ? parsed.maxLuminanceScaled : unset)
                        & setEglSurfaceAttrib(display, drawSurface, EGL_SMPTE2086_MIN_LUMINANCE_EXT, hasMasteringInfo ? parsed.minLuminanceScaled : unset);
            }

            boolean appliedCta = false;
            if (extensions.contains("EGL_EXT_surface_CTA861_3_metadata")
                    && ((parsed != null && parsed.hasContentLightInfo())
                    || (previous != null && previous.hasContentLightInfo()))) {
                appliedCta = updateContentLightAttribute(display, drawSurface,
                        EGL_CTA861_3_MAX_CONTENT_LIGHT_LEVEL_EXT,
                        parsed != null ? parsed.maxCllScaled : 0, previous != null ? previous.maxCllScaled : 0)
                        & updateContentLightAttribute(display, drawSurface,
                        EGL_CTA861_3_MAX_FRAME_AVERAGE_LEVEL_EXT,
                        parsed != null ? parsed.maxFallScaled : 0, previous != null ? previous.maxFallScaled : 0);
            }

            Log.i(TAG, "HDR validation: GLES EGL metadata " + (parsed != null ? "set" : "clear")
                    + ", smpte2086=" + appliedSmpte + ", cta861_3=" + appliedCta);
            lastAppliedMetadataSurface = drawSurface;
            lastAppliedHdrMetadata = metadata;
        }

        private boolean updateContentLightAttribute(android.opengl.EGLDisplay display,
                                                    android.opengl.EGLSurface surface,
                                                    int attribute, int value, int previousValue) {
            return (value <= 0 && previousValue <= 0) || setEglSurfaceAttrib(
                    display, surface, attribute, value > 0 ? value : EGL10.EGL_DONT_CARE);
        }

        private boolean setEglSurfaceAttrib(android.opengl.EGLDisplay display,
                                            android.opengl.EGLSurface surface,
                                            int attribute,
                                            int value) {
            boolean ok = EGL14.eglSurfaceAttrib(display, surface, attribute, value);
            if (!ok) {
                // Consume EGL error so subsequent GL/EGL calls are unaffected.
                EGL14.eglGetError();
            }
            return ok;
        }

        @Override
        public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            destroyInputSurfaceTexture(true);

            textureId = GlUtil.createExternalTexture();
            inputSurfaceTexture = new SurfaceTexture(textureId);
            pendingBufferSizeUpdate.set(true);
            lastAppliedMetadataSurface = null;
            lastAppliedHdrMetadata = null;
            maybeUpdateInputSurfaceDefaultSize();
            inputSurfaceTexture.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
                @Override
                public void onFrameAvailable(SurfaceTexture surfaceTexture) {
                    frameAvailable.set(true);
                    requestRenderForDecodedFrame();
                }
            });

            notifySurfaceAvailable(inputSurfaceTexture);
        }

        @Override
        public void onSurfaceChanged(GL10 gl, int width, int height) {
            GLES20.glViewport(0, 0, width, height);
            surfaceWidth = width;
            surfaceHeight = height;
            applyHdrMetadata(true);
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            if (!initialized) {
                String version = gl.glGetString(GL10.GL_VERSION);
                String extensions = gl.glGetString(GL10.GL_EXTENSIONS);
                int[] parsedVersion = parseGlVersion(version);
                videoProcessor.initialize(parsedVersion[0], parsedVersion[1],
                        extensions != null ? extensions : "");
                initialized = true;
            }

            if (surfaceWidth > 0 && surfaceHeight > 0) {
                videoProcessor.setSurfaceSize(surfaceWidth, surfaceHeight);
                surfaceWidth = -1;
                surfaceHeight = -1;
            }

            maybeUpdateInputSurfaceDefaultSize();
            applyHdrMetadata(false);

            boolean decodedFrameUpdated = false;
            if (frameAvailable.compareAndSet(true, false)) {
                SurfaceTexture surfaceTexture = inputSurfaceTexture;
                if (surfaceTexture != null) {
                    surfaceTexture.updateTexImage();
                    frameTimestampUs = surfaceTexture.getTimestamp() / 1000L;
                    surfaceTexture.getTransformMatrix(transformMatrix);
                    decodedFrameUpdated = true;
                }
            }

            long drawStartNs = decodedFrameUpdated && !firstDecodedFrameLogged
                    ? System.nanoTime()
                    : 0L;
            videoProcessor.draw(textureId, frameTimestampUs, frameWidth, frameHeight, transformMatrix);
            if (drawStartNs != 0L) {
                firstDecodedFrameLogged = true;
                Log.i(TAG, "First decoded GLES frame submitted in "
                        + ((System.nanoTime() - drawStartNs) / 1_000_000.0) + " ms"
                        + ", output=" + Math.max(surfaceWidth, getWidth())
                        + "x" + Math.max(surfaceHeight, getHeight()));
            }
        }

        void release() {
            destroyInputSurfaceTexture(true);
        }

        private void requestRenderForDecodedFrame() {
            int cappedFps = maxRenderFps;
            if (cappedFps <= 0) {
                requestRender();
                return;
            }

            long nowNs = System.nanoTime();
            long minimumFrameIntervalNs = 1_000_000_000L / cappedFps;
            long delayNs;
            synchronized (this) {
                delayNs = lastRenderRequestNs == 0
                        ? 0
                        : minimumFrameIntervalNs - (nowNs - lastRenderRequestNs);
                if (delayNs <= 0) {
                    lastRenderRequestNs = nowNs;
                }
            }

            if (delayNs <= 0) {
                if (renderRequestScheduled.get()) {
                    return;
                }
                requestRender();
                return;
            }
            if (renderRequestScheduled.compareAndSet(false, true)) {
                long delayMs = Math.max(1L, (delayNs + 999_999L) / 1_000_000L);
                mainHandler.postDelayed(scheduledFrameRender, delayMs);
            }
        }

        private void maybeUpdateInputSurfaceDefaultSize() {
            if (!pendingBufferSizeUpdate.get()) {
                return;
            }

            SurfaceTexture surfaceTexture = inputSurfaceTexture;
            if (surfaceTexture == null || frameWidth <= 0 || frameHeight <= 0) {
                return;
            }

            surfaceTexture.setDefaultBufferSize(frameWidth, frameHeight);
            pendingBufferSizeUpdate.set(false);
        }

        private void notifySurfaceAvailable(final SurfaceTexture surfaceTexture) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    surfaceListener.onInputSurfaceAvailable(surfaceTexture);
                }
            });
        }

        private void destroyInputSurfaceTexture(boolean notifyListener) {
            SurfaceTexture oldSurfaceTexture = inputSurfaceTexture;
            if (oldSurfaceTexture != null) {
                if (notifyListener) {
                    notifySurfaceDestroyedBlocking();
                }
                oldSurfaceTexture.release();
                inputSurfaceTexture = null;
            }

            if (textureId != 0) {
                GLES20.glDeleteTextures(1, new int[] {textureId}, 0);
                textureId = 0;
            }

            frameAvailable.set(false);
            initialized = false;
            frameTimestampUs = 0;
            mainHandler.removeCallbacks(scheduledFrameRender);
            renderRequestScheduled.set(false);
            synchronized (this) {
                lastRenderRequestNs = 0;
            }
            firstDecodedFrameLogged = false;
            for (int i = 0; i < transformMatrix.length; i++) {
                transformMatrix[i] = 0.0f;
            }
        }

        private void notifySurfaceDestroyedBlocking() {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                surfaceListener.onInputSurfaceDestroyed();
                return;
            }

            final CountDownLatch latch = new CountDownLatch(1);
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    surfaceListener.onInputSurfaceDestroyed();
                    latch.countDown();
                }
            });

            try {
                latch.await(300, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private int[] parseGlVersion(String version) {
            if (version == null) {
                return new int[] {2, 0};
            }

            String cleaned = version.replace("OpenGL ES ", "");
            String[] parts = cleaned.split("[ .]");
            return new int[] {
                    parseInt(parts, 0, 2),
                    parseInt(parts, 1, 0)
            };
        }

        private int parseInt(String[] parts, int index, int fallback) {
            if (index >= parts.length) {
                return fallback;
            }

            try {
                return Integer.parseInt(parts[index]);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
    }

    private static final class ContextFactory implements EGLContextFactory {
        private final boolean requireSecure;

        private ContextFactory(boolean requireSecure) {
            this.requireSecure = requireSecure;
        }

        @Override
        public EGLContext createContext(EGL10 egl, EGLDisplay display, EGLConfig eglConfig) {
            int[] attrs = new int[] {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                    EGL14.EGL_NONE
            };

            if (requireSecure) {
                attrs = new int[] {
                        EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                        EGL_PROTECTED_CONTENT_EXT, EGL14.EGL_TRUE,
                        EGL14.EGL_NONE
                };
            }

            EGLContext context = egl.eglCreateContext(display, eglConfig, EGL10.EGL_NO_CONTEXT, attrs);
            if (context == null || context == EGL10.EGL_NO_CONTEXT || EGL14.eglGetError() != EGL14.EGL_SUCCESS) {
                if (context != null && context != EGL10.EGL_NO_CONTEXT) {
                    egl.eglDestroyContext(display, context);
                }

                int[] fallbackAttrs = new int[] {
                        EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                        EGL14.EGL_NONE
                };
                context = egl.eglCreateContext(display, eglConfig, EGL10.EGL_NO_CONTEXT, fallbackAttrs);
            }

            return context;
        }

        @Override
        public void destroyContext(EGL10 egl, EGLDisplay display, EGLContext context) {
            egl.eglDestroyContext(display, context);
        }
    }

    static boolean shouldApplyHdrMetadataToSurface(boolean surfaceChanged, byte[] applied, byte[] requested) {
        return surfaceChanged ? requested != null : !Arrays.equals(applied, requested);
    }

    static final class HdrStaticMetadata {
        final int rx, ry, gx, gy, bx, by, wx, wy;
        final int maxLuminanceNits;
        final int maxLuminanceScaled;
        final int minLuminanceScaled;
        final int maxCllNits;
        final int maxCllScaled;
        final int maxFallNits;
        final int maxFallScaled;

        HdrStaticMetadata(int rx, int ry, int gx, int gy, int bx, int by, int wx, int wy,
                          int maxLuminanceNits, int maxLuminanceScaled, int minLuminanceScaled,
                          int maxCllNits, int maxCllScaled, int maxFallNits, int maxFallScaled) {
            this.rx = rx;
            this.ry = ry;
            this.gx = gx;
            this.gy = gy;
            this.bx = bx;
            this.by = by;
            this.wx = wx;
            this.wy = wy;
            this.maxLuminanceNits = maxLuminanceNits;
            this.maxLuminanceScaled = maxLuminanceScaled;
            this.minLuminanceScaled = minLuminanceScaled;
            this.maxCllNits = maxCllNits;
            this.maxCllScaled = maxCllScaled;
            this.maxFallNits = maxFallNits;
            this.maxFallScaled = maxFallScaled;
        }

        boolean hasMasteringInfo() {
            return maxLuminanceNits > 0 && rx > 0 && ry > 0 && gx > 0 && gy > 0 && bx > 0 && by > 0 && wx > 0 && wy > 0;
        }

        boolean hasContentLightInfo() {
            return maxCllNits > 0 || maxFallNits > 0;
        }
    }

    static HdrStaticMetadata parseHdrStaticMetadata(byte[] rawMetadata) {
        if (rawMetadata == null || rawMetadata.length < HDR_METADATA_BYTES) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(rawMetadata).order(ByteOrder.LITTLE_ENDIAN);
        int rx = buf.getShort() & 0xFFFF;
        int ry = buf.getShort() & 0xFFFF;
        int gx = buf.getShort() & 0xFFFF;
        int gy = buf.getShort() & 0xFFFF;
        int bx = buf.getShort() & 0xFFFF;
        int by = buf.getShort() & 0xFFFF;
        int wx = buf.getShort() & 0xFFFF;
        int wy = buf.getShort() & 0xFFFF;
        int maxLuminanceNits = buf.getShort() & 0xFFFF;
        int minLuminanceRaw = buf.getShort() & 0xFFFF;
        int maxCllNits = buf.getShort() & 0xFFFF;
        int maxFallNits = buf.getShort() & 0xFFFF;

        return new HdrStaticMetadata(
                rx, ry, gx, gy, bx, by, wx, wy,
                maxLuminanceNits,
                scaleNitsForEgl(maxLuminanceNits),
                clampToEglInt((long) minLuminanceRaw * 5L),
                maxCllNits,
                scaleNitsForEgl(maxCllNits),
                maxFallNits,
                scaleNitsForEgl(maxFallNits));
    }

    private static int scaleNitsForEgl(int nits) {
        return clampToEglInt((long) nits * EGL_METADATA_SCALING_EXT);
    }

    private static int clampToEglInt(long value) {
        if (value <= 0L) {
            return 0;
        }
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }

    private static final class HdrEglConfigChooser implements GLSurfaceView.EGLConfigChooser {
        private final boolean hdrOutputEnabled;
        private volatile boolean tenBitConfigChosen;

        private HdrEglConfigChooser(boolean hdrOutputEnabled) {
            this.hdrOutputEnabled = hdrOutputEnabled;
        }

        @Override
        public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
            EGLConfig config = null;
            if (hdrOutputEnabled) {
                config = chooseComponentConfig(egl, display, 10, 10, 10, 2);
                tenBitConfigChosen = config != null;
                if (config == null) {
                    Log.w(TAG, "No RGB10_A2 EGL config; falling back to RGBA_8888 for GLES HDR");
                }
            }
            if (config == null) {
                config = chooseComponentConfig(egl, display, 8, 8, 8, 8);
                tenBitConfigChosen = false;
            }
            if (config == null) {
                throw new IllegalArgumentException("No compatible EGL window config");
            }

            int[] value = new int[1];
            int red = getConfigAttribute(egl, display, config, EGL10.EGL_RED_SIZE, value);
            int green = getConfigAttribute(egl, display, config, EGL10.EGL_GREEN_SIZE, value);
            int blue = getConfigAttribute(egl, display, config, EGL10.EGL_BLUE_SIZE, value);
            int alpha = getConfigAttribute(egl, display, config, EGL10.EGL_ALPHA_SIZE, value);
            Log.i(TAG, "EGL config selected: rgba=" + red + "/" + green + "/" + blue + "/" + alpha
                    + ", tenBit=" + tenBitConfigChosen + ", hdrRequested=" + hdrOutputEnabled);
            return config;
        }

        boolean isTenBitConfigChosen() {
            return tenBitConfigChosen;
        }

        private EGLConfig chooseComponentConfig(EGL10 egl,
                                                EGLDisplay display,
                                                int red,
                                                int green,
                                                int blue,
                                                int alpha) {
            int[] attributes = new int[] {
                    EGL10.EGL_RED_SIZE, red,
                    EGL10.EGL_GREEN_SIZE, green,
                    EGL10.EGL_BLUE_SIZE, blue,
                    EGL10.EGL_ALPHA_SIZE, alpha,
                    EGL10.EGL_DEPTH_SIZE, 0,
                    EGL10.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                    EGL10.EGL_NONE
            };
            int[] count = new int[1];
            if (!egl.eglChooseConfig(display, attributes, null, 0, count) || count[0] <= 0) {
                return null;
            }
            EGLConfig[] configs = new EGLConfig[count[0]];
            if (!egl.eglChooseConfig(display, attributes, configs, configs.length, count) || count[0] <= 0) {
                return null;
            }

            int[] value = new int[1];
            for (int i = 0; i < count[0]; i++) {
                EGLConfig candidate = configs[i];
                if (candidate == null) {
                    continue;
                }
                int r = getConfigAttribute(egl, display, candidate, EGL10.EGL_RED_SIZE, value);
                int g = getConfigAttribute(egl, display, candidate, EGL10.EGL_GREEN_SIZE, value);
                int b = getConfigAttribute(egl, display, candidate, EGL10.EGL_BLUE_SIZE, value);
                int a = getConfigAttribute(egl, display, candidate, EGL10.EGL_ALPHA_SIZE, value);
                int d = getConfigAttribute(egl, display, candidate, EGL10.EGL_DEPTH_SIZE, value);
                int s = getConfigAttribute(egl, display, candidate, EGL10.EGL_STENCIL_SIZE, value);
                if (r == red && g == green && b == blue && a == alpha && d == 0 && s == 0) {
                    return candidate;
                }
            }
            return configs[0];
        }

        private int getConfigAttribute(EGL10 egl,
                                       EGLDisplay display,
                                       EGLConfig config,
                                       int attribute,
                                       int[] value) {
            return egl.eglGetConfigAttrib(display, config, attribute, value) ? value[0] : -1;
        }
    }

    private static final class WindowSurfaceFactory implements EGLWindowSurfaceFactory {
        private final boolean requireSecure;
        private final boolean hdrOutputEnabled;
        private final HdrEglConfigChooser configChooser;

        private WindowSurfaceFactory(boolean requireSecure,
                                     boolean hdrOutputEnabled,
                                     HdrEglConfigChooser configChooser) {
            this.requireSecure = requireSecure;
            this.hdrOutputEnabled = hdrOutputEnabled;
            this.configChooser = configChooser;
        }

        @Override
        public EGLSurface createWindowSurface(EGL10 egl, EGLDisplay display, EGLConfig config,
                                              Object nativeWindow) {
            if (hdrOutputEnabled && supportsBt2020PqSurface(egl, display)) {
                int[] hdrAttribs = requireSecure
                        ? new int[] {
                                EGL_GL_COLORSPACE_KHR, EGL_GL_COLORSPACE_BT2020_PQ_EXT,
                                EGL_PROTECTED_CONTENT_EXT, EGL14.EGL_TRUE,
                                EGL10.EGL_NONE
                        }
                        : new int[] {
                                EGL_GL_COLORSPACE_KHR, EGL_GL_COLORSPACE_BT2020_PQ_EXT,
                                EGL10.EGL_NONE
                        };
                EGLSurface hdrSurface = egl.eglCreateWindowSurface(display, config, nativeWindow, hdrAttribs);
                int error = egl.eglGetError();
                if (hdrSurface != null && hdrSurface != EGL10.EGL_NO_SURFACE && error == EGL10.EGL_SUCCESS) {
                    Log.i(TAG, "HDR validation: GLES EGL surface colorspace=BT2020_PQ, tenBit="
                            + configChooser.isTenBitConfigChosen());
                    return hdrSurface;
                }
                Log.w(TAG, "Failed to create GLES HDR EGL surface, error=0x"
                        + Integer.toHexString(error) + "; falling back to default colorspace");
            }

            int[] attribList = requireSecure
                    ? new int[] {EGL_PROTECTED_CONTENT_EXT, EGL14.EGL_TRUE, EGL10.EGL_NONE}
                    : new int[] {EGL10.EGL_NONE};
            EGLSurface surface = egl.eglCreateWindowSurface(display, config, nativeWindow, attribList);
            Log.i(TAG, "HDR validation: GLES EGL surface colorspace=DEFAULT, hdrRequested=" + hdrOutputEnabled
                    + ", tenBit=" + configChooser.isTenBitConfigChosen());
            return surface;
        }

        @Override
        public void destroySurface(EGL10 egl, EGLDisplay display, EGLSurface surface) {
            egl.eglDestroySurface(display, surface);
        }

        private boolean supportsBt2020PqSurface(EGL10 egl, EGLDisplay display) {
            String extensions = egl.eglQueryString(display, EGL_EXTENSIONS);
            return extensions != null
                    && extensions.contains("EGL_KHR_gl_colorspace")
                    && extensions.contains("EGL_EXT_gl_colorspace_bt2020_pq");
        }
    }

    public interface VideoProcessor {
        void initialize(int glMajorVersion, int glMinorVersion, String extensions);

        void setSurfaceSize(int width, int height);

        void draw(int frameTexture,
                  long frameTimestampUs,
                  int frameWidth,
                  int frameHeight,
                  float[] transformMatrix);

        void release();
    }

    public interface SurfaceListener {
        void onInputSurfaceAvailable(SurfaceTexture surfaceTexture);

        void onInputSurfaceDestroyed();
    }
}
