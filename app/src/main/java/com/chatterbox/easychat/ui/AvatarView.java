package com.chatterbox.easychat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.transition.Transition;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.utils.AvatarDisplayUtils;
import com.chatterbox.easychat.utils.AvatarResolver;
import com.chatterbox.easychat.utils.GroupPhotoResolver;
import com.google.android.material.chip.Chip;
import com.google.android.material.imageview.ShapeableImageView;

/** Circular person/group avatar with Glide photos and deterministic neutral fallbacks. */
public final class AvatarView extends FrameLayout {

    private static final int[] TONES = {
            R.color.avatar_tone_1, R.color.avatar_tone_2, R.color.avatar_tone_3, R.color.avatar_tone_4,
            R.color.avatar_tone_5, R.color.avatar_tone_6, R.color.avatar_tone_7, R.color.avatar_tone_8
    };
    private static final int[] TONE_CONTENTS = {
            R.color.avatar_tone_on_1, R.color.avatar_tone_on_2, R.color.avatar_tone_on_3, R.color.avatar_tone_on_4,
            R.color.avatar_tone_on_5, R.color.avatar_tone_on_6, R.color.avatar_tone_on_7, R.color.avatar_tone_on_8
    };

    private final ShapeableImageView imageView;
    private final TextView initialsView;
    private final ImageView groupIconView;
    private int generation;
    private String key = "";

    public AvatarView(@NonNull Context context, AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.view_avatar, this, true);
        imageView = findViewById(R.id.avatar_image);
        initialsView = findViewById(R.id.avatar_initials);
        groupIconView = findViewById(R.id.avatar_group_icon);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        setBackground(null);
        applyTone(0);
    }

    public void setUser(String uid, String name) {
        String requestKey = "user:" + (uid == null ? "" : uid);
        int requestGeneration = begin(requestKey);
        applyTone(AvatarDisplayUtils.toneIndex(uid));
        setDescription(name);
        initialsView.setText(fallbackInitials(name));
        initialsView.setVisibility(View.VISIBLE);
        groupIconView.setVisibility(View.GONE);
        AvatarResolver.resolve(uid, new AvatarResolver.Callback() {
            @Override
            public void onUrl(String url) {
                if (isCurrent(requestGeneration, requestKey)) {
                    loadImage(url, requestGeneration, requestKey);
                }
            }

            @Override
            public void onUnavailable() {
                // Initials are already visible; a denied read must not expose anything.
            }
        });
    }

    public void setGroup(String groupId, String name, String photoUrl) {
        String requestKey = "group:" + (groupId == null ? "" : groupId);
        int requestGeneration = begin(requestKey);
        applyTone(AvatarDisplayUtils.toneIndex(groupId));
        setDescription(name);
        initialsView.setVisibility(View.GONE);
        groupIconView.setVisibility(View.VISIBLE);
        GroupPhotoResolver.resolve(photoUrl, new AvatarResolver.Callback() {
            @Override
            public void onUrl(String url) {
                if (isCurrent(requestGeneration, requestKey)) {
                    loadImage(url, requestGeneration, requestKey);
                }
            }

            @Override
            public void onUnavailable() {
                // Group icon on a neutral tone is already visible.
            }
        });
    }

    public void setLocalImage(Uri uri) {
        String requestKey = "local:" + uri;
        int requestGeneration = begin(requestKey);
        applyTone(0);
        setDescription(null);
        initialsView.setVisibility(View.GONE);
        groupIconView.setVisibility(View.GONE);
        if (uri != null) {
            loadImage(uri, requestGeneration, requestKey);
        }
    }

    /** Loads a direct image URL (e.g. a status thumb download URL). */
    public void setImageUrl(String url) {
        String requestKey = "url:" + (url == null ? "" : url);
        int requestGeneration = begin(requestKey);
        applyTone(0);
        setDescription(null);
        initialsView.setVisibility(View.GONE);
        groupIconView.setVisibility(View.GONE);
        if (url != null && !url.isEmpty()) {
            loadImage(url, requestGeneration, requestKey);
        }
    }

    public void clear() {
        begin("");
        applyTone(0);
        setDescription(null);
        initialsView.setText("?");
        initialsView.setVisibility(View.VISIBLE);
        groupIconView.setVisibility(View.GONE);
    }

    public void setSharedElementTransitionName(String transitionName) {
        imageView.setTransitionName(transitionName);
    }

    public View sharedElementView() {
        return imageView;
    }

    /** Material Chip cannot host a view, so bind its icon through this component instead. */
    public static void bindChip(Chip chip, String uid, String name) {
        if (chip == null) {
            return;
        }
        int size = dpToPx(chip.getContext(), 24);
        Drawable fallback = chipIcon(chip.getContext(), uid, name, size);
        chip.setChipIconSize(size);
        chip.setChipIconTint(null);
        chip.setChipIcon(fallback);
        AvatarResolver.resolve(uid, new AvatarResolver.Callback() {
            @Override
            public void onUrl(String url) {
                Glide.with(chip)
                        .asBitmap()
                        .load(url)
                        .circleCrop()
                        .override(size, size)
                        .into(new CustomTarget<Bitmap>(size, size) {
                            @Override
                            public void onResourceReady(@NonNull Bitmap resource,
                                                        Transition<? super Bitmap> transition) {
                                chip.setChipIcon(new BitmapDrawable(chip.getResources(), resource));
                            }

                            @Override
                            public void onLoadCleared(Drawable placeholder) {
                                chip.setChipIcon(fallback);
                            }
                        });
            }

            @Override
            public void onUnavailable() {
                // Initials icon is already set.
            }
        });
    }

    private static Drawable chipIcon(Context context, String uid, String name, int size) {
        int tone = AvatarDisplayUtils.toneIndex(uid);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        background.setColor(ContextCompat.getColor(context, TONES[tone]));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, background);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(ContextCompat.getColor(context, TONE_CONTENTS[tone]));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dpToPx(context, 12));
        textPaint.setFakeBoldText(true);
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = size / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(fallbackInitials(name), size / 2f, baseline, textPaint);
        return new BitmapDrawable(context.getResources(), bitmap);
    }

    private int begin(String requestKey) {
        generation++;
        key = requestKey;
        Glide.with(imageView).clear(imageView);
        imageView.setImageDrawable(null);
        return generation;
    }

    private boolean isCurrent(int requestGeneration, String requestKey) {
        return requestGeneration == generation && requestKey.equals(key);
    }

    private void loadImage(Object source, int requestGeneration, String requestKey) {
        int size = targetSizePx();
        Glide.with(imageView)
                .load(source)
                .circleCrop()
                .transition(DrawableTransitionOptions.withCrossFade())
                .override(size, size)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(GlideException e, Object model,
                                                Target<Drawable> target, boolean isFirstResource) {
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target,
                                                   DataSource dataSource, boolean isFirstResource) {
                        if (isCurrent(requestGeneration, requestKey)) {
                            initialsView.setVisibility(View.GONE);
                            groupIconView.setVisibility(View.GONE);
                        }
                        return false;
                    }
                })
                .into(imageView);
    }

    private int targetSizePx() {
        int width = getWidth();
        if (width <= 0 && getLayoutParams() != null) {
            width = getLayoutParams().width;
        }
        if (width <= 0) {
            width = dpToPx(getContext(), 48);
        }
        int height = getHeight() > 0 ? getHeight() : width;
        return Math.min(Math.max(width, height), dpToPx(getContext(), 256));
    }

    private void applyTone(int tone) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(ContextCompat.getColor(getContext(), TONES[tone]));
        imageView.setBackground(background);
        int contentColor = ContextCompat.getColor(getContext(), TONE_CONTENTS[tone]);
        initialsView.setTextColor(contentColor);
        groupIconView.setColorFilter(contentColor);
    }

    private void setDescription(String name) {
        if (name == null || name.trim().isEmpty()) {
            setContentDescription(getContext().getString(R.string.avatar));
        } else {
            setContentDescription(getContext().getString(R.string.avatar_of, name.trim()));
        }
    }

    private static String fallbackInitials(String name) {
        String initials = AvatarDisplayUtils.initials(name);
        return initials.isEmpty() ? "?" : initials;
    }

    private static int dpToPx(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}
