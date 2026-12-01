package com.skpro.panel.aim;

/**
 * Outcome of a single aim cycle (one target-selection + one injection attempt).
 *
 * Engines create these on their worker threads; the UI surfaces them through
 * AimEngine.Listener so the panel can show an honest status line.
 */
public class AimResult {

    public static final int FIRED = 0;          // injection actually sent
    public static final int NO_TARGET = 1;      // zero targets inside aim FOV
    public static final int RATE_LIMITED = 2;   // shotIntervalMs not elapsed yet
    public static final int OUT_OF_FOV = 3;     // target exists but outside FOV
    public static final int NO_SERVICE = 4;     // backing service/shell missing
    public static final int UNSUPPORTED = 5;    // engine can't inject on this tier
    public static final int ERROR = 6;          // injection threw / failed

    /** One of the constants above. */
    public final int status;

    /** Engine tag that produced this result (e.g. "AIM-ACCESSIBILITY"). */
    public final String engineTag;

    /** Screen X of the chosen aim point (pixels), -1 when no point. */
    public final int aimX;

    /** Screen Y of the chosen aim point (pixels), -1 when no point. */
    public final int aimY;

    /** true when the aim point was the head band centre, false = box centre. */
    public final boolean headshot;

    /** Human-readable detail for status lines / debug. Never null. */
    public final String message;

    /** System clock millis at result creation. */
    public final long timestampMs;

    public AimResult(int status, String engineTag,
                     int aimX, int aimY, boolean headshot, String message) {
        this.status = status;
        this.engineTag = engineTag == null ? "AIM" : engineTag;
        this.aimX = aimX;
        this.aimY = aimY;
        this.headshot = headshot;
        this.message = message == null ? "" : message;
        this.timestampMs = System.currentTimeMillis();
    }

    /** Compact one-liner for HUD / status text. */
    public String summary() {
        switch (status) {
            case FIRED:       return (headshot ? "HEAD SHOT FIRED" : "SHOT FIRED")
                                     + " @ " + aimX + "," + aimY;
            case NO_TARGET:   return "NO TARGET IN FOV";
            case RATE_LIMITED:return "RATE LIMITED (" + shotGapHint() + ")";
            case OUT_OF_FOV:  return "TARGET OUT OF FOV";
            case NO_SERVICE:  return message.isEmpty()
                                     ? "BACKING SERVICE MISSING" : message;
            case UNSUPPORTED: return message.isEmpty()
                                     ? "NOT SUPPORTED ON THIS TIER" : message;
            default:          return message.isEmpty() ? "AIM ERROR" : message;
        }
    }

    private String shotGapHint() {
        return shotGapMs + "ms gap";
    }

    /** Optional hint set by engines when rate limiting (not persisted). */
    public transient int shotGapMs = 300;

    public static AimResult fired(String tag, int x, int y, boolean head) {
        return new AimResult(FIRED, tag, x, y, head, "");
    }

    public static AimResult none(String tag) {
        return new AimResult(NO_TARGET, tag, -1, -1, false, "");
    }

    public static AimResult limited(String tag, int gapMs) {
        AimResult r = new AimResult(RATE_LIMITED, tag, -1, -1, false, "");
        r.shotGapMs = gapMs;
        return r;
    }

    public static AimResult outOfFov(String tag) {
        return new AimResult(OUT_OF_FOV, tag, -1, -1, false, "");
    }

    public static AimResult noService(String tag, String why) {
        return new AimResult(NO_SERVICE, tag, -1, -1, false, why);
    }

    public static AimResult unsupported(String tag, String why) {
        return new AimResult(UNSUPPORTED, tag, -1, -1, false, why);
    }

    public static AimResult error(String tag, String why) {
        return new AimResult(ERROR, tag, -1, -1, false, why);
    }
          }
