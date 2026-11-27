package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class GroupMessageModelTest {

    @Test
    public void fromNullMap_isNullSafe() {
        GroupMessageModel message = GroupMessageModel.from((Map<String, Object>) null, "m1");
        assertEquals("m1", message.getMessageId());
        assertNull(message.getSenderId());
        assertNull(message.getTimestamp());
        assertFalse(message.isText());
        assertFalse(message.isSystem());
    }

    @Test
    public void fromTextMap_parsesAllFields() {
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", "alice");
        data.put("senderName", "Alice");
        data.put("text", "hello");
        data.put("timestamp", new Timestamp(new Date(1_000L)));
        data.put("type", GroupModel.TYPE_TEXT);

        GroupMessageModel message = GroupMessageModel.from(data, "m2");
        assertEquals("m2", message.getMessageId());
        assertEquals("alice", message.getSenderId());
        assertEquals("Alice", message.getSenderName());
        assertEquals("hello", message.getText());
        assertEquals(new Timestamp(new Date(1_000L)), message.getTimestamp());
        assertTrue(message.isText());
        assertFalse(message.isSystem());
    }

    @Test
    public void fromSystemMap_parsesEventAndTargetWithNoFreeText() {
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", "alice");
        data.put("senderName", "Alice");
        data.put("timestamp", 2_000L);
        data.put("type", GroupModel.TYPE_SYSTEM);
        data.put("systemEvent", GroupModel.EVENT_ADDED);
        data.put("targetUserId", "bob");

        GroupMessageModel message = GroupMessageModel.from(data, "m3");
        assertNull(message.getText());
        assertTrue(message.isSystem());
        assertTrue(message.isEvent(GroupModel.EVENT_ADDED));
        assertFalse(message.isEvent(GroupModel.EVENT_LEFT));
        assertEquals("bob", message.getTargetUserId());
        assertEquals(new Timestamp(new Date(2_000L)), message.getTimestamp());
    }
}
