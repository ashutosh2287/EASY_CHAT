package com.chatterbox.easychat.utils;

import java.util.Locale;

/** Pure avatar presentation rules shared by AvatarView and its JVM tests. */
public final class AvatarDisplayUtils {

    public static final int TONE_COUNT = 8;

    private AvatarDisplayUtils() {
    }

    /** First code point of the first two whitespace-separated words, uppercased. */
    public static String initials(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        int length = trimmed.length();
        int index = 0;
        int words = 0;
        while (index < length && words < 2) {
            int wordStart = index;
            while (index < length && !Character.isWhitespace(trimmed.charAt(index))) {
                index++;
            }
            if (wordStart < index) {
                int codePoint = trimmed.codePointAt(wordStart);
                result.append(new String(Character.toChars(codePoint)).toUpperCase(Locale.ROOT));
                words++;
            }
            while (index < length && Character.isWhitespace(trimmed.charAt(index))) {
                index++;
            }
        }
        return result.toString();
    }

    /** Stable neutral tone for a user or group id, independent of the accent theme. */
    public static int toneIndex(String id) {
        if (id == null || id.isEmpty()) {
            return 0;
        }
        return Math.floorMod(id.hashCode(), TONE_COUNT);
    }
}
