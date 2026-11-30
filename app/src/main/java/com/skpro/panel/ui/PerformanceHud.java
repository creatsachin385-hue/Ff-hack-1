package com.skpro.panel.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.Display;
import android.view.View;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Locale;

/**
 * Honest device-only performance HUD. Samples and renders real device
 * metrics: battery level / temperature / current, free vs total RAM,
 * system CPU load (from /proc/stat deltas, shown as N/A when the OS
 * restricts access), display refresh rate and uptime. It never renders
 * game FPS, game ping or any game-internal value — the footer line
 * makes the data source explicit on every frame.
 */
public final class PerformanceHud extends View {

    private static final long TICK_MS = 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bgRect = new RectF();

    private String[] lines = new String[0];
    private float lineH;
    private float cornerR;
    private int pad;

    private long prevTotal = -1;
    private long prevIdle = -1;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, TICK_MS);
        }
    };

    public PerformanceHud(Context c) { super(c); init(); }
    public PerformanceHud(Context c, AttributeSet a) { super(c, a); init(); }
    public PerformanceHud(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(ThemeManager.GLASS_PANEL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(ThemeManager.GLASS_STROKE);
        strokePaint.setStrokeWidth(ThemeManager.dpi(getContext(), 1));
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setTextSize(ThemeManager.dpi(getContext(), 10));
        lineH = textPaint.getFontSpacing();
        cornerR = ThemeManager.dp(getContext(), 10);
        pad = ThemeManager.dpi(getContext(), 8);
        setContentDescription(
                "Device performance HUD: battery, memory, CPU, display, uptime. "
                        + "Device metrics only, no game data.");
        refresh();
    }

    /** Samples all metrics and redraws. Safe to call from any thread? No — main thread only. */
    public void refresh() {
        lines = buildLines();
        requestLayout();
        invalidate();
    }

    private String[] buildLines() {
        Context ctx = getContext();
        return new String[]{
                "SK DEVICE HUD",
                batteryLine(ctx),
                memoryLine(ctx),
                cpuLine(),
                displayLine(ctx),
                uptimeLine(),
                "SRC: DEVICE ONLY"
        };
    }

    private String batteryLine(Context ctx) {
        BatteryManager bm =
                (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
        int cap = Integer.MIN_VALUE;
        int cur = 0;
        if (bm != null) {
            try {
                cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            } catch (Exception ignored) { }
            try {
                cur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            } catch (Exception ignored) { }
        }
        float temp = -999f;
        try {
            Intent sticky = ctx.registerReceiver(
                    null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (sticky != null) {
                int t = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                if (t > 0) temp = t / 10f;
            }
        } catch (Exception ignored) { }

        StringBuilder sb = new StringBuilder("BAT ");
        sb.append(cap > 0 && cap != Integer.MIN_VALUE ? cap + "%" : "--");
        sb.append("  ");
        sb.append(temp == -999f
                ? "--\u00B0C"
                : String.format(Locale.US, "%.1f\u00B0C", temp));
        sb.append("  ");
        if (cur != 0 && cur != Integer.MIN_VALUE) {
            sb.append(String.format(Locale.US, "%.0fmA", cur / 1000f));
        } else {
            sb.append("--");
        }
        return sb.toString();
    }

    private String memoryLine(Context ctx) {
        ActivityManager am =
                (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return "MEM N/A";
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        double g = 1024d * 1024d * 1024d;
        return String.format(Locale.US, "MEM %.1f/%.1f GB",
                mi.availMem / g, mi.totalMem / g);
    }

    private String cpuLine() {
        long[] t = readCpuTimes();
        if (t == null) {
            prevTotal = -1;
            return "CPU N/A (restricted)";
        }
        if (prevTotal < 0) {
            prevTotal = t[0];
            prevIdle = t[1];
            return "CPU --%";
        }
        long dTotal = t[0] - prevTotal;
        long dIdle = t[1] - prevIdle;
        prevTotal = t[0];
        prevIdle = t[1];
        if (dTotal <= 0 || dIdle < 0) return "CPU --%";
        float pct = (1f - (float) dIdle / (float) dTotal) * 100f;
        if (pct < 0f) pct = 0f;
        if (pct > 100f) pct = 100f;
        return String.format(Locale.US, "CPU %.0f%%", pct);
    }

    /**
     * Reads the aggregate CPU line of /proc/stat. On modern Android the
     * SELinux policy may hide it — returns null in that case and the HUD
     * honestly shows N/A instead of inventing a number.
     */
    private static long[] readCpuTimes() {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader("/proc/stat"));
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.startsWith("cpu ")) continue;
                String[] p = line.trim().split("\\s+");
                if (p.length < 6) return null;
                long total = 0;
                for (int i = 1; i < p.length; i++) {
                    total += parseSafe(p[i]);
                }
                // p[4] = idle, p[5] = iowait
                long idle = parseSafe(p[4]) + parseSafe(p[5]);
                return new long[]{total, idle};
            }
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (r != null) {
                try { r.close(); } catch (Exception ignored) { }
            }
        }
    }

    private static long parseSafe(String s) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return 0L;
        }
    }

    private String displayLine(Context ctx) {
        try {
            DisplayManager dm =
                    (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
            return String.format(Locale.US, "DISP %.0f Hz %dx%d",
                    d.getRefreshRate(),
                    d.getMode().getPhysicalWidth(),
                    d.getMode().getPhysicalHeight());
        } catch (Exception e) {
            return "DISP N/A";
        }
    }

    private String uptimeLine() {
        long s = SystemClock.elapsedRealtime() / 1000L;
        return String.format(Locale.US, "UPT %02d:%02d:%02d",
                s / 3600L, (s % 3600L) / 60L, s % 60L);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        float maxW = 0f;
        for (String l : lines) {
            maxW = Math.max(maxW, textPaint.measureText(l));
        }
        int textW = (int) Math.ceil(maxW) + pad * 2;
        int textH = (int) Math.ceil(lines.length * lineH) + pad * 2;
        setMeasuredDimension(resolve(wSpec, textW), resolve(hSpec, textH));
    }

    private static int resolve(int spec, int content) {
        int mode = android.view.View.MeasureSpec.getMode(spec);
        int size = android.view.View.MeasureSpec.getSize(spec);
        if (mode == android.view.View.MeasureSpec.EXACTLY) return size;
        if (mode == android.view.View.MeasureSpec.AT_MOST) {
            return Math.min(content, size);
        }
        return content;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        bgRect.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(bgRect, cornerR, cornerR, bgPaint);
        canvas.drawRoundRect(bgRect, cornerR, cornerR, strokePaint);

        final float firstBaseline = pad - textPaint.ascent();
        final int last = lines.length - 1;
        for (int i = 0; i < lines.length; i++) {
            if (i == 0) {
                textPaint.setColor(ThemeManager.CRIMSON);
            } else if (i == last) {
                textPaint.setColor(ThemeManager.TEXT_SECONDARY);
            } else {
                textPaint.setColor(ThemeManager.TEXT_PRIMARY);
            }
            canvas.drawText(lines[i], pad, firstBaseline + i * lineH, textPaint);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(ticker);
    }
  }
