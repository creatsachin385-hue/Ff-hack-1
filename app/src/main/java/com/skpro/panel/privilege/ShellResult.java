package com.skpro.panel.privilege;

public final class ShellResult {

    public final int exitCode;
    public final String stdout;
    public final String stderr;
    public final long durationMs;

    public ShellResult(int exitCode, String stdout, String stderr, long durationMs) {
        this.exitCode = exitCode;
        this.stdout = stdout == null ? "" : stdout;
        this.stderr = stderr == null ? "" : stderr;
        this.durationMs = durationMs;
    }

    public boolean ok() {
        return exitCode == 0;
    }

    public static ShellResult failure(String reason) {
        return new ShellResult(-1, "", reason == null ? "unknown" : reason, 0L);
    }

    @Override
    public String toString() {
        return "ShellResult{exit=" + exitCode
                + ", duration=" + durationMs + "ms"
                + ", stdout.len=" + stdout.length()
                + ", stderr.len=" + stderr.length() + "}";
    }
}
