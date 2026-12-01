package com.skpro.panel.esp;

import com.skpro.panel.privilege.ShizukuBridge;
import com.skpro.panel.privilege.ShellResult;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Blocking shell execution through Shizuku with a hard timeout, used by
 * the Shizuku memory engine for its environment probes. All commands
 * run via ShizukuBridge.exec ({ sh -c cmd }) — never su. A timeout or
 * a dead binder yields a synthetic failed ShellResult, never a throw,
 * so callers can branch cleanly on ok().
 */
public final class ShizukuShellRunner {

    private static final ExecutorService POOL =
            Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "skpro-shizuku-shell");
                    t.setDaemon(true);
                    return t;
                }
            });

    private ShizukuShellRunner() { }

    public static boolean isAvailable() {
        try {
            return ShizukuBridge.isReady();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Runs one command. Returns a result with exitCode -1 and a
     * "timeout"/"shizuku dead" stderr when it cannot complete in time.
     */
    public static ShellResult run(final String cmd, long timeoutMs) {
        if (!isAvailable()) {
            return new ShellResult(-1, "", "shizuku not connected", 0L);
        }
        Future<ShellResult> f = POOL.submit(new Callable<ShellResult>() {
            @Override
            public ShellResult call() {
                return ShizukuBridge.exec(cmd);
            }
        });
        try {
            return f.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            f.cancel(true);
            return new ShellResult(-1, "",
                    e.getClass().getSimpleName().toLowerCase(), 0L);
        }
    }

    /** Convenience: first whitespace token of stdout, or "". */
    public static String firstToken(ShellResult r) {
        if (r == null || r.stdout == null) return "";
        final String s = r.stdout.trim();
        final int sp = s.indexOf(' ');
        return sp < 0 ? s : s.substring(0, sp);
    }
    }
