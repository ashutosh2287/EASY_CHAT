package com.chatterbox.easychat.utils;

/**
 * In-memory record of the conversation currently open in the foreground.
 * Used only to suppress duplicate notifications while the user is reading.
 */
public final class ChatForegroundTracker {

    private static volatile String openKey;

    private ChatForegroundTracker() {
    }

    public static String chatKey(String chatroomId) {
        return chatroomId == null || chatroomId.isEmpty() ? null : "chatroom:" + chatroomId;
    }

    public static String groupKey(String groupId) {
        return groupId == null || groupId.isEmpty() ? null : "group:" + groupId;
    }

    public static void set(String key) {
        openKey = key;
    }

    public static void clear(String key) {
        if (key != null && key.equals(openKey)) {
            openKey = null;
        }
    }

    public static boolean isOpen(String key) {
        return key != null && key.equals(openKey);
    }
}
