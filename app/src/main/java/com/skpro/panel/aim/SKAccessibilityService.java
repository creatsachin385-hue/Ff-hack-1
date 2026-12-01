package com.skpro.panel.aim;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * The real gesture injector. User enables it once under
 * Settings > Accessibility > SK PRO PANEL; while connected the aim stack
 * can dispatch synthetic taps.
 *
 * Honest scope: performs gestures only. Window content reading is disabled
 * in the service config — this service never watches the screen.
 */
public class SKAccessibilityService extends AccessibilityService {

    private static final String TAG = "SKAccessibility";

    private static volatile SKAccessibilityService instance = null;
    private static volatile Handler gestureHandler = null;
    private static volatile HandlerThread gestureThread = null;

    private static final AccessibilityService.GestureResultCallback RESULT_CB =
            new AccessibilityService.GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gesture) {
                    Log.d(TAG, "gesture completed");
                }

                @Override
                public void onCancelled(GestureDescription gesture) {
                    Log.w(TAG, "gesture cancelled by system");
                }
            };

    /** true while the user has the service switched ON in system settings. */
    public static boolean isConnected() {
        return instance != null;
    }

    /**
     * Inject one press-hold tap. Safe to call from any thread once the
     * service is connected. Zero-length strokes misbehave on some OEM
     * builds, so the stroke moves a single pixel.
     */
    public static boolean dispatchTap(int x, int y, int durationMs) {
        final SKAccessibilityService svc = instance;
        if (svc == null) return false;
        if (durationMs < 20) durationMs = 20;

        Path p = new Path();
        p.moveTo(x, y);
        p.lineTo(x + 1f, y);

        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0L, durationMs));

        try {
            return svc.dispatchGesture(b.build(), RESULT_CB, gestureHandler);
        } catch (Throwable t) {
            Log.w(TAG, "dispatchGesture failed: " + t.getClass().getSimpleName());
            return false;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        if (gestureThread != null) {
            gestureThread.quitSafely();
            gestureThread = null;
        }
        HandlerThread ht = new HandlerThread("sk-aim-gestures");
        ht.start();
        gestureThread = ht;
        gestureHandler = new Handler(ht.getLooper());
        Log.i(TAG, "connected — gesture injection available");
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        if (gestureThread != null) {
            gestureThread.quitSafely();
            gestureThread = null;
        }
        gestureHandler = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // intentionally empty — this service only performs gestures
    }

    @Override
    public void onInterrupt() {
        // nothing to interrupt — no event stream in use
    }
                 }
