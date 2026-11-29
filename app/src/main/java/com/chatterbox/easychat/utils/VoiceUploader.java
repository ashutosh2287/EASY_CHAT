package com.chatterbox.easychat.utils;

import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.util.HashMap;
import java.util.Map;

/** Uploads one deterministic .m4a path at a time so retries overwrite partial files. */
public class VoiceUploader {

    public interface Callback {
        void onProgress(int percent);

        void onSuccess();

        void onFailure(Exception error);
    }

    private final Map<String, UploadTask> active = new HashMap<>();

    public void upload(String path, String senderId, byte[] audio, Callback callback) {
        cancel(path);
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("audio/mp4")
                .setCustomMetadata("senderId", senderId)
                .build();
        StorageReference ref = FirebaseStorage.getInstance().getReference(path);
        UploadTask task = ref.putBytes(audio, metadata);
        active.put(path, task);
        task.addOnProgressListener(snapshot -> {
                    long total = snapshot.getTotalByteCount();
                    if (total > 0 && callback != null) {
                        callback.onProgress((int) (100 * snapshot.getBytesTransferred() / total));
                    }
                })
                .addOnSuccessListener(snapshot -> {
                    active.remove(path);
                    if (callback != null) {
                        callback.onSuccess();
                    }
                })
                .addOnFailureListener(error -> {
                    active.remove(path);
                    if (callback != null) {
                        callback.onFailure(error);
                    }
                });
    }

    public void cancel(String path) {
        UploadTask task = active.remove(path);
        if (task != null) {
            task.cancel();
        }
    }

    public void cancelAll() {
        for (String path : new java.util.ArrayList<>(active.keySet())) {
            cancel(path);
        }
    }
}
