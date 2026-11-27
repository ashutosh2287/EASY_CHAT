package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.ChatroomIdGenerator;
import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChatroomResolverTest {

    private static final String ALICE = "alice";
    private static final String BOB = "bob";
    private static final String CANONICAL = ChatroomIdGenerator.getChatroomId(ALICE, BOB);
    private static final String LEGACY = "bob_alice";
    private static final List<String> PARTICIPANTS = Arrays.asList(BOB, ALICE);

    private static ChatroomResolver.Room room(String id, String lastMessage, long millis) {
        return new ChatroomResolver.Room(id, Arrays.asList(ALICE, BOB), lastMessage,
                millis < 0 ? null : new Timestamp(new Date(millis)));
    }

    @Test
    public void canonicalExists_canonicalWinsAndNothingIsCreated() {
        ChatroomResolver.Resolution result = ChatroomResolver.resolve(
                CANONICAL, PARTICIPANTS, room(CANONICAL, "hello", 1000L), Collections.emptyList());

        assertEquals(CANONICAL, result.getResolvedId());
        assertFalse(result.shouldCreateCanonical());
    }

    @Test
    public void onlyLegacyExists_legacyWinsAndNothingIsCreated() {
        ChatroomResolver.Resolution result = ChatroomResolver.resolve(
                CANONICAL, PARTICIPANTS, null,
                Collections.singletonList(room(LEGACY, "legacy hello", 1000L)));

        assertEquals(LEGACY, result.getResolvedId());
        assertFalse(result.shouldCreateCanonical());
    }

    @Test
    public void bothExist_roomWithNewestMessageWinsAndNothingIsCreated() {
        ChatroomResolver.Resolution result = ChatroomResolver.resolve(CANONICAL, PARTICIPANTS,
                room(CANONICAL, "canonical hello", 1000L),
                Collections.singletonList(room(LEGACY, "legacy hello", 2000L)));

        assertEquals(LEGACY, result.getResolvedId());
        assertFalse(result.shouldCreateCanonical());
    }

    @Test
    public void bothExist_canonicalWinsWhenLegacyIsEmpty() {
        ChatroomResolver.Resolution result = ChatroomResolver.resolve(CANONICAL, PARTICIPANTS,
                room(CANONICAL, "canonical hello", 1000L),
                Collections.singletonList(room(LEGACY, "", 9000L)));

        assertEquals(CANONICAL, result.getResolvedId());
        assertFalse(result.shouldCreateCanonical());
    }

    @Test
    public void neitherExists_canonicalIsCreated() {
        ChatroomResolver.Resolution result = ChatroomResolver.resolve(
                CANONICAL, PARTICIPANTS, null, Collections.emptyList());

        assertEquals(CANONICAL, result.getResolvedId());
        assertTrue(result.shouldCreateCanonical());
    }

    @Test
    public void secondOpenAfterCreate_doesNotCreateAnotherRoom() {
        ChatroomResolver.Resolution first = ChatroomResolver.resolve(
                CANONICAL, PARTICIPANTS, null, Collections.emptyList());
        assertTrue(first.shouldCreateCanonical());

        // Simulates the transaction retry/second tap seeing the document just
        // created by the first open.
        ChatroomResolver.Resolution second = ChatroomResolver.resolve(CANONICAL, PARTICIPANTS,
                room(CANONICAL, "", 1000L), Collections.emptyList());

        assertEquals(CANONICAL, second.getResolvedId());
        assertFalse(second.shouldCreateCanonical());
    }

    @Test
    public void unrelatedRoomsAreIgnored() {
        ChatroomResolver.Room stranger = new ChatroomResolver.Room("alice_carol",
                Arrays.asList(ALICE, "carol"), "not our chat", new Timestamp(new Date(9999L)));

        ChatroomResolver.Resolution result = ChatroomResolver.resolve(
                CANONICAL, PARTICIPANTS, null, Collections.singletonList(stranger));

        assertEquals(CANONICAL, result.getResolvedId());
        assertTrue(result.shouldCreateCanonical());
    }
}
