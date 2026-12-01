package com.skpro.panel.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.skpro.panel.MainActivity;
import com.skpro.panel.R;
import com.skpro.panel.esp.EspConfig;
import com.skpro.panel.esp.EspConsentHolder;
import com.skpro.panel.esp.EspEngine;
import com.skpro.panel.esp.EspEngineFactory;
import com.skpro.panel.esp.EspRenderer;
import com.skpro.panel.esp.EspState;
import com.skpro.panel.esp.EspTarget;
import com.skpro.panel.esp.ScreenEspEngine;
import com.skpro.panel.panel.privilege.PermissionAutoGrant;
import com.skpro.panel.prefs.PrefsKeys;
import com.skpro.panel.prefs.SettingsRepository;
import com.skpro.panel.privilege.PrivilegeTier;
import com.skpro.panel.privilege.TierBadge;
import com.skpro.panel.privilege.TierDetector;
import com.skpro.panel.ui.CrosshairView;
import com.skpro.panel.ui.FovCircleView;
import com.skpro.panel.ui.PerformanceHud;
import com.skpro.panel.ui.ThemeManager;
import com.skpro.panel.util.CrashReporter;

import java.util.List;

/**
 * Owns every TYPE_APPLICATION_OVERLAY window the panel shows: the
 * control panel itself, the custom crosshair, the FOV circle, the
 * device-only performance HUD and the ESP renderer.
 *
 * ESP lifecycle: the switch arms the engine chain via
 * EspEngineFactory.startBest on a worker thread. The MediaProjection
 * consent result arrives through EspConsentHolder (granted in
 * MainActivity). On Android 14+ the service upgrades its foreground
 * type to specialUse|mediaProjection only while the ESP engine is
 * active, then reverts — a mediaProjection-typed FGS without a live
 * projection is killed by the system after a timeout.
 *
 * Failures are never silent: caught exceptions go to CrashReporter and
 * lastError; engine state changes render in the panel's espStatus line.
 */
public final class OverlayService extends Service {

    public static final String ACTION_START = "com.skpro.panel.panel.START";
    public static final String ACTION_SHOW_PANEL = "com.skpro.panel.panel.SHOW_PANEL";
    public static final String ACTION_HIDE_PANEL = "com.skpro.panel.panel.HIDE_PANEL";
    public static final String ACTION_STOP = "com.skpro.panel.panel.STOP";

    private static final int NOTIF_ID = 1001;

    private static volatile boolean running = false;

    /** Last build failure description, rendered by MainActivity. */
    public static volatile String lastError = null;

    private WindowManager wm;
    private SettingsRepository settings;
    private Handler mainHandler;

    private View panelView;
    private View crosshairView;
    private View fovView;
    private View hudView;
    private View espView;
    private EspRenderer espRenderer;

    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams crosshairParams;
    private WindowManager.LayoutParams fovParams;
    private WindowManager.LayoutParams hudParams;
    private WindowManager.LayoutParams espParams;

    private boolean windowsBuilt = false;

    private Switch swEsp;
    private TextView espStatus;

    private EspConfig espConfig;
    private volatile EspEngine espEngine;
    private volatile boolean espStarting = false;
    private Runnable espToggleRunnable;

    private int fgsTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;

    // drag bookkeeping
    private int dragStartX;
    private int dragStartY;
    private float dragTouchX;
    private float dragTouchY;

    public static boolean isRunning() {
        return running;
    }

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, OverlayService.class);
        i.setAction(ACTION_START);
        ContextCompat.startForegroundService(ctx, i);
    }

    public static void stop(Context ctx) {
        if (!running) return;
        Intent i = new Intent(ctx, OverlayService.class);
        i.setAction(ACTION_STOP);
        ctx.startService(i);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        settings = SettingsRepository.get(this);
        mainHandler = new Handler(Looper.getMainLooper());
        espConfig = new EspConfig();
        goForeground();
        ensureWindows();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final String action =
                (intent == null || intent.getAction() == null)
                        ? ACTION_START : intent.getAction();

        // Re-issue with the CURRENT type set so ESP's mediaProjection
        // type survives SHOW/HIDE notification actions.
        goForeground();

        switch (action) {
            case ACTION_STOP:
                stopEspInternal();
                stopServiceGracefully();
                return START_NOT_STICKY;
            case ACTION_HIDE_PANEL:
                hidePanelWindow();
                break;
            case ACTION_SHOW_PANEL:
            case ACTION_START:
            default:
                ensureWindows();
                break;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopEspInternal();
        removeAllWindows();
        running = false;
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // Foreground + notification
    // ------------------------------------------------------------------

    private void goForeground() {
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        final String channelId = getString(R.string.overlay_notif_channel);
        NotificationChannel ch = new NotificationChannel(
                channelId,
                getString(R.string.overlay_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);

        Notification notif = buildNotification(channelId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, fgsTypes);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void setFgsTypes(int types) {
        if (fgsTypes == types) return;
        fgsTypes = types;
        goForeground();
    }

    private Notification buildNotification(String channelId) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pOpen = PendingIntent.getActivity(
                this, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.overlay_notif_title))
                .setContentText(getString(R.string.overlay_notif_text))
                .setContentIntent(pOpen)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, "Show Panel", servicePI(ACTION_SHOW_PANEL, 2))
                .addAction(0, "Hide Panel", servicePI(ACTION_HIDE_PANEL, 3))
                .addAction(0, "Stop", servicePI(ACTION_STOP, 4))
                .build();
    }

    private PendingIntent servicePI(String action, int rc) {
        Intent i = new Intent(this, OverlayService.class);
        i.setAction(action);
        return PendingIntent.getForegroundService(
                this, rc, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    // ------------------------------------------------------------------
    // Window lifecycle
    // ------------------------------------------------------------------

    private LayoutInflater getOverlayInflater() {
        return LayoutInflater.from(
                new ContextThemeWrapper(this, R.style.Theme_SkPro));
    }

    private void ensureWindows() {
        if (windowsBuilt) {
            refreshTierBadge();
            applyAllToggles();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            attemptAutoGrantThenBuild();
            return;
        }
        buildWindows();
    }

    private void attemptAutoGrantThenBuild() {
        if (!PermissionAutoGrant.canAutoGrant(this)) {
            setFailure("no overlay permission and no Shizuku to auto-grant");
            Toast.makeText(this,
                    "Overlay permission missing — open the app to grant it",
                    Toast.LENGTH_LONG).show();
            stopServiceGracefully();
            return;
        }
        Toast.makeText(this,
                "Auto-granting overlay permission via Shizuku…",
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                Exception err = null;
                try {
                    ok = PermissionAutoGrant.grantOverlay(OverlayService.this);
                } catch (Exception e) {
                    err = e;
                }
                final boolean fOk = ok;
                final Exception fErr = err;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (fOk) {
                            buildWindows();
                        } else {
                            if (fErr != null) {
                                CrashReporter.record(
                                        "OverlayService.autoGrant", fErr);
                            }
                            setFailure("Shizuku auto-grant failed"
                                    + (fErr != null
                                        ? (": " + fErr.getClass().getSimpleName())
                                        : ""));
                            Toast.makeText(OverlayService.this,
                                    "Auto-grant failed — grant manually",
                                    Toast.LENGTH_LONG).show();
                            stopServiceGracefully();
                        }
                    }
                });
            }
        }, "skpro-autogrant").start();
    }

    private void buildWindows() {
        try {
            buildPanel();
            buildCrosshair();
            buildFov();
            buildHud();
            buildEsp();
            windowsBuilt = true;
            lastError = null;
            refreshTierBadge();
            applyAllToggles();
        } catch (Throwable t) {
            CrashReporter.record("OverlayService.buildWindows", t);
            setFailure(t.getClass().getSimpleName()
                    + (t.getMessage() != null
                        ? (": " + t.getMessage()) : ""));
            Toast.makeText(this,
                    "Panel error: " + lastError, Toast.LENGTH_LONG).show();
            removeAllWindows();
            stopServiceGracefully();
        }
    }

    private static void setFailure(String msg) {
        lastError = msg;
    }

    private void stopServiceGracefully() {
        removeAllWindows();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void removeAllWindows() {
        removeIfAttached(panelView);
        removeIfAttached(crosshairView);
        removeIfAttached(fovView);
        removeIfAttached(hudView);
        removeIfAttached(espView);
        windowsBuilt = false;
    }

    private void removeIfAttached(View v) {
        if (v != null && v.getParent() != null) {
            try {
                wm.removeView(v);
            } catch (Exception ignored) { }
        }
    }

    private void syncWindow(View v, WindowManager.LayoutParams p,
                            boolean enabled) {
        boolean attached = v.getParent() != null;
        if (enabled && !attached) {
            wm.addView(v, p);
        } else if (enabled && attached) {
            wm.updateViewLayout(v, p);
        } else if (!enabled && attached) {
            wm.removeView(v);
        }
    }

    // ------------------------------------------------------------------
    // Panel window
    // ------------------------------------------------------------------

    private void buildPanel() {
        panelView = getOverlayInflater()
                .inflate(R.layout.overlay_panel, null);

        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = settings.getInt(PrefsKeys.PANEL_X, 40);
        panelParams.y = settings.getInt(PrefsKeys.PANEL_Y, 160);

        wm.addView(panelView, panelParams);

        View header = panelView.findViewById(R.id.panelHeader);
        header.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dragStartX = panelParams.x;
                        dragStartY = panelParams.y;
                        dragTouchX = ev.getRawX();
                        dragTouchY = ev.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelParams.x = dragStartX
                                + (int) (ev.getRawX() - dragTouchX);
                        panelParams.y = dragStartY
                                + (int) (ev.getRawY() - dragTouchY);
                        clampPanel();
                        wm.updateViewLayout(panelView, panelParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        settings.setInt(PrefsKeys.PANEL_X, panelParams.x);
                        settings.setInt(PrefsKeys.PANEL_Y, panelParams.y);
                        return true;
                    default:
                        return false;
                }
            }
        });

        bindSwitch(panelView.findViewById(R.id.swCrosshair),
                PrefsKeys.CROSSHAIR_ENABLED, false, new Runnable() {
                    @Override public void run() { applyCrosshairWindow(); }
                });
        bindSwitch(panelView.findViewById(R.id.swFov),
                PrefsKeys.FOV_ENABLED, false, new Runnable() {
                    @Override public void run() { applyFovWindow(); }
                });
        bindSwitch(panelView.findViewById(R.id.swHud),
                PrefsKeys.HUD_ENABLED, false, new Runnable() {
                    @Override public void run() { applyHudWindow(); }
                });

        swEsp = panelView.findViewById(R.id.swEsp);
        espStatus = panelView.findViewById(R.id.espStatus);
        espToggleRunnable = new Runnable() {
            @Override public void run() { applyEspWindow(); }
        };
        bindSwitch(swEsp, PrefsKeys.ESP_ENABLED, false, espToggleRunnable);

        panelView.findViewById(R.id.btnHide).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) { hidePanelWindow(); }
                });
        panelView.findViewById(R.id.btnPanelClose).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        stopEspInternal();
                        stopServiceGracefully();
                    }
                });
    }

    private void bindSwitch(Switch s, String key, boolean def,
                            final Runnable onChange) {
        s.setOnCheckedChangeListener(null);
        s.setChecked(settings.getBoolean(key, def));
        s.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(
                            CompoundButton buttonView, boolean isChecked) {
                        settings.setBoolean(key, isChecked);
                        onChange.run();
                    }
                });
    }

    /** Re-sets the ESP switch without re-triggering the toggle. */
    private void setSwitchQuiet(Switch s, boolean checked) {
        s.setOnCheckedChangeListener(null);
        s.setChecked(checked);
        s.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(
                            CompoundButton buttonView, boolean isChecked) {
                        settings.setBoolean(PrefsKeys.ESP_ENABLED, isChecked);
                        if (espToggleRunnable != null) espToggleRunnable.run();
                    }
                });
    }

    private void refreshTierBadge() {
        if (panelView == null) return;
        TierBadge badge = panelView.findViewById(R.id.tierBadge);
        if (badge != null) {
            PrivilegeTier t = TierDetector.detect(false);
            badge.set(t == null ? PrivilegeTier.NONE : t);
        }
    }

    private void hidePanelWindow() {
        if (panelView != null && panelView.getParent() != null) {
            wm.removeView(panelView);
        }
    }

    private void clampPanel() {
        try {
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            int pw = panelView.getMeasuredWidth() > 0
                    ? panelView.getMeasuredWidth()
                    : ThemeManager.dpi(this, 280);
            int ph = panelView.getMeasuredHeight() > 0
                    ? panelView.getMeasuredHeight()
                    : ThemeManager.dpi(this, 320);
            int maxW = Math.max(0, b.width() - pw);
            int maxH = Math.max(0, b.height() - ph);
            if (panelParams.x < 0) panelParams.x = 0;
            if (panelParams.y < 0) panelParams.y = 0;
            if (panelParams.x > maxW) panelParams.x = maxW;
            if (panelParams.y > maxH) panelParams.y = maxH;
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------
    // Crosshair / FOV / HUD windows
    // ------------------------------------------------------------------

    private void buildCrosshair() {
        crosshairView = getOverlayInflater()
                .inflate(R.layout.overlay_crosshair, null);
        crosshairParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        crosshairParams.gravity = Gravity.TOP | Gravity.START;
    }

    private void buildFov() {
        fovView = getOverlayInflater()
                .inflate(R.layout.overlay_fov, null);
        fovParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        fovParams.gravity = Gravity.TOP | Gravity.START;
    }

    private void buildHud() {
        hudView = getOverlayInflater()
                .inflate(R.layout.overlay_hud, null);
        hudParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        hudParams.gravity = Gravity.TOP | Gravity.START;
        hudParams.x = ThemeManager.dpi(this, 12);
        hudParams.y = ThemeManager.dpi(this, 56);
    }

    private void applyCrosshairWindow() {
        if (!windowsBuilt) return;
        boolean enabled =
                settings.getBoolean(PrefsKeys.CROSSHAIR_ENABLED, false);
        if (enabled) {
            CrosshairView cv =
                    crosshairView.findViewById(R.id.crosshairView);
            cv.setStyle(settings.getInt(PrefsKeys.CROSSHAIR_STYLE, 0));
            cv.setColor(settings.getInt(
                    PrefsKeys.CROSSHAIR_COLOR, ThemeManager.CRIMSON));
            cv.setSizePx(ThemeManager.dpi(this,
                    settings.getInt(PrefsKeys.CROSSHAIR_SIZE_DP, 28)));
            cv.setThicknessPx(ThemeManager.dpi(this,
                    settings.getInt(PrefsKeys.CROSSHAIR_THICKNESS_DP, 3)));
            cv.setGapPx(ThemeManager.dpi(this,
                    settings.getInt(PrefsKeys.CROSSHAIR_GAP_DP, 6)));
        }
        syncWindow(crosshairView, crosshairParams, enabled);
    }

    private void applyFovWindow() {
        if (!windowsBuilt) return;
        boolean enabled = settings.getBoolean(PrefsKeys.FOV_ENABLED, false);
        if (enabled) {
            FovCircleView fv = fovView.findViewById(R.id.fovCircleView);
            fv.setRadiusPx(ThemeManager.dpi(this,
                    settings.getInt(PrefsKeys.FOV_RADIUS_DP, 120)));
            fv.setColor(settings.getInt(
                    PrefsKeys.FOV_COLOR, ThemeManager.CYAN));
            fv.setFillAlpha(
                    settings.getInt(PrefsKeys.FOV_FILL_ALPHA, 40));
        }
        syncWindow(fovView, fovParams, enabled);
    }

    private void applyHudWindow() {
        if (!windowsBuilt) return;
        boolean enabled = settings.getBoolean(PrefsKeys.HUD_ENABLED, false);
        syncWindow(hudView, hudParams, enabled);
    }

    private void applyAllToggles() {
        applyCrosshairWindow();
        applyFovWindow();
        applyHudWindow();
        applyEspWindow();
    }

    // ------------------------------------------------------------------
    // ESP window + engine
    // ------------------------------------------------------------------

    private void buildEsp() {
        espView = getOverlayInflater()
                .inflate(R.layout.overlay_esp, null);
        espRenderer = new EspRenderer(this);
        View container = espView.findViewById(R.id.espContainer);
        if (container instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) container).addView(espRenderer,
                    new android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        }
        espParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        espParams.gravity = Gravity.TOP | Gravity.START;
    }

    private final EspEngine.Listener espListener = new EspEngine.Listener() {
        @Override
        public void onTargets(EspEngine engine, List<EspTarget> targets) {
            if (engine != espEngine || espRenderer == null) return;
            if (engine instanceof ScreenEspEngine) {
                ScreenEspEngine se = (ScreenEspEngine) engine;
                final int fw = se.getFrameWidth();
                final int fh = se.getFrameHeight();
                if (fw > 0 && fh > 0) espRenderer.setFrameSize(fw, fh);
            }
            espRenderer.setTargets(targets);
        }

        @Override
        public void onStateChanged(final EspEngine engine,
                                   final EspState state,
                                   final String reason) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    setEspStatusText("ESP: " + engine.getName()
                            + " " + state.name() + " — " + reason);
                    if (state == EspState.FAILED) {
                        stopEspInternal();
                        settings.setBoolean(PrefsKeys.ESP_ENABLED, false);
                        if (swEsp != null) setSwitchQuiet(swEsp, false);
                        syncWindow(espView, espParams, false);
                        Toast.makeText(OverlayService.this,
                                "ESP stopped: " + reason,
                                Toast.LENGTH_LONG).show();
                        setFgsTypes(
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                    }
                }
            });
        }
    };

    private void applyEspWindow() {
        if (!windowsBuilt) return;
        boolean enabled = settings.getBoolean(PrefsKeys.ESP_ENABLED, false);
        if (enabled && espEngine == null && !espStarting) {
            armEsp();
        } else if (!enabled && (espEngine != null || espStarting)) {
            stopEspInternal();
            setFgsTypes(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        }
        syncWindow(espView, espParams, enabled);
    }

    private void armEsp() {
        if (!EspConsentHolder.hasConsent()) {
            settings.setBoolean(PrefsKeys.ESP_ENABLED, false);
            if (swEsp != null) setSwitchQuiet(swEsp, false);
            setEspStatusText("ESP: consent needed — open SK PRO PANEL");
            Toast.makeText(this,
                    "Screen ESP needs capture consent — open the app once",
                    Toast.LENGTH_LONG).show();
            syncWindow(espView, espParams, false);
            return;
        }
        espStarting = true;
        setEspStatusText("ESP: starting engine chain…");
        setFgsTypes(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        final EspConfig cfg = espConfig;
        final EspEngine.Listener listener = espListener;
        final int code = EspConsentHolder.getCode();
        final Intent data = EspConsentHolder.getData();

        new Thread(new Runnable() {
            @Override
            public void run() {
                // Hand consent to the screen engine before the factory
                // walks the chain (screen engine is chain member 1-2).
                for (EspEngine e : EspEngineFactory.createChain(
                        OverlayService.this)) {
                    if (e instanceof ScreenEspEngine) {
                        ((ScreenEspEngine) e).setConsent(code, data);
                    }
                }
                final EspEngine started =
                        EspEngineFactory.startBest(
                                OverlayService.this, cfg, listener);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        espStarting = false;
                        espEngine = started;
                        if (started == null) {
                            settings.setBoolean(PrefsKeys.ESP_ENABLED, false);
                            if (swEsp != null) setSwitchQuiet(swEsp, false);
                            setEspStatusText(
                                    "ESP: no engine could start on this tier");
                            syncWindow(espView, espParams, false);
                            setFgsTypes(ServiceInfo
                                    .FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                        } else {
                            setEspStatusText("ESP: "
                                    + started.getName() + " armed");
                        }
                    }
                });
            }
        }, "skpro-esp-arm").start();
    }

    private void stopEspInternal() {
        final EspEngine e = espEngine;
        espEngine = null;
        espStarting = false;
        if (e != null) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        e.stop();
                    } catch (Throwable ignored) { }
                }
            }, "skpro-esp-stop").start();
        }
        if (espRenderer != null) {
            espRenderer.setTargets(null);
        }
        setEspStatusText(null);
    }

    private void setEspStatusText(String s) {
        if (espStatus == null) return;
        if (s == null || s.length() == 0) {
            espStatus.setVisibility(View.GONE);
        } else {
            espStatus.setVisibility(View.VISIBLE);
            espStatus.setText(s);
        }
    }
    }
