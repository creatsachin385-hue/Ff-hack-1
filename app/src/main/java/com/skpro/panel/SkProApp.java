package com.skpro.panel;

import android.app.Application;

import com.skpro.panel.prefs.SettingsRepository;

/**
 * Application entry point. Warms the settings singleton at process
 * start so the overlay service never races a cold SharedPreferences
 * read on launch.
 */
public final class SkProApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        SettingsRepository.get(this);
    }
}
