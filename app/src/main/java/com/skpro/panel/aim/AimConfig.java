package com.skpro.panel.aim;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Configuration holder for the aim stack.
 *
 * Engines read these volatile fields directly from worker threads while the
 * UI thread writes them (volatile guarantees cross-thread visibility).
 * Persisted in its own prefs file so the aim stack is fully self-contained
 * and never depends on PrefsKeys.
 */
public class AimConfig {

    /** Pick the target closest to the crosshair (screen centre). */
    public static final int MODE_NEAREST_CROSSHAIR = 0;
    /** Pick the biggest detected target on screen. */
    public static final int MODE_LARGEST_TARGET = 1;

    private static final String PREF_FILE = "skpro_aim";

    private static final String K_ENABLED = "aim_enabled";
    private static final String K_HEADSHOT = "aim_headshot";
    private static final String K_HEAD_BAND = "aim_head_band";
    private static final String K_FOV = "aim_fov_px";
    private static final String K_INTERVAL = "aim_interval_ms";
    private static final String K_GESTURE = "aim_gesture_ms";
    private static final String K_MODE = "aim_target_mode";
    private static final String K_PANIC = "aim_panic_kill";

    /** Master switch. Engines must never fire a gesture while false. */
    public volatile boolean enabled = false;

    /** true = aim point is the centre of the head band (top fraction of the box). */
    public volatile boolean headshotPriority = true;

    /** Head band height as a fraction of the target box height. */
    public volatile float headBandFraction = 0.15f;

    /**
     * Aim FOV in screen pixels: targets farther than this from the crosshair
     * (screen centre) are ignored. Independent of the cosmetic FOV circle
     * overlay radius stored in the main settings.
     */
    public volatile int aimFovPx = 260;

    /** Rate limit: minimum gap between two injected gestures. */
    public volatile int shotIntervalMs = 300;

    /** Duration of one injected tap stroke in milliseconds. */
    public volatile int gestureDurationMs = 55;

    /** Target selection strategy: MODE_NEAREST_CROSSHAIR or MODE_LARGEST_TARGET. */
    public volatile int targetMode = MODE_NEAREST_CROSSHAIR;

    /** When true the engine stops instantly on the panic killswitch. */
    public volatile boolean panicKillEnabled = true;

    /** Clamp every field into a safe range. Call after load or UI edits. */
    public void sanityClamp() {
        if (headBandFraction < 0.05f) headBandFraction = 0.05f;
        if (headBandFraction > 0.50f) headBandFraction = 0.50f;
        if (aimFovPx < 40) aimFovPx = 40;
        if (aimFovPx > 1500) aimFovPx = 1500;
        if (shotIntervalMs < 100) shotIntervalMs = 100;
        if (shotIntervalMs > 2000) shotIntervalMs = 2000;
        if (gestureDurationMs < 20) gestureDurationMs = 20;
        if (gestureDurationMs > 400) gestureDurationMs = 400;
        if (targetMode != MODE_LARGEST_TARGET) targetMode = MODE_NEAREST_CROSSHAIR;
    }

    /** Load a config snapshot from the dedicated aim prefs file. */
    public static AimConfig load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
        AimConfig c = new AimConfig();
        c.enabled = p.getBoolean(K_ENABLED, false);
        c.headshotPriority = p.getBoolean(K_HEADSHOT, true);
        c.headBandFraction = p.getFloat(K_HEAD_BAND, 0.15f);
        c.aimFovPx = p.getInt(K_FOV, 260);
        c.shotIntervalMs = p.getInt(K_INTERVAL, 300);
        c.gestureDurationMs = p.getInt(K_GESTURE, 55);
        c.targetMode = p.getInt(K_MODE, MODE_NEAREST_CROSSHAIR);
        c.panicKillEnabled = p.getBoolean(K_PANIC, true);
        c.sanityClamp();
        return c;
    }

    /** Persist this config into the dedicated aim prefs file. */
    public void save(Context ctx) {
        sanityClamp();
        SharedPreferences.Editor e =
                ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit();
        e.putBoolean(K_ENABLED, enabled);
        e.putBoolean(K_HEADSHOT, headshotPriority);
        e.putFloat(K_HEAD_BAND, headBandFraction);
        e.putInt(K_FOV, aimFovPx);
        e.putInt(K_INTERVAL, shotIntervalMs);
        e.putInt(K_GESTURE, gestureDurationMs);
        e.putInt(K_MODE, targetMode);
        e.putBoolean(K_PANIC, panicKillEnabled);
        e.apply();
    }
}
