package com.skpro.panel.util;

import android.util.Log;

public final class Logger {

    private static boolean debugMode = false;

    private Logger() {}

    public static void init(boolean debug) {
        debugMode = debug;
    }

    public static void d(String tag, String msg) {
        if (debugMode) {
            Log.d(tag, msg);
        }
    }

    public static void i(String tag, String msg) {
        if (debugMode) {
            Log.i(tag, msg);
        }
    }

    public static void w(String tag, String msg) {
        Log.w(tag, msg);
    }

    public static void e(String tag, String msg) {
        Log.e(tag, msg);
    }

    public static void e(String tag, String msg, Throwable t) {
        Log.e(tag, msg, t);
    }
                         }
