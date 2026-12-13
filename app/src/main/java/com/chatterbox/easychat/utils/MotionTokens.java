package com.chatterbox.easychat.utils;

import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;

/** Single source of motion durations and shared interpolators. No per-screen values. */
public final class MotionTokens {

    public static final int DURATION_FAST = 120;
    public static final int DURATION_NORMAL = 180;
    public static final int DURATION_SLOW = 250;

    public static final Interpolator EASING_STANDARD = new AccelerateDecelerateInterpolator();
    public static final Interpolator EASING_DECELERATE = new DecelerateInterpolator();

    private MotionTokens() {
    }
}
