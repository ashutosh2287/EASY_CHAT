package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FcmNotificationPayloadTest {

    private static Map<String, String> data(String... pairs) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    public void chatPayloadUsesSenderAsTitleAndMutesByConversation() {
        FcmNotificationPayload payload = FcmNotificationPayload.from(data(
                "type", "chat",
                "senderId", "bob",
                "senderName", "Bob",
                "chatroomId", "alice_bob",
                "bodyPreview", "hello",
                "messageId", "m1"));

        assertEquals("Bob", payload.title());
        assertEquals("hello", payload.text());
        assertEquals("alice_bob", payload.muteKey());
        assertEquals("chatroom:alice_bob", payload.foregroundKey());
        assertFalse(payload.isGroup());
    }

    @Test
    public void groupPayloadUsesGroupNameAndMutesByGroup() {
        FcmNotificationPayload payload = FcmNotificationPayload.from(data(
                "type", "group",
                "senderId", "bob",
                "senderName", "Bob",
                "groupId", "g1",
                "groupName", "Weekend",
                "bodyPreview", "hello",
                "messageId", "m2"));

        assertTrue(payload.isGroup());
        assertEquals("Weekend", payload.title());
        assertEquals("Bob: hello", payload.text());
        assertEquals("g1", payload.muteKey());
        assertEquals("group:g1", payload.foregroundKey());
    }

    @Test
    public void missingGroupNameFallsBackToSender() {
        FcmNotificationPayload payload = FcmNotificationPayload.from(data(
                "type", "group",
                "senderId", "bob",
                "senderName", "Bob",
                "groupId", "g1",
                "bodyPreview", "hello"));

        assertEquals("Bob", payload.title());
        assertEquals("Bob: hello", payload.text());
    }

    @Test
    public void missingSenderNameFallsBackToId() {
        FcmNotificationPayload payload = FcmNotificationPayload.from(data(
                "type", "chat",
                "senderId", "bob",
                "chatroomId", "alice_bob",
                "bodyPreview", "hello"));

        assertEquals("bob", payload.title());
    }

    @Test
    public void legacyAndIncompletePayloadsAreIgnored() {
        assertNull(FcmNotificationPayload.from(null));
        assertNull(FcmNotificationPayload.from(data("userId", "bob", "body", "hello")));
        assertNull(FcmNotificationPayload.from(data("type", "chat", "senderId", "bob")));
        assertNull(FcmNotificationPayload.from(data(
                "type", "chat", "bodyPreview", "hello")));
    }

    @Test
    public void foregroundKeyIsNullWhenConversationIdIsMissing() {
        FcmNotificationPayload payload = FcmNotificationPayload.from(data(
                "type", "chat",
                "senderId", "bob",
                "bodyPreview", "hello"));

        assertNull(payload.foregroundKey());
        assertEquals("bob", payload.muteKey());
    }
}
