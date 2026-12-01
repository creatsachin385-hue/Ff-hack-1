package com.skpro.panel.aim;

import android.content.Context;

import com.skpro.panel.esp.EspTarget;

import java.util.ArrayList;
import java.util.List;

/**
 * Abstract base for every aim tier.
 *
 * Target feed: the overlay service bridges ESP engine output into
 * onTargets(). This class owns target selection (nearest-to-crosshair or
 * largest inside the aim FOV), the shot rate limit and the panic killswitch.
 * Subclasses only implement the tier-specific tap injection.
 */
public abstract class AimEngine {

    public interface Listener {
        void onAimStateChanged(boolean running, String statusLine);
        void onAimResult(AimResult result);
    }

    /** Global panic killswitch — any UI surface can flip it, checked every tick. */
    public static volatile boolean PANIC_TRIGGERED = false;

    public static void triggerPanic() { PANIC_TRIGGERED = true; }
    public static void clearPanic()   { PANIC_TRIGGERED = false; }

    protected final Context appContext;
    protected final AimConfig config;

    private final Object targetLock = new Object();
    private final List<EspTarget> latestTargets = new ArrayList<>();
    private long latestTargetsAtMs = 0L;

    private volatile Listener listener;
    private volatile Thread worker;
    private volatile boolean running = false;
    private volatile boolean wantRun = false;

    private volatile String lastStatusLine = "AIM: IDLE";
    private long lastFireMs = 0L;
    private long lastNonFirePublishMs = 0L;
    private int firedCount = 0;

    protected AimEngine(Context ctx, AimConfig cfg) {
        this.appContext = ctx.getApplicationContext();
        this.config = cfg;
    }

    public abstract String getName();
    public abstract String getSourceTag();

    /** Tier-specific tap injection. Return true when the tap was dispatched. */
    protected abstract boolean injectTap(int x, int y, int durationMs);

    /** One-line health text for the backing mechanism (service/shell/root). */
    protected abstract String healthLine();

    /** Override when the tier needs a live backing service/shell to inject. */
    protected boolean isBackingAlive() { return true; }

    public final void setListener(Listener l) { listener = l; }

    public final synchronized void start() {
        if (running) return;
        wantRun = true;
        firedCount = 0;
        running = true;
        worker = new Thread(new Runnable() {
            @Override public void run() { loop(); }
        }, "aim-" + getSourceTag());
        worker.setPriority(Thread.MAX_PRIORITY - 1);
        worker.start();
        publishState(true, "AIM: " + getName() + " — " + healthLine());
    }

    public final synchronized void stop() {
        wantRun = false;
        running = false;
        Thread t = worker;
        worker = null;
        if (t != null) t.interrupt();
        publishState(false, "AIM: STOPPED");
    }

    public final boolean isRunning() { return running; }

    /** Target intake — overlay service pipes ESP output here. */
    public final void onTargets(List<EspTarget> targets) {
        synchronized (targetLock) {
            latestTargets.clear();
            if (targets != null) latestTargets.addAll(targets);
            latestTargetsAtMs = System.currentTimeMillis();
        }
    }

    public final String statusLine() { return lastStatusLine; }

    public final int getFiredCount() { return firedCount; }

    private void loop() {
        while (wantRun) {
            try {
                Thread.sleep(50L);
            } catch (InterruptedException e) {
                break;
            }
            cycle();
        }
    }

    private void cycle() {
        if (PANIC_TRIGGERED && config.panicKillEnabled) {
            publishQuiet("AIM: PANIC KILL — gestures blocked");
            return;
        }
        if (!config.enabled) {
            publishQuiet("AIM: waiting — switch OFF");
            return;
        }
        if (!isBackingAlive()) {
            publishNonFire(AimResult.noService(getSourceTag(), healthLine()));
            return;
        }

        long now = System.currentTimeMillis();
        EspTarget t = pickTarget();
        if (t == null) {
            publishNonFire(AimResult.none(getSourceTag()));
            return;
        }

        int cx = screenW() / 2;
        int cy = screenH() / 2;
        int px = t.x + t.width / 2;
        int py = config.headshotPriority
                ? (t.y + Math.round(t.height * config.headBandFraction))
                : (t.y + t.height / 2);

        double dx = px - cx;
        double dy = py - cy;
        if (Math.sqrt(dx * dx + dy * dy) > config.aimFovPx) {
            publishNonFire(AimResult.outOfFov(getSourceTag()));
            return;
        }

        long sinceFire = now - lastFireMs;
        if (sinceFire < config.shotIntervalMs) {
            publishNonFire(AimResult.limited(getSourceTag(),
                    (int) (config.shotIntervalMs - sinceFire)));
            return;
        }

        boolean head = config.headshotPriority;
        boolean ok;
        try {
            ok = injectTap(px, py, config.gestureDurationMs);
        } catch (Throwable th) {
            publishNonFire(AimResult.error(getSourceTag(),
                    "inject: " + th.getClass().getSimpleName()));
            return;
        }
        lastFireMs = System.currentTimeMillis();
        if (ok) {
            firedCount++;
            publishResult(AimResult.fired(getSourceTag(), px, py, head));
        } else {
            publishNonFire(AimResult.error(getSourceTag(), "gesture rejected"));
        }
    }

    /** Nearest-to-crosshair or largest, preferring MEMORY-sourced boxes. */
    private EspTarget pickTarget() {
        List<EspTarget> snapshot;
        synchronized (targetLock) {
            if (latestTargets.isEmpty()) return null;
            if (System.currentTimeMillis() - latestTargetsAtMs > 1500L) return null;
            snapshot = new ArrayList<>(latestTargets);
        }
        EspTarget best = null;
        double bestScore = Double.MAX_VALUE;
        int cx = screenW() / 2;
        int cy = screenH() / 2;
        for (EspTarget t : snapshot) {
            int px = t.x + t.width / 2;
            int py = t.y + t.height / 2;
            double dx = px - cx;
            double dy = py - cy;
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > config.aimFovPx) continue;
            double score;
            if (config.targetMode == AimConfig.MODE_LARGEST_TARGET) {
                score = -((double) t.width * (double) t.height);
            } else {
                score = dist;
            }
            if (t.source == EspTarget.SOURCE_MEMORY) score -= 1.0d;
            if (score < bestScore) { bestScore = score; best = t; }
        }
        return best;
    }

    private int screenW() {
        return appContext.getResources().getDisplayMetrics().widthPixels;
    }

    private int screenH() {
        return appContext.getResources().getDisplayMetrics().heightPixels;
    }

    protected void publishState(boolean runningNow, String line) {
        lastStatusLine = line;
        Listener l = listener;
        if (l != null) l.onAimStateChanged(runningNow, line);
    }

    /** Quiet status refresh — throttled, no listener spam. */
    private void publishQuiet(String line) {
        long now = System.currentTimeMillis();
        if (now - lastNonFirePublishMs >= 1000L) {
            lastNonFirePublishMs = now;
            lastStatusLine = line;
        }
    }

    /** Non-fired outcomes go out at most once per second to avoid UI spam. */
    private void publishNonFire(AimResult r) {
        long now = System.currentTimeMillis();
        if (now - lastNonFirePublishMs >= 1000L) {
            lastNonFirePublishMs = now;
            lastStatusLine = "AIM: " + r.summary();
            Listener l = listener;
            if (l != null) l.onAimResult(r);
        }
    }

    private void publishResult(AimResult r) {
        lastStatusLine = "AIM: " + r.summary() + "  (" + firedCount + " fired)";
        Listener l = listener;
        if (l != null) l.onAimResult(r);
    }
          }
