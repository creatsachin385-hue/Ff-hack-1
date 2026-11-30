package com.skpro.panel.prefs;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Single access point for all persisted panel settings. Plain
 * SharedPreferences with apply() writes; the overlay service reads the
 * full state on every start so toggles survive reboot and process death.
 */
public final class SettingsRepository {

    private static volatile SettingsRepository instance;
    private final SharedPreferences prefs;

    private SettingsRepository(Context appContext) {
        prefs = appContext.getSharedPreferences(
                PrefsKeys.FILE, Context.MODE_PRIVATE);
    }

    public static SettingsRepository get(Context ctx) {
        if (instance == null) {
            synchronized (SettingsRepository.class) {
                if (instance == null) {
                    instance = new SettingsRepository(
                            ctx.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public boolean getBoolean(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void setBoolean(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    public int getInt(String key, int def) {
        return prefs.getInt(key, def);
    }

    public void setInt(String key, int value) {
        prefs.edit().putInt(key, value).apply();
    }

    public String getString(String key, String def) {
        return prefs.getString(key, def);
    }

    public void setString(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }
            }
