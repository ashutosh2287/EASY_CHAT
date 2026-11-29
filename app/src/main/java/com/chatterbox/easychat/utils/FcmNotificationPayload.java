package com.chatterbox.easychat.utils;

import java.util.Map;

/** Pure parse of the data-only payload sent by the Cloud Functions. */
public final class FcmNotificationPayload {

    private final String type;
    private final String senderId;
    private final String senderName;
    private final String chatroomId;
    private final String groupId;
    private final String groupName;
    private final String bodyPreview;
    private final String messageId;

    private FcmNotificationPayload(String type, String senderId, String senderName,
                                   String chatroomId, String groupId, String groupName,
                                   String bodyPreview, String messageId) {
        this.type = type;
        this.senderId = senderId;
        this.senderName = senderName;
        this.chatroomId = chatroomId;
        this.groupId = groupId;
        this.groupName = groupName;
        this.bodyPreview = bodyPreview;
        this.messageId = messageId;
    }

    /** Returns null for legacy/malformed payloads so the caller can keep its old path. */
    public static FcmNotificationPayload from(Map<String, String> data) {
        if (data == null) {
            return null;
        }
        String type = value(data.get("type"));
        if (!"chat".equals(type) && !"group".equals(type)) {
            return null;
        }
        String senderId = value(data.get("senderId"));
        String preview = value(data.get("bodyPreview"));
        if (senderId.isEmpty() || preview.isEmpty()) {
            return null;
        }
        String senderName = value(data.get("senderName"));
        return new FcmNotificationPayload(
                type,
                senderId,
                senderName.isEmpty() ? senderId : senderName,
                value(data.get("chatroomId")),
                value(data.get("groupId")),
                value(data.get("groupName")),
                preview,
                value(data.get("messageId"))
        );
    }

    private static String value(String raw) {
        return raw == null ? "" : raw;
    }

    public boolean isGroup() {
        return "group".equals(type);
    }

    public String getSenderId() {
        return senderId;
    }

    public String getChatroomId() {
        return chatroomId;
    }

    public String getGroupId() {
        return groupId;
    }

    public String getMessageId() {
        return messageId;
    }

    /** Mute is keyed by conversation; legacy 1-to-1 payloads fall back to sender id. */
    public String muteKey() {
        if (isGroup()) {
            return groupId;
        }
        return chatroomId.isEmpty() ? senderId : chatroomId;
    }

    public String foregroundKey() {
        return isGroup()
                ? ChatForegroundTracker.groupKey(groupId)
                : ChatForegroundTracker.chatKey(chatroomId);
    }

    public String title() {
        return isGroup() && !groupName.isEmpty() ? groupName : senderName;
    }

    public String text() {
        return isGroup() ? senderName + ": " + bodyPreview : bodyPreview;
    }
}
