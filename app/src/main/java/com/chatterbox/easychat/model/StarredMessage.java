package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

/** One starred message entry stored under users/{me}/starred/{conversationId}_{messageId}. */
public final class StarredMessage {

    public static final String KIND_CHATROOM = "chatroom";
    public static final String KIND_GROUP = "group";

    private static final int PREVIEW_MAX = 200;

    private String conversationId;
    private String kind;
    private String messageId;
    private String senderId;
    private String senderName;
    private String type;
    private String preview;
    private Timestamp timestamp;
    private Timestamp starredAt;

    public StarredMessage() {
    }

    public StarredMessage(String conversationId, String kind, String messageId,
                          String senderId, String senderName, String type, String preview,
                          Timestamp timestamp, Timestamp starredAt) {
        this.conversationId = conversationId;
        this.kind = kind;
        this.messageId = messageId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.type = type;
        this.preview = truncatePreview(preview);
        this.timestamp = timestamp;
        this.starredAt = starredAt;
    }

    private static String truncatePreview(String preview) {
        if (preview == null) {
            return null;
        }
        return preview.length() > PREVIEW_MAX
                ? preview.substring(0, PREVIEW_MAX) : preview;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getPreview() {
        return preview;
    }

    public void setPreview(String preview) {
        this.preview = truncatePreview(preview);
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }

    public Timestamp getStarredAt() {
        return starredAt;
    }

    public void setStarredAt(Timestamp starredAt) {
        this.starredAt = starredAt;
    }

    /** Builds a short preview string from a message: text, 'Photo', or 'Voice message'. */
    public static String previewFor(DisplayMessage message) {
        if (message == null) {
            return null;
        }
        if (message.isVoice()) {
            return "Voice message";
        }
        if (message instanceof ImageMessage && ((ImageMessage) message).isImage()) {
            return "Photo";
        }
        String text = message.getDisplayText();
        if (text != null && !text.isEmpty()) {
            if (text.length() > PREVIEW_MAX) {
                text = text.substring(0, PREVIEW_MAX);
            }
            return text;
        }
        return null;
    }

    public boolean isMedia() {
        return "image".equals(type) || "voice".equals(type);
    }

    public String documentId(String conversationId, String messageId) {
        return conversationId == null || messageId == null
                ? null : conversationId + "_" + messageId;
    }
}

