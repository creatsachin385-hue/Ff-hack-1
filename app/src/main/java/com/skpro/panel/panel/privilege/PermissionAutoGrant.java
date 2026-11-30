package com.skpro.panel.panel.privilege;

import android.content.Context;
import android.provider.Settings;

import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.ShizukuBridge;
import com.skpro.panel.privilege.TierDetector;

/**
 * Grants privileged permissions through the Shizuku shell so the user
 * never touches adb. Each grant runs the platform command and then
 * verifies real system state instead of trusting command output.
 * Every method is blocking — call from a background thread only.
 */
public final class PermissionAutoGrant {

    private PermissionAutoGrant() { }

    /** True when tier detection currently reports SHIZUKU or ROOT. */
    public static boolean canAutoGrant(Context ctx) {
        PrivilegeTier t = TierDetector.detect(false);
        return t != null && t.atLeast(PrivilegeTier.SHIZUKU);
    }

    /**
     * SYSTEM_ALERT_WINDOW via appops (pm grant rejects this permission).
     * Verified with the platform canDrawOverlays check.
     */
    public static boolean grantOverlay(Context ctx) {
        if (!ShizukuBridge.isReady()) return false;
        String pkg = ctx.getPackageName();
        ShizukuBridge.exec("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
        return Settings.canDrawOverlays(ctx);
    }

    /**
     * Battery optimization exemption via the deviceidle whitelist.
     * Best effort: no cheap public verifier exists for whitelist state,
     * so success is assumed once the shell command has run.
     */
    public static boolean batteryWhitelist(Context ctx) {
        if (!ShizukuBridge.isReady()) return false;
        String pkg = ctx.getPackageName();
        ShizukuBridge.exec("dumpsys deviceidle whitelist +" + pkg);
        return true;
    }

    /**
     * Enables an accessibility service without opening system settings.
     * Pass the flat component, e.g.
     * "com.skpro.panel/com.skpro.panel.aim.SKAccessibilityService".
     * Preserves any services the user already enabled, and verified by
     * reading secure settings back.
     */
    public static boolean accessibilityEnable(Context ctx, String flatComponent) {
        if (!ShizukuBridge.isReady()) return false;
        String cmd =
                "cur=$(settings get secure enabled_accessibility_services); "
                        + "[ \"$cur\" = \"null\" ] && cur=\"\"; "
                        + "settings put secure enabled_accessibility_services "
                        + "\"${cur:+$cur:}" + flatComponent + "\"; "
                        + "settings put secure accessibility_enabled 1";
        ShizukuBridge.exec(cmd);
        String now = Settings.Secure.getString(
                ctx.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return now != null && now.contains(flatComponent);
    }

    /** One-shot: overlay permission + battery whitelist. Overlay result wins. */
    public static boolean grantAll(Context ctx) {
        boolean overlay = grantOverlay(ctx);
        batteryWhitelist(ctx);
        return overlay;
    }
            }
