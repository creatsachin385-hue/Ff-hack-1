package com.skpro.panel.esp;

/**
 * Detection workload presets. Higher quality = larger analysis buffer
 * and slower cadence. Chosen so a mid-range device keeps smooth
 * gameplay with the ESP overlay attached; the detection loop runs on
 * its own thread and only posts results to the UI thread.
 */
public enum EspQuality {
    FAST(12, 384),
    BALANCED(10, 480),
    PRECISE(6, 576);

    public final int detectionHz;
    public final int analysisWidth;

    EspQuality(int hz, int width) {
        detectionHz = hz;
        analysisWidth = width;
    }

    /** Safe parse for prefs-stored ordinals. */
    public static EspQuality fromStored(int ordinal) {
        EspQuality[] v = values();
        if (ordinal < 0 || ordinal >= v.length) return BALANCED;
        return v[ordinal];
    }
}
