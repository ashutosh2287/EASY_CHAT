package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Per-sender notification mute state. Stored only on this device, keyed by the
 * sender's user id, which is the id present in incoming 1-to-1 FCM data payloads.
 */
public final class ChatNotificationPrefs {

    private static final String PREFS_NAME = "easychat_chat_prefs";
    private static final String KEY_PREFIX = "muted_until_";

    private ChatNotificationPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void mute(Context context, String userId, long expiryMillis) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        prefs(context).edit().putLong(KEY_PREFIX + userId, expiryMillis).apply();
    }

    public static void unmute(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        prefs(context).edit().remove(KEY_PREFIX + userId).apply();
    }

    public static long getMutedUntil(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return 0L;
        }
        return prefs(context).getLong(KEY_PREFIX + userId, 0L);
    }

    public static boolean isMuted(Context context, String userId) {
        long until = getMutedUntil(context, userId);
        if (until == Long.MAX_VALUE) {
            return true;
        }
        if (until > System.currentTimeMillis()) {
            return true;
        }
        if (until > 0L) {
            unmute(context, userId);
        }
        return false;
    }
}
