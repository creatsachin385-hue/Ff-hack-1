package com.skpro.panel.util;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Records both uncaught crashes AND caught-but-serious errors to
 * app-external storage so the exact stack trace survives process death
 * and can be shown again on the next launch. No PC, no adb, no Shizuku
 * needed. Uncaught handler chains to the previous handler so the
 * system crash dialog still appears.
 */
public final class CrashReporter {

    private static final String FILE_NAME = "last_crash.txt";

    private CrashReporter() { }

    public static void install(Context ctx) {
        final Context app = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(
                new Thread.UncaughtExceptionHandler() {
                    @Override
                    public void uncaughtException(
                            Thread thread, Throwable throwable) {
                        try {
                            write(app, "UNCAUGHT on " + thread.getName(),
                                    throwable);
                        } catch (Throwable ignored) { }
                        if (previous != null) {
                            previous.uncaughtException(thread, throwable);
                        }
                    }
                });
    }

    /**
     * Manual record for exceptions that are caught in code but still
     * mean the feature failed. This is what surfaces silent panel
     * shutdowns that never reach the uncaught handler.
     */
    public static void record(String where, Throwable t) {
        try {
            Context app = AppHolder.get();
            if (app != null) {
                write(app, "CAUGHT at " + where, t);
            }
        } catch (Throwable ignored) { }
    }

    /** Set once from Application.onCreate so record() always works. */
    public static final class AppHolder {
        private static volatile Context appContext;

        public static void set(Context ctx) {
            appContext = ctx.getApplicationContext();
        }

        static Context get() {
            return appContext;
        }

        private AppHolder() { }
    }

    private static void write(Context app, String header, Throwable t) {
        File dir = app.getExternalFilesDir(null);
        if (dir == null) dir = app.getFilesDir();
        if (dir == null) return;

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("TIME: " + new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("SOURCE: " + header);
        pw.println("EXCEPTION: "
                + t.getClass().getName()
                + (t.getMessage() != null ? (": " + t.getMessage()) : ""));
        pw.println("STACK:");
        t.printStackTrace(pw);
        pw.close();

        FileWriter fw = null;
        try {
            fw = new FileWriter(new File(dir, FILE_NAME), false);
            fw.write(sw.toString());
        } catch (Exception ignored) {
        } finally {
            if (fw != null) {
                try { fw.close(); } catch (Exception ignored) { }
            }
        }
    }

    public static boolean hasCrash(Context ctx) {
        File f = fileOf(ctx);
        return f != null && f.exists() && f.length() > 0;
    }

    public static String readLast(Context ctx) {
        File f = fileOf(ctx);
        if (f == null || !f.exists() || f.length() == 0) return null;
        StringBuilder sb = new StringBuilder();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) {
                try { r.close(); } catch (Exception ignored) { }
            }
        }
        String s = sb.toString();
        return s.length() == 0 ? null : s;
    }

    public static void clear(Context ctx) {
        File f = fileOf(ctx);
        if (f != null && f.exists()) {
            f.delete();
        }
    }

    private static File fileOf(Context ctx) {
        File dir = ctx.getExternalFilesDir(null);
        if (dir == null) dir = ctx.getFilesDir();
        if (dir == null) return null;
        return new File(dir, FILE_NAME);
    }
    }
