package com.skpro.panel.prefs;

/**
 * Every persisted setting key used by SK PRO PANEL. Grouped by feature.
 * Values live in one SharedPreferences file so the overlay service can
 * restore the exact panel state after process death.
 */
public final class PrefsKeys {

    public static final String FILE = "skpro_settings";

    // Overlay panel window position (persisted drag position)
    public static final String PANEL_X = "overlay_panel_x";
    public static final String PANEL_Y = "overlay_panel_y";

    // Crosshair
    public static final String CROSSHAIR_ENABLED = "crosshair_enabled";
    public static final String CROSSHAIR_STYLE = "crosshair_style";
    public static final String CROSSHAIR_COLOR = "crosshair_color";
    public static final String CROSSHAIR_SIZE_DP = "crosshair_size_dp";
    public static final String CROSSHAIR_THICKNESS_DP = "crosshair_thickness_dp";
    public static final String CROSSHAIR_GAP_DP = "crosshair_gap_dp";

    // FOV circle
    public static final String FOV_ENABLED = "fov_enabled";
    public static final String FOV_RADIUS_DP = "fov_radius_dp";
    public static final String FOV_COLOR = "fov_color";
    public static final String FOV_FILL_ALPHA = "fov_fill_alpha";

    // Device HUD
    public static final String HUD_ENABLED = "hud_enabled";

    // Screen ESP — key reserved now, window wiring lands with the esp package
    public static final String ESP_ENABLED = "esp_enabled";

    private PrefsKeys() { }
}
