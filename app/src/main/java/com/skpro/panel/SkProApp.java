package com.skpro.panel;

import android.app.Application;
import android.content.Context;

import com.skpro.panel.prefs.SettingsRepository;
import com.skpro.panel.util.Logger;
import com.skpro.panel.util.StringObfuscator;

public class SkProApp extends Application {

    private static SkProApp INSTANCE;
    private SettingsRepository prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        Logger.init(BuildConfig.DEBUG);
        StringObfuscator.primeKey(this);
        prefs = new SettingsRepository(this);
        Logger.i("SkProApp", "app created, debug=" + BuildConfig.DEBUG);
    }

    public static SkProApp get() {
        return INSTANCE;
    }

    public static Context context() {
        return INSTANCE.getApplicationContext();
    }

    public SettingsRepository prefs() {
        return prefs;
    }
}
