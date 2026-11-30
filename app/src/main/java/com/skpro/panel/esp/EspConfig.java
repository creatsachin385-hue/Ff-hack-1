package com.skpro.panel.esp;

import java.util.ArrayList;
import java.util.List;

/**
 * Full detection configuration shared by all ESP engines. Pixel fields
 * are used only by the screen engine; memory engines ignore them and
 * have their own knobs added in later chunks. Defaults target the red
 * enemy nameplate/health-bar markers. Hue is degrees 0-360, saturation
 * and value are 0-100.
 */
public final class EspConfig {

    /** One inclusive HSV test range. */
    public static final class HsvRange {
        public final float hMin, hMax, sMin, sMax, vMin, vMax;

        public HsvRange(float hMin, float hMax,
                        float sMin, float sMax,
                        float vMin, float vMax) {
            this.hMin = hMin;
            this.hMax = hMax;
            this.sMin = sMin;
            this.sMax = sMax;
            this.vMin = vMin;
            this.vMax = vMax;
        }

        public boolean test(float h, float s, float v) {
            return h >= hMin && h <= hMax
                    && s >= sMin && s <= sMax
                    && v >= vMin && v <= vMax;
        }
    }

    public int detectionHz = EspQuality.BALANCED.detectionHz;
    public int analysisWidth = EspQuality.BALANCED.analysisWidth;

    /** HSV ranges that mark a pixel as "enemy marker". */
    public final List<HsvRange> ranges = new ArrayList<>();

    /** Minimum blob area in analysis-space pixels to count as a target. */
    public int minBoxAreaPx = 90;

    /** Blobs closer than this (analysis px) are merged into one box. */
    public int mergeGapPx = 10;

    /** Hard cap on simultaneous rendered targets. */
    public int maxTargets = 6;

    /** Renderer drops boxes older than this many milliseconds. */
    public int staleAfterMs = 400;

    public static EspConfig defaults() {
        EspConfig c = new EspConfig();
        // Red markers: hue wraps around 0, so two windows cover it.
        c.ranges.add(new HsvRange(0f, 14f, 55f, 100f, 35f, 100f));
        c.ranges.add(new HsvRange(340f, 360f, 55f, 100f, 35f, 100f));
        return c;
    }

    public void applyQuality(EspQuality q) {
        detectionHz = q.detectionHz;
        analysisWidth = q.analysisWidth;
    }
}
