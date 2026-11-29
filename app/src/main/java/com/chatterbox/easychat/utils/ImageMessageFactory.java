package com.chatterbox.easychat.utils;

import java.util.HashMap;
import java.util.Map;

/** Pure builders for image-message documents and their deterministic Storage paths. */
public final class ImageMessageFactory {

    public static final String TYPE_IMAGE = "image";
    public static final int MAX_CAPTION_LENGTH = 1000;
    public static final int MAX_IMAGE_DIMENSION = ImageResizeMath.MAX_LONG_SIDE;

    private ImageMessageFactory() {
    }

    public static String fullPath(String conversationId, String messageId) {
        return "chatMedia/" + requireId(conversationId) + "/" + requireId(messageId) + ".jpg";
    }

    public static String thumbPath(String conversationId, String messageId) {
        return "chatMedia/" + requireId(conversationId) + "/" + requireId(messageId) + "_thumb.jpg";
    }

    /** Map written to chatrooms/{chatroomId}/chats/{messageId}. */
    public static Map<String, Object> chatMessageMap(String senderId, String chatroomId,
                                                      String messageId, int width, int height,
                                                      String caption, Object timestamp) {
        return chatMessageMap(senderId, chatroomId, messageId, width, height, caption,
                timestamp, null, false);
    }

    public static Map<String, Object> chatMessageMap(String senderId, String chatroomId,
                                                      String messageId, int width, int height,
                                                      String caption, Object timestamp,
                                                      Map<String, Object> replyTo) {
        return chatMessageMap(senderId, chatroomId, messageId, width, height, caption,
                timestamp, replyTo, false);
    }

    public static Map<String, Object> chatMessageMap(String senderId, String chatroomId,
                                                      String messageId, int width, int height,
                                                      String caption, Object timestamp,
                                                      Map<String, Object> replyTo,
                                                      boolean forwarded) {
        validate(senderId, width, height, caption);
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("type", TYPE_IMAGE);
        data.put("timestamp", timestamp);
        data.put("storagePath", fullPath(chatroomId, messageId));
        data.put("thumbPath", thumbPath(chatroomId, messageId));
        data.put("width", width);
        data.put("height", height);
        if (caption != null && !caption.trim().isEmpty()) {
            data.put("caption", caption.trim());
        }
        if (replyTo != null) {
            data.put("replyTo", replyTo);
        }
        if (forwarded) {
            data.put("forwarded", true);
        }
        return data;
    }

    /** Map written to groups/{groupId}/messages/{messageId}. */
    public static Map<String, Object> groupMessageMap(String senderId, String senderName,
                                                       String groupId, String messageId,
                                                       int width, int height, String caption,
                                                       Object timestamp) {
        return groupMessageMap(senderId, senderName, groupId, messageId, width, height,
                caption, timestamp, null, false);
    }

    public static Map<String, Object> groupMessageMap(String senderId, String senderName,
                                                       String groupId, String messageId,
                                                       int width, int height, String caption,
                                                       Object timestamp,
                                                       Map<String, Object> replyTo) {
        return groupMessageMap(senderId, senderName, groupId, messageId, width, height,
                caption, timestamp, replyTo, false);
    }

    public static Map<String, Object> groupMessageMap(String senderId, String senderName,
                                                       String groupId, String messageId,
                                                       int width, int height, String caption,
                                                       Object timestamp,
                                                       Map<String, Object> replyTo,
                                                       boolean forwarded) {
        validate(senderId, width, height, caption);
        if (senderName == null || senderName.isEmpty()) {
            throw new IllegalArgumentException("Sender name is required");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("type", TYPE_IMAGE);
        data.put("timestamp", timestamp);
        data.put("storagePath", fullPath(groupId, messageId));
        data.put("thumbPath", thumbPath(groupId, messageId));
        data.put("width", width);
        data.put("height", height);
        if (caption != null && !caption.trim().isEmpty()) {
            data.put("caption", caption.trim());
        }
        if (replyTo != null) {
            data.put("replyTo", replyTo);
        }
        if (forwarded) {
            data.put("forwarded", true);
        }
        return data;
    }

    private static void validate(String senderId, int width, int height, String caption) {
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender id is required");
        }
        if (width <= 0 || width > MAX_IMAGE_DIMENSION || height <= 0 || height > MAX_IMAGE_DIMENSION) {
            throw new IllegalArgumentException("Image dimensions must be 1-1600");
        }
        if (caption != null && caption.length() > MAX_CAPTION_LENGTH) {
            throw new IllegalArgumentException("Caption must be at most 1000 characters");
        }
    }

    private static String requireId(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid chat media id");
        }
        return value;
    }
}
