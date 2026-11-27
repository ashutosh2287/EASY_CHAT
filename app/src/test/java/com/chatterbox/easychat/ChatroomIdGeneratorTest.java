package com.chatterbox.easychat;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ChatroomIdGeneratorTest {

    @Test
    public void getChatroomId_returnsConsistentIdRegardlessOfOrder() {
        String id1 = ChatroomIdGenerator.getChatroomId("alice", "bob");
        String id2 = ChatroomIdGenerator.getChatroomId("bob", "alice");
        assertEquals(id1, id2);
    }

    @Test
    public void getChatroomId_returnsExpectedFormat() {
        String id = ChatroomIdGenerator.getChatroomId("userA", "userB");
        assertEquals("userA_userB", id);
    }

    @Test
    public void getChatroomId_returnsConsistentForDifferentInputs() {
        String id = ChatroomIdGenerator.getChatroomId("alice", "charlie");
        assertEquals("alice_charlie", id);
    }

    @Test
    public void getChatroomId_returnsNullForNullInput() {
        assertNull(ChatroomIdGenerator.getChatroomId(null, "bob"));
        assertNull(ChatroomIdGenerator.getChatroomId("alice", null));
        assertNull(ChatroomIdGenerator.getChatroomId(null, null));
    }

    @Test
    public void getChatroomId_returnsNotNullForValidInput() {
        assertNotNull(ChatroomIdGenerator.getChatroomId("user1", "user2"));
    }

    @Test
    public void getChatroomId_isDeterministic() {
        String first = ChatroomIdGenerator.getChatroomId("alpha", "beta");
        for (int i = 0; i < 100; i++) {
            assertEquals(first, ChatroomIdGenerator.getChatroomId("alpha", "beta"));
        }
    }

    @Test
    public void getChatroomId_noHashCollisionRisk() {
        String normalCase = ChatroomIdGenerator.getChatroomId("ab", "ba");
        assertEquals("ab_ba", normalCase);
    }

    @Test
    public void isValidIdForParticipants_acceptsCanonicalAndLegacyReversed() {
        assertTrue(ChatroomIdGenerator.isValidIdForParticipants("alice_bob", "alice", "bob"));
        assertTrue(ChatroomIdGenerator.isValidIdForParticipants("bob_alice", "alice", "bob"));
        assertTrue(ChatroomIdGenerator.isCanonicalIdForParticipants("alice_bob", "alice", "bob"));
        assertTrue(ChatroomIdGenerator.isLegacyReversedIdForParticipants("bob_alice", "alice", "bob"));
    }

    @Test
    public void isValidIdForParticipants_rejectsUnrelatedIds() {
        assertFalse(ChatroomIdGenerator.isValidIdForParticipants("alice_carol", "alice", "bob"));
        assertFalse(ChatroomIdGenerator.isValidIdForParticipants(null, "alice", "bob"));
        assertFalse(ChatroomIdGenerator.isValidIdForParticipants("alice_bob", null, "bob"));
    }
}
