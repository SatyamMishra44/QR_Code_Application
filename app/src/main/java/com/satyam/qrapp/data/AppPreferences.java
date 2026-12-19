package com.satyam.qrapp.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Local SharedPreferences wrapper storing user appearance and scanner preferences.
 */
public class AppPreferences {

    private static final String PREFS_NAME = "qr_studio_prefs";

    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_VIBRATE_ON_SCAN = "vibrate_on_scan";
    private static final String KEY_AUTO_COPY = "auto_copy";
    private static final String KEY_QR_ONLY = "qr_only";
    private static final String KEY_USE_FRONT_CAMERA = "use_front_camera";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    private final SharedPreferences prefs;

    public AppPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
        applyThemeMode(mode);
    }

    public static void applyThemeMode(int mode) {
        switch (mode) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case THEME_SYSTEM:
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public boolean isVibrateOnScan() {
        return prefs.getBoolean(KEY_VIBRATE_ON_SCAN, true);
    }

    public void setVibrateOnScan(boolean enabled) {
        prefs.edit().putBoolean(KEY_VIBRATE_ON_SCAN, enabled).apply();
    }

    public boolean isAutoCopyEnabled() {
        return prefs.getBoolean(KEY_AUTO_COPY, false);
    }

    public void setAutoCopyEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_COPY, enabled).apply();
    }

    public boolean isQrOnlyMode() {
        return prefs.getBoolean(KEY_QR_ONLY, false);
    }

    public void setQrOnlyMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_QR_ONLY, enabled).apply();
    }

    public boolean isUseFrontCamera() {
        return prefs.getBoolean(KEY_USE_FRONT_CAMERA, false);
    }

    public void setUseFrontCamera(boolean enabled) {
        prefs.edit().putBoolean(KEY_USE_FRONT_CAMERA, enabled).apply();
    }
}
