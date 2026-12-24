package com.ssalab.logger.ui.theme;

import android.content.Context;
import androidx.appcompat.app.AppCompatDelegate;

/** Appearance is persisted independently of the device and session settings. */
public final class ThemePreferences {
    private static final String PREFS = "appearance";
    private static final String MODE = "night_mode";
    private ThemePreferences() { }

    public static int getMode(Context context) {
        int mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        return normalize(mode);
    }

    public static void saveMode(Context context, int mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(MODE, normalize(mode)).apply();
    }

    private static int normalize(int mode) {
        return mode == AppCompatDelegate.MODE_NIGHT_NO || mode == AppCompatDelegate.MODE_NIGHT_YES
                ? mode : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }
}
