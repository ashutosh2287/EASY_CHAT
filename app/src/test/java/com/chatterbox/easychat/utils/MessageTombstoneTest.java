package com.chatterbox.easychat.utils;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Date;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class MessageTombstoneTest {

    @Test
    public void updates_markDeletedAndRemoveEveryContentKey() {
        Map<String, Object> updates = MessageTombstone.updates("alice");

        assertEquals(28, updates.size());
        assertEquals("deleted", updates.get("type"));
        assertEquals("alice", updates.get("deletedBy"));
        assertTrue(updates.containsKey("deletedAt"));
        for (String key : new String[]{
                "message", "text", "caption", "storagePath", "thumbPath", "width", "height",
                "replyTo", "forwarded", "editedAt", "reactions", "linkPreview", "durationMs",
                "question", "options", "multiChoice", "anonymous", "closesAt", "votes",
                "title", "startAt", "endAt", "location", "note", "rsvp"}) {
            assertTrue("missing deletion for " + key, updates.containsKey(key));
        }
    }

    @Test
    public void updates_rejectBlankSender() {
        try {
            MessageTombstone.updates("  ");
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void withinWindow_acceptsRecentMessagesOnly() {
        long now = 1_700_000_000_000L;
        assertTrue(MessageTombstone.withinWindow(new Timestamp(new Date(now - 1_000L)), now));
        assertFalse(MessageTombstone.withinWindow(
                new Timestamp(new Date(now - MessageTombstone.DELETE_WINDOW_MS)), now));
        assertFalse(MessageTombstone.withinWindow(null, now));
    }
}
