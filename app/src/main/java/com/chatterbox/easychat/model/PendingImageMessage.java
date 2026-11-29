package com.chatterbox.easychat.model;

import com.chatterbox.easychat.utils.ImageMessageFactory;
import com.google.firebase.Timestamp;

/** An image being encoded or uploaded; shown in the chat until Firestore confirms it. */
public class PendingImageMessage implements ImageMessage {

    private final String messageId;
    private final String conversationId;
    private final String senderId;
    private final String senderName;
    private final String localImageUri;
    private int width;
    private int height;
    private final String caption;
    private final Timestamp timestamp;
    private boolean uploading = true;
    private boolean failed;
    private int progress;
    private ReplyTo replyTo;

    public PendingImageMessage(String messageId, String conversationId, String senderId,
                               String senderName, String localImageUri, int width, int height,
                               String caption, Timestamp timestamp) {
        this.messageId = messageId;
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.localImageUri = localImageUri;
        this.width = width;
        this.height = height;
        this.caption = caption;
        this.timestamp = timestamp;
    }

    public void setDimensions(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public void setUploading(boolean uploading) {
        this.uploading = uploading;
    }

    public void setFailed(boolean failed) {
        this.failed = failed;
    }

    public void setProgress(int progress) {
        this.progress = Math.max(0, Math.min(100, progress));
    }

    public void setReplyTo(ReplyTo replyTo) {
        this.replyTo = replyTo;
    }

    @Override
    public ReplyTo getReplyTo() {
        return replyTo;
    }

    @Override
    public boolean isImage() {
        return true;
    }

    @Override
    public String getStoragePath() {
        return ImageMessageFactory.fullPath(conversationId, messageId);
    }

    @Override
    public String getThumbPath() {
        return ImageMessageFactory.thumbPath(conversationId, messageId);
    }

    @Override
    public int getImageWidth() {
        return width;
    }

    @Override
    public int getImageHeight() {
        return height;
    }

    @Override
    public String getCaption() {
        return caption;
    }

    @Override
    public String getLocalImageUri() {
        return localImageUri;
    }

    @Override
    public boolean isUploading() {
        return uploading;
    }

    @Override
    public boolean isUploadFailed() {
        return failed;
    }

    @Override
    public int getUploadProgress() {
        return progress;
    }

    @Override
    public String getDocumentId() {
        return messageId;
    }

    @Override
    public String getSenderId() {
        return senderId;
    }

    @Override
    public String getSenderName() {
        return senderName;
    }

    @Override
    public String getDisplayText() {
        return caption;
    }

    @Override
    public Timestamp getTimestamp() {
        return timestamp;
    }

    @Override
    public boolean isEdited() {
        return false;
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
