package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** Device-local app lock preferences; never stored in Firestore. */
public final class AppLockState {

    public static final long IMMEDIATE = 0L;
    public static final long ONE_MINUTE = 60_000L;
    public static final long FIVE_MINUTES = 300_000L;

    private static final String PREFS = "easychat_prefs";
    private static final String KEY_ENABLED = "app_lock_enabled";
    private static final String KEY_DELAY_MS = "app_lock_delay_ms";
    private static final String KEY_SCREEN_PRIVACY = "app_lock_screen_privacy";
    private static final String KEY_BACKGROUND_MS = "app_lock_background_ms";

    private AppLockState() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        SharedPreferences.Editor editor = prefs(context).edit().putBoolean(KEY_ENABLED, enabled);
        if (!enabled) {
            editor.putLong(KEY_BACKGROUND_MS, 0L);
        }
        editor.apply();
    }

    public static long delayMs(Context context) {
        return prefs(context).getLong(KEY_DELAY_MS, ONE_MINUTE);
    }

    public static void setDelayMs(Context context, long delayMs) {
        prefs(context).edit().putLong(KEY_DELAY_MS, delayMs).apply();
    }

    public static boolean isScreenPrivacy(Context context) {
        return prefs(context).getBoolean(KEY_SCREEN_PRIVACY, false);
    }

    public static void setScreenPrivacy(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_SCREEN_PRIVACY, enabled).apply();
    }

    public static long lastBackgroundMs(Context context) {
        return prefs(context).getLong(KEY_BACKGROUND_MS, 0L);
    }

    public static void markBackground(Context context) {
        prefs(context).edit().putLong(KEY_BACKGROUND_MS, System.currentTimeMillis()).apply();
    }

    public static void clearBackground(Context context) {
        prefs(context).edit().putLong(KEY_BACKGROUND_MS, 0L).apply();
    }
}
