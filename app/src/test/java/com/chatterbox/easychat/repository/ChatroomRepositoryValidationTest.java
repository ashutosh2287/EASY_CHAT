package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ChatroomRepositoryValidationTest {

    private static final String ALICE = "alice";
    private static final String BOB = "bob";

    private static ChatroomModel chatroom(String chatroomId, List<String> userIds) {
        ChatroomModel model = new ChatroomModel();
        model.setChatroomId(chatroomId);
        model.setUserIds(userIds);
        return model;
    }

    private static ChatroomModel validChatroom() {
        return chatroom(ChatroomIdGenerator.getChatroomId(ALICE, BOB), Arrays.asList(ALICE, BOB));
    }

    private static void expectIllegalArgument(Runnable action, String expectedMessage) {
        try {
            action.run();
            fail("Expected IllegalArgumentException: " + expectedMessage);
        } catch (IllegalArgumentException e) {
            assertEquals(expectedMessage, e.getMessage());
        }
    }

    // --- validateChatroomModel ---

    @Test
    public void validateChatroomModel_acceptsCanonicalChatroom() {
        ChatroomRepository.validateChatroomModel(validChatroom());
    }

    @Test
    public void validateChatroomModel_rejectsNullModel() {
        expectIllegalArgument(
                () -> ChatroomRepository.validateChatroomModel(null),
                "Chatroom ID is required");
    }

    @Test
    public void validateChatroomModel_rejectsEmptyChatroomId() {
        expectIllegalArgument(
                () -> ChatroomRepository.validateChatroomModel(chatroom("", Arrays.asList(ALICE, BOB))),
                "Chatroom ID is required");
    }

    @Test
    public void validateChatroomModel_rejectsChatroomIdThatDoesNotMatchParticipants() {
        expectIllegalArgument(
                () -> ChatroomRepository.validateChatroomModel(chatroom("wrong_id", Arrays.asList(ALICE, BOB))),
                "Chatroom ID does not match its participants");
    }

    @Test
    public void validateChatroomModel_acceptsParticipantsInEitherOrder() {
        ChatroomRepository.validateChatroomModel(
                chatroom(ChatroomIdGenerator.getChatroomId(ALICE, BOB), Arrays.asList(BOB, ALICE)));
    }

    @Test
    public void validateChatroomModel_acceptsLegacyReversedChatroomId() {
        ChatroomRepository.validateChatroomModel(chatroom("bob_alice", Arrays.asList(ALICE, BOB)));
    }

    @Test
    public void validateChatroomModel_rejectsUnrelatedChatroomId() {
        expectIllegalArgument(
                () -> ChatroomRepository.validateChatroomModel(
                        chatroom("alice_carol", Arrays.asList(ALICE, BOB))),
                "Chatroom ID does not match its participants");
    }

    // --- validatedUserIds ---

    @Test
    public void validatedUserIds_returnsDefensiveCopy() {
        List<String> input = Arrays.asList(ALICE, BOB);
        List<String> result = ChatroomRepository.validatedUserIds(input);

        assertEquals(Arrays.asList(ALICE, BOB), result);
        assertNotSame(input, result);
    }

    @Test
    public void validatedUserIds_rejectsNull() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(null),
                "A chatroom must have exactly two participants");
    }

    @Test
    public void validatedUserIds_rejectsTooFewParticipants() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Collections.singletonList(ALICE)),
                "A chatroom must have exactly two participants");
    }

    @Test
    public void validatedUserIds_rejectsTooManyParticipants() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Arrays.asList(ALICE, BOB, "carol")),
                "A chatroom must have exactly two participants");
    }

    @Test
    public void validatedUserIds_rejectsIdenticalParticipants() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Arrays.asList(ALICE, ALICE)),
                "Chatroom participants must be two distinct user IDs");
    }

    @Test
    public void validatedUserIds_rejectsEmptyFirstParticipant() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Arrays.asList("", BOB)),
                "Chatroom participants must be two distinct user IDs");
    }

    @Test
    public void validatedUserIds_rejectsEmptySecondParticipant() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Arrays.asList(ALICE, "")),
                "Chatroom participants must be two distinct user IDs");
    }

    @Test
    public void validatedUserIds_rejectsNullParticipant() {
        expectIllegalArgument(
                () -> ChatroomRepository.validatedUserIds(Arrays.asList(ALICE, null)),
                "Chatroom participants must be two distinct user IDs");
    }

    // --- stringMap ---

    @Test
    public void stringMap_returnsEmptyMapForNullInput() {
        assertTrue(ChatroomRepository.stringMap(null).isEmpty());
    }

    @Test
    public void stringMap_returnsEmptyMapForNonMapInput() {
        assertTrue(ChatroomRepository.stringMap("not a map").isEmpty());
        assertTrue(ChatroomRepository.stringMap(42).isEmpty());
        assertTrue(ChatroomRepository.stringMap(Arrays.asList(ALICE, BOB)).isEmpty());
    }

    @Test
    public void stringMap_convertsStringKeyedMap() {
        Map<String, Object> raw = new HashMap<>();
        raw.put(ALICE, "Alice");
        raw.put(BOB, "Bob");

        Map<String, String> result = ChatroomRepository.stringMap(raw);

        assertEquals(2, result.size());
        assertEquals("Alice", result.get(ALICE));
        assertEquals("Bob", result.get(BOB));
    }

    @Test
    public void stringMap_dropsEntriesWithNonStringKeysOrValues() {
        Map<Object, Object> raw = new HashMap<>();
        raw.put(ALICE, "Alice");
        raw.put(7, "Seven");
        raw.put("carol", 7);

        Map<String, String> result = ChatroomRepository.stringMap(raw);

        assertEquals(1, result.size());
        assertEquals("Alice", result.get(ALICE));
    }

    // --- displayName ---

    @Test
    public void displayName_returnsUsernameWhenPresent() {
        UserModel user = new UserModel();
        user.setUsername("alice");

        assertEquals("alice", ChatroomRepository.displayName(user, "fallback"));
    }

    @Test
    public void displayName_fallsBackWhenUsernameIsNull() {
        assertEquals("fallback", ChatroomRepository.displayName(new UserModel(), "fallback"));
    }

    @Test
    public void displayName_fallsBackWhenUsernameIsEmpty() {
        UserModel user = new UserModel();
        user.setUsername("");

        assertEquals("fallback", ChatroomRepository.displayName(user, "fallback"));
    }
}