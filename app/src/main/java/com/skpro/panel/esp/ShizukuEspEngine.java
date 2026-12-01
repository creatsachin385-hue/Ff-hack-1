package com.skpro.panel.esp;

import android.content.Context;

import com.skpro.panel.privilege.ShellResult;

import java.util.Collections;

/**
 * Shizuku-tier memory ESP engine, pre-shell-module stage.
 *
 * What it does NOW (honest, no pretending):
 *  1. verifies the Shizuku binder + granted permission
 *  2. verifies the game process exists (pidof)
 *  3. canary-probes /proc/<pid>/maps through the shell — this is the
 *     same permission gate the real memory reader hits; shell uid is
 *     usually DENIED by SELinux for another app's mem/maps, and when
 *     it is, this engine FAILEDs with that exact reason so the factory
 *     chain falls through to the screen engine and the badge flips.
 *
 * When the probe passes (kernel allows shell-domain access), the engine
 * reports DEGRADED with "parser arrives with shell module" — real
 * /proc/mem parsing ships in Chunk 6 via assets/sk_shell.dex +
 * app_process. Until then it publishes zero targets and fakes nothing.
 */
public final class ShizukuEspEngine extends EspEngine {

    public static final String NAME = "SHIZUKU-MEM";
    public static final String GAME_PKG = "com.dts.freefiremax";

    private static final long PROBE_TIMEOUT_MS = 4000L;

    private volatile String gamePid = null;

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getSourceTag() {
        return EspTarget.SOURCE_MEMORY;
    }

    @Override
    protected boolean onStart(Context ctx, EspConfig config) {
        if (!ShizukuShellRunner.isAvailable()) {
            setState(EspState.FAILED,
                    "Shizuku not connected or permission not granted");
            return false;
        }

        setState(EspState.SCANNING, "probing game process…");
        final ShellResult pidRes = ShizukuShellRunner.run(
                "pidof " + GAME_PKG, PROBE_TIMEOUT_MS);
        final String pid = ShizukuShellRunner.firstToken(pidRes);
        if (pid.length() == 0) {
            quality.recordError("pidof failed: "
                    + (pidRes != null ? pidRes.stderr : "no result"));
            setState(EspState.FAILED,
                    "game process not found — open Free Fire Max first");
            return false;
        }

        setState(EspState.SCANNING, "probing memory access…");
        final ShellResult mapsRes = ShizukuShellRunner.run(
                "head -c 4 /proc/" + pid + "/maps 2>/dev/null"
                        + " || cat /proc/" + pid + "/maps 2>&1 | head -n 1",
                PROBE_TIMEOUT_MS);
        final boolean readable =
                mapsRes != null && mapsRes.ok()
                        && mapsRes.stdout != null
                        && mapsRes.stdout.trim().length() > 0;

        if (!readable) {
            final String err = mapsRes != null ? mapsRes.stderr : "";
            final boolean denied =
                    err != null && (err.contains("Permission")
                            || err.contains("denied"));
            quality.recordError("maps probe: " + err);
            setState(EspState.FAILED,
                    denied
                            ? "kernel denied memory access (shell uid) — "
                                    + "falling back to screen ESP"
                            : "memory probe failed: "
                                    + (err.length() > 0 ? err : "no output"));
            return false;
        }

        gamePid = pid;
        publishTargets(Collections.<EspTarget>emptyList());
        setState(EspState.DEGRADED,
                "memory access verified (pid " + pid
                        + ") — parser arrives with shell module");
        return true;
    }

    @Override
    protected void onStop() {
        gamePid = null;
    }

    public String getGamePid() {
        return gamePid;
    }
        }
