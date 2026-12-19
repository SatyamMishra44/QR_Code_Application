package com.satyam.qrapp;

import android.app.Application;

import com.satyam.qrapp.data.AppPreferences;

/**
 * Applies saved user theme preference cleanly before any Activity inflates.
 */
public class SafeQrApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppPreferences prefs = new AppPreferences(this);
        AppPreferences.applyThemeMode(prefs.getThemeMode());
    }
}
