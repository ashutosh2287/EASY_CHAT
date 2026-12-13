package com.chatterbox.easychat.utils;

import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.chatterbox.easychat.R;

/** Loads the stored group-photo path through Storage rules, or a legacy URL directly. */
public final class GroupPhotoResolver {

    private GroupPhotoResolver() {
    }

    public static void load(ImageView target, String photo) {
        if (target == null) {
            return;
        }
        showPlaceholder(target);
        resolve(photo, new AvatarResolver.Callback() {
            @Override
            public void onUrl(String url) {
                show(target, url);
            }

            @Override
            public void onUnavailable() {
                showPlaceholder(target);
            }
        });
    }

    /** Resolves a real group photo without choosing a placeholder; the caller owns the fallback UI. */
    public static void resolve(String photo, AvatarResolver.Callback callback) {
        if (callback == null) {
            return;
        }
        if (photo == null || photo.trim().isEmpty()) {
            callback.onUnavailable();
            return;
        }
        if (GroupPhotoPaths.isDirectUrl(photo)) {
            callback.onUrl(photo);
            return;
        }
        if (!GroupPhotoPaths.isPath(photo)) {
            callback.onUnavailable();
            return;
        }
        ChatImageUrlResolver.resolve(photo, new ChatImageUrlResolver.Callback() {
            @Override
            public void onUrl(String url) {
                callback.onUrl(url);
            }

            @Override
            public void onError(Exception error) {
                callback.onUnavailable();
            }
        });
    }

    private static void show(ImageView target, String url) {
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(target)
                .load(url)
                .override(512, 512)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(R.drawable.ic_group)
                .error(R.drawable.ic_group)
                .into(target);
    }

    private static void showPlaceholder(ImageView target) {
        target.setScaleType(ImageView.ScaleType.CENTER);
        target.setImageResource(R.drawable.ic_group);
    }
}
