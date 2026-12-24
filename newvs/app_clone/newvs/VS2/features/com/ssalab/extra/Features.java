package com.ssalab.extra;

import android.app.Activity;
import android.util.Log;

public final class Features {
    private Features() {}

    // Called on the UI thread after MainActivity.setContentView().
    public static void onReady(Activity activity) {
        Log.d("SSALAB-Features", "MainActivity ready");
        // Example: android.widget.Toast.makeText(activity, "SSALAB", 0).show();
    }
}
