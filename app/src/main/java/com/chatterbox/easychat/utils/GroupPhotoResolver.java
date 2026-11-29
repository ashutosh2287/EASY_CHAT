package com.chatterbox.easychat.utils;

import android.widget.ImageView;

import com.bumptech.glide.Glide;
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
        if (photo == null || photo.trim().isEmpty()) {
            return;
        }
        if (GroupPhotoPaths.isDirectUrl(photo)) {
            show(target, photo);
            return;
        }
        if (!GroupPhotoPaths.isPath(photo)) {
            return;
        }
        ChatImageUrlResolver.resolve(photo, new ChatImageUrlResolver.Callback() {
            @Override
            public void onUrl(String url) {
                show(target, url);
            }

            @Override
            public void onError(Exception error) {
                showPlaceholder(target);
            }
        });
    }

    private static void show(ImageView target, String url) {
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(target)
                .load(url)
                .placeholder(R.drawable.ic_group)
                .error(R.drawable.ic_group)
                .into(target);
    }

    private static void showPlaceholder(ImageView target) {
        target.setScaleType(ImageView.ScaleType.CENTER);
        target.setImageResource(R.drawable.ic_group);
    }
}
