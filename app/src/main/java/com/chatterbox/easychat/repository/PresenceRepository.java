package com.chatterbox.easychat.repository;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Last-seen lives in users/{uid}/private_data/presence. The rules gate reads on
 * the owner's lastSeen audience, so a denied read is reported as a null timestamp.
 */
public final class PresenceRepository {

    private final FirebaseFirestore db;

    public PresenceRepository() {
        db = FirebaseFirestore.getInstance();
    }

    private DocumentReference presence(String uid) {
        return db.collection("users").document(uid).collection("private_data")
                .document("presence");
    }

    /** Successful null means missing, denied, or not yet recorded. */
    public void getLastSeen(String uid, OnCompleteListener<Timestamp> callback) {
        if (uid == null || uid.isEmpty()) {
            if (callback != null) {
                callback.onComplete(Tasks.<Timestamp>forResult(null));
            }
            return;
        }
        presence(uid).get().addOnCompleteListener(task -> {
            Timestamp value = null;
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                value = task.getResult().getTimestamp("lastSeenTimestamp");
            }
            if (callback != null) {
                callback.onComplete(Tasks.forResult(value));
            }
        });
    }

    public void updateMyLastSeen(OnCompleteListener<Void> callback) {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (callback != null) {
                callback.onComplete(Tasks.forException(new IllegalStateException("Not signed in")));
            }
            return;
        }
        updateLastSeen(user.getUid()).addOnCompleteListener(task -> {
            if (callback != null) {
                callback.onComplete(task);
            }
        });
    }

    /** Owner-only write; rules reject any uid other than the caller's. */
    public Task<Void> updateLastSeen(String uid) {
        if (uid == null || uid.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("User id is required"));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("lastSeenTimestamp", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        return presence(uid).set(data);
    }
}
