package com.skpro.panel.aim;

import android.content.Context;
import android.content.pm.PackageManager;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/**
 * SHIZUKU-tier aim engine: injects taps through the Shizuku shell process
 * (uid 2000) using the platform `input swipe X Y X Y DUR` command, which
 * behaves as a press-hold for gestureDurationMs.
 *
 * Honest scope: same finger-mover as the accessibility tier — it does not
 * read game memory. Coordinate-based memory aiming arrives in Chunk 6.
 */
public class ShizukuAimEngine extends AimEngine {

    private volatile String lastError = null;

    public ShizukuAimEngine(Context ctx, AimConfig cfg) {
        super(ctx, cfg);
    }

    @Override
    public String getName() {
        return "SHIZUKU SHELL TAP";
    }

    @Override
    public String getSourceTag() {
        return "AIM-SHIZUKU";
    }

    @Override
    protected String healthLine() {
        try {
            if (!Shizuku.pingBinder()) return "Shizuku not running";
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return "Shizuku permission missing";
            }
        } catch (Throwable t) {
            return "Shizuku error: " + t.getClass().getSimpleName();
        }
        return lastError == null ? "shell ready (uid 2000)"
                : "shell error: " + lastError;
    }

    @Override
    protected boolean isBackingAlive() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    protected boolean injectTap(int x, int y, int durationMs) {
        String cmd = "input swipe " + x + " " + y + " " + x + " " + y + " "
                + Math.max(20, durationMs);
        try {
            Process p = newRemoteProcess(new String[]{"sh", "-c", cmd});
            boolean done = p.waitFor(2500L, TimeUnit.MILLISECONDS);
            if (!done) {
                p.destroyForcibly();
                lastError = "timeout";
                return false;
            }
            if (p.exitValue() != 0) {
                lastError = "exit " + p.exitValue();
                return false;
            }
            lastError = null;
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
            return false;
        }
    }

    /**
     * Shizuku.newProcess is a hidden API — reflect it, same trick as the
     * Chunk 1 shell runner.
     */
    private static Process newRemoteProcess(String[] cmd) throws Exception {
        Class<?> c = Class.forName("rikka.shizuku.Shizuku");
        java.lang.reflect.Method m = c.getDeclaredMethod("newProcess",
                String[].class, Map.class, String.class);
        m.setAccessible(true);
        return (Process) m.invoke(null, cmd, null, null);
    }
          }
