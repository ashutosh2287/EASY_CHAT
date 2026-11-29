package com.chatterbox.easychat.utils;

/** Pure unread-count math shared by the Chats list and message writers. */
public final class UnreadCounts {

    public static final long MAX_DISPLAY = 99L;
    public static final long QUERY_CAP = 100L;

    private UnreadCounts() {
    }

    /** Never persist or render a negative count. */
    public static long nonNegative(long count) {
        return Math.max(0L, count);
    }

    /** Increments from a non-negative base so corrupt data cannot go negative. */
    public static long increment(long current) {
        return nonNegative(current) + 1L;
    }

    /** Caps a query count to the point where the UI can show "99+". */
    public static long cap(long count) {
        return Math.min(nonNegative(count), QUERY_CAP);
    }

    public static boolean hasUnread(long count) {
        return nonNegative(count) > 0L;
    }

    public static String label(long count) {
        long value = cap(count);
        if (value == 0L) {
            return "";
        }
        return value > MAX_DISPLAY ? "99+" : Long.toString(value);
    }
}
