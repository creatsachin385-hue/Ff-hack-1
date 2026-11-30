package com.skpro.panel.esp;

/**
 * Lifecycle state for every ESP engine and per-feature component.
 * The UI must render this honestly: a feature that is not SCANNING is
 * never drawn as active, and UNAVAILABLE always carries a reason.
 */
public enum EspState {
    /** Idle, dependencies satisfied, ready to start. */
    READY,
    /** Running and producing fresh results. */
    SCANNING,
    /** Running but with reduced confidence or stale data. */
    DEGRADED,
    /** Start or runtime failure — the engine detail carries the reason. */
    FAILED,
    /** Dependencies missing (module absent, permission refused). */
    UNAVAILABLE;

    public boolean isActive() {
        return this == SCANNING || this == DEGRADED;
    }

    public boolean isUsable() {
        return this == READY || this == SCANNING || this == DEGRADED;
    }
}
