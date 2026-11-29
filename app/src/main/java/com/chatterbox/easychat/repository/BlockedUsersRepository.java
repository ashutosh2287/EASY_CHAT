package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Live, in-memory view of users/{me}/blocked. Blocking never touches messages. */
public class BlockedUsersRepository {

    private static final String TAG = "BlockedUsersRepository";
    private static final Set<String> CACHE = Collections.synchronizedSet(new HashSet<>());

    public interface OnChangeListener {
        void onChanged(Set<String> blocked);
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private ListenerRegistration listener;
    private OnChangeListener changeListener;

    /** Cleared on logout so a new account never inherits the previous block set. */
    public static void clearOnLogout() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    public void start(OnChangeListener callback) {
        changeListener = callback;
        if (listener != null) {
            return;
        }
        String me = currentUserId();
        if (me == null) {
            clearAndNotify();
            return;
        }
        listener = db.collection("users").document(me).collection("blocked")
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        Log.e(TAG, "Failed to observe blocked users: " + error.getMessage());
                        return;
                    }
                    synchronized (CACHE) {
                        CACHE.clear();
                        if (snapshots != null) {
                            for (var document : snapshots.getDocuments()) {
                                CACHE.add(document.getId());
                            }
                        }
                    }
                    notifyChanged();
                });
    }

    public void stop() {
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        changeListener = null;
    }

    public boolean isBlocked(String userId) {
        if (userId == null) {
            return false;
        }
        synchronized (CACHE) {
            return CACHE.contains(userId);
        }
    }

    public Set<String> snapshot() {
        synchronized (CACHE) {
            return Collections.unmodifiableSet(new HashSet<>(CACHE));
        }
    }

    public Task<Void> block(String otherUserId) {
        if (!isValidTarget(otherUserId)) {
            return Tasks.forException(new IllegalArgumentException("Invalid user id"));
        }
        String me = currentUserId();
        if (me == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("blockedUid", otherUserId);
        data.put("createdAt", FieldValue.serverTimestamp());
        return db.collection("users").document(me).collection("blocked")
                .document(otherUserId).set(data);
    }

    public Task<Void> unblock(String otherUserId) {
        if (!isValidTarget(otherUserId)) {
            return Tasks.forException(new IllegalArgumentException("Invalid user id"));
        }
        String me = currentUserId();
        if (me == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return db.collection("users").document(me).collection("blocked")
                .document(otherUserId).delete();
    }

    private static boolean isValidTarget(String userId) {
        return userId != null && !userId.isEmpty() && !userId.equals(currentUserId());
    }

    private static String currentUserId() {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    private void clearAndNotify() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        notifyChanged();
    }

    private void notifyChanged() {
        if (changeListener != null) {
            changeListener.onChanged(snapshot());
        }
    }
}
