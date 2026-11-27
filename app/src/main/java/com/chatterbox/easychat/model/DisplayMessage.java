package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

/** Common shape shared by 1-to-1 messages and group messages (text or system). */
public interface DisplayMessage {

    String getDocumentId();

    String getSenderId();

    String getSenderName();

    /** Text to render inside a bubble; system events return null. */
    String getDisplayText();

    Timestamp getTimestamp();

    boolean isEdited();

    boolean isSystem();

    String getSystemEvent();

    String getTargetUserId();
}
