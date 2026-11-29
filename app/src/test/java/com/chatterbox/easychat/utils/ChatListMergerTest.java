package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.model.ChatListEntry;
import com.chatterbox.easychat.model.ChatPrefs;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.GroupModel;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    private static ChatPrefs prefs(boolean pinned, boolean archived, Long mutedUntil,
                                   long updatedAtMillis) {
        Map<String, Object> data = new HashMap<>();
        data.put("pinned", pinned);
        data.put("archived", archived);
        data.put("mutedUntil", mutedUntil == null
                ? null : new Timestamp(new Date(mutedUntil)));
        data.put("updatedAt", new Timestamp(new Date(updatedAtMillis)));
        return ChatPrefs.from(data);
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

    @Test
    public void merge_pinsOnlyThreeNewestPinnedRowsAtTheTop() {
        Map<String, ChatPrefs> prefs = new HashMap<>();
        prefs.put("p1", prefs(true, false, null, 500L));
        prefs.put("p2", prefs(true, false, null, 500L));
        prefs.put("p3", prefs(true, false, null, 500L));
        prefs.put("p4", prefs(true, false, null, 500L));
        prefs.put("normal", prefs(false, false, null, 500L));

        List<ChatListEntry> entries = ChatListMerger.merge(
                Arrays.asList(
                        room("p1", Arrays.asList("alice", "u1"), 1000L),
                        room("p2", Arrays.asList("alice", "u2"), 4000L),
                        room("p3", Arrays.asList("alice", "u3"), 3000L),
                        room("p4", Arrays.asList("alice", "u4"), 5000L),
                        room("normal", Arrays.asList("alice", "u5"), 6000L)),
                Collections.emptyList(), prefs, false);

        assertEquals("p4", entries.get(0).getId());
        assertEquals("p2", entries.get(1).getId());
        assertEquals("p3", entries.get(2).getId());
        assertTrue(entries.get(0).isPinned());
        assertTrue(entries.get(2).isPinned());
        assertFalse(entries.get(3).isPinned());
        assertEquals("normal", entries.get(3).getId());
        assertEquals("p1", entries.get(4).getId());
    }

    @Test
    public void merge_archivedRowsOnlyAppearInArchivedView() {
        Map<String, ChatPrefs> prefs = new HashMap<>();
        prefs.put("archived", prefs(false, true, null, 1000L));
        List<ChatroomModel> rooms = Arrays.asList(
                room("archived", Arrays.asList("alice", "bob"), 2000L),
                room("active", Arrays.asList("alice", "carol"), 1000L));

        List<ChatListEntry> main = ChatListMerger.merge(rooms, null, prefs, false);
        assertEquals(Collections.singletonList("active"), ids(main));

        List<ChatListEntry> archived = ChatListMerger.merge(rooms, null, prefs, true);
        assertEquals(Collections.singletonList("archived"), ids(archived));
    }

    @Test
    public void filter_supportsUnreadAndGroupsChips() {
        ChatListEntry readRoom = ChatListEntry.chatroom("read", room("read", 2000L));
        ChatListEntry unreadRoom = ChatListEntry.chatroom("unread", room("unread", 3000L));
        unreadRoom.setUnreadCount(2L);
        ChatListEntry groupEntry = ChatListEntry.group("group", group("group", 1000L));
        List<ChatListEntry> all = Arrays.asList(readRoom, unreadRoom, groupEntry);

        assertEquals(Arrays.asList("unread"), ids(ChatListMerger.filter(all, ChatListMerger.Filter.UNREAD)));
        assertEquals(Arrays.asList("group"), ids(ChatListMerger.filter(all, ChatListMerger.Filter.GROUPS)));
        assertEquals(3, ChatListMerger.filter(all, ChatListMerger.Filter.ALL).size());
    }

    @Test
    public void shouldUnarchiveOnlyForIncomingMessageAfterArchiveAndNotWhenMuted() {
        ChatroomModel model = room("room", Arrays.asList("alice", "bob"), 2000L);
        model.setLastMessageSenderId("bob");
        ChatListEntry entry = ChatListEntry.chatroom("room", model);
        entry.setPrefs(prefs(false, true, null, 1000L));
        assertTrue(ChatListMerger.shouldUnarchive(entry, "alice", 3000L));

        ChatListEntry muted = ChatListEntry.chatroom("room", model);
        muted.setPrefs(prefs(false, true, 4000L, 1000L));
        assertFalse(ChatListMerger.shouldUnarchive(muted, "alice", 3000L));

        model.setLastMessageSenderId("alice");
        assertFalse(ChatListMerger.shouldUnarchive(entry, "alice", 3000L));

        model.setLastMessageTimestamp(new Timestamp(new Date(500L)));
        assertFalse(ChatListMerger.shouldUnarchive(entry, "alice", 3000L));
    }

    private static List<String> ids(List<ChatListEntry> entries) {
        List<String> result = new java.util.ArrayList<>();
        for (ChatListEntry entry : entries) {
            result.add(entry.getId());
        }
        return result;
    }
}
