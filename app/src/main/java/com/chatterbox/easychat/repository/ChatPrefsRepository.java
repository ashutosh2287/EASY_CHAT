package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.ChatPrefs;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/** Owner-only chat preferences; one document per conversation id. */
public class ChatPrefsRepository {

    /** Cap the prefs mirror so a long-lived account never re-reads the whole collection. */
    private static final int CHAT_PREFS_OBSERVE_LIMIT = 100;

    private final FirebaseFirestore db;

    public ChatPrefsRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public CollectionReference getChatPrefs(String uid) {
        validateId(uid);
        return db.collection("users").document(uid).collection("chatPrefs");
    }

    public ListenerRegistration observeChatPrefs(String uid, EventListener<QuerySnapshot> listener) {
        return observeChatPrefs(uid, CHAT_PREFS_OBSERVE_LIMIT, listener);
    }

    public ListenerRegistration observeChatPrefs(String uid, int limit,
                                                 EventListener<QuerySnapshot> listener) {
        return getChatPrefs(uid).limit(limit).addSnapshotListener(listener);
    }

    public Task<Void> setPinned(String uid, String conversationId, boolean pinned) {
        return writeFlag(uid, conversationId, "pinned", pinned);
    }

    public Task<Void> setArchived(String uid, String conversationId, boolean archived) {
        return writeFlag(uid, conversationId, "archived", archived);
    }

    /** A null/zero expiry removes the mute; Long.MAX_VALUE is clamped to a real Date. */
    public Task<Void> setMutedUntil(String uid, String conversationId, Long expiryMillis,
                                    OnCompleteListener<Void> callback) {
        DocumentReference ref = reference(uid, conversationId);
        Task<Void> task = ref.get().continueWithTask(snapshotTask -> {
            ChatPrefs current = ChatPrefs.from(snapshotTask.getResult());
            Map<String, Object> data = new HashMap<>();
            data.put("pinned", current.isPinned());
            data.put("archived", current.isArchived());
            data.put("updatedAt", FieldValue.serverTimestamp());
            if (expiryMillis == null || expiryMillis <= 0L) {
                data.put("mutedUntil", null);
            } else {
                data.put("mutedUntil", new Timestamp(
                        new Date(ChatPrefs.clampExpiry(expiryMillis))));
            }
            return ref.set(data);
        });
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
        return task;
    }

    private Task<Void> writeFlag(String uid, String conversationId, String key, boolean value) {
        DocumentReference ref = reference(uid, conversationId);
        return ref.get().continueWithTask(snapshotTask -> {
            ChatPrefs current = ChatPrefs.from(snapshotTask.getResult());
            Map<String, Object> data = new HashMap<>();
            data.put("pinned", current.isPinned());
            data.put("archived", current.isArchived());
            data.put("mutedUntil", current.getMutedUntil());
            data.put("updatedAt", FieldValue.serverTimestamp());
            data.put(key, value);
            return ref.set(data);
        });
    }

    private DocumentReference reference(String uid, String conversationId) {
        validateId(uid);
        validateId(conversationId);
        return db.collection("users").document(uid)
                .collection("chatPrefs").document(conversationId);
    }

    private static void validateId(String id) {
        if (id == null || id.isEmpty() || id.length() > ChatPrefs.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Invalid chat preference id");
        }
    }
}
