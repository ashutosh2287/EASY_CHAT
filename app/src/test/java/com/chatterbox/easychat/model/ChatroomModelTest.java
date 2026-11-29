package com.chatterbox.easychat.model;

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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class ChatroomModelTest {

    @Test
    public void defaultConstructor_createsEmptyModel() {
        ChatroomModel model = new ChatroomModel();
        assertNull(model.getChatroomId());
        assertNull(model.getUserIds());
        assertNull(model.getLastMessageTimestamp());
        assertNull(model.getLastMessageSenderId());
        assertNull(model.getLastMessage());
        assertNull(model.getOtherUserProfilePic());
        assertNull(model.getOtherUserName());
        assertNull(model.getOtherUserNames());
        assertNull(model.getOtherUserProfilePics());
    }

    @Test
    public void constructorWithAllFields_setsFields() {
        Timestamp ts = new Timestamp(new Date(1234567890000L));
        List<String> userIds = Arrays.asList("user1", "user2");
        ChatroomModel model = new ChatroomModel("room1", userIds, ts, "sender1", "last msg");

        assertEquals("room1", model.getChatroomId());
        assertSame(userIds, model.getUserIds());
        assertSame(ts, model.getLastMessageTimestamp());
        assertEquals("sender1", model.getLastMessageSenderId());
        assertEquals("last msg", model.getLastMessage());
    }

    @Test
    public void constructorWithoutSenderId_setsSenderIdNull() {
        Timestamp ts = new Timestamp(new Date());
        List<String> userIds = Arrays.asList("user1", "user2");
        ChatroomModel model = new ChatroomModel("room1", userIds, ts, "last msg");

        assertEquals("room1", model.getChatroomId());
        assertSame(userIds, model.getUserIds());
        assertSame(ts, model.getLastMessageTimestamp());
        assertNull(model.getLastMessageSenderId());
        assertEquals("last msg", model.getLastMessage());
    }

    @Test
    public void setters_updateFields() {
        ChatroomModel model = new ChatroomModel();
        Timestamp ts = new Timestamp(new Date());
        List<String> userIds = Arrays.asList("a", "b");

        model.setChatroomId("new_id");
        model.setUserIds(userIds);
        model.setLastMessageTimestamp(ts);
        model.setLastMessageSenderId("sender");
        model.setLastMessage("new message");
        model.setOtherUserProfilePic("pic_url");
        model.setOtherUserName("Other User");

        assertEquals("new_id", model.getChatroomId());
        assertSame(userIds, model.getUserIds());
        assertSame(ts, model.getLastMessageTimestamp());
        assertEquals("sender", model.getLastMessageSenderId());
        assertEquals("new message", model.getLastMessage());
        assertEquals("pic_url", model.getOtherUserProfilePic());
        assertEquals("Other User", model.getOtherUserName());
    }

    @Test
    public void otherUserNamesMap_operations() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> names = new HashMap<>();
        names.put("user1", "Alice");
        names.put("user2", "Bob");
        model.setOtherUserNames(names);

        assertSame(names, model.getOtherUserNames());
        assertEquals("Alice", model.getOtherUserName("user1"));
        assertEquals("Bob", model.getOtherUserName("user2"));
        assertNull(model.getOtherUserName("user3"));
        assertNull(model.getOtherUserName(null));
    }

    @Test
    public void otherUserProfilePicsMap_operations() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> pics = new HashMap<>();
        pics.put("user1", "pic1.jpg");
        pics.put("user2", "pic2.jpg");
        model.setOtherUserProfilePics(pics);

        assertSame(pics, model.getOtherUserProfilePics());
        assertEquals("pic1.jpg", model.getOtherUserProfilePic("user1"));
        assertEquals("pic2.jpg", model.getOtherUserProfilePic("user2"));
        assertNull(model.getOtherUserProfilePic("user3"));
        assertNull(model.getOtherUserProfilePic(null));
    }

    @Test
    public void hasOtherUserMetadata_returnsTrueWhenBothMapsHaveKey() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> names = new HashMap<>();
        names.put("user1", "Alice");
        Map<String, String> pics = new HashMap<>();
        pics.put("user1", "pic.jpg");
        model.setOtherUserNames(names);
        model.setOtherUserProfilePics(pics);

        assertTrue(model.hasOtherUserMetadata("user1"));
    }

    @Test
    public void hasOtherUserMetadata_returnsFalseWhenNamesMapMissing() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> pics = new HashMap<>();
        pics.put("user1", "pic.jpg");
        model.setOtherUserProfilePics(pics);

        assertFalse(model.hasOtherUserMetadata("user1"));
    }

    @Test
    public void hasOtherUserMetadata_returnsFalseWhenPicsMapMissing() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> names = new HashMap<>();
        names.put("user1", "Alice");
        model.setOtherUserNames(names);

        assertFalse(model.hasOtherUserMetadata("user1"));
    }

    @Test
    public void hasOtherUserMetadata_returnsFalseForNullUserId() {
        ChatroomModel model = new ChatroomModel();
        Map<String, String> names = new HashMap<>();
        names.put("user1", "Alice");
        Map<String, String> pics = new HashMap<>();
        pics.put("user1", "pic.jpg");
        model.setOtherUserNames(names);
        model.setOtherUserProfilePics(pics);

        assertFalse(model.hasOtherUserMetadata(null));
    }

    @Test
    public void hasOtherUserMetadata_returnsFalseForEmptyMaps() {
        ChatroomModel model = new ChatroomModel();
        model.setOtherUserNames(Collections.emptyMap());
        model.setOtherUserProfilePics(Collections.emptyMap());

        assertFalse(model.hasOtherUserMetadata("user1"));
    }

    @Test
    public void unreadCounts_defaultToZeroWhenMissing() {
        ChatroomModel model = new ChatroomModel();
        assertEquals(0, model.getUnreadCount("user1"));
        assertNull(model.getUnreadCounts());

        model.setUnreadCounts(new HashMap<>());
        assertEquals(0, model.getUnreadCount("user1"));
        assertEquals(0, model.getUnreadCount(null));
    }

    @Test
    public void unreadCounts_returnStoredValue() {
        ChatroomModel model = new ChatroomModel();
        Map<String, Long> counts = new HashMap<>();
        counts.put("user1", 3L);
        model.setUnreadCounts(counts);

        assertSame(counts, model.getUnreadCounts());
        assertEquals(3, model.getUnreadCount("user1"));
        assertEquals(0, model.getUnreadCount("user2"));
    }

    @Test
    public void lastRead_returnsStoredTimestamp() {
        ChatroomModel model = new ChatroomModel();
        Timestamp timestamp = new Timestamp(new Date(1700000000000L));
        Map<String, Timestamp> lastRead = new HashMap<>();
        lastRead.put("user1", timestamp);
        model.setLastRead(lastRead);

        assertSame(lastRead, model.getLastRead());
        assertSame(timestamp, model.getLastRead("user1"));
        assertNull(model.getLastRead("user2"));
        assertNull(model.getLastRead(null));
    }

    @Test
    public void lastRead_returnsNullWhenMapMissing() {
        ChatroomModel model = new ChatroomModel();
        assertNull(model.getLastRead());
        assertNull(model.getLastRead("user1"));
    }

    @Test
    public void clearedAt_parsesOwnAndOtherCutoffs() {
        Map<String, Object> clearedAt = new HashMap<>();
        clearedAt.put("user1", 1700000000000L);
        Map<String, Object> data = new HashMap<>();
        data.put("clearedAt", clearedAt);

        ChatroomModel model = ChatroomModel.from(data, "user1_user2");

        assertEquals(new Timestamp(new Date(1700000000000L)), model.getClearedAt("user1"));
        assertNull(model.getClearedAt("user2"));
        assertNull(model.getClearedAt(null));
    }

    @Test
    public void fromMap_handlesLegacyMissingAndNullFields() {
        Map<String, Object> data = new HashMap<>();
        data.put("userIds", Arrays.asList("bob", "alice"));
        data.put("lastMessage", "hello");
        data.put("otherUserNames", null);
        data.put("unreadCounts", null);

        ChatroomModel model = ChatroomModel.from(data, "bob_alice");

        assertEquals("bob_alice", model.getChatroomId());
        assertEquals(Arrays.asList("bob", "alice"), model.getUserIds());
        assertEquals("hello", model.getLastMessage());
        assertNull(model.getLastMessageTimestamp());
        assertTrue(model.getOtherUserNames().isEmpty());
        assertEquals(0, model.getUnreadCount("alice"));
        assertFalse(model.hasOtherUserMetadata("alice"));
    }

    @Test
    public void fromMap_coercesLegacyTimestampAndCountTypes() {
        Map<String, Object> names = new HashMap<>();
        names.put("alice", "Alice");
        names.put("bob", null);
        Map<String, Object> pics = new HashMap<>();
        pics.put("alice", "pic.jpg");
        pics.put("bob", null);
        Map<String, Object> counts = new HashMap<>();
        counts.put("alice", 3);
        Map<String, Object> lastRead = new HashMap<>();
        lastRead.put("alice", 1700000000000L);

        Map<String, Object> data = new HashMap<>();
        data.put("chatroomId", "alice_bob");
        data.put("userIds", Arrays.asList("alice", "bob", null, ""));
        data.put("lastMessageTimestamp", 1699999999000L);
        data.put("otherUserNames", names);
        data.put("otherUserProfilePics", pics);
        data.put("unreadCounts", counts);
        data.put("lastRead", lastRead);

        ChatroomModel model = ChatroomModel.from(data, "ignored");

        assertEquals("alice_bob", model.getChatroomId());
        assertEquals(Arrays.asList("alice", "bob"), model.getUserIds());
        assertNotNull(model.getLastMessageTimestamp());
        assertEquals(1699999999000L, model.getLastMessageTimestamp().toDate().getTime());
        assertTrue(model.hasOtherUserMetadata("alice"));
        assertNull(model.getOtherUserNames().get("bob"));
        assertEquals(3, model.getUnreadCount("alice"));
        assertNotNull(model.getLastRead("alice"));
        assertEquals(1700000000000L, model.getLastRead("alice").toDate().getTime());
    }
}