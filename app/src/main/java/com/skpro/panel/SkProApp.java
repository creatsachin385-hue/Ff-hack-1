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
 * pingBinder() always stays false and the tier never rises above BASIC.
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
                        // Binder just arrived (or was already there):
                        // clear the tier cache so the next detect sees it.
                        TierDetector.reset();
                    }

                    @Override
                    public void onBinderDead() {
                        TierDetector.reset();
                    }
                });
    }
}
