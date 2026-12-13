package com.chatterbox.easychat.utils;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.util.HashMap;
import java.util.Map;

/** Uploads the full image and thumbnail with rules-valid metadata; supports cancel. */
public class ChatImageUploader {

    public interface Callback {
        void onProgress(int percent);

        void onSuccess();

        void onFailure(Exception error);
    }

    private final Map<String, UploadTask[]> active = new HashMap<>();

    /** Both paths are deterministic, so a retry safely overwrites a partial upload. */
    public void upload(String fullPath, String thumbPath, byte[] full, byte[] thumbnail,
                       String senderId, Callback callback) {
        upload(fullPath, thumbPath, full, thumbnail, senderId, "senderId", callback);
    }

    /**
     * Uploads the full image and thumbnail with custom metadata; supports cancel.
     * @param metadataKey the Firestore/Storage metadata field name ("senderId" for chat,
     *                    "ownerId" for status media)
     */
    public void upload(String fullPath, String thumbPath, byte[] full, byte[] thumbnail,
                       String senderId, String metadataKey, Callback callback) {
        cancel(fullPath);

        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .setCustomMetadata(metadataKey, senderId)
                .build();
        StorageReference storage = FirebaseStorage.getInstance().getReference();
        UploadTask fullTask = storage.child(fullPath).putBytes(full, metadata);
        UploadTask thumbTask = storage.child(thumbPath).putBytes(thumbnail, metadata);
        UploadTask[] tasks = { fullTask, thumbTask };
        active.put(fullPath, tasks);

        fullTask.addOnProgressListener(snapshot -> {
            int percent = (int) (100L * snapshot.getBytesTransferred()
                    / Math.max(1L, snapshot.getTotalByteCount()));
            callback.onProgress(Math.max(0, Math.min(100, percent)));
        }).addOnFailureListener(error -> finish(fullPath, callback, error));

        thumbTask.addOnFailureListener(error -> finish(fullPath, callback, error));

        Task<Void> both = Tasks.whenAll(fullTask, thumbTask);
        both.addOnSuccessListener(ignored -> {
            if (active.remove(fullPath) != null) {
                callback.onSuccess();
            }
        }).addOnFailureListener(error -> finish(fullPath, callback, error));
    }

    public void cancel(String fullPath) {
        UploadTask[] tasks = active.remove(fullPath);
        if (tasks == null) {
            return;
        }
        for (UploadTask task : tasks) {
            task.cancel();
        }
    }

    public void cancelAll() {
        for (String path : new java.util.ArrayList<>(active.keySet())) {
            cancel(path);
        }
    }

    /** Guards against a late failure arriving after the other task already finished. */
    private void finish(String fullPath, Callback callback, Exception error) {
        if (active.remove(fullPath) != null) {
            callback.onFailure(error);
        }
    }
}
