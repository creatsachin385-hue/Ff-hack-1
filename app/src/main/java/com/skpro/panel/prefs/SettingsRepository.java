package com.skpro.panel.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.skpro.panel.util.Logger;

public class SettingsRepository {

    private static final String TAG = "SettingsRepo";
    private static final String FILE_PLAIN = "skpro_prefs_plain";
    private static final String FILE_ENCRYPTED = "skpro_prefs_encrypted";

    private static volatile SharedPreferences cached;

    private final SharedPreferences prefs;

    public SettingsRepository(Context ctx) {
        SharedPreferences sp = cached;
        if (sp == null) {
            sp = openPrefs(ctx);
            cached = sp;
        }
        this.prefs = sp;
    }

    private static SharedPreferences openPrefs(Context ctx) {
        try {
            MasterKey key = new MasterKey.Builder(ctx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            SharedPreferences enc = EncryptedSharedPreferences.create(
                    ctx,
                    FILE_ENCRYPTED,
                    key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
            Logger.d(TAG, "encrypted prefs opened");
            return enc;
        } catch (Throwable t) {
            Logger.w(TAG, "encrypted prefs unavailable, plain fallback: "
                    + t.getClass().getSimpleName());
            return ctx.getSharedPreferences(FILE_PLAIN, Context.MODE_PRIVATE);
        }
    }

    public void putString(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }

    public String getString(String key, String def) {
        return prefs.getString(key, def);
    }

    public void putBoolean(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    public boolean getBoolean(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void putInt(String key, int value) {
        prefs.edit().putInt(key, value).apply();
    }

    public int getInt(String key, int def) {
        return prefs.getInt(key, def);
    }

    public void putLong(String key, long value) {
        prefs.edit().putLong(key, value).apply();
    }

    public long getLong(String key, long def) {
        return prefs.getLong(key, def);
    }

    public void putFloat(String key, float value) {
        prefs.edit().putFloat(key, value).apply();
    }

    public float getFloat(String key, float def) {
        return prefs.getFloat(key, def);
    }

    public void remove(String key) {
        prefs.edit().remove(key).apply();
    }

    public void clearAll() {
        prefs.edit().clear().apply();
    }

    public boolean contains(String key) {
        return prefs.contains(key);
    }
              }
