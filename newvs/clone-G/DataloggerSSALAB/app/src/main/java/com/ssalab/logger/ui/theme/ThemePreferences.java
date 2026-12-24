package com.ssalab.logger.ui.theme;

import android.content.Context;

/* JADX INFO: loaded from: classes6.dex */
public final class ThemePreferences {
    private static final String MODE = "night_mode";
    private static final String PREFS = "appearance";

    private ThemePreferences() {
    }

    public static int getMode(Context context) {
        return normalize(context.getSharedPreferences(PREFS, 0).getInt(MODE, -1));
    }

    private static int normalize(int i) {
        if (i == 1 || i == 2) {
            return i;
        }
        return -1;
    }

    public static void saveMode(Context context, int i) {
        context.getSharedPreferences(PREFS, 0).edit().putInt(MODE, normalize(i)).apply();
    }
}
