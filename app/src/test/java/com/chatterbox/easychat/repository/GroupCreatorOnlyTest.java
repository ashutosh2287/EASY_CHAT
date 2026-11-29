package com.chatterbox.easychat.repository;

import org.junit.Test;

import com.chatterbox.easychat.model.GroupModel;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class GroupCreatorOnlyTest {

    @Test
    public void creatorIsTheOnlyMemberAndAdmin() {
        Map<String, Object> data = GroupRepository.buildCreatorOnlyGroupMap(
                "Weekend", null, "alice", "Alice", "createdAt", "previewAt");

        assertEquals(Collections.singletonList("alice"), data.get("members"));
        assertEquals(Collections.singletonList("alice"), data.get("admins"));
        assertEquals("alice", data.get("createdBy"));
        assertEquals("alice", data.get("lastMessageSenderId"));
        assertEquals("", data.get("lastMessage"));
        assertFalse(data.containsKey("photoUrl"));
    }

    @Test
    public void photoUrlIsKeptWhenPresent() {
        Map<String, Object> data = GroupRepository.buildCreatorOnlyGroupMap(
                "Weekend", "profilePics/group.jpg", "alice", "Alice", 1L, 2L);

        assertTrue(data.containsKey("photoUrl"));
        assertEquals(1L, data.get("createdAt"));
        assertEquals(2L, data.get("lastMessageTimestamp"));
    }

    @Test
    public void blankCreatorOrNameIsRejected() {
        expectIllegal(() -> GroupRepository.buildCreatorOnlyGroupMap(
                "", null, "alice", "Alice", 1L, 2L));
        expectIllegal(() -> GroupRepository.buildCreatorOnlyGroupMap(
                "Weekend", null, "", "Alice", 1L, 2L));
        expectIllegal(() -> GroupRepository.buildCreatorOnlyGroupMap(
                "Weekend", null, "alice", "", 1L, 2L));
    }

    @Test
    public void nextAdminList_promotesDemotesAndRejectsInvalidTargets() {
        Map<String, Object> data = new HashMap<>();
        data.put("members", Arrays.asList("alice", "bob"));
        data.put("admins", Collections.singletonList("alice"));
        GroupModel group = GroupModel.from(data, "g1");

        assertEquals(Arrays.asList("alice", "bob"),
                GroupRepository.nextAdminList(group, "alice", "bob", true));
        assertEquals(Collections.singletonList("alice"),
                GroupRepository.nextAdminList(group, "alice", "bob", false));

        expectIllegal(() -> GroupRepository.nextAdminList(group, "alice", "alice", false));
        expectIllegal(() -> GroupRepository.nextAdminList(group, "alice", "intruder", true));
        expectIllegal(() -> GroupRepository.nextAdminList(group, "bob", "alice", true));
    }

    private static void expectIllegal(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
