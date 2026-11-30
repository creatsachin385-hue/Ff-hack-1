package com.skpro.panel.esp;

import android.content.Context;

import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.TierDetector;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the honest engine candidate chain for the current privilege
 * tier. Preference order:
 *  - ROOT:    RootEspEngine, then ScreenEspEngine
 *  - SHIZUKU: ShizukuEspEngine, then ScreenEspEngine (memory read can
 *             fail with EPERM/EACCES at any time — the screen engine is
 *             the real fallback, and the UI badge flips to SCREEN)
 *  - NONE:    ScreenEspEngine only
 *
 * startBest() walks the chain and returns the first engine that
 * actually starts; if none starts it returns null and the caller shows
 * UNAVAILABLE — it never pretends an engine is running.
 */
public final class EspEngineFactory {

    private EspEngineFactory() { }

    public static List<EspEngine> createChain(Context ctx) {
        List<EspEngine> chain = new ArrayList<EspEngine>();
        PrivilegeTier t = TierDetector.detect(false);
        if (t == null) t = PrivilegeTier.NONE;

        switch (t) {
            case ROOT:
                chain.add(new com.skpro.panel.esp.RootEspEngine());
                chain.add(new com.skpro.panel.esp.ScreenEspEngine());
                break;
            case SHIZUKU:
                chain.add(new com.skpro.panel.esp.ShizukuEspEngine());
                chain.add(new com.skpro.panel.esp.ScreenEspEngine());
                break;
            default:
                chain.add(new com.skpro.panel.esp.ScreenEspEngine());
                break;
        }
        return chain;
    }

    /**
     * Tries every engine in tier order; returns the first one that
     * actually started, or null when none could. The returned engine's
     * getName()/getSourceTag() drive the honest badge.
     */
    public static EspEngine startBest(Context ctx, EspConfig config,
                                      EspEngine.Listener listener) {
        for (EspEngine e : createChain(ctx)) {
            e.addListener(listener);
            if (e.start(ctx, config)) {
                return e;
            }
            e.removeListener(listener);
            e.stop();
        }
        return null;
    }
                          }
