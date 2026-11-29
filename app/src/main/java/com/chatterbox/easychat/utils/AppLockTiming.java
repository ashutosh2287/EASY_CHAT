package com.chatterbox.easychat.utils;

/** Pure background-delay decision; safe to unit test without Android. */
public final class AppLockTiming {

    private AppLockTiming() {
    }

    /**
     * Locks only when the app was actually backgrounded and the chosen delay
     * has elapsed. A backwards clock never locks.
     */
    public static boolean shouldLock(boolean enabled, long lastBackgroundMs,
                                     long nowMs, long delayMs) {
        if (!enabled || lastBackgroundMs <= 0 || nowMs < lastBackgroundMs) {
            return false;
        }
        return nowMs - lastBackgroundMs >= Math.max(0L, delayMs);
    }
}
