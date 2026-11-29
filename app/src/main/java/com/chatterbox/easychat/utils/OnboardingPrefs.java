package com.chatterbox.easychat.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** Device-local first-run flag; onboarding is shown before phone login only once. */
public final class OnboardingPrefs {

    public static final int DEST_MAIN = 0;
    public static final int DEST_ONBOARDING = 1;
    public static final int DEST_LOGIN = 2;

    private static final String PREFS = "easychat_prefs";
    private static final String KEY_DONE = "onboarding_done";

    private OnboardingPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isDone(Context context) {
        return prefs(context).getBoolean(KEY_DONE, false);
    }

    public static void markDone(Context context) {
        prefs(context).edit().putBoolean(KEY_DONE, true).apply();
    }

    public static int nextDestination(boolean loggedIn, boolean onboardingDone) {
        if (loggedIn) {
            return DEST_MAIN;
        }
        return onboardingDone ? DEST_LOGIN : DEST_ONBOARDING;
    }
}
