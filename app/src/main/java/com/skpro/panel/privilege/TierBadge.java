package com.skpro.panel.privilege;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

import com.skpro.panel.ui.ThemeManager;

/**
 * Small pill badge shown in the overlay panel header. Renders the
 * currently active privilege tier with tier-matched stroke + tint.
 * Label is honest: BASIC / SHIZUKU / ROOT — never claims a higher
 * tier than detection returned.
 */
public final class TierBadge extends AppCompatTextView {

    private final GradientDrawable pill = new GradientDrawable();
    private PrivilegeTier tier = PrivilegeTier.NONE;

    public TierBadge(Context c) { super(c); init(); }
    public TierBadge(Context c, AttributeSet a) { super(c, a); init(); }
    public TierBadge(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        setTypeface(Typeface.DEFAULT_BOLD);
        setTextSize(11f);
        int h = (int) ThemeManager.dp(getContext(), 6);
        int v = (int) ThemeManager.dp(getContext(), 3);
        setPadding(h, v, h, v);
        applyTier();
    }

    public void set(PrivilegeTier t) {
        tier = (t == null) ? PrivilegeTier.NONE : t;
        applyTier();
    }

    public PrivilegeTier getTier() {
        return tier;
    }

    private void applyTier() {
        int accent = ThemeManager.tierColor(tier);
        String label;
        switch (tier) {
            case ROOT:    label = "ROOT";    break;
            case SHIZUKU: label = "SHIZUKU"; break;
            default:      label = "BASIC";   break;
        }
        setText(label);

        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(ThemeManager.dp(getContext(), 8));
        pill.setColor(ThemeManager.withAlpha(accent, 0x2E));
        pill.setStroke((int) ThemeManager.dp(getContext(), 1), accent);
        setBackground(pill);

        setTextColor(accent == ThemeManager.TIER_NONE
                ? ThemeManager.TEXT_PRIMARY : accent);
        setContentDescription("Active tier: " + label);
    }
          }
