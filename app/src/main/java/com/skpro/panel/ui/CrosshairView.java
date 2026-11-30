package com.skpro.panel.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * Overlay crosshair renderer. Draws one of four styles centered in the
 * view. Pure draw code only — persistence and overlay window placement
 * live in OverlayService; this view renders whatever state is set.
 */
public final class CrosshairView extends View {

    public static final int STYLE_CROSS = 0;
    public static final int STYLE_DOT   = 1;
    public static final int STYLE_T     = 2;
    public static final int STYLE_X     = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int style = STYLE_CROSS;
    private int color = ThemeManager.CRIMSON;
    private int sizePx = 48;
    private int thicknessPx = 4;
    private int gapPx = 6;

    public CrosshairView(Context c) { super(c); init(); }
    public CrosshairView(Context c, AttributeSet a) { super(c, a); init(); }
    public CrosshairView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setStyle(int s) {
        style = (s < STYLE_CROSS || s > STYLE_X) ? STYLE_CROSS : s;
        invalidate();
    }

    public void setColor(int c) {
        color = c;
        invalidate();
    }

    public void setSizePx(int px) {
        sizePx = clamp(px, 8, 400);
        invalidate();
    }

    public void setThicknessPx(int px) {
        thicknessPx = clamp(px, 1, 32);
        invalidate();
    }

    public void setGapPx(int px) {
        gapPx = clamp(px, 0, sizePx / 2);
        invalidate();
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float cx = getWidth() / 2f;
        final float cy = getHeight() / 2f;
        final float arm = sizePx / 2f;

        paint.setColor(color);
        paint.setStrokeWidth(thicknessPx);

        if (style == STYLE_DOT) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, Math.max(2f, thicknessPx), paint);
            paint.setStyle(Paint.Style.STROKE);
            return;
        }

        if (style == STYLE_CROSS) {
            line(canvas, cx, cy - gapPx, cx, cy - gapPx - arm); // top
            line(canvas, cx, cy + gapPx, cx, cy + gapPx + arm); // bottom
            line(canvas, cx - gapPx, cy, cx - gapPx - arm, cy); // left
            line(canvas, cx + gapPx, cy, cx + gapPx + arm, cy); // right
        } else if (style == STYLE_T) {
            // ⊥ shape: left + right + bottom arms (classic "T" crosshair)
            line(canvas, cx - gapPx, cy, cx - gapPx - arm, cy);
            line(canvas, cx + gapPx, cy, cx + gapPx + arm, cy);
            line(canvas, cx, cy + gapPx, cx, cy + gapPx + arm);
        } else { // STYLE_X — diagonal arms at 45 degrees
            final float k = 0.70710678f;
            final float o = gapPx * k;
            final float a = (gapPx + arm) * k;
            line(canvas, cx - o, cy - o, cx - a, cy - a); // top-left
            line(canvas, cx + o, cy - o, cx + a, cy - a); // top-right
            line(canvas, cx - o, cy + o, cx - a, cy + a); // bottom-left
            line(canvas, cx + o, cy + o, cx + a, cy + a); // bottom-right
        }
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2) {
        c.drawLine(x1, y1, x2, y2, paint);
    }
  }
