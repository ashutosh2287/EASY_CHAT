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
 * A 24-hour status item stored at {@code statuses/{ownerId}/items/{statusId>}.
 * Supports two kinds: {@link #KIND_TEXT} (text + background token) and
 * {@link #KIND_IMAGE} (image + thumb paths, dimensions, optional caption).
 * Missing kind defaults to text so legacy documents keep loading.
 *
 * <p>The pure helpers in this class are deliberately free of Android and Firestore
 * dependencies so they can be covered by JVM unit tests. Colors are never stored in
 * the document: {@code backgroundToken} names a theme role that the UI resolves.</p>
 */
public class StatusItem {

    public static final String KIND_TEXT = "text";
    public static final String KIND_IMAGE = "image";
    public static final int MAX_TEXT_LENGTH = 500;
    public static final int MAX_CAPTION_LENGTH = 200;
    public static final int MAX_DIMENSION = 1600;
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
    private String imagePath;
    private String thumbPath;
    private Integer width;
    private Integer height;
    private String caption;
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

    public StatusItem(String ownerId, String imagePath, String thumbPath,
                      int width, int height, String caption,
                      Timestamp createdAt, Timestamp expiresAt) {
        this.ownerId = ownerId;
        this.kind = KIND_IMAGE;
        this.imagePath = imagePath;
        this.thumbPath = thumbPath;
        this.width = width;
        this.height = height;
        this.caption = caption;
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
        item.setImagePath(asString(data.get("imagePath")));
        item.setThumbPath(asString(data.get("thumbPath")));
        item.setWidth(asInt(data.get("width")));
        item.setHeight(asInt(data.get("height")));
        item.setCaption(asString(data.get("caption")));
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

    private static Integer asInt(Object value) {
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (value instanceof Long) {
            return ((Long) value).intValue();
        }
        if (value instanceof Double) {
            return ((Double) value).intValue();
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

    /** Image path must be statusMedia/{ownerId}/{statusId}.jpg. */
    public static boolean isValidImagePath(String imagePath, String ownerId, String statusId) {
        return imagePath != null
                && imagePath.equals("statusMedia/" + ownerId + "/" + statusId + ".jpg");
    }

    /** Thumb path must be statusMedia/{ownerId}/{statusId}_thumb.jpg. */
    public static boolean isValidThumbPath(String thumbPath, String ownerId, String statusId) {
        return thumbPath != null
                && thumbPath.equals("statusMedia/" + ownerId + "/" + statusId + "_thumb.jpg");
    }

    /** Dimensions must be within 1..1600 inclusive. */
    public static boolean isValidDimensions(Integer width, Integer height) {
        return width != null && width > 0 && width <= MAX_DIMENSION
                && height != null && height > 0 && height <= MAX_DIMENSION;
    }

    /** Caption is optional; when present it must be within the limit enforced by rules. */
    public static boolean isValidCaption(String caption) {
        return caption == null || caption.length() <= MAX_CAPTION_LENGTH;
    }

    /** A text status is valid when text is present and within limit. */
    public static boolean isValidTextStatus(String text, String backgroundToken) {
        return isValidText(text)
                && (backgroundToken == null || isValidBackground(backgroundToken));
    }

    /** An image status is valid when paths, dimensions, and caption (if present) are valid. */
    public static boolean isValidImageStatus(String imagePath, String thumbPath,
                                             Integer width, Integer height, String caption,
                                             String ownerId, String statusId) {
        return isValidImagePath(imagePath, ownerId, statusId)
                && isValidThumbPath(thumbPath, ownerId, statusId)
                && isValidDimensions(width, height)
                && isValidCaption(caption);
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

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public String getThumbPath() {
        return thumbPath;
    }

    public void setThumbPath(String thumbPath) {
        this.thumbPath = thumbPath;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    /** Returns true when the item carries image payload rather than text. */
    public boolean isImage() {
        return KIND_IMAGE.equals(kind);
    }
}
