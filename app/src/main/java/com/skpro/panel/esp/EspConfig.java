package com.skpro.panel.esp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Detection configuration for the screen ESP engine and tuning limits
 * for the memory engines. HSV ranges describe enemy-marker colors in
 * the game frame (nameplate / outline highlights). All defaults are
 * heuristics — the detector only ever claims what it actually finds,
 * and the UI labels the engine source (SCREEN vs MEMORY) so results
 * are never misrepresented.
 */
public final class EspConfig {

    /** One HSV threshold range. Hue 0-360 (wraps), saturation/value 0-1. */
    public static final class Range {
        public final float hMin;
        public final float hMax;
        public final float sMin;
        public final float vMin;

        public Range(float hMin, float hMax, float sMin, float vMin) {
            this.hMin = hMin;
            this.hMax = hMax;
            this.sMin = sMin;
            this.vMin = vMin;
        }
    }

    /** Downsample step: analyze every Nth pixel in both axes. */
    public int sampleStep = 4;

    /** Detection cadence cap (Hz) — keeps CPU honest and bounded. */
    public int detectionHz = 15;

    /** Blob filters, expressed in downsampled-grid pixels. */
    public int minBlobArea = 40;
    public int maxBlobArea = 20000;
    public float aspectMin = 0.25f;
    public float aspectMax = 4.0f;

    /** Blobs closer than this (grid px) merge into one target box. */
    public float mergeDistance = 14f;

    /** Confidence floor: blobs below this are discarded. */
    public float minConfidence = 0.35f;

    private final List<Range> ranges = new ArrayList<Range>();

    public EspConfig() {
        // Default: red enemy nameplate band (hue wraps 335 -> 25)
        ranges.add(new Range(335f, 25f, 0.45f, 0.35f));
        // Default: bright orange accent band
        ranges.add(new Range(25f, 45f, 0.50f, 0.40f));
    }

    public List<Range> getRanges() {
        return Collections.unmodifiableList(ranges);
    }

    public void setRanges(List<Range> newRanges) {
        ranges.clear();
        if (newRanges != null) {
            ranges.addAll(newRanges);
        }
    }

    public void resetToDefaults() {
        ranges.clear();
        ranges.add(new Range(335f, 25f, 0.45f, 0.35f));
        ranges.add(new Range(25f, 45f, 0.50f, 0.40f));
        sampleStep = 4;
        detectionHz = 15;
        minBlobArea = 40;
        maxBlobArea = 20000;
        aspectMin = 0.25f;
        aspectMax = 4.0f;
        mergeDistance = 14f;
        minConfidence = 0.35f;
    }
}
