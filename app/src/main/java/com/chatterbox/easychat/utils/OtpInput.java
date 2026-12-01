package com.chatterbox.easychat.utils;

/** Pure, Firebase-free input rules for the six-box OTP field. */
public final class OtpInput {

    public static final int LENGTH = 6;

    private OtpInput() {
    }

    /** Digits only, capped at {@link #LENGTH}. Spaces, dashes and letters are dropped. */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length() && digits.length() < LENGTH; i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return digits.toString();
    }

    /** Append typed/pasted text to the current value, keeping only the first {@link #LENGTH} digits. */
    public static String append(String current, String added) {
        return normalize(safe(current) + safe(added));
    }

    /** Remove the last digit; empty stays empty. */
    public static String delete(String current) {
        String value = safe(current);
        return value.isEmpty() ? "" : value.substring(0, value.length() - 1);
    }

    public static boolean isComplete(String current) {
        return safe(current).length() == LENGTH;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}