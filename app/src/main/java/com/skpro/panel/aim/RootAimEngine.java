package com.skpro.panel.aim;

import android.content.Context;

import java.io.DataOutputStream;
import java.util.concurrent.TimeUnit;

/**
 * ROOT-tier aim engine: injects taps through a su shell with the platform
 * `input swipe X Y X Y DUR` command (press-hold for gestureDurationMs).
 *
 * Honest scope: finger mover, not a memory aimbot — real coordinate-based
 * aiming arrives with the Chunk 6 native bridge.
 */
public class RootAimEngine extends AimEngine {

    private static final long PROBE_TTL_MS = 5000L;

    private volatile String lastError = null;
    private volatile long lastProbeAtMs = 0L;
    private volatile boolean lastProbeOk = false;

    public RootAimEngine(Context ctx, AimConfig cfg) {
        super(ctx, cfg);
    }

    @Override
    public String getName() {
        return "ROOT SHELL TAP";
    }

    @Override
    public String getSourceTag() {
        return "AIM-ROOT";
    }

    @Override
    protected String healthLine() {
        boolean ok = isBackingAlive();
        if (!ok) {
            return lastError == null ? "no root (su failed)"
                    : "root error: " + lastError;
        }
        return lastError == null ? "su ready" : "su ready (last: " + lastError + ")";
    }

    @Override
    protected boolean isBackingAlive() {
        long now = System.currentTimeMillis();
        if (now - lastProbeAtMs < PROBE_TTL_MS) return lastProbeOk;
        lastProbeOk = execSu("id -u", 3000L);
        lastProbeAtMs = System.currentTimeMillis();
        return lastProbeOk;
    }

    @Override
    protected boolean injectTap(int x, int y, int durationMs) {
        String cmd = "input swipe " + x + " " + y + " " + x + " " + y + " "
                + Math.max(20, durationMs);
        return execSu(cmd, 2500L);
    }

    /** One-shot su command with a hard timeout and a watchdog kill. */
    private boolean execSu(String cmd, long timeoutMs) {
        try {
            Process p = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(p.getOutputStream());
            os.writeBytes(cmd);
            os.writeBytes("\nexit\n");
            os.flush();
            boolean done = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!done) {
                p.destroyForcibly();
                lastError = "timeout";
                return false;
            }
            int code = p.exitValue();
            if (code != 0) {
                lastError = "exit " + code;
                return false;
            }
            lastError = null;
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
            return false;
        }
    }
}
