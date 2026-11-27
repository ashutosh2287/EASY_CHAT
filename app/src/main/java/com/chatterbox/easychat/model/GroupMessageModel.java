package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.Map;

/** Null-safe model for documents in groups/{groupId}/messages. */
public class GroupMessageModel implements DisplayMessage {

    @DocumentId
    private String messageId;
    private String senderId;
    private String senderName;
    private String text;
    private Timestamp timestamp;
    private String type;
    private String systemEvent;
    private String targetUserId;

    public GroupMessageModel() {
    }

    public static GroupMessageModel from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new GroupMessageModel();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static GroupMessageModel from(Map<String, Object> data, String documentId) {
        GroupMessageModel model = new GroupMessageModel();
        model.setMessageId(documentId);
        if (data == null) {
            return model;
        }

        model.setSenderId(asString(data.get("senderId")));
        model.setSenderName(asString(data.get("senderName")));
        model.setText(asString(data.get("text")));
        model.setTimestamp(asTimestamp(data.get("timestamp")));
        model.setType(asString(data.get("type")));
        model.setSystemEvent(asString(data.get("systemEvent")));
        model.setTargetUserId(asString(data.get("targetUserId")));
        return model;
    }

    public boolean isText() {
        return GroupModel.TYPE_TEXT.equals(type);
    }

    public boolean isSystem() {
        return GroupModel.TYPE_SYSTEM.equals(type);
    }

    public boolean isEvent(String event) {
        return event != null && event.equals(systemEvent);
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    @Override
    public String getDocumentId() {
        return messageId;
    }

    @Override
    public String getDisplayText() {
        return text;
    }

    @Override
    public boolean isEdited() {
        return false;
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

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getSystemEvent() {
        return systemEvent;
    }

    public void setSystemEvent(String systemEvent) {
        this.systemEvent = systemEvent;
    }

    public String getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(String targetUserId) {
        this.targetUserId = targetUserId;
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
}
