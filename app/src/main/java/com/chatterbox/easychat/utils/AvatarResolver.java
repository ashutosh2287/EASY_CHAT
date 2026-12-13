package com.chatterbox.easychat.utils;

import android.net.Uri;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.firebase.storage.FirebaseStorage;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolves avatars to download URLs in memory; Storage rules decide whether the
 * signed-in user may read profilePics/{uid}.jpg. No tokenized URL is persisted.
 */
public final class AvatarResolver {

    static final String DEFAULT_AVATAR_PATH = "profilePics/default_profile_pic.png";

    public interface Callback {
        void onUrl(String url);

        void onUnavailable();
    }

    private static final Map<String, String> CACHE = new HashMap<>();
    private static final String UNAVAILABLE = "";

    private AvatarResolver() {
    }

    public static void load(ImageView target, String uid, int placeholderRes, int maxSizePx) {
        if (target == null) {
            return;
        }
        resolve(uid, new Callback() {
            @Override
            public void onUrl(String url) {
                show(target, url, placeholderRes, maxSizePx);
            }

            @Override
            public void onUnavailable() {
                target.setImageResource(placeholderRes);
            }
        });
    }

    /** Resolves a real avatar without choosing a placeholder; the caller owns the fallback UI. */
    public static void resolve(String uid, Callback callback) {
        if (callback == null) {
            return;
        }
        String path = avatarPath(uid);
        if (DEFAULT_AVATAR_PATH.equals(path)) {
            callback.onUnavailable();
            return;
        }
        String cached = CACHE.get(path);
        if (cached != null) {
            if (UNAVAILABLE.equals(cached)) {
                callback.onUnavailable();
            } else {
                callback.onUrl(cached);
            }
            return;
        }
        FirebaseStorage.getInstance().getReference(path).getDownloadUrl()
                .addOnSuccessListener(uri -> {
                    String url = uri.toString();
                    CACHE.put(path, url);
                    callback.onUrl(url);
                })
                .addOnFailureListener(error -> {
                    CACHE.put(path, UNAVAILABLE);
                    callback.onUnavailable();
                });
    }

    public static void clear(String uid) {
        CACHE.remove(avatarPath(uid));
    }

    static String avatarPath(String uid) {
        return uid == null || uid.isEmpty() ? DEFAULT_AVATAR_PATH : "profilePics/" + uid + ".jpg";
    }

    private static void show(ImageView target, String url, int placeholderRes, int maxSizePx) {
        Glide.with(target)
                .load(url)
                .override(maxSizePx, maxSizePx)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(placeholderRes)
                .fallback(placeholderRes)
                .into(target);
    }
}
