package com.chatterbox.easychat;

public class ChatroomIdGenerator {

    private ChatroomIdGenerator() {}

    public static String getChatroomId(String userId1, String userId2) {
        if (userId1 == null || userId2 == null) {
            return null;
        }
        if (userId1.compareTo(userId2) < 0) {
            return userId1 + "_" + userId2;
        } else {
            return userId2 + "_" + userId1;
        }
    }

    /** True only for the current canonical sorted form. */
    public static boolean isCanonicalIdForParticipants(String chatroomId, String userId1, String userId2) {
        return chatroomId != null && chatroomId.equals(getChatroomId(userId1, userId2));
    }

    /**
     * Legacy chatrooms were sometimes stored as {@code uid2_uid1} instead of the
     * canonical {@code uid1_uid2}. Both forms identify the same two participants.
     */
    public static boolean isValidIdForParticipants(String chatroomId, String userId1, String userId2) {
        if (chatroomId == null || userId1 == null || userId2 == null) {
            return false;
        }
        return chatroomId.equals(userId1 + "_" + userId2)
                || chatroomId.equals(userId2 + "_" + userId1);
    }

    /** True for a legacy reversed ID that is not the canonical form. */
    public static boolean isLegacyReversedIdForParticipants(String chatroomId, String userId1, String userId2) {
        return isValidIdForParticipants(chatroomId, userId1, userId2)
                && !isCanonicalIdForParticipants(chatroomId, userId1, userId2);
    }
}
