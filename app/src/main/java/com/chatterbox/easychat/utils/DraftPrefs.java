package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Date;
import java.util.Map;

/**
 * Device-local draft storage per conversation. Drafts are unsent composer text saved
 * locally so they survive process death. Capped at 5000 characters; drafts older than
 * 30 days are dropped on read and write.
 */
public final class DraftPrefs {

    private static final String PREFS = "easychat_drafts";
    private static final String KEY_PREFIX = "draft_";
    private static final long MAX_CHARS = 5000;
    private static final long MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000;

    static String getPrefsName() {
        return PREFS;
    }

    static String getKeyPrefix() {
        return KEY_PREFIX;
    }

    private DraftPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Returns the stored draft text for a conversation, or null if none or expired. */
    public static String getDraft(Context context, String chatroomId) {
        if (chatroomId == null || chatroomId.isEmpty()) {
            return null;
        }
        SharedPreferences p = prefs(context);
        long savedAt = p.getLong(KEY_PREFIX + chatroomId + "_at", 0L);
        if (savedAt == 0L || System.currentTimeMillis() - savedAt > MAX_AGE_MS) {
            clearDraft(context, chatroomId);
            return null;
        }
        return p.getString(KEY_PREFIX + chatroomId, null);
    }

    /** Saves a draft for a conversation. Truncates to 5000 characters. Empty string clears the draft. */
    public static void saveDraft(Context context, String chatroomId, String text) {
        if (chatroomId == null || chatroomId.isEmpty()) {
            return;
        }
        if (text == null || text.isEmpty()) {
            clearDraft(context, chatroomId);
            return;
        }
        if (text.length() > MAX_CHARS) {
            text = text.substring(0, (int) MAX_CHARS);
        }
        SharedPreferences.Editor editor = prefs(context).edit();
        editor.putString(KEY_PREFIX + chatroomId, text);
        editor.putLong(KEY_PREFIX + chatroomId + "_at", System.currentTimeMillis());
        editor.apply();
    }

    /** Removes the stored draft for a conversation. */
    public static void clearDraft(Context context, String chatroomId) {
        if (chatroomId == null || chatroomId.isEmpty()) {
            return;
        }
        SharedPreferences.Editor editor = prefs(context).edit();
        editor.remove(KEY_PREFIX + chatroomId);
        editor.remove(KEY_PREFIX + chatroomId + "_at");
        editor.apply();
    }

    /** Removes every draft older than 30 days. Call on app start. */
    public static void pruneExpired(Context context) {
        Map<String, ?> all = prefs(context).getAll();
        long now = System.currentTimeMillis();
        SharedPreferences.Editor editor = prefs(context).edit();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(KEY_PREFIX) || !key.endsWith("_at")) {
                continue;
            }
            String chatroomId = key.substring(KEY_PREFIX.length(),
                    key.length() - "_at".length());
            long savedAt = (Long) entry.getValue();
            if (now - savedAt > MAX_AGE_MS) {
                editor.remove(KEY_PREFIX + chatroomId);
                editor.remove(key);
            }
        }
        editor.apply();
    }
}
