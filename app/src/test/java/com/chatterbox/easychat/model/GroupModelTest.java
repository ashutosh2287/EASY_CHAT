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
    public void toTextMessageMap_forwardedFlagIsOptional() {
        Map<String, Object> data = GroupModel.toTextMessageMap(
                CREATOR, "Alice", "hello", "TS", null, true);

        assertEquals(6, data.size());
        assertEquals(Boolean.TRUE, data.get("forwarded"));
        assertFalse(GroupModel.toTextMessageMap(CREATOR, "Alice", "hello", "TS")
                .containsKey("forwarded"));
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
        Map<String, Object> lastRead = new HashMap<>();
        lastRead.put(CREATOR, 3_000L);
        data.put("lastRead", lastRead);
        Map<String, Object> clearedAt = new HashMap<>();
        clearedAt.put(CREATOR, 4_000L);
        data.put("clearedAt", clearedAt);

        GroupModel model = GroupModel.from(data, "g2");
        assertEquals("g2", model.getGroupId());
        assertEquals("Trip", model.getName());
        assertEquals(Arrays.asList(CREATOR, "bob"), model.getMembers());
        assertEquals(Collections.singletonList(CREATOR), model.getAdmins());
        assertEquals(new Timestamp(new Date(1_000L)), model.getCreatedAt());
        assertEquals(new Timestamp(new Date(2_000L)), model.getLastMessageTimestamp());
        assertEquals(new Timestamp(new Date(3_000L)), model.getLastRead(CREATOR));
        assertEquals(new Timestamp(new Date(4_000L)), model.getClearedAt(CREATOR));
        assertNull(model.getClearedAt("bob"));
        assertNull(empty.getLastRead(CREATOR));
        assertNull(empty.getClearedAt(CREATOR));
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

    @Test
    public void toPollMessageMap_buildsStrictShapeOnly() {
        Map<String, Object> poll = GroupModel.toPollMessageMap(CREATOR, "alice", "Day?",
                Arrays.asList("Sat", "Sun"), true, false, 1_700_000_000_000L, Timestamp.now());

        assertEquals(GroupModel.TYPE_POLL, poll.get("type"));
        assertEquals("Day?", poll.get("question"));
        assertEquals(Arrays.asList("Sat", "Sun"), poll.get("options"));
        assertEquals(true, poll.get("multiChoice"));
        assertEquals(false, poll.get("anonymous"));
        assertTrue(poll.get("votes") instanceof Map);
        assertTrue(poll.containsKey("closesAt"));
        assertTrue(poll.containsKey("timestamp"));

        Map<String, Object> openEnded = GroupModel.toPollMessageMap(CREATOR, "alice", "Day?",
                Arrays.asList("Sat", "Sun"), false, true, null, Timestamp.now());
        assertFalse(openEnded.containsKey("closesAt"));
    }

    @Test
    public void toPollMessageMap_rejectsOutOfRangeQuestionsAndOptions() {
        expectIllegal(() -> GroupModel.validatePoll("", Arrays.asList("a", "b")));
        expectIllegal(() -> GroupModel.validatePoll(repeat("x", 201), Arrays.asList("a", "b")));
        expectIllegal(() -> GroupModel.validatePoll("q", Collections.singletonList("a")));
        expectIllegal(() -> GroupModel.validatePoll("q", Arrays.asList("a", "  ")));
        expectIllegal(() -> GroupModel.validatePoll("q", Arrays.asList("a", repeat("x", 61))));
        expectIllegal(() -> GroupModel.validatePoll("q",
                Arrays.asList("1", "2", "3", "4", "5", "6", "7")));
    }

    @Test
    public void toEventMessageMap_buildsStrictShapeOnly() {
        long start = 1_700_000_000_000L;
        Map<String, Object> event = GroupModel.toEventMessageMap(CREATOR, "alice", "Hike",
                start, start + 3600000L, "Park", "Bring water", Timestamp.now());

        assertEquals(GroupModel.TYPE_EVENT, event.get("type"));
        assertEquals("Hike", event.get("title"));
        assertEquals(new Timestamp(new Date(start)), event.get("startAt"));
        assertEquals(new Timestamp(new Date(start + 3600000L)), event.get("endAt"));
        assertEquals("Park", event.get("location"));
        assertEquals("Bring water", event.get("note"));
        assertTrue(event.get("rsvp") instanceof Map);

        Map<String, Object> minimal = GroupModel.toEventMessageMap(CREATOR, "alice", "Hike",
                start, null, "", "", Timestamp.now());
        assertFalse(minimal.containsKey("endAt"));
        assertFalse(minimal.containsKey("location"));
        assertFalse(minimal.containsKey("note"));
    }

    @Test
    public void toEventMessageMap_rejectsBadTimesAndLongFields() {
        long start = 1_700_000_000_000L;
        expectIllegal(() -> GroupModel.validateEvent("  ", start, null, null, null));
        expectIllegal(() -> GroupModel.validateEvent(repeat("x", 101), start, null, null, null));
        expectIllegal(() -> GroupModel.validateEvent("Hike", null, null, null, null));
        expectIllegal(() -> GroupModel.validateEvent("Hike", start, start - 1, null, null));
        expectIllegal(() -> GroupModel.validateEvent("Hike", start, null, repeat("x", 101), null));
        expectIllegal(() -> GroupModel.validateEvent("Hike", start, null, null, repeat("x", 501)));
    }

    @Test
    public void fromMap_parsesPinDescriptionAndAdminsOnly() {
        Map<String, Object> data = new HashMap<>();
        data.put("name", "Squad");
        data.put("members", Arrays.asList(CREATOR, "bob"));
        data.put("admins", Collections.singletonList(CREATOR));
        data.put("pinnedMessageId", "m1");
        data.put("description", "Weekend plans");
        data.put("adminsOnly", true);

        GroupModel group = GroupModel.from(data, "g1");

        assertEquals("g1", group.getGroupId());
        assertEquals("m1", group.getPinnedMessageId());
        assertEquals("Weekend plans", group.getDescription());
        assertTrue(group.isAdminsOnly());
        assertTrue(group.isAdmin(CREATOR));
        assertFalse(group.isAdmin("bob"));
    }

    @Test
    public void validateDescription_allowsEmptyAndRejectsOver200() {
        GroupModel.validateDescription("");
        GroupModel.validateDescription(null);
        GroupModel.validateDescription(repeat("x", 200));
        expectIllegal(() -> GroupModel.validateDescription(repeat("x", 201)));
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
