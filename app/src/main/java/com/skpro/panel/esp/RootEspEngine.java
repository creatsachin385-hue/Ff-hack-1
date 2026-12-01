package com.skpro.panel.esp;

import android.content.Context;

import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.TierDetector;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Collections;

/**
 * Root-tier memory ESP engine, pre-native stage.
 *
 * What it does NOW (honest, no pretending):
 *  1. verifies ROOT tier freshly (detect(true) — no stale cache)
 *  2. verifies the game process exists (su -c pidof)
 *  3. canary-probes /proc/<pid>/maps through su — root uid normally
 *     passes SELinux for same-process mem access where shell uid fails
 *
 * When the probe passes, the engine reports DEGRADED with "native
 * bridge arrives in Chunk 6" — the real libil2cpp.so signature scan +
 * JNI reader ships there (cpp/il2cpp_bridge.cpp + memory/ package).
 * Until then it publishes zero targets and fakes nothing.
 *
 * su execution is self-contained here (Runtime.exec + watchdog) so this
 * file depends only on RootBridge.isRooted() + TierDetector, both
 * stable since Chunk 1.
 */
public final class RootEspEngine extends EspEngine {

    public static final String NAME = "ROOT-MEM";
    public static final String GAME_PKG = "com.dts.freefiremax";

    private static final long PROBE_TIMEOUT_MS = 4000L;
    private static final int MAX_OUT_BYTES = 65536;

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
        TierDetector.reset();
        PrivilegeTier t = TierDetector.detect(true);
        if (t == null || t != PrivilegeTier.ROOT) {
            setState(EspState.FAILED, "root not available");
            return false;
        }

        setState(EspState.SCANNING, "probing game process…");
        final String pidOut = runSu("pidof " + GAME_PKG, PROBE_TIMEOUT_MS);
        final String pid = firstToken(pidOut);
        if (pid.length() == 0) {
            quality.recordError("pidof failed: "
                    + (pidOut == null || pidOut.length() == 0
                        ? "no output" : pidOut.trim()));
            setState(EspState.FAILED,
                    "game process not found — open Free Fire Max first");
            return false;
        }

        setState(EspState.SCANNING, "probing memory access…");
        final String mapsHead = firstLine(
                runSu("head -n 1 /proc/" + pid + "/maps", PROBE_TIMEOUT_MS));
        final boolean readable =
                mapsHead != null && mapsHead.trim().length() > 0;

        if (!readable) {
            quality.recordError("maps probe: no output");
            setState(EspState.FAILED,
                    "root memory probe failed — kernel denied access");
            return false;
        }

        gamePid = pid;
        publishTargets(Collections.<EspTarget>emptyList());
        setState(EspState.DEGRADED,
                "root memory access verified (pid " + pid
                        + ") — native bridge arrives with Chunk 6");
        return true;
    }

    @Override
    protected void onStop() {
        gamePid = null;
    }

    public String getGamePid() {
        return gamePid;
    }

    // ------------------------------------------------------------------
    // Self-contained su execution
    // ------------------------------------------------------------------

    /** Runs one command through su; returns stdout ("", never null). */
    private static String 
