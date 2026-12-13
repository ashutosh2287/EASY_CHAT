package com.chatterbox.easychat.model;

/** Disappearing messages durations in seconds. */
public final class DisappearDurations {
    private DisappearDurations() {}
    public static final long OFF = 0L;
    public static final long DAY_1 = 86400L;        // 24 hours
    public static final long DAY_7 = 604800L;       // 7 days
    public static final long DAY_90 = 7776000L;     // 90 days
    public static final long[] ALLOWED = {OFF, DAY_1, DAY_7, DAY_90};
    public static boolean isAllowed(long value) {
        for (long v : ALLOWED) if (v == value) return true;
        return false;
    }
    public static String toDisplayString(long value) {
        if (value == OFF) return "Off";
        if (value == DAY_1) return "24 hours";
        if (value == DAY_7) return "7 days";
        if (value == DAY_90) return "90 days";
        return "Off";
    }
}