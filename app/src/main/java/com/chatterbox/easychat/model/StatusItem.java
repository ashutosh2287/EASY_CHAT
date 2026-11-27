package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A text-only, 24-hour status item stored at {@code statuses/{ownerId}/items/{statusId}}.
 *
 * <p>The pure helpers in this class are deliberately free of Android and Firestore
 * dependencies so they can be covered by JVM unit tests. Colors are never stored in
 * the document: {@code backgroundToken} names a theme role that the UI resolves.</p>
 */
public class StatusItem {

    public static final String KIND_TEXT = "text";
    public static final int MAX_TEXT_LENGTH = 500;
    public static final long DURATION_MS = 24L * 60 * 60 * 1000;

    public static final String BACKGROUND_SURFACE = "surface";
    public static final String BACKGROUND_PRIMARY_CONTAINER = "primaryContainer";
    public static final String BACKGROUND_SECONDARY_CONTAINER = "secondaryContainer";

    public static final List<String> BACKGROUND_TOKENS = Arrays.asList(
            BACKGROUND_SURFACE, BACKGROUND_PRIMARY_CONTAINER, BACKGROUND_SECONDARY_CONTAINER);

    private static final Set<String> VALID_BACKGROUNDS = new HashSet<>(BACKGROUND_TOKENS);

    @DocumentId
    private String statusId;
    private String ownerId;
    private String kind;
    private String text;
    private String backgroundToken;
    private Timestamp createdAt;
    private Timestamp expiresAt;

    public StatusItem() {
    }

    public StatusItem(String ownerId, String text, String backgroundToken,
                      Timestamp createdAt, Timestamp expiresAt) {
        this.ownerId = ownerId;
        this.kind = KIND_TEXT;
        this.text = text;
        this.backgroundToken = backgroundToken;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /** Null-safe parser for status documents, matching the rest of the model layer. */
    public static StatusItem from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new StatusItem();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static StatusItem from(Map<String, Object> data, String documentId) {
        StatusItem item = new StatusItem();
        item.setStatusId(documentId);
        if (data == null) {
            return item;
        }
        item.setOwnerId(asString(data.get("ownerId")));
        item.setKind(asString(data.get("kind")));
        item.setText(asString(data.get("text")));
        item.setBackgroundToken(asString(data.get("backgroundToken")));
        item.setCreatedAt(asTimestamp(data.get("createdAt")));
        item.setExpiresAt(asTimestamp(data.get("expiresAt")));
        return item;
    }

    private static String asString(Object value) {
        return value instanceof String ? (String) value : null;
    }

    private static Timestamp asTimestamp(Object value) {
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

    /** Text must be present and within the same limit enforced by Firestore rules. */
    public static boolean isValidText(String text) {
        return text != null && !text.trim().isEmpty() && text.length() <= MAX_TEXT_LENGTH;
    }

    /** Only known token names are accepted; the UI maps them to theme attributes. */
    public static boolean isValidBackground(String token) {
        return token != null && VALID_BACKGROUNDS.contains(token);
    }

    /** Expiry is always exactly 24 hours after creation. */
    public static long expiryFor(long createdAtMillis) {
        return createdAtMillis + DURATION_MS;
    }

    public long createdAtMillis() {
        return createdAt == null ? Long.MIN_VALUE : createdAt.toDate().getTime();
    }

    public long expiresAtMillis() {
        return expiresAt == null ? Long.MIN_VALUE : expiresAt.toDate().getTime();
    }

    /** Missing or already-expired timestamps are treated as expired so they are hidden. */
    public boolean isExpired(long nowMillis) {
        return expiresAtMillis() <= nowMillis;
    }

    /** Newest first; malformed timestamps sort last. */
    public static void sortNewestFirst(java.util.List<StatusItem> items) {
        if (items == null) {
            return;
        }
        java.util.Collections.sort(items, (a, b) -> Long.compare(b.createdAtMillis(), a.createdAtMillis()));
    }

    public String getStatusId() {
        return statusId;
    }

    public void setStatusId(String statusId) {
        this.statusId = statusId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getBackgroundToken() {
        return backgroundToken;
    }

    public void setBackgroundToken(String backgroundToken) {
        this.backgroundToken = backgroundToken;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Timestamp expiresAt) {
        this.expiresAt = expiresAt;
    }
}
