package com.skpro.panel.esp;

/**
 * Per-feature engine state machine. Every ESP engine reports one of
 * these states at all times; the UI is required to render the state
 * honestly — a FAILED or UNAVAILABLE engine is never drawn as active.
 */
public enum EspState {

    READY("engine running"),
    SCANNING("acquiring capture / scanning memory"),
    DEGRADED("running with reduced quality"),
    FAILED("start failed"),
    UNAVAILABLE("not available on this device or tier");

    public final String defaultReason;

    EspState(String defaultReason) {
        this.defaultReason = defaultReason;
    }
}
