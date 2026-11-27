package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.repository.ChatroomResolver;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Pure merge of the existing 1-to-1 query and the group query. Sorting happens
 * on the client so neither collection needs a new composite Firestore index.
 */
public final class ChatListMerger {

    /** Newest first; undated rows last; ties broken deterministically. */
    public static final Comparator<ChatListEntry> NEWEST_FIRST = (left, right) -> {
        long leftTime = millis(left.getLastMessageTimestamp());
        long rightTime = millis(right.getLastMessageTimestamp());
        if (leftTime != rightTime) {
            return Long.compare(rightTime, leftTime);
        }
        int byKind = left.getKind().compareTo(right.getKind());
        if (byKind != 0) {
            return byKind;
        }
        String leftId = left.getId() == null ? "" : left.getId();
        String rightId = right.getId() == null ? "" : right.getId();
        return leftId.compareTo(rightId);
    };

    private ChatListMerger() {
    }

    public static List<ChatListEntry> merge(Collection<ChatroomModel> chatrooms,
                                            Collection<GroupModel> groups) {
        List<ChatListEntry> entries = new ArrayList<>();
        // Empty rooms are hidden until the first message, and duplicate rooms
        // for the same two participants collapse to one row using the same
        // preference rule as ChatActivity's room resolution.
        for (ChatroomModel model : ChatroomResolver.forChatList(chatrooms)) {
            if (model != null && model.getChatroomId() != null) {
                entries.add(ChatListEntry.chatroom(model.getChatroomId(), model));
            }
        }
        if (groups != null) {
            for (GroupModel model : groups) {
                if (model != null && model.getGroupId() != null) {
                    entries.add(ChatListEntry.group(model.getGroupId(), model));
                }
            }
        }
        entries.sort(NEWEST_FIRST);
        return entries;
    }

    private static long millis(Timestamp timestamp) {
        return timestamp == null ? Long.MIN_VALUE : timestamp.toDate().getTime();
    }
}
