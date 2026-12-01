package com.skpro.panel.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Horizontal chip selector for the aim engine tier:
 * AUTO / GESTURE / SHIZUKU / ROOT.
 * Persists the choice in the dedicated aim prefs file ("skpro_aim") so the
 * whole aim stack stays self-contained. Framework widgets only.
 */
public class EngineSelectorView extends LinearLayout {

    public static final int ENGINE_AUTO = 0;
    public static final int ENGINE_GESTURE = 1;
    public static final int ENGINE_SHIZUKU = 2;
    public static final int ENGINE_ROOT = 3;

    public static final String[] ENGINE_LABELS =
            {"AUTO", "GESTURE", "SHIZUKU", "ROOT"};

    private static final String PREF_FILE = "skpro_aim";
    private static final String KEY = "aim_engine_select";

    public interface OnEnginePicked {
        void onPicked(int engine);
    }

    private final TextView[] chips = new TextView[4];
    private int selectedEngine;
    private OnEnginePicked listener;

    public EngineSelectorView(Context c) {
        this(c, null);
    }

    public EngineSelectorView(Context c, AttributeSet a) {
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
        title.setText("AIM ENGINE");
        title.setTextColor(0xFF00E5FF);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.15f);
        addView(title);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        rp.topMargin = dp(10);
        addView(row, rp);

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView chip = new TextView(c);
            chip.setText(ENGINE_LABELS[i]);
            chip.setTextSize(12);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setGravity(Gravity.CENTER);
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(idx, true); }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            if (i > 0) cp.leftMargin = dp(8);
            row.addView(chip, cp);
            chips[i] = chip;
        }

        SharedPreferences p = c.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
        selectedEngine = p.getInt(KEY, ENGINE_AUTO);
        if (selectedEngine < 0 || selectedEngine > 3) selectedEngine = ENGINE_AUTO;
        refreshChips();
    }

    public int getSelected() { return selectedEngine; }

    public void setOnEnginePicked(OnEnginePicked l) { listener = l; }

    public void select(int engine, boolean notify) {
        if (engine < 0 || engine > 3) engine = ENGINE_AUTO;
        selectedEngine = engine;
        getContext().getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .edit().putInt(KEY, engine).apply();
        refreshChips();
        if (notify && listener != null) listener.onPicked(engine);
    }

    private void refreshChips() {
        for (int i = 0; i < 4; i++) {
            boolean on = (i == selectedEngine);
            GradientDrawable d = new GradientDrawable();
            d.setColor(on ? 0x2600E5FF : 0x14141414);
            d.setCornerRadius(dp(12));
            d.setStroke(dp(1), on ? 0xFF00E5FF : 0xFF3A3A3A);
            chips[i].setBackground(d);
            chips[i].setTextColor(on ? 0xFF00E5FF : 0xFF888888);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
          }
