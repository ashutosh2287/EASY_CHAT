package com.chatterbox.easychat.utils;

import android.view.View;
import android.view.animation.Interpolator;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerView.ItemAnimator.ItemHolderInfo;

/**
 * Item animator for the chat message list. Inserts fade in with an 8dp slide-up
 * (180 ms) when live-message animation is enabled; change animations are always
 * suppressed so reaction and upload-progress rebinds do not flicker.
 */
public class LiveMessageAnimator extends DefaultItemAnimator {

    private boolean animateInserts;
    private final float slideUpPx;
    private final Interpolator interpolator;

    public LiveMessageAnimator(float slideUpPx, Interpolator interpolator) {
        this.slideUpPx = slideUpPx;
        this.interpolator = interpolator;
        setSupportsChangeAnimations(false);
    }

    public void setAnimateInserts(boolean animateInserts) {
        this.animateInserts = animateInserts;
    }

    public boolean animateInsert(@NonNull RecyclerView.ViewHolder holder) {
        if (!animateInserts) {
            dispatchAnimationFinished(holder);
            return false;
        }
        View view = holder.itemView;
        view.setAlpha(0f);
        view.setTranslationY(slideUpPx);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(MotionTokens.DURATION_NORMAL)
                .setInterpolator(interpolator)
                .withEndAction(() -> {
                    view.setAlpha(1f);
                    view.setTranslationY(0f);
                    dispatchAnimationFinished(holder);
                })
                .start();
        return true;
    }

    public boolean animateChange(@NonNull RecyclerView.ViewHolder oldHolder,
                                 @NonNull RecyclerView.ViewHolder newHolder,
                                 @NonNull ItemHolderInfo oldInfo,
                                 @NonNull ItemHolderInfo newInfo) {
        // Change animations are off: apply end state without animating.
        dispatchAnimationFinished(oldHolder);
        dispatchAnimationFinished(newHolder);
        return false;
    }
}
