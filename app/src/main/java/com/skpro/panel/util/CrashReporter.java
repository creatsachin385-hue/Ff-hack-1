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
 * Writes any uncaught crash to app-external storage so the exact stack
 * trace survives the process death and can be shown again on the next
 * launch. No PC, no adb, no Shizuku needed. Chains to the previous
 * handler so the system crash dialog still appears.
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
                            write(app, thread, throwable);
                        } catch (Throwable ignored) { }
                        if (previous != null) {
                            previous.uncaughtException(thread, throwable);
                        }
                    }
                });
    }

    private static void write(Context app, Thread thread, Throwable t) {
        File dir = app.getExternalFilesDir(null);
        if (dir == null) dir = app.getFilesDir();
        if (dir == null) return;

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("TIME: " + new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("THREAD: " + thread.getName());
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
