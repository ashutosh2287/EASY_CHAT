package com.chatterbox.easychat.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.provider.Settings;

/**
 * Single gate for whether animations should run. Returns false when the system animator duration
 * scale is 0 (user disabled animations) or the device is low-RAM. When false, callers skip the
 * animation and apply the end state at once.
 */
public final class Motion {

    private Motion() {
    }

    public static boolean enabled(Context context) {
        return enabled(context, animatorDurationScale(context));
    }

    /** Package-visible so tests can inject the scale value. */
    static boolean enabled(Context context, float scale) {
        if (scale == 0f) {
            return false;
        }
        ActivityManager am = context.getSystemService(ActivityManager.class);
        return am == null || !am.isLowRamDevice();
    }

    private static float animatorDurationScale(Context context) {
        return Settings.Global.getFloat(
                context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f);
    }
}
