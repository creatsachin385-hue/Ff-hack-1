package com.skpro.panel.esp;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns the MediaProjection capture pipeline: virtual display +
 * ImageReader at a capped ~720p working resolution. Incoming frames
 * are copied into a reusable RGBA byte buffer under lock and the image
 * is closed immediately, so the detector can poll the latest frame at
 * its own cadence without back-pressure against the compositor.
 *
 * Requires a user-approved projection (resultCode + data from the
 * consent dialog in an Activity). If the user revokes projection from
 * the status bar, onError fires and the holder marks itself dead —
 * the owning engine must then stop honestly.
 */
public final class ScreenCaptureHolder {

    public interface ErrorListener {
        void onCaptureError(String message);
    }

    public static final int TARGET_WIDTH = 720;

    private final Object frameLock = new Object();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread captureThread;
    private Handler captureHandler;

    private byte[] frameBytes = new byte[0];
    private int frameWidth = 0;
    private int frameHeight = 0;
    private long frameSeq = 0;

    private volatile ErrorListener errorListener;
    private volatile String lastError = null;

    public void setErrorListener(ErrorListener l) {
        errorListener = l;
    }

        public String getLastError() {
        return lastError;
    }

    /** Current captured frame width in pixels (0 = none yet). */
    public int getWidthPx() {
        synchronized (frameLock) {
            return frameWidth;
        }
    }

    /** Current captured frame height in pixels (0 = none yet). */
    public int getHeightPx() {
        synchronized (frameLock) {
            return frameHeight;
        }
    }

    /** True while projection + reader are alive. */
    public boolean isRunning() {
        return running.get();
    }

    /**
     * Starts capture. resultCode/data come from
     * MediaProjectionManager.createScreenCaptureIntent() consent flow.
     * Returns false (and records the reason) when it cannot start.
     */
    public boolean start(Context ctx, int resultCode, Intent data) {
        if (running.get()) return true;
        try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) ctx.getSystemService(
                            Context.MEDIA_PROJECTION_SERVICE);
            if (mpm == null) {
                lastError = "no MediaProjectionManager";
                return false;
            }
            projection = mpm.getMediaProjection(resultCode, data);
            if (projection == null) {
                lastError = "consent denied";
                return false;
            }

            DisplayMetrics dm = realMetrics(ctx);
            int width = dm.widthPixels;
            int height = dm.heightPixels;
            if (width <= 0 || height <= 0) {
                lastError = "bad display metrics";
                release();
                return false;
            }
            // Cap the long edge scale to TARGET_WIDTH, keep aspect.
            if (width > height) {
                height = Math.round(height * (TARGET_WIDTH / (float) width));
                width = TARGET_WIDTH;
            } else {
                width = Math.round(width * (TARGET_WIDTH / (float) height));
                height = TARGET_WIDTH;
            }
            width = Math.max(2, width) & ~1; // even dimensions
            height = Math.max(2, height) & ~1;

            captureThread = new HandlerThread("skpro-capture");
            captureThread.start();
            captureHandler = new Handler(captureThread.getLooper());

            imageReader = ImageReader.newInstance(
                    width, height, PixelFormat.RGBA_8888, 2);
            imageReader.setOnImageAvailableListener(
                    new ImageReader.OnImageAvailableListener() {
                        @Override
                        public void onImageAvailable(ImageReader reader) {
                            drainLatest(reader);
                        }
                    }, captureHandler);

            projection.registerCallback(
                    new MediaProjection.Callback() {
                        @Override
                        public void onStop() {
                            notifyError("projection revoked by user");
                        }
                    }, captureHandler);

            virtualDisplay = projection.createVirtualDisplay(
                    "skpro-esp",
                    width, height, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, captureHandler);

            frameWidth = width;
            frameHeight = height;
            running.set(true);
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName()
                    + (t.getMessage() != null ? (": " + t.getMessage()) : "");
            release();
            return false;
        }
    }

    /** Snapshot of the latest frame. Returns null when none yet. */
    public Frame getLatestFrame() {
        synchronized (frameLock) {
            if (frameBytes.length == 0 || frameWidth <= 0) return null;
            byte[] copy = new byte[frameBytes.length];
            System.arraycopy(frameBytes, 0, copy, 0, frameBytes.length);
            return new Frame(copy, frameWidth, frameHeight, frameSeq);
        }
    }

    public static final class Frame {
        public final byte[] rgba;
        public final int width;
        public final int height;
        public final long seq;

        Frame(byte[] rgba, int width, int height, long seq) {
            this.rgba = rgba;
            this.width = width;
            this.height = height;
            this.seq = seq;
        }
    }

    public void stop() {
        running.set(false);
        release();
    }

    private void release() {
        if (virtualDisplay != null) {
            try { virtualDisplay.release(); } catch (Throwable ignored) { }
            virtualDisplay = null;
        }
        if (imageReader != null) {
            try { imageReader.close(); } catch (Throwable ignored) { }
            imageReader = null;
        }
        if (projection != null) {
            try { projection.stop(); } catch (Throwable ignored) { }
            projection = null;
        }
        if (captureThread != null) {
            try { captureThread.quitSafely(); } catch (Throwable ignored) { }
            captureThread = null;
            captureHandler = null;
        }
        synchronized (frameLock) {
            frameBytes = new byte[0];
            frameWidth = 0;
            frameHeight = 0;
        }
    }

    /** Copies the newest image into the frame buffer, closes all others. */
    private void drainLatest(ImageReader reader) {
        Image image = null;
        try {
            while ((image = reader.acquireLatestImage()) != null) {
                copyImage(image);
                image.close();
                image = null;
            }
        } catch (Throwable t) {
            if (image != null) {
                try { image.close(); } catch (Throwable ignored) { }
            }
            notifyError("reader: " + t.getClass().getSimpleName());
        }
    }

    private void copyImage(Image image) {
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        int w = image.getWidth();
        int h = image.getHeight();

        byte[] out;
        synchronized (frameLock) {
            if (frameBytes.length != rowStride * h) {
                frameBytes = new byte[rowStride * h];
            }
            out = frameBytes;
        }
        if (rowStride == w * pixelStride) {
            buf.position(0);
            buf.limit(w * pixelStride * h);
            buf.get(out, 0, w * pixelStride * h);
        } else {
            // Row padding present: copy row by row.
            buf.position(0);
            for (int row = 0; row < h; row++) {
                buf.position(row * rowStride);
                buf.get(out, row * w * pixelStride, w * pixelStride);
            }
        }
        synchronized (frameLock) {
            frameWidth = w;
            frameHeight = h;
            frameSeq++;
        }
    }

    private static DisplayMetrics realMetrics(Context ctx) {
        WindowManager wm = (WindowManager)
                ctx.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
        }
        if (dm.widthPixels <= 0) {
            dm.widthPixels = 720;
            dm.heightPixels = 1600;
            dm.densityDpi = 320;
        }
        return dm;
    }

    private void notifyError(String msg) {
        lastError = msg;
        ErrorListener l = errorListener;
        if (l != null) {
            try { l.onCaptureError(msg); } catch (Throwable ignored) { }
        }
    }
        }
