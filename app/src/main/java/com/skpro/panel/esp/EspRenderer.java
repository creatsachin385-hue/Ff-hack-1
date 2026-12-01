package com.skpro.panel.esp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.Collections;
import java.util.List;

/**
 * Full-screen overlay renderer for detected targets. Every box is
 * drawn with its honest source tag (SCREEN or MEMORY) and confidence.
 *
 * Targets arrive in the ENGINE's coordinate space (for the screen
 * engine: captured-frame pixels, ~720 wide). setFrameSize() tells the
 * renderer that space; boxes are then scaled to this view's size so
 * they land on the right screen positions. Without a frame size (0)
 * coordinates are used as-is (memory engines report screen pixels).
 */
public final class EspRenderer extends View {

    private static final int COLOR_SCREEN = 0xFF00E5FF; // cyan
    private static final int COLOR_MEMORY = 0xFF2ECC71; // green
    private static final int COLOR_HEAD = 0xFFDC143C;   // crimson
    private static final int COLOR_LABEL_BG = 0xB3000000;
    private static final int COLOR_LABEL_TEXT = 0xFFF5F5F5;

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private volatile List<EspTarget> targets = Collections.emptyList();
    private volatile boolean showLabels = true;
    private volatile boolean showHeadBand = true;

    private volatile int frameW = 0;
    private volatile int frameH = 0;

    public EspRenderer(Context c) { super(c); init(); }
    public EspRenderer(Context c, AttributeSet a) { super(c, a); init(); }
    public EspRenderer(Context c, AttributeSet a, int s) {
        super(c, a, s); init();
    }

    private void init() {
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(2f);
        headPaint.setStyle(Paint.Style.STROKE);
        headPaint.setStrokeWidth(2f);
        labelBgPaint.setStyle(Paint.Style.FILL);
        labelPaint.setTypeface(Typeface.MONOSPACE);
        labelPaint.setTextSize(28f);
        setContentDescription(
                "ESP overlay. Boxes are drawn only for targets the active "
                        + "engine actually detected; each box shows its source "
                        + "(SCREEN or MEMORY) and confidence.");
    }

    /**
     * Declares the coordinate space of incoming targets. 0/0 disables
     * scaling (targets already in view pixels).
     */
    public void setFrameSize(int w, int h) {
        frameW = w;
        frameH = h;
    }

    public void setTargets(List<EspTarget> list) {
        targets = (list == null) ? Collections.<EspTarget>emptyList() : list;
        postInvalidate();
    }

    public void setShowLabels(boolean show) {
        showLabels = show;
        postInvalidate();
    }

    public void setShowHeadBand(boolean show) {
        showHeadBand = show;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final List<EspTarget> list = targets;
        if (list.isEmpty()) return;

        final float sx = (frameW > 0 && getWidth() > 0)
                ? getWidth() / (float) frameW : 1f;
        final float sy = (frameH > 0 && getHeight() > 0)
                ? getHeight() / (float) frameH : 1f;

        for (EspTarget t : list) {
            final int color = EspTarget.SOURCE_MEMORY.equals(t.source)
                    ? COLOR_MEMORY : COLOR_SCREEN;

            final float left = t.x * sx;
            final float top = t.y * sy;
            final float right = (t.x + t.width) * sx;
            final float bottom = (t.y + t.height) * sy;

            boxPaint.setColor(color);
            canvas.drawRect(left, top, right, bottom, boxPaint);

            if (showHeadBand && t.height > 8) {
                headPaint.setColor(COLOR_HEAD);
                final float hy = t.headY() * sy;
                canvas.drawLine(left, hy, right, hy, headPaint);
            }

            if (showLabels) {
                final String text = t.source + " " + t.label
                        + " " + String.format("%.0f%%", t.confidence * 100f);
                final float tw = labelPaint.measureText(text);
                final float tx = left;
                float ty = top - 8f;
                if (ty - labelPaint.getTextSize() < 0) {
                    ty = bottom + labelPaint.getTextSize() + 4f;
                }
                labelBgPaint.setColor(COLOR_LABEL_BG);
                canvas.drawRect(tx, ty - labelPaint.getTextSize(),
                        tx + tw, ty + 4f, labelBgPaint);
                labelPaint.setColor(COLOR_LABEL_TEXT);
                canvas.drawText(text, tx, ty, labelPaint);
            }
        }
    }
            }
