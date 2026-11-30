package com.skpro.panel.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * FOV guide circle overlay. Purely visual aim-range reference:
 * stroke ring plus optional translucent fill. Radius is clamped to a
 * sane minimum so the circle never collapses into nothing.
 */
public final class FovCircleView extends View {

    private static final int MIN_RADIUS_PX = 20;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int radiusPx = 120;
    private int color = ThemeManager.CYAN;
    private int fillAlpha = 0;   // 0-255, 0 = no fill
    private int strokeWidthPx = 2;

    public FovCircleView(Context c) { super(c); init(); }
    public FovCircleView(Context c, AttributeSet a) { super(c, a); init(); }
    public FovCircleView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        strokePaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setRadiusPx(int px) {
        radiusPx = Math.max(MIN_RADIUS_PX, px);
        invalidate();
    }

    public void setColor(int c) {
        color = c;
        invalidate();
    }

    public void setFillAlpha(int a) {
        fillAlpha = a < 0 ? 0 : (a > 255 ? 255 : a);
        invalidate();
    }

    public void setStrokeWidthPx(int px) {
        strokeWidthPx = px < 1 ? 1 : (px > 24 ? 24 : px);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float cx = getWidth() / 2f;
        final float cy = getHeight() / 2f;

        if (fillAlpha > 0) {
            fillPaint.setColor((fillAlpha << 24) | (color & 0x00FFFFFF));
            canvas.drawCircle(cx, cy, radiusPx, fillPaint);
        }
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(strokeWidthPx);
        canvas.drawCircle(cx, cy, radiusPx, strokePaint);
    }
                                                            }
