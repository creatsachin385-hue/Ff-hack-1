package com.skpro.panel;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.skpro.panel.panel.OverlayService;
import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.TierDetector;
import com.skpro.panel.ui.ThemeManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Entry screen: shows live privilege tier, honest capability matrix and
 * quick actions. When overlay permission is available the floating
 * panel service is started automatically; the notification stays as the
 * manual show/hide/stop control surface.
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQ_POST_NOTIFICATIONS = 100;
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    private View tierDot;
    private TextView tierValue;
    private TextView tierDescription;
    private TextView tierLastCheck;
    private TextView capabilitiesText;
    private Button btnRecheck;
    private Button btnShizuku;
    private Button btnOverlaySettings;

    private boolean lastKnownOverlayGranted = false;
    private final SimpleDateFormat clock =
            new SimpleDateFormat("HH:mm:ss", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tierDot = findViewById(R.id.tierDot);
        tierValue = findViewById(R.id.tierValue);
        tierDescription = findViewById(R.id.tierDescription);
        tierLastCheck = findViewById(R.id.tierLastCheck);
        capabilitiesText = findViewById(R.id.capabilitiesText);
        btnRecheck = findViewById(R.id.btnRecheck);
        btnShizuku = findViewById(R.id.btnShizuku);
        btnOverlaySettings = findViewById(R.id.btnOverlaySettings);

        requestNotificationPermissionIfNeeded();

        btnRecheck.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runTierCheck(); }
        });
        btnShizuku.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOrInstallShizuku(); }
        });
        btnOverlaySettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOverlaySettings(); }
        });

        lastKnownOverlayGranted = Settings.canDrawOverlays(this);
        if (lastKnownOverlayGranted && !OverlayService.isRunning()) {
            OverlayService.start(this);
        }

        runTierCheck();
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

    private void runTierCheck() {
        btnRecheck.setEnabled(false);
        tierLastCheck.setText("Checking…");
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
