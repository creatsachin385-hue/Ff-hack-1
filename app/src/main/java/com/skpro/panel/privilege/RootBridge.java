package com.skpro.panel.privilege;

import com.skpro.panel.util.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;

public final class RootBridge {

    private static final String TAG = "RootBridge";
    private static final long DEFAULT_TIMEOUT_MS = 3000L;

    private static Boolean cachedRooted;

    private RootBridge() {}

    public static boolean isRooted() {
        if (cachedRooted != null) {
            return cachedRooted.booleanValue();
        }
        boolean rooted = probeRoot();
        cachedRooted = Boolean.valueOf(rooted);
        Logger.i(TAG, "root detected = " + rooted);
        return rooted;
    }

    public static void reset() {
        cachedRooted = null;
    }

    private static boolean probeRoot() {
        String[] suPaths = new String[] {
                "/system/bin/su",
                "/system/xbin/su",
                "/sbin/su",
                "/su/bin/su",
                "/data/local/xbin/su",
                "/data/local/bin/su",
                "/system/sd/xbin/su",
                "/system/bin/failsafe/su",
                "/data/local/su"
        };
        for (int i = 0; i < suPaths.length; i++) {
            File f = new File(suPaths[i]);
            if (f.exists()) {
                Logger.d(TAG, "su exists at " + suPaths[i]);
            }
        }

        ShellResult r = exec("id");
        if (r.ok() && r.stdout.contains("uid=0")) {
            return true;
        }
        return false;
    }

    public static ShellResult exec(String cmd) {
        return exec(cmd, DEFAULT_TIMEOUT_MS);
    }

    public static ShellResult exec(String cmd, long timeoutMs) {
        long t0 = System.currentTimeMillis();
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[] { "su", "-c", cmd });
            final Process fp = p;
            Thread watchdog = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(timeoutMs);
                    } catch (InterruptedException ignored) {
                    }
                    try {
                        fp.destroy();
                    } catch (Throwable ignored) {
                    }
                }
            });
            watchdog.setDaemon(true);
            watchdog.start();

            String out = readAll(p.getInputStream());
            String err = readAll(p.getErrorStream());
            int code = p.waitFor();
            long dt = System.currentTimeMillis() - t0;
            return new ShellResult(code, out, err, dt);
        } catch (Throwable t) {
            return ShellResult.failure(t.getClass().getSimpleName()
                    + ":" + t.getMessage());
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String readAll(InputStream in) {
        if (in == null) {
            return "";
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(in));
        StringBuilder sb = new StringBuilder();
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                br.close();
            } catch (Throwable ignored) {
            }
        }
        return sb.toString();
    }
          }
