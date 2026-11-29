package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;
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

    @Test
    public void fromImageMap_parsesMediaFieldsNullSafely() {
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", "alice");
        data.put("senderName", "Alice");
        data.put("type", "image");
        data.put("timestamp", 3_000L);
        data.put("storagePath", "chatMedia/g1/m3.jpg");
        data.put("thumbPath", "chatMedia/g1/m3_thumb.jpg");
        data.put("width", 1600);
        data.put("height", 900);
        data.put("caption", "Sunset");

        GroupMessageModel message = GroupMessageModel.from(data, "m3");

        assertTrue(message.isImage());
        assertFalse(message.isText());
        assertFalse(message.isSystem());
        assertEquals("Sunset", message.getDisplayText());
        assertEquals("chatMedia/g1/m3.jpg", message.getStoragePath());
        assertEquals("chatMedia/g1/m3_thumb.jpg", message.getThumbPath());
        assertEquals(1600, message.getImageWidth());
        assertEquals(900, message.getImageHeight());
        assertFalse(message.isUploading());
    }

    @Test
    public void fromMap_parsesValidReactionsAndIgnoresJunk() {
        Map<String, Object> data = new HashMap<>();
        Map<String, Object> reactions = new HashMap<>();
        reactions.put("alice", "\uD83D\uDC4D");
        reactions.put("bob", "nope");
        data.put("reactions", reactions);

        GroupMessageModel message = GroupMessageModel.from(data, "m3");

        assertEquals(1, message.getReactions().size());
        assertEquals("\uD83D\uDC4D", message.getReactions().get("alice"));
    }

    @Test
    public void malformedImageFields_doNotThrow() {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "image");
        data.put("width", "wide");
        data.put("height", "tall");

        GroupMessageModel message = GroupMessageModel.from(data, "m4");

        assertTrue(message.isImage());
        assertEquals(0, message.getImageWidth());
        assertEquals(0, message.getImageHeight());
        assertNull(message.getStoragePath());
    }

    @Test
    public void fromMap_parsesForwardedOnlyWhenTrue() {
        Map<String, Object> data = new HashMap<>();
        data.put("forwarded", true);
        assertTrue(GroupMessageModel.from(data, "m5").isForwarded());
        data.put("forwarded", 1);
        assertFalse(GroupMessageModel.from(data, "m5").isForwarded());
        assertFalse(GroupMessageModel.from(new HashMap<>(), "m5").isForwarded());
    }

    @Test
    public void fromMap_parsesDeletedTombstone() {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "deleted");
        data.put("deletedBy", "alice");
        GroupMessageModel message = GroupMessageModel.from(data, "m6");

        assertTrue(message.isDeleted());
        assertFalse(message.isImage());
        assertFalse(message.isSystem());
        assertNull(message.getDisplayText());
    }

    @Test
    public void fromMap_parsesPollFieldsAndVotes() {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "poll");
        data.put("question", "Which day?");
        data.put("options", Arrays.asList("Sat", "Sun"));
        data.put("multiChoice", true);
        data.put("anonymous", true);
        data.put("closesAt", new Timestamp(new Date(1_700_000_000_000L)));
        Map<String, Object> votes = new HashMap<>();
        votes.put("alice", Arrays.asList(0L, 1L));
        votes.put("bob", Arrays.asList("bad"));
        data.put("votes", votes);

        GroupMessageModel message = GroupMessageModel.from(data, "poll1");

        assertTrue(message.isPoll());
        assertFalse(message.isImage());
        assertEquals("Which day?", message.getDisplayText());
        assertEquals(Arrays.asList("Sat", "Sun"), message.getPollOptions());
        assertTrue(message.isPollMultiChoice());
        assertTrue(message.isPollAnonymous());
        assertEquals(1_700_000_000_000L, message.getPollClosesAt().toDate().getTime());
        assertEquals(Arrays.asList(0, 1), message.getPollVotes().get("alice"));
        assertFalse(message.getPollVotes().containsKey("bob"));
    }

    @Test
    public void fromMap_parsesEventFieldsAndRsvp() {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "event");
        data.put("title", "Hike");
        data.put("startAt", new Timestamp(new Date(1_700_000_000_000L)));
        data.put("endAt", new Timestamp(new Date(1_700_000_600_000L)));
        data.put("location", "Park");
        data.put("note", "Bring water");
        Map<String, Object> rsvp = new HashMap<>();
        rsvp.put("alice", "going");
        rsvp.put("bob", 1);
        data.put("rsvp", rsvp);

        GroupMessageModel message = GroupMessageModel.from(data, "event1");

        assertTrue(message.isEvent());
        assertFalse(message.isPoll());
        assertEquals("Hike", message.getDisplayText());
        assertEquals(1_700_000_000_000L, message.getEventStartAt().toDate().getTime());
        assertEquals(1_700_000_600_000L, message.getEventEndAt().toDate().getTime());
        assertEquals("Park", message.getEventLocation());
        assertEquals("Bring water", message.getEventNote());
        assertEquals("going", message.getEventRsvp().get("alice"));
        assertFalse(message.getEventRsvp().containsKey("bob"));
    }
}
