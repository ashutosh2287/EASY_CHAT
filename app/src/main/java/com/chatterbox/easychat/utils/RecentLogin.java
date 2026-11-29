package com.chatterbox.easychat.utils;

/** Pure recent-login check shared by the client gate and its unit tests. */
public final class RecentLogin {

    private RecentLogin() {
    }

    public static boolean isRecent(long lastSignInMs, long nowMs, long maxAgeMs) {
        if (lastSignInMs <= 0 || maxAgeMs <= 0) {
            return false;
        }
        long age = nowMs - lastSignInMs;
        return age >= -60_000L && age <= maxAgeMs;
    }
}
