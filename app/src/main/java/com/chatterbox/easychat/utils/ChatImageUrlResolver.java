package com.chatterbox.easychat.utils;

import android.net.Uri;

import com.google.firebase.storage.FirebaseStorage;

import java.util.HashMap;
import java.util.Map;

/** Resolves Storage paths once per process; messages never store tokenized URLs. */
public final class ChatImageUrlResolver {

    public interface Callback {
        void onUrl(String url);

        void onError(Exception error);
    }

    private static final Map<String, String> CACHE = new HashMap<>();

    private ChatImageUrlResolver() {
    }

    public static void resolve(String path, Callback callback) {
        String cached = CACHE.get(path);
        if (cached != null) {
            callback.onUrl(cached);
            return;
        }
        FirebaseStorage.getInstance().getReference(path).getDownloadUrl()
                .addOnSuccessListener((Uri uri) -> {
                    String url = uri.toString();
                    CACHE.put(path, url);
                    callback.onUrl(url);
                })
                .addOnFailureListener(callback::onError);
    }

    public static void invalidate(String path) {
        CACHE.remove(path);
    }
}
