package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

/** A reaction on a status item, stored at statuses/{ownerId}/items/{statusId}/views/{viewerId}. */
public final class StatusReaction {

    private static final String[] VALID_EMOJIS = {
            "thumbs_up", "heart", "laugh", "wow", "sad", "pray"
    };

    private String reaction;
    private Timestamp reactedAt;

    public StatusReaction() {
    }

    public StatusReaction(String reaction, Timestamp reactedAt) {
        this.reaction = reaction;
        this.reactedAt = reactedAt;
    }

    public String getReaction() {
        return reaction;
    }

    public void setReaction(String reaction) {
        this.reaction = reaction;
    }

    public Timestamp getReactedAt() {
        return reactedAt;
    }

    public void setReactedAt(Timestamp reactedAt) {
        this.reactedAt = reactedAt;
    }

    public static boolean isValidEmoji(String emoji) {
        if (emoji == null) {
            return false;
        }
        for (String valid : VALID_EMOJIS) {
            if (valid.equals(emoji)) {
                return true;
            }
        }
        return false;
    }

    public static String getEmojiString(String emojiKey) {
        // This will be called with the string resource name
        // The actual emoji string is in strings.xml
        return null; // Not used directly; UI reads from strings.xml
    }
}