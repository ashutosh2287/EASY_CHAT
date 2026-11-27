package com.chatterbox.easychat.repository;

import android.util.Log;

import com.chatterbox.easychat.model.GroupModel;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * All access to the separate groups collection. Group writes that must be atomic
 * (group document + a system/text message) are done with a single WriteBatch.
 * No 1-to-1 chatroom path is touched.
 */
public class GroupRepository {

    public static final int PAGE_SIZE = 50;
    private static final String TAG = "GroupRepository";

    private final FirebaseFirestore db;

    public GroupRepository() {
        this(FirebaseFirestore.getInstance());
    }

    GroupRepository(FirebaseFirestore db) {
        this.db = db;
    }

    // ------------------------------------------------------------------
    // References and queries (mirrors MessageRepository's cursor pattern)
    // ------------------------------------------------------------------

    public CollectionReference getGroupsReference() {
        return db.collection("groups");
    }

    public DocumentReference getGroupReference(String groupId) {
        return getGroupsReference().document(groupId);
    }

    public CollectionReference getMessagesReference(String groupId) {
        return getGroupReference(groupId).collection("messages");
    }

    public Query getMessagesOrderedByTimestamp(String groupId) {
        return getMessagesReference(groupId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE);
    }

    public Query getMessagesBefore(String groupId, DocumentSnapshot cursor) {
        return getMessagesReference(groupId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(PAGE_SIZE);
    }

    public void loadMessagesBefore(String groupId, DocumentSnapshot cursor,
                                   OnCompleteListener<QuerySnapshot> callback) {
        Query query = cursor == null ? getMessagesOrderedByTimestamp(groupId)
                : getMessagesBefore(groupId, cursor);
        if (callback != null) {
            query.get().addOnCompleteListener(callback);
        } else {
            query.get();
        }
    }

    public ListenerRegistration observeMessages(String groupId,
                                                EventListener<QuerySnapshot> listener) {
        return getMessagesOrderedByTimestamp(groupId).addSnapshotListener(listener);
    }

    /** No orderBy: the Chats list sorts the merged 1-to-1 + group rows client-side. */
    public Query getGroupsForUser(String userId) {
        return getGroupsReference().whereArrayContains("members", userId);
    }

    public ListenerRegistration observeGroupsForUser(String userId,
                                                     EventListener<QuerySnapshot> listener) {
        return getGroupsForUser(userId).addSnapshotListener(listener);
    }

    public void getGroup(String groupId, OnCompleteListener<DocumentSnapshot> callback) {
        if (callback != null) {
            getGroupReference(groupId).get().addOnCompleteListener(callback);
        } else {
            getGroupReference(groupId).get();
        }
    }

    // ------------------------------------------------------------------
    // Writes
    // ------------------------------------------------------------------

    /**
     * Creates the group and its "created" system message in one batch. The
     * returned DocumentReference is the new group (use getId() for the group id).
     */
    public void createGroup(String name, String photoUrl, String creatorId, String creatorName,
                            List<String> memberIds,
                            OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> groupData;
        Map<String, Object> systemMessage;
        try {
            groupData = GroupModel.toGroupCreateMap(name, photoUrl, creatorId, creatorName,
                    memberIds, FieldValue.serverTimestamp(), FieldValue.serverTimestamp());
            systemMessage = GroupModel.toSystemMessageMap(creatorId, creatorName,
                    FieldValue.serverTimestamp(), GroupModel.EVENT_CREATED, creatorId);
        } catch (IllegalArgumentException e) {
            failReference(callback, e);
            return;
        }

        DocumentReference groupRef = getGroupsReference().document();
        DocumentReference messageRef = getMessagesReference(groupRef.getId()).document();
        WriteBatch batch = db.batch();
        batch.set(groupRef, groupData);
        batch.set(messageRef, systemMessage);
        commitReference(batch, groupRef, callback);
    }

    /** Sends a text message and refreshes the group's chat-list preview atomically. */
    public void sendMessage(String groupId, String senderId, String senderName, String text,
                            OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> messageData;
        try {
            messageData = GroupModel.toTextMessageMap(senderId, senderName, text,
                    FieldValue.serverTimestamp());
        } catch (IllegalArgumentException e) {
            failReference(callback, e);
            return;
        }

        DocumentReference messageRef = getMessagesReference(groupId).document();
        WriteBatch batch = db.batch();
        batch.set(messageRef, messageData);
        batch.update(getGroupReference(groupId),
                "lastMessage", text,
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commitReference(batch, messageRef, callback);
    }

    /** Admin-only metadata edit; Firestore rules reject non-admins. */
    public void updateGroupName(String groupId, String name, OnCompleteListener<Void> callback) {
        try {
            GroupModel.validateName(name);
        } catch (IllegalArgumentException e) {
            fail(callback, e);
            return;
        }
        commit(db.batch().update(getGroupReference(groupId), "name", name), callback);
    }

    public void addMember(String groupId, String adminId, String adminName, String targetUserId,
                          OnCompleteListener<Void> callback) {
        withGroup(groupId, callback, (group, snapshot) -> {
            if (!group.isAdmin(adminId)) {
                throw new IllegalArgumentException("Only admins can add members");
            }
            List<String> nextMembers = nextMembersAfterAdd(group, targetUserId);
            Map<String, Object> systemMessage = GroupModel.toSystemMessageMap(
                    adminId, adminName, FieldValue.serverTimestamp(),
                    GroupModel.EVENT_ADDED, targetUserId);

            WriteBatch batch = db.batch();
            batch.update(getGroupReference(groupId), "members", nextMembers);
            batch.set(getMessagesReference(groupId).document(), systemMessage);
            commit(batch, callback);
        });
    }

    public void removeMember(String groupId, String adminId, String adminName, String targetUserId,
                             OnCompleteListener<Void> callback) {
        withGroup(groupId, callback, (group, snapshot) -> {
            if (!group.isAdmin(adminId)) {
                throw new IllegalArgumentException("Only admins can remove members");
            }
            if (adminId.equals(targetUserId)) {
                throw new IllegalArgumentException("Use leaveGroup to leave a group");
            }
            Map<String, Object> updates = buildAdminRemovalUpdates(group, targetUserId);
            Map<String, Object> systemMessage = GroupModel.toSystemMessageMap(
                    adminId, adminName, FieldValue.serverTimestamp(),
                    GroupModel.EVENT_REMOVED, targetUserId);

            WriteBatch batch = db.batch();
            batch.update(getGroupReference(groupId), updates);
            batch.set(getMessagesReference(groupId).document(), systemMessage);
            commit(batch, callback);
        });
    }

    /** Removes the caller and promotes another member when the caller is the last admin. */
    public void leaveGroup(String groupId, String userId, String userName,
                           OnCompleteListener<Void> callback) {
        withGroup(groupId, callback, (group, snapshot) -> {
            Map<String, Object> updates = buildLeaveUpdates(group, userId);
            Map<String, Object> systemMessage = GroupModel.toSystemMessageMap(
                    userId, userName, FieldValue.serverTimestamp(),
                    GroupModel.EVENT_LEFT, userId);

            WriteBatch batch = db.batch();
            batch.update(getGroupReference(groupId), updates);
            batch.set(getMessagesReference(groupId).document(), systemMessage);
            commit(batch, callback);
        });
    }

    // ------------------------------------------------------------------
    // Pure transition helpers (kept here so they can be unit tested)
    // ------------------------------------------------------------------

    public static List<String> nextMembersAfterAdd(GroupModel group, String targetUserId) {
        requireGroup(group);
        if (targetUserId == null || targetUserId.trim().isEmpty()) {
            throw new IllegalArgumentException("Target user id is required");
        }
        if (group.isMember(targetUserId)) {
            throw new IllegalArgumentException("User is already a member");
        }
        if (group.getMembers().size() >= GroupModel.MAX_MEMBERS) {
            throw new IllegalArgumentException("Group is full (50 members)");
        }
        return group.withMember(targetUserId);
    }

    public static List<String> nextMembersAfterRemove(GroupModel group, String targetUserId) {
        requireGroup(group);
        if (!group.isMember(targetUserId)) {
            throw new IllegalArgumentException("User is not a member");
        }
        List<String> nextMembers = group.withoutMember(targetUserId);
        if (nextMembers.size() < GroupModel.MIN_MEMBERS) {
            throw new IllegalArgumentException("Group must keep at least 2 members");
        }
        return nextMembers;
    }

    public static Map<String, Object> buildAdminRemovalUpdates(GroupModel group,
                                                               String targetUserId) {
        List<String> nextMembers = nextMembersAfterRemove(group, targetUserId);
        List<String> nextAdmins = new ArrayList<>(group.getAdmins());
        if (group.isAdmin(targetUserId)) {
            nextAdmins.remove(targetUserId);
        }
        requireValidAdmins(group, nextMembers, nextAdmins);
        return membershipUpdates(nextMembers, nextAdmins);
    }

    public static Map<String, Object> buildLeaveUpdates(GroupModel group, String userId) {
        requireGroup(group);
        if (!group.isMember(userId)) {
            throw new IllegalArgumentException("Caller is not a member");
        }
        List<String> nextMembers = group.withoutMember(userId);
        // The rules require at least one member to remain for audit history.
        if (nextMembers.isEmpty()) {
            throw new IllegalArgumentException("Last member cannot leave; use group deletion instead");
        }

        List<String> nextAdmins;
        if (group.isAdmin(userId)) {
            nextAdmins = group.withoutAdmin(userId);
            if (nextAdmins.isEmpty()) {
                // Deterministic promotion: first remaining member in join order.
                nextAdmins = new ArrayList<>();
                nextAdmins.add(nextMembers.get(0));
            }
        } else {
            nextAdmins = new ArrayList<>(group.getAdmins());
        }
        requireValidAdmins(group, nextMembers, nextAdmins);
        return membershipUpdates(nextMembers, nextAdmins);
    }

    private static Map<String, Object> membershipUpdates(List<String> members, List<String> admins) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("members", members);
        updates.put("admins", admins);
        return updates;
    }

    private static void requireGroup(GroupModel group) {
        if (group == null) {
            throw new IllegalArgumentException("Group is required");
        }
    }

    private static void requireValidAdmins(GroupModel group, List<String> members,
                                           List<String> admins) {
        if (admins.isEmpty()) {
            throw new IllegalArgumentException("Group must have at least one admin");
        }
        if (!members.containsAll(admins)) {
            throw new IllegalArgumentException("Admins must also be members");
        }
    }

    // ------------------------------------------------------------------
    // Failure diagnostics
    // ------------------------------------------------------------------

    /** Real class, Firestore code (when present), and message for logcat. */
    public static String describeFailure(Throwable error) {
        if (error == null) {
            return "class=null, message=null";
        }
        String description = "class=" + error.getClass().getName()
                + ", message=" + error.getMessage();
        if (error instanceof FirebaseFirestoreException) {
            description += ", code=" + ((FirebaseFirestoreException) error).getCode();
        }
        return description;
    }

    public static boolean isPermissionFailure(Throwable error) {
        return error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                    == FirebaseFirestoreException.Code.PERMISSION_DENIED;
    }

    public static boolean isNetworkFailure(Throwable error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) error).getCode();
            return code == FirebaseFirestoreException.Code.UNAVAILABLE
                    || code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED;
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Firestore plumbing
    // ------------------------------------------------------------------

    private void withGroup(String groupId, OnCompleteListener<Void> callback,
                           BiConsumer<GroupModel, DocumentSnapshot> action) {
        getGroupReference(groupId).get().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                fail(callback, task.getException());
                return;
            }
            DocumentSnapshot snapshot = task.getResult();
            if (snapshot == null || !snapshot.exists()) {
                fail(callback, new IllegalStateException("Group not found"));
                return;
            }
            try {
                action.accept(GroupModel.from(snapshot), snapshot);
            } catch (RuntimeException e) {
                fail(callback, e);
            }
        });
    }

    private static void commit(WriteBatch batch, OnCompleteListener<Void> callback) {
        if (callback != null) {
            batch.commit().addOnCompleteListener(callback);
        } else {
            batch.commit();
        }
    }

    private static void commitReference(WriteBatch batch, DocumentReference result,
                                        OnCompleteListener<DocumentReference> callback) {
        batch.commit().addOnCompleteListener(task -> {
            if (callback == null) {
                return;
            }
            if (task.isSuccessful()) {
                callback.onComplete(Tasks.forResult(result));
            } else {
                Exception error = task.getException();
                Log.e(TAG, "createGroup failed: " + describeFailure(error), error);
                callback.onComplete(Tasks.<DocumentReference>forException(error));
            }
        });
    }

    private static void fail(OnCompleteListener<Void> callback, Exception exception) {
        if (callback != null) {
            callback.onComplete(Tasks.<Void>forException(exception));
        }
    }

    private static void failReference(OnCompleteListener<DocumentReference> callback,
                                      Exception exception) {
        if (callback != null) {
            callback.onComplete(Tasks.<DocumentReference>forException(exception));
        }
    }
}
