package com.skpro.panel.esp;

import android.content.Context;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Abstract base for every ESP engine (screen-read, Shizuku memory,
 * root memory). Owns the honest state machine and the listener plumbing
 * so concrete engines only implement acquire/release + detection.
 *
 * Contract for concrete engines:
 *  - onStart(ctx, config) must acquire its resources and return false
 *    (with setState(FAILED, reason)) if it cannot run — it must never
 *    return true and then silently produce nothing.
 *  - Detection results are published ONLY via publishTargets().
 *  - The engine never invents targets; if detection finds nothing it
 *    publishes an empty list so the UI can show "0 targets" honestly.
 */
public abstract class EspEngine {

    public interface Listener {
        /** Called on the engine's worker thread. */
        void onTargets(EspEngine engine, List<EspTarget> targets);

        /** Called on the engine's worker thread on every state change. */
        void onStateChanged(EspEngine engine, EspState state, String reason);
    }

    private volatile EspState state = EspState.UNAVAILABLE;
    private volatile String stateReason = EspState.UNAVAILABLE.defaultReason;
    private volatile boolean started = false;

    protected final EspQuality quality = new EspQuality();
    private final CopyOnWriteArrayList<Listener> listeners =
            new CopyOnWriteArrayList<Listener>();

    /** Human-readable engine name, e.g. "SCREEN-READ" or "SHIZUKU-MEM". */
    public abstract String getName();

    /** EspTarget.SOURCE_SCREEN or EspTarget.SOURCE_MEMORY — honest tag. */
    public abstract String getSourceTag();

    /** Acquire resources. Return false on failure after setting FAILED. */
    protected abstract boolean onStart(Context ctx, EspConfig config);

    /** Release everything. Must be safe to call twice. */
    protected abstract void onStop();

    public final void addListener(Listener l) {
        if (l != null) listeners.add(l);
    }

    public final void removeListener(Listener l) {
        if (l != null) listeners.remove(l);
    }

    public final synchronized boolean start(Context ctx, EspConfig config) {
        if (started) return true;
        boolean ok = false;
        try {
            ok = onStart(ctx, config);
        } catch (Throwable t) {
            setState(EspState.FAILED,
                    t.getClass().getSimpleName()
                            + (t.getMessage() != null
                                ? (": " + t.getMessage()) : ""));
            return false;
        }
        started = ok;
        if (!ok && state != EspState.FAILED) {
            setState(EspState.FAILED, "start rejected");
        }
        return ok;
    }

    public final synchronized void stop() {
        if (!started) return;
        started = false;
        try {
            onStop();
        } catch (Throwable ignored) { }
        publishTargets(Collections.<EspTarget>emptyList());
        setState(EspState.UNAVAILABLE, "stopped");
    }

    public final boolean isStarted() {
        return started;
    }

    public final EspState getState() {
        return state;
    }

    public final String getStateReason() {
        return stateReason;
    }

    public final EspQuality getQuality() {
        return quality;
    }

    protected final void setState(EspState s, String reason) {
        state = s;
        stateReason = (reason == null || reason.length() == 0)
                ? s.defaultReason : reason;
        for (Listener l : listeners) {
            try {
                l.onStateChanged(this, state, stateReason);
            } catch (Throwable ignored) { }
        }
    }

    /**
     * The ONLY path for detection output. Updates quality metrics and
     * notifies listeners. Safe from any thread.
     */
    protected final void publishTargets(List<EspTarget> targets) {
        final List<EspTarget> safe =
                (targets == null) ? Collections.<EspTarget>emptyList() : targets;
        quality.recordFrame(safe.size());
        for (Listener l : listeners) {
            try {
                l.onTargets(this, safe);
            } catch (Throwable ignored) { }
        }
    }

    /** One-line honest status for badges and HUD, e.g. "SCREEN 15Hz t=2". */
    public final String statusLine() {
        return getName() + " " + quality.summary()
                + " [" + state.name() + "]";
    }
  }
