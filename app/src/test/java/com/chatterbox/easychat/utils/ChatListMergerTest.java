package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChatListMergerTest {

    private static ChatroomModel room(String id, long millis) {
        return room(id, Arrays.asList("alice", "bob"), millis);
    }

    private static ChatroomModel room(String id, List<String> userIds, long millis) {
        ChatroomModel model = new ChatroomModel();
        model.setChatroomId(id);
        model.setUserIds(userIds);
        model.setLastMessage("hello");
        model.setLastMessageTimestamp(new Timestamp(new Date(millis)));
        return model;
    }

    private static GroupModel group(String id, long millis) {
        GroupModel model = new GroupModel();
        model.setGroupId(id);
        model.setLastMessageTimestamp(new Timestamp(new Date(millis)));
        return model;
    }

    @Test
    public void merge_sortsBothSourcesTogetherNewestFirst() {
        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(room("room-old", Arrays.asList("alice", "bob"), 1000L),
                        room("room-new", Arrays.asList("alice", "carol"), 5000L)),
                Collections.singletonList(group("group-mid", 3000L)));

        assertEquals(3, entries.size());
        assertEquals("room-new", entries.get(0).getId());
        assertEquals("group-mid", entries.get(1).getId());
        assertEquals("room-old", entries.get(2).getId());
        assertTrue(entries.get(1).isGroup());
        assertFalse(entries.get(0).isGroup());
    }

    @Test
    public void merge_putsUndatedRowsLast() {
        ChatroomModel undated = room("room-undated", 0L);
        undated.setLastMessageTimestamp(null);

        List<ChatListEntry> entries = ChatListMerger.merge(
                Collections.singletonList(undated), Collections.singletonList(group("group-old", 1000L)));

        assertEquals("group-old", entries.get(0).getId());
        assertEquals("room-undated", entries.get(1).getId());
    }

    @Test
    public void merge_breaksTimestampTiesDeterministically() {
        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(room("b-room", Arrays.asList("alice", "bob"), 2000L),
                        room("a-room", Arrays.asList("alice", "carol"), 2000L)),
                Arrays.asList(group("z-group", 2000L), group("a-group", 2000L)));

        // Chatrooms sort before groups, then by document id.
        assertEquals("a-room", entries.get(0).getId());
        assertEquals("b-room", entries.get(1).getId());
        assertEquals("a-group", entries.get(2).getId());
        assertEquals("z-group", entries.get(3).getId());
    }

    @Test
    public void merge_ignoresNullsAndKeepsOriginalModels() {
        ChatroomModel chatroom = room("room", 2000L);
        GroupModel group = group("group", 1000L);

        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(chatroom, null), Arrays.asList(group, null));

        assertEquals(2, entries.size());
        assertEquals(chatroom, entries.get(0).getChatroom());
        assertEquals(group, entries.get(1).getGroup());
    }

    @Test
    public void merge_handlesNullCollections() {
        assertTrue(ChatListMerger.merge(null, null).isEmpty());
    }

    @Test
    public void merge_hidesRoomsWithoutALastMessage() {
        ChatroomModel empty = room("empty-room", 9000L);
        empty.setLastMessage("");
        ChatroomModel withMessage = room("with-message", 1000L);

        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(empty, withMessage), Collections.emptyList());

        assertEquals(1, entries.size());
        assertEquals("with-message", entries.get(0).getId());
    }

    @Test
    public void merge_collapsesDuplicateRoomsAndPrefersNewestMessage() {
        ChatroomModel canonical = room("alice_bob", 1000L);
        ChatroomModel legacy = room("bob_alice", 2000L);
        legacy.setLastMessage("newest legacy message");

        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(canonical, legacy), Collections.emptyList());

        assertEquals(1, entries.size());
        assertEquals("bob_alice", entries.get(0).getId());
        assertEquals(legacy, entries.get(0).getChatroom());
    }
}
