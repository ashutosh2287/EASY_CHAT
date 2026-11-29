package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

/** One row in the Chats list: either an existing 1-to-1 room or a Firestore group. */
public final class ChatListEntry {

    public enum Kind {
        CHATROOM,
        GROUP
    }

    private final Kind kind;
    private final String id;
    private final ChatroomModel chatroom;
    private final GroupModel group;
    private ChatPrefs prefs;
    private boolean pinnedInList;
    private long unreadCount;

    private ChatListEntry(Kind kind, String id, ChatroomModel chatroom, GroupModel group) {
        this.kind = kind;
        this.id = id;
        this.chatroom = chatroom;
        this.group = group;
    }

    public static ChatListEntry chatroom(String id, ChatroomModel model) {
        return new ChatListEntry(Kind.CHATROOM, id, model, null);
    }

    public static ChatListEntry group(String id, GroupModel model) {
        return new ChatListEntry(Kind.GROUP, id, null, model);
    }

    public Kind getKind() {
        return kind;
    }

    public String getId() {
        return id;
    }

    public ChatroomModel getChatroom() {
        return chatroom;
    }

    public GroupModel getGroup() {
        return group;
    }

    public boolean isGroup() {
        return kind == Kind.GROUP;
    }

    /** Null while the room has no messages yet; those rows sort last. */
    public Timestamp getLastMessageTimestamp() {
        return isGroup() ? group.getLastMessageTimestamp() : chatroom.getLastMessageTimestamp();
    }

    public ChatPrefs getPrefs() {
        return prefs;
    }

    public void setPrefs(ChatPrefs prefs) {
        this.prefs = prefs;
    }

    public boolean isPinned() {
        return pinnedInList;
    }

    public void setPinnedInList(boolean pinnedInList) {
        this.pinnedInList = pinnedInList;
    }

    public boolean isMuted() {
        return prefs != null && prefs.isMuted(System.currentTimeMillis());
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = Math.max(0L, unreadCount);
    }
}
