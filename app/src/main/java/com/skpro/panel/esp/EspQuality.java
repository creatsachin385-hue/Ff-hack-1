package com.skpro.panel.esp;

import android.os.SystemClock;

/**
 * Honest per-engine quality metrics: measured detection rate, frame
 * counts, last target count, last error. Nothing here is estimated or
 * faked — every number comes from an actual recorded event. The summary
 * string is shown next to the engine badge so the user always sees what
 * the engine is really doing.
 */
public final class EspQuality {

    private static final int RATE_WINDOW_MS = 3000;

    private final Object lock = new Object();

    private long windowStartMs = 0;
    private int windowFrames = 0;
    private float measuredHz = 0f;

    private long totalFrames = 0;
    private long totalTargets = 0;
    private int lastTargetCount = 0;
    private long lastFrameAtMs = 0;

    private String lastError = null;
    private long lastErrorAtMs = 0;

    public void recordFrame(int targetCount) {
        final long now = SystemClock.elapsedRealtime();
        synchronized (lock) {
            totalFrames++;
            totalTargets += targetCount;
            lastTargetCount = targetCount;
            lastFrameAtMs = now;

            if (windowStartMs == 0) {
                windowStartMs = now;
                windowFrames = 1;
                return;
            }
            long span = now - windowStartMs;
            windowFrames++;
            if (span >= RATE_WINDOW_MS) {
                measuredHz = windowFrames * 1000f / span;
                windowStartMs = now;
                windowFrames = 0;
            }
        }
    }

    public void recordError(String message) {
        synchronized (lock) {
            lastError = message;
            lastErrorAtMs = SystemClock.elapsedRealtime();
        }
    }

    public float getMeasuredHz() {
        synchronized (lock) {
            return measuredHz;
        }
    }

    public int getLastTargetCount() {
        synchronized (lock) {
            return lastTargetCount;
        }
    }

    public long getTotalFrames() {
        synchronized (lock) {
            return totalFrames;
        }
    }

    public long getTotalTargets() {
        synchronized (lock) {
            return totalTargets;
        }
    }

    /** Milliseconds since the last frame, or -1 if none yet. */
    public long getMsSinceLastFrame() {
        synchronized (lock) {
            return lastFrameAtMs == 0 ? -1
                    : SystemClock.elapsedRealtime() - lastFrameAtMs;
        }
    }

    public String getLastError() {
        synchronized (lock) {
            return lastError;
        }
    }

    /** Compact honest summary, e.g. "12.5Hz t=3 f=187". */
    public String summary() {
        synchronized (lock) {
            return String.format("%.1fHz t=%d f=%d",
                    measuredHz, lastTargetCount, totalFrames);
        }
    }
}
