package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import java.util.List;
import java.util.Map;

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

    /** Quoted message payload; legacy documents return null. */
    default ReplyTo getReplyTo() {
        return null;
    }

    /** uid -> emoji reactions; legacy documents return null. */
    default Map<String, String> getReactions() {
        return null;
    }

    /** Copied messages carry a true flag; legacy documents return false. */
    default boolean isForwarded() {
        return false;
    }

    /** Tombstones keep ordering but render as a placeholder; legacy messages return false. */
    default boolean isDeleted() {
        return false;
    }

    /** Sender-generated link metadata; legacy and receiver-only messages return null. */
    default com.chatterbox.easychat.utils.LinkPreviewFetcher.LinkPreview getLinkPreview() {
        return null;
    }

    /** Voice bubbles carry a storage path and a bounded clip length. */
    default boolean isVoice() {
        return false;
    }

    default String getVoiceStoragePath() {
        return null;
    }

    default long getDurationMs() {
        return 0;
    }

    /** Polls are group-only; all other message types return false. */
    default boolean isPoll() {
        return false;
    }

    default String getPollQuestion() {
        return null;
    }

    default List<String> getPollOptions() {
        return null;
    }

    default Map<String, List<Integer>> getPollVotes() {
        return null;
    }

    default boolean isPollMultiChoice() {
        return false;
    }

    default boolean isPollAnonymous() {
        return false;
    }

    default Timestamp getPollClosesAt() {
        return null;
    }

    /** Events are group-only; all other message types return false. */
    default boolean isEvent() {
        return false;
    }

    default String getEventTitle() {
        return null;
    }

    default Timestamp getEventStartAt() {
        return null;
    }

    default Timestamp getEventEndAt() {
        return null;
    }

    default String getEventLocation() {
        return null;
    }

    default String getEventNote() {
        return null;
    }

    default Map<String, String> getEventRsvp() {
        return null;
    }
}
