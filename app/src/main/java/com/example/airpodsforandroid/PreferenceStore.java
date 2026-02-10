package com.example.airpodsforandroid;

import android.content.Context;
import android.content.SharedPreferences;

public class PreferenceStore {
    private static final String PREFS = "airpods_prefs";
    public static final String KEY_AUTO_POPUP = "auto_popup";
    public static final String KEY_NOTIFICATION = "notification";

    private final SharedPreferences prefs;

    public PreferenceStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isAutoPopupEnabled() {
        return prefs.getBoolean(KEY_AUTO_POPUP, true);
    }

    public boolean isNotificationEnabled() {
        return prefs.getBoolean(KEY_NOTIFICATION, true);
    }

    public void setAutoPopupEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_POPUP, enabled).apply();
    }

    public void setNotificationEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_NOTIFICATION, enabled).apply();
    }
}
