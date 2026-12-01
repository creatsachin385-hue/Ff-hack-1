package com.skpro.panel.esp;

import android.content.Context;
import android.content.Intent;

import java.util.List;

/**
 * Screen-read ESP engine: MediaProjection capture + pixel analysis.
 * Works on every privilege tier (NONE included) because it needs no
 * shell or root — only the user's one-time projection consent.
 *
 * Honest limits, enforced by design:
 *  - targets are boxed only where matching pixels actually appear in
 *    the captured frame (visible enemies only, never behind walls)
 *  - every target carries SOURCE_SCREEN and the renderer prints it
 *  - no capture consent => FAILED with a clear reason, never a fake run
 */
public final class ScreenEspEngine extends EspEngine {

    private ScreenCaptureHolder holder;
    private ScreenEspDetector detector;
    private EspConfig config;
    private Thread worker;
    private volatile boolean loopRunning = false;

    private Integer consentCode = null;
    private Intent consentData = null;

    public static final String NAME = "SCREEN-READ";

    /** Must be called before start() with the consent dialog result. */
    public void setConsent(int resultCode, Intent data) {
        consentCode = resultCode;
        consentData = data;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getSourceTag() {
        return EspTarget.SOURCE_SCREEN;
    }

    /** Captured frame width in px — renderer uses it for scaling. */
    public int getFrameWidth() {
        return holder == null ? 0 : holder.getWidthPx();
    }

    /** Captured frame height in px — renderer uses it for scaling. */
    public int getFrameHeight() {
        return holder == null ? 0 : holder.getHeightPx();
    }

    @Override
    protected boolean onStart(final Context ctx, final EspConfig cfg) {
        if (consentCode == null || consentData == null) {
            setState(EspState.FAILED,
                    "screen capture consent missing — allow it in the app");
            return false;
        }
        config = cfg;
        detector = new ScreenEspDetector();

        holder = new ScreenCaptureHolder();
        holder.setErrorListener(new ScreenCaptureHolder.ErrorListener() {
            @Override
            public void onCaptureError(String message) {
                quality.recordError(message);
                loopRunning = false;
                setState(EspState.FAILED, "capture: " + message);
            }
        });

        setState(EspState.SCANNING, "starting capture…");
        if (!holder.start(ctx, consentCode, consentData)) {
            setState(EspState.FAILED,
                    "capture start failed: "
                            + (holder.getLastError() != null
                                ? holder.getLastError() : "unknown"));
            return false;
        }

        final int hz = Math.max(1, Math.min(30, config.detectionHz));
        final long intervalMs = 1000L / hz;

        loopRunning = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                boolean firstFrameSeen = false;
                while (loopRunning) {
                    try {
                        Thread.sleep(intervalMs);
                    } catch (InterruptedException e) {
                        break;
                    }
                    final ScreenCaptureHolder.Frame frame =
                            holder.getLatestFrame();
                    if (frame == null) continue;

                    List<EspTarget> targets =
                            detector.detect(frame, config);
                    publishTargets(targets);

                    if (!firstFrameSeen) {
                        firstFrameSeen = true;
                        setState(EspState.READY,
                                "screen read live at ~" + hz + "Hz");
                    }
                }
            }
        }, "skpro-screen-esp");
        worker.start();
        return true;
    }

    @Override
    protected void onStop() {
        loopRunning = false;
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        if (holder != null) {
            holder.stop();
            holder = null;
        }
        detector = null;
        config = null;
    }
    }
