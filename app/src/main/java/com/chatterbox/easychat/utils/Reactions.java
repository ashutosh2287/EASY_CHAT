package com.chatterbox.easychat.utils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Pure helpers for the bounded uid -> emoji reaction map stored on messages. */
public final class Reactions {

    public static final String[] EMOJIS = {
            "\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02",
            "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F"
    };
    public static final int MAX_REACTIONS = 50;

    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(EMOJIS));

    private Reactions() {
    }

    /** Ignores malformed or oversized legacy maps so the UI never shows junk. */
    public static Map<String, String> parse(Object value) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        Map<?, ?> data = (Map<?, ?>) value;
        if (data.size() > MAX_REACTIONS) {
            return result;
        }
        for (Map.Entry<?, ?> entry : data.entrySet()) {
            Object key = entry.getKey();
            Object emoji = entry.getValue();
            if (key instanceof String && !((String) key).isEmpty()
                    && ((String) key).length() <= 128
                    && ALLOWED.contains(emoji)) {
                result.put((String) key, (String) emoji);
            }
        }
        return result;
    }

    /** Stable emoji-count summary; labels come from the fixed emoji list. */
    public static String summary(Map<String, String> reactions) {
        Map<String, String> valid = parse(reactions);
        if (valid.isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        for (String emoji : EMOJIS) {
            int count = 0;
            for (String value : valid.values()) {
                if (emoji.equals(value)) {
                    count++;
                }
            }
            if (count == 0) {
                continue;
            }
            if (result.length() > 0) {
                result.append("  ");
            }
            result.append(emoji).append(' ').append(count);
        }
        return result.toString();
    }

    /** Returns a new map; choosing the same emoji removes the caller's reaction. */
    public static Map<String, String> toggle(Map<String, String> reactions, String uid,
                                             String emoji) {
        Map<String, String> result = parse(reactions);
        if (uid == null || uid.isEmpty() || !ALLOWED.contains(emoji)) {
            return result;
        }
        if (emoji.equals(result.get(uid))) {
            result.remove(uid);
        } else {
            result.put(uid, emoji);
        }
        return result;
    }
}
