package com.skpro.panel.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.skpro.panel.aim.AccessibilityAimEngine;
import com.skpro.panel.aim.AimConfig;
import com.skpro.panel.aim.AimEngine;
import com.skpro.panel.aim.AimResult;
import com.skpro.panel.aim.RootAimEngine;
import com.skpro.panel.aim.SHIM_UNUSED;
import com.skpro.panel.aim.ShizukuAimEngine;
import com.skpro.panel.aim.SKAccessibilityService;
import com.skpro.panel.esp.EspConsentHolder;

import java.util.concurrent.TimeUnit;

/**
 * Setup + live-test surface for the aim stack (fully programmatic UI).
 *
 * Honest scope: the aim engines need an ESP target feed to pick real aim
 * points — that bridge is wired inside the final overlay build. Until then
 * the TEST TAP button verifies the injection path of the selected engine
 * by tapping the screen centre, exactly where the crosshair sits.
 */
public class AimTrainerActivity extends Activity {

    private static final int REQ_SCREEN_CONSENT = 300;

    private AimConfig config;

    private EngineSelectorView engineSelector;
    private MediaProjectionPromptCard screenCard;
    private AccessibilityPromptCard accCard;
    private Switch swEnabled;
    private Switch swHeadshot;
    private TextView fovValue;
    private TextView intervalValue;
    private TextView btnNearest;
    private TextView btnLargest;
    private TextView btnStartStop;
    private TextView btnTestTap;
    private TextView btnPanic;
    private TextView statusLine;
    private TextView resultLine;

    private AimEngine currentEngine;
    private boolean aimRunning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = AimConfig.load(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0A0A0A);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(24));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("AIM TRAINER");
        title.setTextColor(0xFF00E5FF);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.12f);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Engine pick, permissions and live injection test. "
                + "Target feed comes from the panel ESP in the final build.");
        sub.setTextColor(0xFF888888);
        sub.setTextSize(12);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(4);
        root.addView(sub, sp);

        // --- engine selector card ---
        engineSelector = new EngineSelectorView(this);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        ep.topMargin = dp(14);
        root.addView(engineSelector, ep);
        engineSelector.setOnEnginePicked(new EngineSelectorView.OnEnginePicked() {
            @Override public void onPicked(int engine) {
                stopAim();
                statusLine.setText("ENGINE: " + engineLabel(engine)
                        + " — stopped, press START AIM");
            }
        });

        // --- screen access card ---
        screenCard = new MediaProjectionPromptCard(this);
        root.addView(screenCard, cardParams());
        screenCard.setHost(new MediaProjectionPromptCard.Host() {
            @Override public void onGrantScreenAccessClicked() {
                MediaProjectionManager mpm = (MediaProjectionManager)
                        getSystemService(MEDIA_PROJECTION_SERVICE);
                startActivityForResult(mpm.createScreenCaptureIntent(),
                        REQ_SCREEN_CONSENT);
            }
        });

        // --- accessibility card ---
        accCard = new AccessibilityPromptCard(this);
        root.addView(accCard, cardParams());
        accCard.setHost(new AccessibilityPromptCard.Host() {
            @Override public void onOpenAccessibilitySettings() {
                try {
                    startActivity(new Intent(
                            android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Throwable ignored) { }
            }
        });

        // --- switches ---
        swEnabled = addSwitch(root, "AIM ENABLED", config.enabled);
        swEnabled.setOnCheckedChangeListener(new Switch.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b,
                                                   boolean on) {
                config.enabled = on;
                config.save(AimTrainerActivity.this);
            }
        });

        swHeadshot = addSwitch(root, "HEADSHOT PRIORITY (top of box)",
                config.headshotPriority);
        swHeadshot.setOnCheckedChangeListener(
                new Switch.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b,
                                                   boolean on) {
                config.headshotPriority = on;
                config.save(AimTrainerActivity.this);
            }
        });

        // --- target mode chips ---
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.topMargin = dp(14);
        root.addView(modeRow, mp);

        TextView modeTitle = new TextView(this);
        modeTitle.setText("TARGET MODE");
        modeTitle.setTextColor(0xFF00E5FF);
        modeTitle.setTextSize(12);
        modeTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams mtp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        mtp.topMargin = dp(14);
        root.addView(modeTitle, mtp);

        btnNearest = makeChip("NEAREST");
        btnLargest = makeChip("LARGEST");
        modeRow.addView(btnNearest);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = dp(8);
        modeRow.addView(btnLargest, gap);
        btnNearest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setMode(AimConfig.MODE_NEAREST_CROSSHAIR); }
        });
        btnLargest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setMode(AimConfig.MODE_LARGEST_TARGET); }
        });
        refreshModeChips();

        // --- FOV slider ---
        fovValue = addSlider(root, "AIM FOV", 40, 1500, config.aimFovPx,
                new SliderCallback() {
                    @Override public void onValueChanged(int v) {
                        config.aimFovPx = v;
                        config.save(AimTrainerActivity.this);
                    }
                });

        // --- interval slider ---
        intervalValue = addSlider(root, "SHOT INTERVAL (ms)", 100, 1000,
                config.shotIntervalMs, new SliderCallback() {
                    @Override public void onValueChanged(int v) {
                        config.shotIntervalMs = v;
                        config.save(AimTrainerActivity.this);
                    }
                });

        // --- action buttons ---
        btnStartStop = makeButton("START AIM", 0xFF00E5FF);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sp2.topMargin = dp(16);
        root.addView(btnStartStop, sp2);
        btnStartStop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (aimRunning) stopAim(); else startAim();
            }
        });

        btnTestTap = makeButton("TEST TAP (SCREEN CENTRE)", 0xFF00E5FF);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(10);
        root.addView(btnTestTap, tp);
        btnTestTap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { testTapCentre(); }
        });

        btnPanic = makeButton("PANIC KILLSWITCH", 0xFFDC143C);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        pp.topMargin = dp(10);
        root.addView(btnPanic, pp);
        btnPanic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePanic(); }
        });

        // --- status ---
        statusLine = new TextView(this);
        statusLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusLine.setTextSize(13);
        statusLine.setTextColor(0xFF00E676);
        statusLine.setText("AIM: IDLE");
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        stp.topMargin = dp(16);
        root.addView(statusLine, stp);

        resultLine = new TextView(this);
        resultLine.setTypeface(Typeface.MONOSPACE);
        resultLine.setTextSize(12);
        resultLine.setTextColor(0xFF888888);
        resultLine.setText("");
        root.addView(resultLine);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        accCard.refreshStatus();
        screenCard.setStatus(EspConsentHolder.hasConsent()
                ? "SCREEN ACCESS GRANTED (this session)"
                : "SCREEN ACCESS NOT GRANTED", EspConsentHolder.hasConsent());
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopAim();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAim();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SCREEN_CONSENT) {
            if (resultCode == RESULT_OK && data != null) {
                EspConsentHolder.put(requestCode, resultCode, data);
                screenCard.setStatus("SCREEN ACCESS GRANTED (this session)", true);
            } else {
                screenCard.setStatus("SCREEN ACCESS DENIED", false);
            }
        }
    }

    private void startAim() {
        stopAim();
        AimEngine engine = resolveEngine();
        if (engine == null) {
            statusLine.setText("AIM: no engine available");
            statusLine.setTextColor(0xFFFF5370);
            return;
        }
        engine.setListener(new AimEngine.Listener() {
            @Override public void onAimStateChanged(boolean running, String line) {
                statusLine.setText(line);
                statusLine.setTextColor(running ? 0xFF00E676 : 0xFFFF5370);
            }
            @Override public void onAimResult(AimResult r) {
                resultLine.setText(r.summary());
            }
        });
        engine.start();
        currentEngine = engine;
        aimRunning = true;
        btnStartStop.setText("STOP AIM");
    }

    private void stopAim() {
        AimEngine e = currentEngine;
        currentEngine = null;
        aimRunning = false;
        btnStartStop.setText("START AIM");
        if (e != null) e.stop();
    }

    /** AUTO resolves by tier; explicit chip wins. Never returns null silently. */
    private AimEngine resolveEngine() {
        int sel = engineSelector.getSelected();
        if (sel == EngineSelectorView.ENGINE_AUTO) {
            if (SKAccessibilityService.isConnected()) {
                sel = EngineSelectorView.ENGINE_GESTURE;
            } else if (shizukuReady()) {
                sel = EngineSelectorView.ENGINE_SHIZUKU;
            } else {
                sel = EngineSelectorView.ENGINE_ROOT;
            }
        }
        switch (sel) {
            case EngineSelectorView.ENGINE_GESTURE:
                return new AccessibilityAimEngine(this, config);
            case EngineSelectorView.ENGINE_SHIZUKU:
                return new ShizukuAimEngine(this, config);
            default:
                return new RootAimEngine(this, config);
        }
    }

    private boolean shizukuReady() {
        try {
            Class<?> c = Class.forName("rikka.shizuku.Shizuku");
            Object ping = c.getDeclaredMethod("pingBinder").invoke(null);
            if (!Boolean.TRUE.equals(ping)) return false;
            Object perm = c.getDeclaredMethod("checkSelfPermission").invoke(null);
            return Integer.valueOf(0).equals(perm);
        } catch (Throwable t) {
            return false;
        }
    }

    /** One-shot injection probe at the crosshair point (screen centre). */
    private void testTapCentre() {
        int cx = getResources().getDisplayMetrics().widthPixels / 2;
        int cy = getResources().getDisplayMetrics().heightPixels / 2;
        int sel = engineSelector.getSelected();
        if (sel == EngineSelectorView.ENGINE_AUTO) {
            sel = SKAccessibilityService.isConnected()
                    ? EngineSelectorView.ENGINE_GESTURE
                    : (shizukuReady() ? EngineSelectorView.ENGINE_SHIZUKU
                        : EngineSelectorView.ENGINE_ROOT);
        }
        boolean ok;
        String tag;
        switch (sel) {
            case EngineSelectorView.ENGINE_GESTURE:
                ok = SKAccessibilityService.dispatchTap(cx, cy, 80);
                tag = "GESTURE";
                break;
            case EngineSelectorView.ENGINE_SHIZUKU:
                ok = shellTap(cx, cy, true);
                tag = "SHIZUKU";
                break;
            default:
                ok = shellTap(cx, cy, false);
                tag = "ROOT";
                break;
        }
        resultLine.setText(tag + " TEST TAP @ " + cx + "," + cy + " — "
                + (ok ? "DISPATCHED" : "REJECTED (check engine health)"));
        resultLine.setTextColor(ok ? 0xFF00E676 : 0xFFFF5370);
    }

    /** Shell tap for SHIZUKU (via Shizuku) or ROOT (via su). */
    private boolean shellTap(int x, int y, boolean viaShizuku) {
        String cmd = "input swipe " + x + " " + y + " " + x + " " + y + " 80";
        try {
            Process p;
            if (viaShizuku) {
                Class<?> c = Class.forName("rikka.shizuku.Shizuku");
                java.lang.reflect.Method m = c.getDeclaredMethod("newProcess",
                        String[].class, java.util.Map.class, String.class);
                m.setAccessible(true);
                p = (Process) m.invoke(null,
                        new String[]{"sh", "-c", cmd}, null, null);
            } else {
                p = Runtime.getRuntime().exec("su");
                java.io.DataOutputStream os =
                        new java.io.DataOutputStream(p.getOutputStream());
                os.writeBytes(cmd);
                os.writeBytes("\nexit\n");
                os.flush();
            }
            boolean done = p.waitFor(2500L, TimeUnit.MILLISECONDS);
            if (!done) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private void togglePanic() {
        if (AimEngine.PANIC_TRIGGERED) {
            AimEngine.clearPanic();
            btnPanic.setText("PANIC KILLSWITCH");
            resultLine.setText("PANIC CLEARED — aim may start again");
            resultLine.setTextColor(0xFF00E676);
        } else {
            AimEngine.triggerPanic();
            stopAim();
            config.enabled = false;
            config.save(this);
            swEnabled.setChecked(false);
            btnPanic.setText("CLEAR PANIC");
            resultLine.setText("PANIC — all gestures blocked until cleared");
            resultLine.setTextColor(0xFFFF5370);
        }
    }

    private void setMode(int mode) {
        config.targetMode = mode;
        config.save(this);
        refreshModeChips();
    }

    private void refreshModeChips() {
        boolean nearest = config.targetMode == AimConfig.MODE_NEAREST_CROSSHAIR;
        chipState(btnNearest, nearest);
        chipState(btnLargest, !nearest);
    }

    // ---------- programmatic widget helpers ----------

    private interface SliderCallback {
        void onValueChanged(int v);
    }

    private Switch addSwitch(LinearLayout parent, String label, boolean initial) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(0xFFE0E0E0);
        sw.setTextSize(14);
        sw.setPadding(0, dp(10), 0, dp(10));
        sw.setChecked(initial);
        sw.setThumbTintList(ColorStateList.valueOf(0xFF00E5FF));
        sw.setTrackTintList(ColorStateList.valueOf(0xFF3A3A3A));
        parent.addView(sw, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return sw;
    }

    private TextView addSlider(LinearLayout parent, String label,
                               int min, int max, int value, SliderCallback cb) {
        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(0xFF00E5FF);
        title.setTextSize(12);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(14);
        parent.addView(title, tp);

        final TextView valueView = new TextView(this);
        valueView.setText(String.valueOf(value));
        valueView.setTextColor(0xFFE0E0E0);
        valueView.setTextSize(13);
        valueView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        vp.topMargin = dp(4);
        parent.addView(valueView, vp);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, Math.min(max, value) - min));
        bar.setProgressTintList(ColorStateList.valueOf(0xFF00E5FF));
        bar.setThumbTintList(ColorStateList.valueOf(0xFF00E5FF));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(6);
        parent.addView(bar, bp);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress,
                                                    boolean fromUser) {
                int v = progress + min;
                valueView.setText(String.valueOf(v));
                cb.onValueChanged(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        return valueView;
    }

    private TextView makeChip(String label) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(12);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(dp(14), dp(8), dp(14), dp(8));
        chip.setGravity(Gravity.CENTER);
        chip.setClickable(true);
        chipState(chip, false);
        return chip;
    }

    private void chipState(TextView chip, boolean on) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(on ? 0x2600E5FF : 0x14141414);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), on ? 0xFF00E5FF : 0xFF3A3A3A);
        chip.setBackground(d);
        chip.setTextColor(on ? 0xFF00E5FF : 0xFF888888);
    }

    private TextView makeButton(String label, int color) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(color);
        b.setPadding(dp(12), dp(14), dp(12), dp(14));
        b.setClickable(true);
        GradientDrawable d = new GradientDrawable();
        d.setColor((color & 0x00FFFFFF) | 0x1A000000);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), color);
        b.setBackground(d);
        return b;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(14);
        return p;
    }

    private String engineLabel(int engine) {
        return EngineSelectorView.ENGINE_LABELS[
                Math.max(0, Math.min(3, engine))];
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
  }
