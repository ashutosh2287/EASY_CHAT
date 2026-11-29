package com.chatterbox.easychat.model;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ReplyToTest {

    private static ReplyTo sample() {
        return new ReplyTo("m1", "alice", "Alice", "hello", "text");
    }

    @Test
    public void roundTripsStrictShape() {
        ReplyTo reply = sample();
        Map<String, Object> data = reply.toMap();
        assertEquals(5, data.size());
        ReplyTo parsed = ReplyTo.from(data);
        assertEquals("m1", parsed.getMessageId());
        assertEquals("alice", parsed.getSenderId());
        assertEquals("Alice", parsed.getSenderName());
        assertEquals("hello", parsed.getPreview());
        assertEquals("text", parsed.getType());
    }

    @Test
    public void rejectsMalformedPayloads() {
        assertNull(ReplyTo.from(null));
        assertNull(ReplyTo.from("not a map"));
        Map<String, Object> missing = sample().toMap();
        missing.remove("preview");
        assertNull(ReplyTo.from(missing));
        Map<String, Object> extra = sample().toMap();
        extra.put("secret", 1);
        ReplyTo parsed = ReplyTo.from(extra);
        assertTrue(parsed != null);
        assertEquals(5, parsed.toMap().size());
        Map<String, Object> overlong = sample().toMap();
        overlong.put("preview", new String(new char[101]).replace('\0', 'x'));
        assertNull(ReplyTo.from(overlong));
        Map<String, Object> badType = sample().toMap();
        badType.put("type", "video");
        assertNull(ReplyTo.from(badType));
    }

    @Test
    public void modelFromMapIgnoresInvalidReply() {
        Map<String, Object> data = new HashMap<>();
        data.put("message", "hi");
        data.put("senderId", "alice");
        data.put("replyTo", sample().toMap());
        assertEquals("m1", ChatMessageModel.from(data, "m2").getReplyTo().getMessageId());

        data.put("replyTo", "broken");
        assertNull(ChatMessageModel.from(data, "m2").getReplyTo());
    }
}
