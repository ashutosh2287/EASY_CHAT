package com.chatterbox.easychat.utils;

/** Expiry calculation for per-conversation notification muting. */
public final class MuteDurations {

    public static final String OFF = "off";
    public static final String EIGHT_HOURS = "8h";
    public static final String SEVEN_DAYS = "7d";
    public static final String ALWAYS = "always";

    private static final long HOUR_MS = 60L * 60L * 1000L;
    private static final long DAY_MS = 24L * HOUR_MS;

    private MuteDurations() {
    }

    /** Returns the absolute expiry time, 0 for "off", or Long.MAX_VALUE for "always". */
    public static long expiryMillis(String option, long nowMillis) {
        if (option == null) {
            return 0L;
        }
        switch (option) {
            case EIGHT_HOURS:
                return nowMillis + 8L * HOUR_MS;
            case SEVEN_DAYS:
                return nowMillis + 7L * DAY_MS;
            case ALWAYS:
                return Long.MAX_VALUE;
            case OFF:
            default:
                return 0L;
        }
    }
}
