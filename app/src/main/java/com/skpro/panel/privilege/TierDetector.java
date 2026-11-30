package com.skpro.panel.privilege;

import com.skpro.panel.util.Logger;

public final class TierDetector {

    private static final String TAG = "TierDetector";
    private static final long CACHE_TTL_MS = 5000L;

    private static PrivilegeTier lastTier = PrivilegeTier.NONE;
    private static long lastDetectionMs = 0L;

    private TierDetector() {}

    public static PrivilegeTier detect() {
        return detect(false);
    }

    public static synchronized PrivilegeTier detect(boolean forceFresh) {
        long now = System.currentTimeMillis();
        if (!forceFresh && (now - lastDetectionMs) < CACHE_TTL_MS) {
            return lastTier;
        }

        PrivilegeTier tier;
        if (RootBridge.isRooted()) {
            tier = PrivilegeTier.ROOT;
        } else if (ShizukuBridge.isReady()) {
            tier = PrivilegeTier.SHIZUKU;
        } else {
            tier = PrivilegeTier.NONE;
        }

        lastTier = tier;
        lastDetectionMs = now;
        Logger.i(TAG, "detected tier = " + tier.label());
        return tier;
    }

    public static synchronized void reset() {
        lastDetectionMs = 0L;
        RootBridge.reset();
    }
          }
