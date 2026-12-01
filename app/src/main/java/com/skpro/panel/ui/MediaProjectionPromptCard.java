package com.skpro.panel.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Explainer card for the screen-capture ESP path: what MediaProjection
 * consent does, current status, and a tap target that asks the host
 * activity to launch the system consent dialog.
 * Fully programmatic — framework widgets only.
 */
public class MediaProjectionPromptCard extends LinearLayout {

    public interface Host {
        void onGrantScreenAccessClicked();
    }

    private final TextView status;
    private Host host;

    public MediaProjectionPromptCard(Context c) {
        this(c, null);
    }

    public MediaProjectionPromptCard(Context c, AttributeSet a) {
        super(c, a);
        setOrientation(VERTICAL);
        int pad = dp(14);
        setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6141414);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0x22DC143C);
        setBackground(bg);

        TextView title = new TextView(c);
        title.setText("SCREEN ACCESS (ESP)");
        title.setTextColor(0xFFDC143C);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.12f);
        addView(title);

        TextView body = new TextView(c);
        body.setText("Screen ESP reads the game surface via MediaProjection. "
                + "Android shows a consent dialog — on Android 14+ it must be "
                + "granted again each session. Nothing is recorded or stored.");
        body.setTextColor(0xFFB0B0B0);
        body.setTextSize(12);
        body.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(8);
        addView(body, bp);

        status = new TextView(c);
        status.setTextSize(12);
        status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(10);
        addView(status, sp);

        TextView action = makeActionButton(c, "GRANT SCREEN ACCESS");
        action.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (host != null) host.onGrantScreenAccessClicked();
            }
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(12);
        addView(action, ap);
    }

    public void setHost(Host h) { host = h; }

    public void setStatus(String text, boolean ok) {
        status.setText(text);
        status.setTextColor(ok ? 0xFF00E676 : 0xFFFF5370);
    }

    private TextView makeActionButton(Context c, String label) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFFDC143C);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setClickable(true);
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1ADC143C);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), 0xFFDC143C);
        b.setBackground(d);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
