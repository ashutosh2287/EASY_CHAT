package com.chatterbox.easychat.utils;

import java.util.Set;

/** Pure block filter shared by the Chats list and message list. */
public final class BlockedUsers {

    private BlockedUsers() {
    }

    /** Messages from a blocked sender stay in Firestore but are never rendered. */
    public static boolean hides(String senderId, Set<String> blocked) {
        return senderId != null && blocked != null && blocked.contains(senderId);
    }
}
