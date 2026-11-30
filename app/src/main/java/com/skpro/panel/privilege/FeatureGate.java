package com.skpro.panel.privilege;

public final class FeatureGate {

    public enum Feature {
        CROSSHAIR,
        FOV_CIRCLE,
        AIM_TRAINER,
        PERFORMANCE_HUD,
        FIREBASE_LOGIN,
        OVERLAY_AUTO_GRANT,
        BATTERY_WHITELIST,
        ACCESSIBILITY_AUTO_ENABLE,
        SCREEN_ESP,
        ACCESSIBILITY_AIMAIM,
        SHIZUKU_MEMORY_ESP,
        ROOT_MEMORY_ESP,
        OFFSCREEN_ESP,
        WORLD_SPACE_DATA,
        NATIVE_AIMAIM
    }

    private FeatureGate() {}

    public static boolean isEnabled(PrivilegeTier tier, Feature feature) {
        if (tier == null) {
            return false;
        }
        switch (feature) {
            case CROSSHAIR:
            case FOV_CIRCLE:
            case AIM_TRAINER:
            case PERFORMANCE_HUD:
            case FIREBASE_LOGIN:
            case SCREEN_ESP:
            case ACCESSIBILITY_AIMAIM:
                return true;

            case OVERLAY_AUTO_GRANT:
            case BATTERY_WHITELIST:
            case ACCESSIBILITY_AUTO_ENABLE:
            case SHIZUKU_MEMORY_ESP:
                return tier.atLeast(PrivilegeTier.SHIZUKU);

            case ROOT_MEMORY_ESP:
            case OFFSCREEN_ESP:
            case WORLD_SPACE_DATA:
            case NATIVE_AIMAIM:
                return tier.atLeast(PrivilegeTier.ROOT);

            default:
                return false;
        }
    }

    public static String unlockHint(Feature f) {
        switch (f) {
            case OVERLAY_AUTO_GRANT:
            case BATTERY_WHITELIST:
            case ACCESSIBILITY_AUTO_ENABLE:
            case SHIZUKU_MEMORY_ESP:
                return "Requires Shizuku";
            case ROOT_MEMORY_ESP:
            case OFFSCREEN_ESP:
            case WORLD_SPACE_DATA:
            case NATIVE_AIMAIM:
                return "Requires root";
            default:
                return "";
        }
    }
}
