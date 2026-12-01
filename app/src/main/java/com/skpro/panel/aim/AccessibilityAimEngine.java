package com.skpro.panel.aim;

import android.content.Context;

/**
 * NONE-tier aim engine: injects taps through the connected
 * SKAccessibilityService using GestureDescription strokes.
 *
 * Honest scope: this moves the FINGER, it cannot read game memory.
 * Targets always come from the ESP chain (screen capture on this tier).
 */
public class AccessibilityAimEngine extends AimEngine {

    public AccessibilityAimEngine(Context ctx, AimConfig cfg) {
        super(ctx, cfg);
    }

    @Override
    public String getName() {
        return "ACCESSIBILITY GESTURES";
    }

    @Override
    public String getSourceTag() {
        return "AIM-ACCESSIBILITY";
    }

    @Override
    protected String healthLine() {
        return SKAccessibilityService.isConnected()
                ? "service connected"
                : "service OFF — enable in Settings > Accessibility";
    }

    @Override
    protected boolean isBackingAlive() {
        return SKAccessibilityService.isConnected();
    }

    @Override
    protected boolean injectTap(int x, int y, int durationMs) {
        return SKAccessibilityService.dispatchTap(x, y, durationMs);
    }
}
