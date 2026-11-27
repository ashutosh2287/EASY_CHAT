package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.Map;

public class ChatMessageModel implements DisplayMessage {
    @DocumentId
    private String documentId;
    private String message;
    private String senderId;
    private Timestamp timestamp;
    private Timestamp editedAt;

    public ChatMessageModel() {
    }

    public ChatMessageModel(String message, String senderId, Timestamp timestamp) {
        this.message = message;
        this.senderId = senderId;
        this.timestamp = timestamp;
    }

    /** Null-safe parser for current and legacy message documents. */
    public static ChatMessageModel from(DocumentSnapshot snapshot) {
        if (snapshot == null) {
            return new ChatMessageModel();
        }
        return from(snapshot.getData(), snapshot.getId());
    }

    public static ChatMessageModel from(Map<String, Object> data, String documentId) {
        ChatMessageModel model = new ChatMessageModel();
        model.setDocumentId(documentId);
        if (data == null) {
            return model;
        }
        Object message = data.get("message");
        Object senderId = data.get("senderId");
        model.setMessage(message instanceof String ? (String) message : "");
        model.setSenderId(senderId instanceof String ? (String) senderId : null);
        model.setTimestamp(asTimestamp(data.get("timestamp")));
        model.setEditedAt(asTimestamp(data.get("editedAt")));
        return model;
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

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }

    public String getDocumentId() {
        return documentId;
    }

    public void setDocumentId(String documentId) {
        this.documentId = documentId;
    }

    public Timestamp getEditedAt() {
        return editedAt;
    }

    public void setEditedAt(Timestamp editedAt) {
        this.editedAt = editedAt;
    }

    public boolean isEdited() {
        return editedAt != null;
    }

    @Override
    public String getDisplayText() {
        return message;
    }

    @Override
    public String getSenderName() {
        return null;
    }

    @Override
    public boolean isSystem() {
        return false;
    }

    @Override
    public String getSystemEvent() {
        return null;
    }

    @Override
    public String getTargetUserId() {
        return null;
    }
}
