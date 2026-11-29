package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.PrivacySettings;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

/** Owner-only privacy settings under users/{uid}/settings/privacy. */
public final class PrivacySettingsRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private CollectionReference settings(String uid) {
        return db.collection("users").document(uid).collection("settings");
    }

    public DocumentReference document(String uid) {
        return settings(uid).document("privacy");
    }

    public String currentUserId() {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    public Task<PrivacySettings> get(String uid) {
        return document(uid).get().continueWith(task ->
                task.isSuccessful() ? PrivacySettings.from(task.getResult()) : PrivacySettings.defaults());
    }

    public Task<PrivacySettings> getMine() {
        String uid = currentUserId();
        return get(uid);
    }

    public ListenerRegistration observe(String uid, EventListener<PrivacySettings> listener) {
        return document(uid).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                return;
            }
            listener.onEvent(PrivacySettings.from(snapshot), null);
        });
    }

    public ListenerRegistration observeMine(EventListener<PrivacySettings> listener) {
        return observe(currentUserId(), listener);
    }

    public Task<Boolean> isReadReceiptsEnabled() {
        return getMine().continueWith(task -> task.isSuccessful()
                && task.getResult() != null && task.getResult().isReadReceipts());
    }

    public Task<Void> save(String uid, PrivacySettings settings) {
        if (!settings.isValid()) {
            throw new IllegalArgumentException("Invalid privacy settings");
        }
        var data = settings.toMap();
        data.put("updatedAt", FieldValue.serverTimestamp());
        return document(uid).set(data);
    }

    public Task<Void> saveMine(PrivacySettings settings) {
        return save(currentUserId(), settings);
    }

    public Task<Void> setReadReceipts(boolean enabled, OnCompleteListener<Void> callback) {
        Task<Void> task = document(currentUserId()).update("readReceipts", enabled,
                "updatedAt", FieldValue.serverTimestamp());
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
        return task;
    }
}
