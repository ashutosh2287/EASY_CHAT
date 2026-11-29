package com.chatterbox.easychat.utils;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

/** Field updates that turn a message into a sender-only tombstone. */
public final class MessageTombstone {

    public static final String TYPE = "deleted";
    public static final long DELETE_WINDOW_MS = 2L * 24 * 60 * 60 * 1000;

    private static final String[] CONTENT_KEYS = {
            "message", "text", "caption", "storagePath", "thumbPath", "width", "height",
            "replyTo", "forwarded", "editedAt", "reactions", "linkPreview", "durationMs",
            "question", "options", "multiChoice", "anonymous", "closesAt", "votes",
            "title", "startAt", "endAt", "location", "note", "rsvp"
    };

    private MessageTombstone() {
    }

    public static Map<String, Object> updates(String senderId) {
        if (senderId == null || senderId.trim().isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("type", TYPE);
        updates.put("deletedBy", senderId);
        updates.put("deletedAt", FieldValue.serverTimestamp());
        for (String key : CONTENT_KEYS) {
            updates.put(key, FieldValue.delete());
        }
        return updates;
    }

    public static boolean canDelete(Timestamp timestamp) {
        return withinWindow(timestamp, System.currentTimeMillis());
    }

    public static boolean withinWindow(Timestamp timestamp, long nowMs) {
        return timestamp != null
               && timestamp.toDate().getTime() + DELETE_WINDOW_MS > nowMs;
    }
}
