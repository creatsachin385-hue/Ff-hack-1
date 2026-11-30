package com.skpro.panel.util;

import android.content.Context;

import java.io.InputStream;

public final class StringObfuscator {

    private static volatile byte[] KEY = null;
    private static volatile boolean keyAttempted = false;

    private StringObfuscator() {}

    public static void primeKey(Context ctx) {
        if (keyAttempted) {
            return;
        }
        keyAttempted = true;
        try {
            InputStream in = ctx.getAssets().open("string_keys.bin");
            int avail = in.available();
            byte[] buf = new byte[Math.max(avail, 64)];
            int read = in.read(buf);
            in.close();
            if (read > 0) {
                byte[] trimmed = new byte[read];
                System.arraycopy(buf, 0, trimmed, 0, read);
                KEY = trimmed;
                Logger.d("StringObf", "key loaded len=" + read);
            }
        } catch (Throwable t) {
            Logger.d("StringObf", "no key file — plain dev mode");
        }
    }

    public static String dec(byte[] encoded) {
        if (encoded == null) {
            return "";
        }
        byte[] key = KEY;
        if (key == null || key.length == 0) {
            return new String(encoded, java.nio.charset.StandardCharsets.UTF_8);
        }
        byte[] decoded = new byte[encoded.length];
        for (int i = 0; i < encoded.length; i++) {
            decoded[i] = (byte) (encoded[i] ^ key[i % key.length]);
        }
        return new String(decoded, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static byte[] enc(byte[] plain) {
        byte[] key = KEY;
        if (key == null || key.length == 0) {
            return plain;
        }
        byte[] out = new byte[plain.length];
        for (int i = 0; i < plain.length; i++) {
            out[i] = (byte) (plain[i] ^ key[i % key.length]);
        }
        return out;
    }
              }
