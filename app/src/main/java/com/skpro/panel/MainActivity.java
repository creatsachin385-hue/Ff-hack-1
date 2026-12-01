package com.skpro.panel;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.skpro.panel.esp.EspConsentHolder;
import com.skpro.panel.panel.OverlayService;
import com.skpro.panel.prefs.PrefsKeys;
import com.skpro.panel.prefs.SettingsRepository;
import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.TierDetector;
import com.skpro.panel.ui.ThemeManager;
import com.skpro.panel.util.CrashReporter;

import rikka.shizuku.Shizuku;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Entry screen: live privilege tier, honest capability matrix, quick
 * actions, panel status line and a crash/error viewer. Shizuku
 * permission is requested in-app; the MediaProjection consent for the
 * screen ESP engine is requested here whenever ESP is enabled but no
 * valid consent exists (the service itself cannot show the system
 * consent dialog).
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQ_POST_NOTIFICATIONS = 100;
    private static final int REQ_ESP_CONSENT = 200;
    private static final int SHIZUKU_REQUEST_CODE = 10001;
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    private View tierDot;
    private TextView tierValue;
    private TextView tierDescription;
    private TextView tierLastCheck;
    private TextView panelStatus;
    private TextView capabilitiesText;
    private Button btnRecheck;
    private Button btnShizuku;
    private Button btnOverlaySettings;
    private Button btnCrash;

    private boolean lastKnownOverlayGranted = false;
    private boolean espConsentDialogShowing = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clock =
            new SimpleDateFormat("HH:mm:ss", Locale.US);

    private final Runnable statusRecheck = new Runnable() {
        @Override public void run() { updatePanelStatus(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        CrashReporter.AppHolder.set(this);

        tierDot = findViewById(R.id.tierDot);
        tierValue = findViewById(R.id.tierValue);
        tierDescription = findViewById(R.id.tierDescription);
        tierLastCheck = findViewById(R.id.tierLastCheck);
        panelStatus = findViewById(R.id.panelStatus);
        capabilitiesText = findViewById(R.id.capabilitiesText);
        btnRecheck = findViewById(R.id.btnRecheck);
        btnShizuku = findViewById(R.id.btnShizuku);
        btnOverlaySettings = findViewById(R.id.btnOverlaySettings);
        btnCrash = findViewById(R.id.btnCrash);

        requestNotificationPermissionIfNeeded();

        // Must be registered before any requestPermission call.
        Shizuku.addRequestPermissionResultListener(
                new Shizuku.OnRequestPermissionResultListener() {
                    @Override
                    public void onRequestPermissionResult(
                            int requestCode, int grantResult) {
                        if (requestCode == SHIZUKU_REQUEST_CODE
                                && grantResult
                                        == PackageManager.PERMISSION_GRANTED) {
                            TierDetector.reset();
                            runTierCheck();
                        }
                    }
                });

        btnRecheck.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runTierCheck(); }
        });
        btnShizuku.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!tryShizukuRequest()) {
                    openOrInstallShizuku();
                }
            }
        });
        btnOverlaySettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOverlaySettings(); }
        });
        btnCrash.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showCrashDialog(); }
        });

        lastKnownOverlayGranted = Settings.canDrawOverlays(this);
        if (lastKnownOverlayGranted && !OverlayService.isRunning()) {
            OverlayService.start(this);
        }

        runTierCheck();
        updatePanelStatus();
        // Service start is async — re-check once it has had time to bind.
        mainHandler.postDelayed(statusRecheck, 2500);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean granted = Settings.canDrawOverlays(this);
        // Grant just happened (user came back from system settings):
        // bring the panel up without pressing anything.
        if (granted && !lastKnownOverlayGranted && !OverlayService.isRunning()) {
            OverlayService.start(this);
        }
        lastKnownOverlayGranted = granted;
        updatePanelStatus();
        maybeRequestEspConsent();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(statusRecheck);
        super.onDestroy();
    }

    /**
     * Fires the system screen-capture consent dialog when the user has
     * ESP enabled but no valid consent is held (never granted, or
     * consumed by the previous session — Android 14+ consent is
     * single-use). One dialog per resume; no loops.
     */
    private void maybeRequestEspConsent() {
        if (espConsentDialogShowing) return;
        if (!SettingsRepository.get(this)
                .getBoolean(PrefsKeys.ESP_ENABLED, false)) return;
        if (EspConsentHolder.hasConsent()) return;
        try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) getSystemService(
                            Context.MEDIA_PROJECTION_SERVICE);
            if (mpm == null) return;
            espConsentDialogShowing = true;
            startActivityForResult(
                    mpm.createScreenCaptureIntent(), REQ_ESP_CONSENT);
        } catch (Exception e) {
            espConsentDialogShowing = false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ESP_CONSENT) {
            espConsentDialogShowing = false;
            if (resultCode == RESULT_OK && data != null) {
                EspConsentHolder.put(resultCode, data);
                Toast.makeText(this,
                        "Capture consent granted — toggle Screen ESP in the panel",
                        Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this,
                        "Capture denied — Screen ESP stays off",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    /**
     * Persistent, honest panel state line: RUNNING / STARTING / BLOCKED
     * / ERROR. ERROR never disappears on its own.
     */
    private void updatePanelStatus() {
        if (panelStatus == null) return;
        boolean overlay = Settings.canDrawOverlays(this);
        boolean running = OverlayService.isRunning();
        String error = OverlayService.lastError;

        if (error != null) {
            panelStatus.setText("PANEL: ERROR — " + error
                    + "\nTap VIEW LAST CRASH for details, then RECHECK TIER");
            panelStatus.setTextColor(0xFFDC143C);
        } else if (overlay && running) {
            panelStatus.setText("PANEL: RUNNING — floating panel is active");
            panelStatus.setTextColor(0xFF2ECC71);
        } else if (overlay) {
            panelStatus.setText("PANEL: STARTING — service is launching…");
            panelStatus.setTextColor(0xFFFFA726);
            mainHandler.removeCallbacks(statusRecheck);
            mainHandler.postDelayed(statusRecheck, 2500);
        } else {
            panelStatus.setText(
                    "PANEL: BLOCKED — tap OVERLAY SETTINGS and allow");
            panelStatus.setTextColor(0xFFDC143C);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this,
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_POST_NOTIFICATIONS);
        }
    }

    /** In-app Shizuku permission request. True when a dialog was shown. */
    private boolean tryShizukuRequest() {
        try {
            if (Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission()
                            != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
                return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private void runTierCheck() {
        btnRecheck.setEnabled(false);
        tierLastCheck.setText("Checking…");
        tryShizukuRequest();
        new Thread(new Runnable() {
            @Override
            public void run() {
                TierDetector.reset();
                final PrivilegeTier tier = TierDetector.detect(true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnRecheck.setEnabled(true);
                        renderTier(tier);
                        updatePanelStatus();
                    }
                });
            }
        }, "skpro-tier-check").start();
    }

    private void renderTier(PrivilegeTier tier) {
        final PrivilegeTier t = tier == null ? PrivilegeTier.NONE : tier;
        final int accent = ThemeManager.tierColor(t);

        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(accent);
        tierDot.setBackground(dot);

        tierValue.setText(label(t));
        tierValue.setTextColor(accent);
        tierDescription.setText(description(t));
        tierLastCheck.setText("Last check: " + clock.format(new Date()));
        capabilitiesText.setText(buildCapabilities(t));

        btnShizuku.setVisibility(t.atLeast(PrivilegeTier.SHIZUKU)
                ? View.GONE : View.VISIBLE);
    }

    private static String label(PrivilegeTier t) {
        switch (t) {
            case ROOT:    return "ROOT";
            case SHIZUKU: return "SHIZUKU";
            default:      return "BASIC";
        }
    }

    private static String description(PrivilegeTier t) {
        switch (t) {
            case ROOT:
                return "Full privilege: root memory ESP + native aim + all overlays.";
            case SHIZUKU:
                return "Shell access via Shizuku: memory ESP + permission auto-grants.";
            default:
                return "No shell access: overlay tools + screen ESP only.";
        }
    }

    private String buildCapabilities(PrivilegeTier t) {
        StringBuilder sb = new StringBuilder();
        add(sb, "Custom Crosshair", true);
        add(sb, "FOV Circle", true);
        add(sb, "Device HUD", true);
        add(sb, "Screen ESP (MediaProjection)", true);
        add(sb, "Overlay Auto-Grant", t.atLeast(PrivilegeTier.SHIZUKU));
        add(sb, "Battery Whitelist", t.atLeast(PrivilegeTier.SHIZUKU));
        add(sb, "Accessibility Auto-Enable", t.atLeast(PrivilegeTier.SHIZUKU));
        add(sb, "Shizuku Memory ESP", t.atLeast(PrivilegeTier.SHIZUKU));
        add(sb, "Root Memory ESP", t == PrivilegeTier.ROOT);
        add(sb, "Firebase VIP Login", true);
        return sb.toString();
    }

    private static void add(StringBuilder sb, String name, boolean ok) {
        sb.append(ok ? "[OK] " : "[--] ").append(name).append('\n');
    }

    private void showCrashDialog() {
        if (!CrashReporter.hasCrash(this)) {
            Toast.makeText(this,
                    "No crash recorded", Toast.LENGTH_SHORT).show();
            return;
        }
        final String log = CrashReporter.readLast(this);

        TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11f);
        int pad = ThemeManager.dpi(this, 16);
        tv.setPadding(pad, pad, pad, pad);
        tv.setText(log == null ? "(unreadable)" : log);
        tv.setTextIsSelectable(true);

        ScrollView sv = new ScrollView(this);
        sv.addView(tv);

        new AlertDialog.Builder(this)
                .setTitle("Last crash / error")
                .setView(sv)
                .setPositiveButton("COPY",
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        copyToClipboard(log);
                    }
                })
                .setNeutralButton("CLOSE", null)
                .setNegativeButton("DELETE",
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        CrashReporter.clear(MainActivity.this);
                        Toast.makeText(MainActivity.this,
                                "Log deleted", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void copyToClipboard(String s) {
        if (s == null) return;
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(
                        ClipData.newPlainText("skpro_crash", s));
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) { }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Overlay settings unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void openOrInstallShizuku() {
        try {
            Intent launch = getPackageManager()
                    .getLaunchIntentForPackage(SHIZUKU_PKG);
            if (launch != null) {
                startActivity(launch);
                return;
            }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("market://details?id=" + SHIZUKU_PKG)));
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://play.google.com/store/apps/details?id="
                                + SHIZUKU_PKG)));
            }
        } catch (Exception e) {
            Toast.makeText(this,
                    "Could not open Shizuku", Toast.LENGTH_SHORT).show();
        }
    }
            }
