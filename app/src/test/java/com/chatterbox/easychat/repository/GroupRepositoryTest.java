package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.GroupModel;
import com.google.firebase.firestore.FirebaseFirestoreException;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
public class GroupRepositoryTest {

    private static final String ALICE = "alice";
    private static final String BOB = "bob";
    private static final String CAROL = "carol";

    private static GroupModel group(List<String> members, List<String> admins) {
        GroupModel group = new GroupModel();
        group.setGroupId("g1");
        group.setMembers(new ArrayList<>(members));
        group.setAdmins(new ArrayList<>(admins));
        return group;
    }

    @Test
    public void pageSize_matchesOneToOnePagination() {
        assertEquals(50, GroupRepository.PAGE_SIZE);
    }

    @Test
    public void nextMembersAfterAdd_appendsTarget() {
        GroupModel group = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));

        assertEquals(Arrays.asList(ALICE, BOB, CAROL),
                GroupRepository.nextMembersAfterAdd(group, CAROL));
        assertEquals(Arrays.asList(ALICE, BOB), group.getMembers());
    }

    @Test
    public void nextMembersAfterAdd_rejectsDuplicateFullAndBlank() {
        GroupModel group = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));
        expectIllegal(() -> GroupRepository.nextMembersAfterAdd(group, BOB));
        expectIllegal(() -> GroupRepository.nextMembersAfterAdd(group, " "));
        expectIllegal(() -> GroupRepository.nextMembersAfterAdd(null, CAROL));

        List<String> full = new ArrayList<>();
        for (int i = 0; i < GroupModel.MAX_MEMBERS; i++) {
            full.add("u" + i);
        }
        expectIllegal(() -> GroupRepository.nextMembersAfterAdd(
                group(full, Collections.singletonList("u0")), "extra"));
    }

    @Test
    public void nextMembersAfterRemove_rejectsNonMemberAndLastMember() {
        GroupModel group = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));

        expectIllegal(() -> GroupRepository.nextMembersAfterRemove(group, CAROL));
        expectIllegal(() -> GroupRepository.nextMembersAfterRemove(
                group(Collections.singletonList(ALICE), Collections.singletonList(ALICE)), ALICE));
    }

    @Test
    public void buildLeaveUpdates_normalMemberKeepsAdmins() {
        GroupModel group = group(Arrays.asList(ALICE, BOB, CAROL), Collections.singletonList(ALICE));

        Map<String, Object> updates = GroupRepository.buildLeaveUpdates(group, BOB);

        assertEquals(Arrays.asList(ALICE, CAROL), updates.get("members"));
        assertEquals(Collections.singletonList(ALICE), updates.get("admins"));
    }

    @Test
    public void buildLeaveUpdates_lastAdminPromotesFirstRemainingMember() {
        GroupModel group = group(Arrays.asList(ALICE, BOB, CAROL), Collections.singletonList(ALICE));

        Map<String, Object> updates = GroupRepository.buildLeaveUpdates(group, ALICE);

        assertEquals(Arrays.asList(BOB, CAROL), updates.get("members"));
        assertEquals(Collections.singletonList(BOB), updates.get("admins"));
    }

    @Test
    public void buildLeaveUpdates_removingOneOfSeveralAdminsKeepsTheOthers() {
        GroupModel group = group(Arrays.asList(ALICE, BOB, CAROL), Arrays.asList(ALICE, BOB));

        Map<String, Object> updates = GroupRepository.buildLeaveUpdates(group, ALICE);

        assertEquals(Arrays.asList(BOB, CAROL), updates.get("members"));
        assertEquals(Collections.singletonList(BOB), updates.get("admins"));
    }

    @Test
    public void buildLeaveUpdates_rejectsLastMemberAndNonMember() {
        expectIllegal(() -> GroupRepository.buildLeaveUpdates(
                group(Collections.singletonList(ALICE), Collections.singletonList(ALICE)), ALICE));
        expectIllegal(() -> GroupRepository.buildLeaveUpdates(
                group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE)), CAROL));
    }

    @Test
    public void buildAdminRemovalUpdates_removesTargetFromAdminsToo() {
        GroupModel group = group(Arrays.asList(ALICE, BOB, CAROL), Arrays.asList(ALICE, BOB));

        Map<String, Object> updates = GroupRepository.buildAdminRemovalUpdates(group, BOB);

        assertEquals(Arrays.asList(ALICE, CAROL), updates.get("members"));
        assertEquals(Collections.singletonList(ALICE), updates.get("admins"));
        assertFalse(((List<?>) updates.get("admins")).contains(BOB));
    }

    @Test
    public void buildAdminRemovalUpdates_rejectsRemovalOfSoleAdminAndShrinkBelowTwo() {
        GroupModel soleAdmin = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));
        expectIllegal(() -> GroupRepository.buildAdminRemovalUpdates(soleAdmin, ALICE));

        GroupModel pair = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));
        expectIllegal(() -> GroupRepository.buildAdminRemovalUpdates(pair, BOB));
    }

    @Test
    public void leaveUpdates_neverPromoteSomeoneOutsideTheRemainingMembers() {
        // Carol was an admin but was removed from members earlier; a stale group
        // snapshot must never produce an admin who is not a member.
        GroupModel stale = group(Arrays.asList(ALICE, BOB), Arrays.asList(CAROL));
        expectIllegal(() -> GroupRepository.buildLeaveUpdates(stale, ALICE));
    }

    @Test
    public void leaveUpdates_areIndependentCopies() {
        GroupModel group = group(Arrays.asList(ALICE, BOB), Collections.singletonList(ALICE));
        Map<String, Object> updates = GroupRepository.buildLeaveUpdates(group, ALICE);

        ((List<String>) updates.get("members")).add("intruder");
        assertEquals(Collections.singletonList(BOB), group.withoutMember(ALICE));
        assertTrue(group.isMember(ALICE));
    }

    @Test
    public void describeFailure_includesRealClassCodeAndMessage() {
        FirebaseFirestoreException error = new FirebaseFirestoreException(
                "No matching allow statements", FirebaseFirestoreException.Code.PERMISSION_DENIED);

        String description = GroupRepository.describeFailure(error);

        assertTrue(description.contains(FirebaseFirestoreException.class.getName()));
        assertTrue(description.contains("PERMISSION_DENIED"));
        assertTrue(description.contains("No matching allow statements"));
    }

    @Test
    public void failureClassification_distinguishesPermissionFromNetwork() {
        FirebaseFirestoreException denied = new FirebaseFirestoreException(
                "denied", FirebaseFirestoreException.Code.PERMISSION_DENIED);
        FirebaseFirestoreException offline = new FirebaseFirestoreException(
                "offline", FirebaseFirestoreException.Code.UNAVAILABLE);

        assertTrue(GroupRepository.isPermissionFailure(denied));
        assertFalse(GroupRepository.isPermissionFailure(offline));
        assertTrue(GroupRepository.isNetworkFailure(offline));
        assertFalse(GroupRepository.isNetworkFailure(denied));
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
