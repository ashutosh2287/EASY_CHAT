package com.chatterbox.easychat.model;

/** Common shape for both stored and in-flight image messages. */
public interface ImageMessage extends DisplayMessage {

    boolean isImage();

    String getStoragePath();

    String getThumbPath();

    int getImageWidth();

    int getImageHeight();

    String getCaption();

    /** Local content Uri string, present only while an upload is in flight. */
    String getLocalImageUri();

    boolean isUploading();

    boolean isUploadFailed();

    int getUploadProgress();
}
