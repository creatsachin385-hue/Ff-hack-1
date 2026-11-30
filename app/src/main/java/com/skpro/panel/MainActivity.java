package com.skpro.panel;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.skpro.panel.prefs.PrefsKeys;
import com.skpro.panel.privilege.FeatureGate;
import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.ShizukuBridge;
import com.skpro.panel.privilege.TierDetector;
import com.skpro.panel.util.Logger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private View tierDot;
    private TextView tierValue;
    private TextView tierDescription;
    private TextView tierLastCheck;
    private TextView capabilitiesText;
    private Button btnRecheck;
    private Button btnShizuku;
    private Button btnOverlaySettings;

    private PrivilegeTier currentTier = PrivilegeTier.NONE;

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

        btnRecheck.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                recheck();
            }
        });

        btnShizuku.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openShizuku();
            }
        });

        btnOverlaySettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOverlaySettings();
            }
        });

        recheck();
    }

    @Override
    protected void onResume() {
        super.onResume();
        recheck();
    }

    private void recheck() {
        TierDetector.reset();
        currentTier = TierDetector.detect(true);
        updateTierUI(currentTier);

        SkProApp.get().prefs().putString(PrefsKeys.LAST_TIER, currentTier.label());
        SkProApp.get().prefs().putLong(PrefsKeys.LAST_TIER_MS, System.currentTimeMillis());
    }

    private void updateTierUI(PrivilegeTier tier) {
        int color;
        String label;
        String desc;

        switch (tier) {
            case ROOT:
                color = ContextCompat.getColor(this, R.color.tier_root);
                label = getString(R.string.tier_root);
                desc = getString(R.string.desc_root);
                break;
            case SHIZUKU:
                color = ContextCompat.getColor(this, R.color.tier_shizuku);
                label = getString(R.string.tier_shizuku);
                desc = getString(R.string.desc_shizuku);
                break;
            default:
                color = ContextCompat.getColor(this, R.color.tier_none);
                label = getString(R.string.tier_none);
                desc = getString(R.string.desc_none);
                break;
        }

        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        int sizePx = Math.round(14f * getResources().getDisplayMetrics().density);
        dot.setSize(sizePx, sizePx);
        tierDot.setBackground(dot);

        tierValue.setText(label);
        tierValue.setTextColor(color);
        tierDescription.setText(desc);

        String time = new SimpleDateFormat("HH:mm:ss", Locale.US)
                .format(new Date(System.currentTimeMillis()));
        tierLastCheck.setText(getString(R.string.last_check_fmt, time));

        capabilitiesText.setText(buildCapabilities(tier));

        if (tier.atLeast(PrivilegeTier.SHIZUKU)) {
            btnShizuku.setVisibility(View.GONE);
        } else if (ShizukuBridge.isInstalled(this)) {
            btnShizuku.setVisibility(View.VISIBLE);
            btnShizuku.setText(R.string.btn_shizuku);
        } else {
            btnShizuku.setVisibility(View.VISIBLE);
            btnShizuku.setText(R.string.btn_shizuku_install);
        }
    }

    private String buildCapabilities(PrivilegeTier tier) {
        StringBuilder sb = new StringBuilder();
        appendLine(sb, "OK", "Crosshair overlay");
        appendLine(sb, "OK", "FOV circle");
        appendLine(sb, "OK", "Aim trainer");
        appendLine(sb, "OK", "Performance HUD (native metrics)");
        appendLine(sb, "OK", "Screen ESP (MediaProjection)");
        appendLine(sb, "OK", "Accessibility aim (touch injection)");

        if (FeatureGate.isEnabled(tier, FeatureGate.Feature.OVERLAY_AUTO_GRANT)) {
            appendLine(sb, "OK", "Overlay auto-grant");
            appendLine(sb, "OK", "Battery whitelist + notification grant");
        } else {
            appendLine(sb, "--", "Overlay auto-grant (needs Shizuku)");
        }

        if (FeatureGate.isEnabled(tier, FeatureGate.Feature.SHIZUKU_MEMORY_ESP)) {
            appendLine(sb, "OK", "Shizuku memory ESP (device-dependent)");
        } else {
            appendLine(sb, "--", "Shizuku memory ESP (needs Shizuku)");
        }

        if (FeatureGate.isEnabled(tier, FeatureGate.Feature.ROOT_MEMORY_ESP)) {
            appendLine(sb, "OK", "Root memory ESP (native)");
            appendLine(sb, "OK", "Offscreen + world-space data");
            appendLine(sb, "OK", "Native input aim (low latency)");
        } else {
            appendLine(sb, "--", "Root memory ESP (needs root)");
        }

        return sb.toString().trim();
    }

    private void appendLine(StringBuilder sb, String mark, String text) {
        sb.append('[').append(mark).append(']').append(' ').append(text).append('\n');
    }

    private void openShizuku() {
        if (ShizukuBridge.isInstalled(this)) {
            Intent i = getPackageManager().getLaunchIntentForPackage(
                    ShizukuBridge.SHIZUKU_PKG);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } else {
                Logger.w(TAG, "shizuku launch intent null");
            }
        } else {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("market://details?id=" + ShizukuBridge.SHIZUKU_PKG));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                Intent i = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id="
                                + ShizukuBridge.SHIZUKU_PKG));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            Logger.e(TAG, "overlay settings intent failed: " + t.getMessage());
        }
    }
}
