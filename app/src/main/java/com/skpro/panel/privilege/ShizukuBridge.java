package com.skpro.panel.privilege;

import android.content.Context;
import android.content.pm.PackageManager;

import com.skpro.panel.util.Logger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

public final class ShizukuBridge {

    private static final String TAG = "ShizukuBridge";
    public static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    private static volatile Method newProcessMethod;

    private ShizukuBridge() {}

    // Shizuku.newProcess is private in api 13.1.5 — reflective access.
    // Library classes are bundled in our APK, reflection is unrestricted there.
    // Signature: newProcess(String[] cmd, String[] env, String cwd)
    private static Process newRemoteProcess(String[] cmd) throws Exception {
        Method m = newProcessMethod;
        if (m == null) {
            synchronized (ShizukuBridge.class) {
                m = newProcessMethod;
                if (m == null) {
                    Class<?> c = Class.forName("rikka.shizuku.Shizuku");
                    try {
                        m = c.getDeclaredMethod("newProcess",
                                String[].class, String[].class, String.class);
                    } catch (NoSuchMethodException e) {
                        m = c.getMethod("newProcess",
                                String[].class, String[].class, String.class);
                    }
                    m.setAccessible(true);
                    newProcessMethod = m;
                }
            }
        }
        return (Process) m.invoke(null, cmd, null, null);
    }

    public static boolean isInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isReady() {
        try {
            if (!rikka.shizuku.Shizuku.pingBinder()) {
                return false;
            }
            int uid = rikka.shizuku.Shizuku.getUid();
            if (uid != 2000 && uid != 0) {
                return false;
            }
            int perm = rikka.shizuku.Shizuku.checkSelfPermission();
            return perm == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            Logger.d(TAG, "isReady failed: " + t.getClass().getSimpleName());
            return false;
        }
    }

    public static int getUid() {
        try {
            return rikka.shizuku.Shizuku.getUid();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static void requestPermission(int requestCode) {
        try {
            rikka.shizuku.Shizuku.requestPermission(requestCode);
        } catch (Throwable t) {
            Logger.w(TAG, "requestPermission failed: " + t.getMessage());
        }
    }

    public static ShellResult exec(String cmd) {
        long t0 = System.currentTimeMillis();
        Process p = null;
        try {
            String[] command = new String[] { "sh", "-c", cmd };
            p = newRemoteProcess(command);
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

    public static Process newProcess(String[] cmd) throws Exception {
        return newRemoteProcess(cmd);
    }

    public static boolean grantOverlay(String pkg) {
        ShellResult r = exec("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
        return r.ok();
    }

    public static boolean grantNotification(String pkg) {
        ShellResult r = exec("pm grant " + pkg
                + " android.permission.POST_NOTIFICATIONS");
        return r.ok();
    }

    public static boolean whitelistBattery(String pkg) {
        ShellResult r = exec("dumpsys deviceidle whitelist +" + pkg);
        return r.ok();
    }

    public static boolean enableAccessibility(String pkg, String service) {
        ShellResult r = exec("settings put secure enabled_accessibility_services "
                + pkg + "/" + service);
        return r.ok();
    }

    public static String dumpsys(String section) {
        ShellResult r = exec("dumpsys " + section);
        return r.ok() ? r.stdout : "";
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
