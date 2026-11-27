package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
public class GroupModelTest {

    private static final String CREATOR = "alice";

    @Test
    public void toGroupCreateMap_hasRequiredFieldsAndCreatorAsAdmin() {
        Map<String, Object> data = GroupModel.toGroupCreateMap(
                "Weekend plan", "https://example.com/p.png", CREATOR, "Alice",
                Arrays.asList(CREATOR, "bob"), "SERVER_TS", "SERVER_TS");

        assertEquals("Weekend plan", data.get("name"));
        assertEquals("https://example.com/p.png", data.get("photoUrl"));
        assertEquals(CREATOR, data.get("createdBy"));
        assertEquals("SERVER_TS", data.get("createdAt"));
        assertEquals("SERVER_TS", data.get("lastMessageTimestamp"));
        assertEquals(Arrays.asList(CREATOR, "bob"), data.get("members"));
        assertEquals(Collections.singletonList(CREATOR), data.get("admins"));
        assertEquals("", data.get("lastMessage"));
        assertEquals(CREATOR, data.get("lastMessageSenderId"));
        assertEquals("Alice", data.get("lastMessageSenderName"));
    }

    @Test
    public void toGroupCreateMap_omitsBlankPhotoUrl() {
        Map<String, Object> data = GroupModel.toGroupCreateMap(
                "Trip", "  ", CREATOR, "Alice", Arrays.asList(CREATOR, "bob"), 1L, 1L);

        assertFalse(data.containsKey("photoUrl"));
    }

    @Test
    public void validateCreation_acceptsMinimumV1Group() {
        GroupModel.validateCreation("Hi", CREATOR, "Alice", Arrays.asList(CREATOR, "bob"));
    }

    @Test
    public void validateCreation_rejectsInvalidNames() {
        expectIllegal(() -> GroupModel.validateCreation("", CREATOR, "Alice",
                Arrays.asList(CREATOR, "bob")));
        expectIllegal(() -> GroupModel.validateCreation("   ", CREATOR, "Alice",
                Arrays.asList(CREATOR, "bob")));
        expectIllegal(() -> GroupModel.validateCreation(repeat("x", 41), CREATOR, "Alice",
                Arrays.asList(CREATOR, "bob")));
    }

    @Test
    public void validateCreation_rejectsInvalidMembershipAndActors() {
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "Alice",
                Collections.singletonList(CREATOR)));
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "Alice", null));
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "Alice",
                Arrays.asList(CREATOR, CREATOR)));
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "Alice",
                Arrays.asList("bob", "carol")));
        expectIllegal(() -> GroupModel.validateCreation("Hi", null, "Alice",
                Arrays.asList(CREATOR, "bob")));
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "  ",
                Arrays.asList(CREATOR, "bob")));
    }

    @Test
    public void validateCreation_rejectsMoreThanFiftyMembers() {
        List<String> members = new java.util.ArrayList<>();
        for (int i = 0; i < GroupModel.MAX_MEMBERS + 1; i++) {
            members.add("u" + i);
        }
        members.add(0, CREATOR);
        expectIllegal(() -> GroupModel.validateCreation("Hi", CREATOR, "Alice", members));
    }

    @Test
    public void toTextMessageMap_hasExpectedKeysAndValidatesText() {
        Map<String, Object> data = GroupModel.toTextMessageMap(CREATOR, "Alice", "hello", "TS");

        assertEquals(5, data.size());
        assertEquals(CREATOR, data.get("senderId"));
        assertEquals("Alice", data.get("senderName"));
        assertEquals("hello", data.get("text"));
        assertEquals("TS", data.get("timestamp"));
        assertEquals(GroupModel.TYPE_TEXT, data.get("type"));

        expectIllegal(() -> GroupModel.toTextMessageMap(CREATOR, "Alice", "  ", "TS"));
        expectIllegal(() -> GroupModel.toTextMessageMap(CREATOR, "Alice",
                repeat("x", GroupModel.MAX_MESSAGE_LENGTH + 1), "TS"));
        expectIllegal(() -> GroupModel.toTextMessageMap("", "Alice", "hi", "TS"));
    }

    @Test
    public void toSystemMessageMap_hasExpectedKeysAndValidatesEvent() {
        Map<String, Object> data = GroupModel.toSystemMessageMap(
                CREATOR, "Alice", "TS", GroupModel.EVENT_ADDED, "bob");

        assertEquals(6, data.size());
        assertEquals(CREATOR, data.get("senderId"));
        assertEquals("Alice", data.get("senderName"));
        assertEquals("TS", data.get("timestamp"));
        assertEquals(GroupModel.TYPE_SYSTEM, data.get("type"));
        assertEquals(GroupModel.EVENT_ADDED, data.get("systemEvent"));
        assertEquals("bob", data.get("targetUserId"));

        expectIllegal(() -> GroupModel.toSystemMessageMap(
                CREATOR, "Alice", "TS", "unknown", "bob"));
        expectIllegal(() -> GroupModel.toSystemMessageMap(
                CREATOR, "Alice", "TS", GroupModel.EVENT_LEFT, ""));
    }

    @Test
    public void isKnownEvent_onlyAcceptsV1Events() {
        assertTrue(GroupModel.isKnownEvent(GroupModel.EVENT_CREATED));
        assertTrue(GroupModel.isKnownEvent(GroupModel.EVENT_ADDED));
        assertTrue(GroupModel.isKnownEvent(GroupModel.EVENT_REMOVED));
        assertTrue(GroupModel.isKnownEvent(GroupModel.EVENT_LEFT));
        assertFalse(GroupModel.isKnownEvent("joined"));
        assertFalse(GroupModel.isKnownEvent(null));
    }

    @Test
    public void fromMap_isNullSafeAndParsesListsAndTimestamps() {
        GroupModel empty = GroupModel.from(null, "g1");
        assertEquals("g1", empty.getGroupId());
        assertNull(empty.getName());
        assertTrue(empty.getMembers().isEmpty());
        assertTrue(empty.getAdmins().isEmpty());
        assertFalse(empty.isMember(CREATOR));

        Map<String, Object> data = new HashMap<>();
        data.put("name", "Trip");
        data.put("members", Arrays.asList(CREATOR, "bob"));
        data.put("admins", Collections.singletonList(CREATOR));
        data.put("createdAt", new Timestamp(new Date(1_000L)));
        data.put("lastMessageTimestamp", 2_000L);

        GroupModel model = GroupModel.from(data, "g2");
        assertEquals("g2", model.getGroupId());
        assertEquals("Trip", model.getName());
        assertEquals(Arrays.asList(CREATOR, "bob"), model.getMembers());
        assertEquals(Collections.singletonList(CREATOR), model.getAdmins());
        assertEquals(new Timestamp(new Date(1_000L)), model.getCreatedAt());
        assertEquals(new Timestamp(new Date(2_000L)), model.getLastMessageTimestamp());
        assertTrue(model.isMember(CREATOR));
        assertTrue(model.isAdmin(CREATOR));
        assertFalse(model.isAdmin("bob"));
    }

    @Test
    public void membershipHelpers_returnCopiesWithoutMutatingSource() {
        GroupModel model = GroupModel.from(new HashMap<>(), "g");
        model.setMembers(new java.util.ArrayList<>(Arrays.asList(CREATOR, "bob")));
        model.setAdmins(new java.util.ArrayList<>(Collections.singletonList(CREATOR)));

        assertEquals(Arrays.asList(CREATOR, "bob", "carol"), model.withMember("carol"));
        assertEquals(Collections.singletonList("bob"), model.withoutMember(CREATOR));
        assertEquals(Arrays.asList(CREATOR, "bob"), model.withAdmin("bob"));
        assertEquals(Collections.emptyList(), model.withoutAdmin(CREATOR));

        // Original lists are untouched, so a rejected write cannot corrupt UI state.
        assertEquals(Arrays.asList(CREATOR, "bob"), model.getMembers());
        assertEquals(Collections.singletonList(CREATOR), model.getAdmins());
        assertEquals(model.withMember("bob"), model.getMembers());
    }

    private static void expectIllegal(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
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
