package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.Map;

/** Per-user, per-conversation preferences stored in users/{uid}/chatPrefs/{id}. */
public final class ChatPrefs {

    public static final int MAX_ID_LENGTH = 128;
    public static final long FOREVER_MILLIS = 253_402_300_799_000L; // 9999-12-31

    private boolean pinned;
    private boolean archived;
    private Timestamp mutedUntil;
    private Timestamp updatedAt;

    public static ChatPrefs from(DocumentSnapshot snapshot) {
        return snapshot == null ? null : from(snapshot.getData());
    }

    public static ChatPrefs from(Map<String, Object> data) {
        ChatPrefs prefs = new ChatPrefs();
        if (data == null) {
            return prefs;
        }
        prefs.pinned = Boolean.TRUE.equals(data.get("pinned"));
        prefs.archived = Boolean.TRUE.equals(data.get("archived"));
        prefs.mutedUntil = asTimestamp(data.get("mutedUntil"));
        prefs.updatedAt = asTimestamp(data.get("updatedAt"));
        return prefs;
    }

    public boolean isPinned() {
        return pinned;
    }

    public boolean isArchived() {
        return archived;
    }

    public ChatPrefs withArchived(boolean value) {
        ChatPrefs copy = new ChatPrefs();
        copy.pinned = pinned;
        copy.archived = value;
        copy.mutedUntil = mutedUntil;
        copy.updatedAt = updatedAt;
        return copy;
    }

    public Timestamp getMutedUntil() {
        return mutedUntil;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public boolean isMuted(long nowMillis) {
        return mutedUntil != null && millis(mutedUntil) > nowMillis;
    }

    public long updatedAtMillis() {
        return millis(updatedAt);
    }

    /** Long.MAX_VALUE from the legacy mute dialog cannot become a Java Date. */
    public static long clampExpiry(long expiryMillis) {
        if (expiryMillis == Long.MAX_VALUE || expiryMillis > FOREVER_MILLIS) {
            return FOREVER_MILLIS;
        }
        return Math.max(0L, expiryMillis);
    }

    static Timestamp asTimestamp(Object value) {
        if (value instanceof Timestamp) {
            return (Timestamp) value;
        }
        if (value instanceof Date) {
            return new Timestamp((Date) value);
        }
        if (value instanceof Number) {
            return new Timestamp(new Date(((Number) value).longValue()));
        }
        return null;
    }

    private static long millis(Timestamp timestamp) {
        return timestamp == null ? 0L : timestamp.toDate().getTime();
    }
}
