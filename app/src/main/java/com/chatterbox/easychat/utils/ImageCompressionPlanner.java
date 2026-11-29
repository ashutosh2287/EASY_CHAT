package com.chatterbox.easychat.utils;

/** Pure decision logic for retrying a JPEG at lower quality, then a smaller size. */
public final class ImageCompressionPlanner {

    public static final int TARGET_BYTES = 950_000;
    public static final int UPLOAD_LIMIT_BYTES = 4 * 1024 * 1024 + 512 * 1024;

    /** Quality is reduced first; once it bottoms out, the long side is reduced. */
    private static final int[][] ATTEMPTS = {
            { 1600, 80 }, { 1600, 70 }, { 1600, 60 }, { 1600, 50 },
            { 1280, 50 }, { 1024, 50 }
    };

    private ImageCompressionPlanner() {
    }

    public static int attemptCount() {
        return ATTEMPTS.length;
    }

    public static int longSide(int index) {
        return ATTEMPTS[index][0];
    }

    public static int quality(int index) {
        return ATTEMPTS[index][1];
    }

    public static boolean isUnderTarget(int bytes) {
        return bytes <= TARGET_BYTES;
    }

    /** Returns the same attempt when the target is met or the minimum is reached. */
    public static int nextAttempt(int index, int bytes) {
        if (isUnderTarget(bytes) || index >= ATTEMPTS.length - 1) {
            return index;
        }
        return index + 1;
    }

    /** Uploads above 4.5 MiB are blocked even though Storage allows 5 MiB. */
    public static boolean isTooLarge(int bytes) {
        return bytes > UPLOAD_LIMIT_BYTES;
    }
}
