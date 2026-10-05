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
}
