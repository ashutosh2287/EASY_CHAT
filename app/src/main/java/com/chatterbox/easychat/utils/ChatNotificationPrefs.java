package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.chatterbox.easychat.model.ChatPrefs;
import com.chatterbox.easychat.repository.ChatPrefsRepository;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Single check point for conversation mutes. The source of truth is Firestore;
 * legacy device-local values are migrated on first read and then removed.
 */
public final class ChatNotificationPrefs {

    private static final String TAG = "ChatNotificationPrefs";
    private static final String PREFS_NAME = "easychat_chat_prefs";
    private static final String KEY_PREFIX = "muted_until_";
    private static final long READ_TIMEOUT_SECONDS = 2L;

    private static final Map<String, ChatPrefs> CACHE = new ConcurrentHashMap<>();
    private static ListenerRegistration listener;
    private static String observedUid;
    private static ChatPrefsRepository repository;
    private static Runnable onChanged;

    private ChatNotificationPrefs() {
    }

    private static ChatPrefsRepository repository() {
        if (repository == null) {
            repository = new ChatPrefsRepository();
        }
        return repository;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Keeps the in-memory mirror warm for UI and notification checks. */
    public static void startObserving(String uid) {
        startObserving(uid, null);
    }

    public static void startObserving(String uid, Runnable changed) {
        if (uid == null || uid.isEmpty()) {
            return;
        }
        if (uid.equals(observedUid)) {
            onChanged = changed;
            return;
        }
        stopObserving();
        observedUid = uid;
        onChanged = changed;
        listener = repository().observeChatPrefs(uid,
                (QuerySnapshot snapshots, FirebaseFirestoreException error) -> {
            if (error != null || snapshots == null) {
                return;
            }
            CACHE.clear();
            for (DocumentSnapshot snapshot : snapshots.getDocuments()) {
                CACHE.put(snapshot.getId(), ChatPrefs.from(snapshot));
            }
            if (onChanged != null) {
                onChanged.run();
            }
        });
    }

    public static void stopObserving() {
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        observedUid = null;
        onChanged = null;
        CACHE.clear();
    }

    public static Map<String, ChatPrefs> snapshot() {
        return new HashMap<>(CACHE);
    }

    /** UI path: never blocks; falls back to an unmigrated local value only. */
    public static boolean isMutedCached(Context context, String conversationId, String legacyKey) {
        ChatPrefs prefs = cached(conversationId);
        if (prefs != null) {
            return prefs.isMuted(System.currentTimeMillis());
        }
        long legacy = legacyMutedUntil(context, conversationId, legacyKey);
        return legacy > System.currentTimeMillis();
    }

    /** FCM path: one bounded read when the process has no live listener. */
    public static boolean isMuted(Context context, String conversationId, String legacyKey) {
        long now = System.currentTimeMillis();
        ChatPrefs prefs = cached(conversationId);
        if (prefs != null) {
            return prefs.isMuted(now);
        }
        long legacy = legacyMutedUntil(context, conversationId, legacyKey);
        if (legacy > now) {
            migrateLegacy(context, conversationId, legacy);
            return true;
        }
        String uid = currentUid();
        if (uid == null || conversationId == null || conversationId.isEmpty()) {
            return false;
        }
        try {
            DocumentSnapshot snapshot = Tasks.await(
                    repository().getChatPrefs(uid).document(conversationId).get(),
                    READ_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            prefs = ChatPrefs.from(snapshot);
            CACHE.put(conversationId, prefs);
            return prefs.isMuted(now);
        } catch (Exception error) {
            Log.w(TAG, "Mute lookup failed; showing the notification", error);
            return false;
        }
    }

    public static void mute(Context context, String conversationId, String legacyKey,
                            long expiryMillis) {
        writeMute(context, conversationId, legacyKey,
                expiryMillis <= 0L ? null : ChatPrefs.clampExpiry(expiryMillis));
    }

    public static void unmute(Context context, String conversationId, String legacyKey) {
        writeMute(context, conversationId, legacyKey, null);
    }

    private static void writeMute(Context context, String conversationId, String legacyKey,
                                  Long expiryMillis) {
        String uid = currentUid();
        if (uid == null || conversationId == null || conversationId.isEmpty()) {
            return;
        }
        repository().setMutedUntil(uid, conversationId, expiryMillis, task -> {
            if (!task.isSuccessful()) {
                Log.w(TAG, "Failed to save chat mute", task.getException());
                return;
            }
            clearLegacy(context, conversationId);
            clearLegacy(context, legacyKey);
        });
    }

    private static void migrateLegacy(Context context, String conversationId, long expiryMillis) {
        String uid = currentUid();
        if (uid == null || conversationId == null || conversationId.isEmpty()) {
            return;
        }
        repository().setMutedUntil(uid, conversationId, expiryMillis, task -> {
            if (task.isSuccessful()) {
                clearLegacy(context, conversationId);
            }
        });
    }

    private static ChatPrefs cached(String conversationId) {
        return conversationId == null ? null : CACHE.get(conversationId);
    }

    private static long legacyMutedUntil(Context context, String conversationId, String legacyKey) {
        long fromConversation = readLegacy(context, conversationId);
        long fromSender = readLegacy(context, legacyKey);
        return Math.max(fromConversation, fromSender);
    }

    private static long readLegacy(Context context, String key) {
        if (key == null || key.isEmpty()) {
            return 0L;
        }
        return prefs(context).getLong(KEY_PREFIX + key, 0L);
    }

    private static void clearLegacy(Context context, String key) {
        if (key == null || key.isEmpty()) {
            return;
        }
        prefs(context).edit().remove(KEY_PREFIX + key).apply();
    }

    private static String currentUid() {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        return auth.getCurrentUser() == null ? null : auth.getCurrentUser().getUid();
    }
}
