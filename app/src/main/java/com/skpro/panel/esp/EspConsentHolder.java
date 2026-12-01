package com.skpro.panel.esp;

import android.content.Intent;

/**
 * Process-wide transfer point for the MediaProjection consent result.
 * The consent dialog can only be shown from an Activity, but the screen
 * engine lives in OverlayService — so MainActivity stores the approved
 * result here, and the service picks it up when arming the engine.
 *
 * Android 14+ treats projection consent as single-use: once a
 * MediaProjection has been created from it, the holder is cleared and a
 * fresh consent is requested the next time the engine starts. Never
 * cache across engine restarts.
 */
public final class EspConsentHolder {

    private static volatile Integer resultCode = null;
    private static volatile Intent data = null;
    private static volatile long grantedAtMs = 0L;

    private EspConsentHolder() { }

    public static void put(int code, Intent intent) {
        resultCode = code;
        data = intent;
        grantedAtMs = System.currentTimeMillis();
    }

    public static boolean hasConsent() {
        return resultCode != null && data != null;
    }

    public static Integer getCode() {
        return resultCode;
    }

    public static Intent getData() {
        return data;
    }

    public static long getGrantedAtMs() {
        return grantedAtMs;
    }

    /** Called right after the consent has been consumed successfully. */
    public static void clear() {
        resultCode = null;
        data = null;
        grantedAtMs = 0L;
    }
  }
