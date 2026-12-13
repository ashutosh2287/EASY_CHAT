package com.chatterbox.easychat.model;

import com.chatterbox.easychat.utils.ImageMessageFactory;
import com.chatterbox.easychat.utils.LinkPreviewFetcher.LinkPreview;
import com.chatterbox.easychat.utils.Reactions;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.Map;

public class ChatMessageModel implements ImageMessage {
    @DocumentId
    private String documentId;
    private String message;
    private String senderId;
    private Timestamp timestamp;
    private Timestamp editedAt;
    private String type;
    private String storagePath;
    private String thumbPath;
    private int imageWidth;
    private int imageHeight;
    private String caption;
    private ReplyTo replyTo;
    private Map<String, String> reactions;
    private boolean forwarded;
    private LinkPreview linkPreview;
    private long durationMs;
    private Timestamp expireAt;          // server timestamp when message should expire (disappearing messages)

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
        model.setType(data.get("type") instanceof String ? (String) data.get("type") : null);
        model.setStoragePath(data.get("storagePath") instanceof String
                ? (String) data.get("storagePath") : null);
        model.setThumbPath(data.get("thumbPath") instanceof String
                ? (String) data.get("thumbPath") : null);
        model.setImageWidth(asInt(data.get("width")));
        model.setImageHeight(asInt(data.get("height")));
        model.setCaption(data.get("caption") instanceof String
                ? (String) data.get("caption") : null);
        model.setReplyTo(ReplyTo.from(data.get("replyTo")));
        model.setReactions(Reactions.parse(data.get("reactions")));
        model.setForwarded(data.get("forwarded") instanceof Boolean
                && (Boolean) data.get("forwarded"));
        model.setLinkPreview(LinkPreview.from(data.get("linkPreview")));
        model.setDurationMs(data.get("durationMs") instanceof Number
                ? ((Number) data.get("durationMs")).longValue() : 0);
        model.setExpireAt(asTimestamp(data.get("expireAt")));
        return model;
    }

    private static int asInt(Object value) {
        return value instanceof Number ? Math.max(0, ((Number) value).intValue()) : 0;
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
        return isImage() ? caption : message;
    }

    @Override
    public boolean isImage() {
        return ImageMessageFactory.TYPE_IMAGE.equals(type);
    }

    @Override
    public String getStoragePath() {
        return storagePath;
    }

    public void setStoragePath(String storagePath) {
        this.storagePath = storagePath;
    }

    @Override
    public String getThumbPath() {
        return thumbPath;
    }

    public void setThumbPath(String thumbPath) {
        this.thumbPath = thumbPath;
    }

    @Override
    public int getImageWidth() {
        return imageWidth;
    }

    public void setImageWidth(int imageWidth) {
        this.imageWidth = imageWidth;
    }

    @Override
    public int getImageHeight() {
        return imageHeight;
    }

    public void setImageHeight(int imageHeight) {
        this.imageHeight = imageHeight;
    }

    @Override
    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    @Override
    public ReplyTo getReplyTo() {
        return replyTo;
    }

    public void setReplyTo(ReplyTo replyTo) {
        this.replyTo = replyTo;
    }

    @Override
    public Map<String, String> getReactions() {
        return reactions;
    }

    public void setReactions(Map<String, String> reactions) {
        this.reactions = reactions;
    }

    @Override
    public boolean isForwarded() {
        return forwarded;
    }

    public void setForwarded(boolean forwarded) {
        this.forwarded = forwarded;
    }

    @Override
    public LinkPreview getLinkPreview() {
        return linkPreview;
    }

    public void setLinkPreview(LinkPreview linkPreview) {
        this.linkPreview = linkPreview;
    }

    @Override
    public boolean isVoice() {
        return "voice".equals(type);
    }

    @Override
    public String getVoiceStoragePath() {
        return storagePath;
    }

    @Override
    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public Timestamp getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(Timestamp expireAt) {
        this.expireAt = expireAt;
    }

    public boolean isExpired() {
        if (expireAt == null) {
            return false;
        }
        return expireAt.toDate().getTime() <= System.currentTimeMillis();
    }

    @Override
    public boolean isDeleted() {
        return "deleted".equals(type);
    }

    @Override
    public String getLocalImageUri() {
        return null;
    }

    @Override
    public boolean isUploading() {
        return false;
    }

    @Override
    public boolean isUploadFailed() {
        return false;
    }

    @Override
    public int getUploadProgress() {
        return 0;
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
