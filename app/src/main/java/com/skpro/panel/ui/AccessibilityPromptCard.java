package com.skpro.panel.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.skpro.panel.aim.SKAccessibilityService;

/**
 * Explainer card for the gesture-injection service: one-time enable in
 * system settings, live connection status, and a tap target that asks the
 * host activity to open the Accessibility settings screen.
 * Fully programmatic — framework widgets only.
 */
public class AccessibilityPromptCard extends LinearLayout {

    public interface Host {
        void onOpenAccessibilitySettings();
    }

    private final TextView status;
    private Host host;

    public AccessibilityPromptCard(Context c) {
        this(c, null);
    }

    public AccessibilityPromptCard(Context c, AttributeSet a) {
        super(c, a);
        setOrientation(VERTICAL);
        int pad = dp(14);
        setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6141414);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0x2200E5FF);
        setBackground(bg);

        TextView title = new TextView(c);
        title.setText("AIM GESTURES (ACCESSIBILITY)");
        title.setTextColor(0xFF00E5FF);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.12f);
        addView(title);

        TextView body = new TextView(c);
        body.setText("One-time enable: Settings > Accessibility > SK PRO PANEL. "
                + "The service only injects tap gestures — it never reads "
                + "screen content (window reading is disabled in its config).");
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

        TextView action = makeActionButton(c, "OPEN ACCESSIBILITY SETTINGS");
        action.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (host != null) host.onOpenAccessibilitySettings();
            }
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(12);
        addView(action, ap);
    }

    public void setHost(Host h) { host = h; }

    /** Re-check on every onResume so the status is always live. */
    public void refreshStatus() {
        boolean on = SKAccessibilityService.isConnected();
        status.setText(on ? "SERVICE CONNECTED — gestures available"
                : "SERVICE OFF — one-time enable needed");
        status.setTextColor(on ? 0xFF00E676 : 0xFFFF5370);
    }

    private TextView makeActionButton(Context c, String label) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFF00E5FF);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setClickable(true);
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x1A00E5FF);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), 0xFF00E5FF);
        b.setBackground(d);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
  }
