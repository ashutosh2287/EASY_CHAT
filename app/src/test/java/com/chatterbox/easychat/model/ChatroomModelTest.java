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
}