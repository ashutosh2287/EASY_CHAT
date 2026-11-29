package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ImageMessageFactoryTest {

    @Test
    public void paths_areDeterministicAndSeparateFullFromThumb() {
        assertEquals("chatMedia/alice_bob/m1.jpg",
                ImageMessageFactory.fullPath("alice_bob", "m1"));
        assertEquals("chatMedia/alice_bob/m1_thumb.jpg",
                ImageMessageFactory.thumbPath("alice_bob", "m1"));
    }

    @Test
    public void chatMap_hasStrictImageShapeAndNoDownloadUrl() {
        Map<String, Object> data = ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 1200, 800, " Trip ", "TS");

        assertEquals(8, data.size());
        assertEquals("image", data.get("type"));
        assertEquals("chatMedia/alice_bob/m1.jpg", data.get("storagePath"));
        assertEquals("chatMedia/alice_bob/m1_thumb.jpg", data.get("thumbPath"));
        assertEquals(1200, data.get("width"));
        assertEquals(800, data.get("height"));
        assertEquals("Trip", data.get("caption"));
        assertEquals("TS", data.get("timestamp"));
        assertFalse(data.containsKey("message"));
        assertFalse(data.containsKey("url"));
    }

    @Test
    public void chatMap_omitsBlankCaption() {
        Map<String, Object> data = ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 800, 600, "  ", "TS");
        assertFalse(data.containsKey("caption"));
    }

    @Test
    public void groupMap_includesSenderNameAndUsesGroupPath() {
        Map<String, Object> data = ImageMessageFactory.groupMessageMap(
                "alice", "Alice", "g1", "m2", 1600, 900, null, "TS");

        assertEquals(8, data.size());
        assertEquals("Alice", data.get("senderName"));
        assertEquals("chatMedia/g1/m2.jpg", data.get("storagePath"));
        assertEquals("chatMedia/g1/m2_thumb.jpg", data.get("thumbPath"));
        assertFalse(data.containsKey("caption"));
    }

    @Test
    public void forwardedMaps_addFlagOnlyWhenRequested() {
        Map<String, Object> chat = ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 800, 600, null, "TS", null, true);
        assertEquals(Boolean.TRUE, chat.get("forwarded"));
        assertEquals(8, chat.size());

        Map<String, Object> group = ImageMessageFactory.groupMessageMap(
                "alice", "Alice", "g1", "m2", 800, 600, null, "TS", null, true);
        assertEquals(Boolean.TRUE, group.get("forwarded"));
        assertEquals(9, group.size());

        assertFalse(ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 800, 600, null, "TS").containsKey("forwarded"));
    }

    @Test
    public void builders_rejectInvalidInput() {
        expectIllegal(() -> ImageMessageFactory.chatMessageMap(
                "", "alice_bob", "m1", 800, 600, null, "TS"));
        expectIllegal(() -> ImageMessageFactory.chatMessageMap(
                "alice", "../bad", "m1", 800, 600, null, "TS"));
        expectIllegal(() -> ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 1601, 600, null, "TS"));
        expectIllegal(() -> ImageMessageFactory.chatMessageMap(
                "alice", "alice_bob", "m1", 800, 600, repeat("x", 1001), "TS"));
        expectIllegal(() -> ImageMessageFactory.groupMessageMap(
                "alice", "", "g1", "m1", 800, 600, null, "TS"));
    }

    private static void expectIllegal(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(true);
        }
    }

    private static String repeat(String value, int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
