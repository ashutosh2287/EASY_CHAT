package com.chatterbox.easychat.utils;

import android.net.Uri;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.google.firebase.storage.FirebaseStorage;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolves avatars to download URLs in memory; Storage rules decide whether the
 * signed-in user may read profilePics/{uid}.jpg. No tokenized URL is persisted.
 */
public final class AvatarResolver {

    static final String DEFAULT_AVATAR_PATH = "profilePics/default_profile_pic.png";

    private static final Map<String, String> CACHE = new HashMap<>();

    private AvatarResolver() {
    }

    public static void load(ImageView target, String uid, int placeholderRes) {
        if (target == null) {
            return;
        }
        String path = avatarPath(uid);
        String cached = CACHE.get(path);
        if (cached != null) {
            show(target, cached, placeholderRes);
            return;
        }
        FirebaseStorage.getInstance().getReference(path).getDownloadUrl()
                .addOnSuccessListener((Uri uri) -> {
                    String url = uri.toString();
                    CACHE.put(path, url);
                    show(target, url, placeholderRes);
                })
                .addOnFailureListener(error -> target.setImageResource(placeholderRes));
    }

    public static void clear(String uid) {
        CACHE.remove(avatarPath(uid));
    }

    static String avatarPath(String uid) {
        return uid == null || uid.isEmpty() ? DEFAULT_AVATAR_PATH : "profilePics/" + uid + ".jpg";
    }

    private static void show(ImageView target, String url, int placeholderRes) {
        Glide.with(target)
                .load(url)
                .placeholder(placeholderRes)
                .fallback(placeholderRes)
                .into(target);
    }
}
