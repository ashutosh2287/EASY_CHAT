package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatPrefs;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.repository.ChatroomResolver;
import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Pure merge of the existing 1-to-1 query and the group query. Sorting happens
 * on the client so neither collection needs a new composite Firestore index.
 */
public final class ChatListMerger {

    public enum Filter {
        ALL,
        UNREAD,
        GROUPS
    }

    public static final int MAX_PINNED = 3;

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
        return merge(chatrooms, groups, null, false);
    }

    /**
     * Merges both sources, applies per-user preferences, and puts up to three
     * pinned conversations above the rest. Archived rows appear only in the
     * archived view. The plain two-argument merge keeps the forward picker
     * independent of the user's organisation choices.
     */
    public static List<ChatListEntry> merge(Collection<ChatroomModel> chatrooms,
                                            Collection<GroupModel> groups,
                                            Map<String, ChatPrefs> prefs,
                                            boolean archivedView) {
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

        List<ChatListEntry> result = new ArrayList<>();
        List<ChatListEntry> pinned = new ArrayList<>();
        for (ChatListEntry entry : entries) {
            ChatPrefs pref = prefs == null ? null : prefs.get(entry.getId());
            entry.setPrefs(pref);
            boolean archived = pref != null && pref.isArchived();
            if (archived == archivedView) {
                if (pref != null && pref.isPinned()) {
                    pinned.add(entry);
                } else {
                    result.add(entry);
                }
            }
        }

        pinned.sort(NEWEST_FIRST);
        int pinCount = Math.min(MAX_PINNED, pinned.size());
        List<ChatListEntry> topPinned = new ArrayList<>();
        for (int i = 0; i < pinCount; i++) {
            ChatListEntry entry = pinned.get(i);
            entry.setPinnedInList(true);
            topPinned.add(entry);
        }
        // A fourth pinned row still appears, but in normal newest-first order.
        result.addAll(pinned.subList(pinCount, pinned.size()));
        result.sort(NEWEST_FIRST);
        topPinned.addAll(result);
        return topPinned;
    }

    /** Filter chips operate on the already merged, unread-injected rows. */
    public static List<ChatListEntry> filter(List<ChatListEntry> entries, Filter filter) {
        List<ChatListEntry> result = new ArrayList<>();
        if (entries == null || filter == null) {
            return result;
        }
        for (ChatListEntry entry : entries) {
            boolean keep;
            switch (filter) {
                case UNREAD:
                    keep = entry.getUnreadCount() > 0L;
                    break;
                case GROUPS:
                    keep = entry.isGroup();
                    break;
                case ALL:
                default:
                    keep = true;
                    break;
            }
            if (keep) {
                result.add(entry);
            }
        }
        return result;
    }

    /** An archived chat returns on a new incoming message unless it is muted. */
    public static boolean shouldUnarchive(ChatListEntry entry, String myUid, long nowMillis) {
        ChatPrefs pref = entry.getPrefs();
        if (pref == null || !pref.isArchived() || pref.isMuted(nowMillis)) {
            return false;
        }
        long updatedAt = pref.updatedAtMillis();
        Timestamp lastMessage = entry.getLastMessageTimestamp();
        if (updatedAt <= 0L || lastMessage == null) {
            return false;
        }
        return millis(lastMessage) > updatedAt
                && (myUid == null || !myUid.equals(lastMessageSenderId(entry)));
    }

    private static String lastMessageSenderId(ChatListEntry entry) {
        return entry.isGroup()
                ? entry.getGroup().getLastMessageSenderId()
                : entry.getChatroom().getLastMessageSenderId();
    }

    private static long millis(Timestamp timestamp) {
        return timestamp == null ? Long.MIN_VALUE : timestamp.toDate().getTime();
    }
}
