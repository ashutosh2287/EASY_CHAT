package com.chatterbox.easychat.utils;

import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

/** Uploads and removes group photos at the deterministic, member-scoped path. */
public final class GroupPhotoUploader {

    public interface Callback {
        void onSuccess();

        void onFailure(Exception error);
    }

    private GroupPhotoUploader() {
    }

    public static void upload(String groupId, byte[] bytes, String uploaderId,
                              Callback callback) {
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .setCustomMetadata("uploaderId", uploaderId)
                .build();
        reference(groupId).putBytes(bytes, metadata)
                .addOnSuccessListener(task -> callback.onSuccess())
                .addOnFailureListener(callback::onFailure);
    }

    public static void delete(String groupId, Callback callback) {
        reference(groupId).delete()
                .addOnSuccessListener(task -> callback.onSuccess())
                .addOnFailureListener(callback::onFailure);
    }

    private static StorageReference reference(String groupId) {
        return FirebaseStorage.getInstance().getReference(GroupPhotoPaths.path(groupId));
    }
}
