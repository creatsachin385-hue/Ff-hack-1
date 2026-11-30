package com.skpro.panel;

import android.app.Application;

import com.skpro.panel.prefs.SettingsRepository;
import com.skpro.panel.privilege.TierDetector;
import com.skpro.panel.util.CrashReporter;

import rikka.shizuku.Shizuku;

/**
 * Application entry point. Installs the crash recorder, warms the
 * settings singleton and registers the Shizuku binder listener so
 * ShizukuBridge can actually see the binder — without this listener
 * pingBinder() stays false and the tier never rises above BASIC.
 *
 * Only OnBinderReceivedListener is registered: in Shizuku API 13.x
 * that interface declares onBinderReceived() alone. Binder death needs
 * no special handling — TierDetector's short cache self-heals on the
 * next detect() call.
 */
public final class SkProApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        CrashReporter.install(this);
        SettingsRepository.get(this);

        Shizuku.addBinderReceivedListenerSticky(
                new Shizuku.OnBinderReceivedListener() {
                    @Override
                    public void onBinderReceived() {
                        // Binder arrived (or was already there): clear
                        // the tier cache so the next detect() sees it.
                        TierDetector.reset();
                    }
                });
    }
}
