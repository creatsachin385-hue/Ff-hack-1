package com.skpro.panel.esp;

/**
 * One detected target in full-screen pixel coordinates. The source tag
 * is mandatory and honest: SCREEN means "found by analyzing captured
 * frames (visible enemies only)", MEMORY means "read from game memory".
 * The renderer prints this tag next to every box.
 */
public final class EspTarget {

    public static final String SOURCE_SCREEN = "SCREEN";
    public static final String SOURCE_MEMORY = "MEMORY";

    public final int x;
    public final int y;
    public final int width;
    public final int height;
    public final String label;
    public final float confidence;
    public final String source;

    public EspTarget(int x, int y, int width, int height,
                     String label, float confidence, String source) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.label = label == null ? "?" : label;
        this.confidence = confidence;
        this.source = source == null ? SOURCE_SCREEN : source;
    }

    public int centerX() {
        return x + width / 2;
    }

    public int centerY() {
        return y + height / 2;
    }

    /** Top 15% band of the box — the head zone used by the aim engine. */
    public int headY() {
        return y + (int) (height * 0.15f);
    }

    @Override
    public String toString() {
        return source + " " + label
                + " [" + x + "," + y + " " + width + "x" + height + "]"
                + " c=" + String.format("%.2f", confidence);
    }
          }
