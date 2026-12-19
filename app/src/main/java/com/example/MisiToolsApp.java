package com.example;

import android.app.Application;

import com.google.android.material.color.DynamicColors;

/**
 * Application entry point enabling wallpaper-adaptive Material You dynamic colors
 * across all activities on Android 12+ (API 31+).
 */
public class MisiToolsApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DynamicColors.applyToActivitiesIfAvailable(this);
    }
}
