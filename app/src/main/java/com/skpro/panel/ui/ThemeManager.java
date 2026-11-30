package com.skpro.panel.ui;

import android.content.Context;

import com.skpro.panel.privilege.PrivilegeTier;

/**
 * Central color + density helpers for the SK PRO PANEL cyberpunk theme.
 * Matte black base, crimson accent, cyan tech highlight. Every overlay
 * surface and custom view pulls from here so the palette stays
 * consistent across the whole app.
 */
public final class ThemeManager {

    // Core palette
    public static final int BG_MATTE       = 0xFF0A0A0A;
    public static final int GLASS_PANEL    = 0xD9141414; // ~85% black glass
    public static final int GLASS_STROKE   = 0x33FFFFFF;
    public static final int CRIMSON        = 0xFFDC143C;
    public static final int CYAN           = 0xFF00E5FF;
    public static final int TEXT_PRIMARY   = 0xFFF5F5F5;
    public static final int TEXT_SECONDARY = 0xFF9E9E9E;
    public static final int OK_GREEN       = 0xFF2ECC71;

    // Tier accents
    public static final int TIER_NONE      = 0xFF9E9E9E;
    public static final int TIER_SHIZUKU   = 0xFF00E5FF;
    public static final int TIER_ROOT      = 0xFFDC143C;

    private ThemeManager() { }

    public static int tierColor(String tierName) {
        if (tierName == null) return TIER_NONE;
        switch (tierName.toUpperCase()) {
            case "ROOT":    return TIER_ROOT;
            case "SHIZUKU": return TIER_SHIZUKU;
            default:        return TIER_NONE;
        }
    }

    public static int tierColor(PrivilegeTier tier) {
        return tierColor(tier == null ? null : tier.name());
    }

    /** Packs an 0-255 alpha onto an opaque color int. */
    public static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    public static float dp(Context ctx, float dp) {
        return dp * ctx.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context ctx, float dp) {
        return Math.round(dp(ctx, dp));
    }
                }
