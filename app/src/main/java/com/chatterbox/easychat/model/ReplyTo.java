package com.chatterbox.easychat.model;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Strict quoted-message payload stored on chat and group message documents. */
public final class ReplyTo {

    public static final int MAX_ID_LENGTH = 128;
    public static final int MAX_SENDER_NAME_LENGTH = 50;
    public static final int MAX_PREVIEW_LENGTH = 100;
    public static final Set<String> ALLOWED_TYPES = new HashSet<>(
            Arrays.asList("text", "image", "voice"));

    private final String messageId;
    private final String senderId;
    private final String senderName;
    private final String preview;
    private final String type;
    private final String thumbUrl;

    public ReplyTo(String messageId, String senderId, String senderName,
                   String preview, String type, String thumbUrl) {
        this.messageId = messageId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.preview = preview;
        this.type = type;
        this.thumbUrl = thumbUrl;
    }

    /** Backward-compatible constructor without thumbnail URL. */
    public ReplyTo(String messageId, String senderId, String senderName,
                   String preview, String type) {
        this(messageId, senderId, senderName, preview, type, null);
    }

    /** Null-safe parser; malformed or legacy payloads are ignored. */
    public static ReplyTo from(Object value) {
        if (!(value instanceof Map)) {
            return null;
        }
        Map<?, ?> data = (Map<?, ?>) value;
        String messageId = string(data.get("messageId"));
        String senderId = string(data.get("senderId"));
        String senderName = string(data.get("senderName"));
        String preview = string(data.get("preview"));
        String type = string(data.get("type"));
        String thumbUrl = string(data.get("thumbUrl"));
        if (isMissing(messageId, MAX_ID_LENGTH) || isMissing(senderId, MAX_ID_LENGTH)
                || isMissing(senderName, MAX_SENDER_NAME_LENGTH) || preview == null
                || preview.length() > MAX_PREVIEW_LENGTH || !ALLOWED_TYPES.contains(type)) {
            return null;
        }
        return new ReplyTo(messageId, senderId, senderName, preview, type);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> data = new HashMap<>();
        data.put("messageId", messageId);
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("preview", preview);
        data.put("type", type);
        if (thumbUrl != null) {
            data.put("thumbUrl", thumbUrl);
        }
        return data;
    }

    public String getThumbUrl() {
        return thumbUrl;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getSenderId() {
        return senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getPreview() {
        return preview;
    }

    public String getType() {
        return type;
    }

    private static String string(Object value) {
        return value instanceof String ? (String) value : null;
    }

    private static boolean isMissing(String value, int maxLength) {
        return value == null || value.isEmpty() || value.length() > maxLength;
    }
}
