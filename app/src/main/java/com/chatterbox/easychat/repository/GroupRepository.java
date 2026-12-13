package com.chatterbox.easychat.repository;

import android.util.Log;

import com.chatterbox.easychat.model.GroupModel;
import com.chatterbox.easychat.model.DisappearDurations;
import com.chatterbox.easychat.utils.GroupPhotoPaths;
import com.chatterbox.easychat.utils.MessageTombstone;
import com.chatterbox.easychat.utils.UnreadCounts;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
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
import java.util.Collections;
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

    /**
     * Bounded unread count for the Chats list. The timestamp predicate uses the
     * single-field index; excluding my own messages keeps the query honest on
     * this device even before the read marker is written.
     */
    public void countUnreadMessages(String groupId, String userId, Timestamp after,
                                    OnCompleteListener<AggregateQuerySnapshot> callback) {
        if (groupId == null) {
            return;
        }
        Query query = getMessagesReference(groupId);
        if (userId != null && !userId.isEmpty()) {
            query = query.whereNotEqualTo("senderId", userId);
        }
        if (after != null) {
            query = query.whereGreaterThan("timestamp", after);
        }
        Task<AggregateQuerySnapshot> task = query.limit(UnreadCounts.QUERY_CAP)
                .count().get(AggregateSource.SERVER);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    // ------------------------------------------------------------------
    // Writes
    // ------------------------------------------------------------------

    /**
     * Creates the group with the creator as the only member/admin, plus its
     * "created" system message, in one batch. Use getId() on the result for the group id.
     */
    public void createGroup(String name, String photoUrl, String creatorId, String creatorName,
                            OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> groupData;
        Map<String, Object> systemMessage;
        try {
            groupData = buildCreatorOnlyGroupMap(name, photoUrl, creatorId, creatorName,
                    FieldValue.serverTimestamp(), FieldValue.serverTimestamp());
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

    /** Legacy signature kept for compatibility; memberIds are ignored. */
    public void createGroup(String name, String photoUrl, String creatorId, String creatorName,
                            List<String> memberIds,
                            OnCompleteListener<DocumentReference> callback) {
        createGroup(name, photoUrl, creatorId, creatorName, callback);
    }

    /** Rules allow a one-member create; extras must be added one by one by an admin. */
    public static Map<String, Object> buildCreatorOnlyGroupMap(String name, String photoUrl,
                                                               String creatorId, String creatorName,
                                                               Object createdAt,
                                                               Object lastMessageTimestamp) {
        GroupModel.validateName(name);
        if (creatorId == null || creatorId.trim().isEmpty()) {
            throw new IllegalArgumentException("Creator id is required");
        }
        if (creatorName == null || creatorName.trim().isEmpty()) {
            throw new IllegalArgumentException("Creator name is required");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        if (photoUrl != null && !photoUrl.trim().isEmpty()) {
            data.put("photoUrl", photoUrl);
        }
        data.put("createdBy", creatorId);
        data.put("createdAt", createdAt);
        data.put("members", Collections.singletonList(creatorId));
        data.put("admins", Collections.singletonList(creatorId));
        data.put("lastMessage", "");
        data.put("lastMessageSenderId", creatorId);
        data.put("lastMessageSenderName", creatorName);
        data.put("lastMessageTimestamp", lastMessageTimestamp);
        return data;
    }

    /** Sends a text message and refreshes the group's chat-list preview atomically. */
    public void sendMessage(String groupId, String senderId, String senderName, String text,
                            OnCompleteListener<DocumentReference> callback) {
        sendMessage(groupId, senderId, senderName, text, null, false, callback);
    }

    public void sendMessage(String groupId, String senderId, String senderName, String text,
                            Map<String, Object> replyTo,
                            OnCompleteListener<DocumentReference> callback) {
        sendMessage(groupId, senderId, senderName, text, replyTo, false, callback);
    }

    public void sendMessage(String groupId, String senderId, String senderName, String text,
                            Map<String, Object> replyTo, boolean forwarded,
                            OnCompleteListener<DocumentReference> callback) {
        sendMessage(groupId, senderId, senderName, text, replyTo, forwarded, null, callback);
    }

    public void sendMessage(String groupId, String senderId, String senderName, String text,
                            Map<String, Object> replyTo, boolean forwarded,
                            Map<String, Object> linkPreview,
                            OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> messageData;
        try {
            messageData = GroupModel.toTextMessageMap(senderId, senderName, text,
                    FieldValue.serverTimestamp(), replyTo, forwarded, linkPreview);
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
                "lastMessageType", "text",
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commitReference(batch, messageRef, callback);
    }

    /** Writes an image message and refreshes the group preview in one batch. */
    public void sendImageMessage(String groupId, String messageId, String senderId,
                                 String senderName, String preview,
                                 Map<String, Object> messageData,
                                 OnCompleteListener<Void> callback) {
        WriteBatch batch = db.batch();
        batch.set(getMessagesReference(groupId).document(messageId), messageData);
        batch.update(getGroupReference(groupId),
                "lastMessage", preview,
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageType", "image",
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commit(batch, callback);
    }

    /** Writes a voice message and refreshes the group preview in one batch. */
    public void sendVoiceMessage(String groupId, String messageId, String senderId,
                                 String senderName, String storagePath, long durationMs,
                                 OnCompleteListener<Void> callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("senderName", senderName);
        data.put("type", "voice");
        data.put("timestamp", FieldValue.serverTimestamp());
        data.put("storagePath", storagePath);
        data.put("durationMs", durationMs);
        WriteBatch batch = db.batch();
        batch.set(getMessagesReference(groupId).document(messageId), data);
        batch.update(getGroupReference(groupId),
                "lastMessage", "Voice message",
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageType", "voice",
                "lastMessageDurationMs", durationMs,
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commit(batch, callback);
    }

    /** Writes a poll and refreshes the group preview in one batch. */
    public void sendPoll(String groupId, String messageId, String senderId, String senderName,
                         String question, List<String> options, boolean multiChoice,
                         boolean anonymous, Long closesAtMillis,
                         OnCompleteListener<Void> callback) {
        Map<String, Object> data;
        try {
            data = GroupModel.toPollMessageMap(senderId, senderName, question, options,
                    multiChoice, anonymous, closesAtMillis, FieldValue.serverTimestamp());
        } catch (IllegalArgumentException e) {
            fail(callback, e);
            return;
        }
        WriteBatch batch = db.batch();
        batch.set(getMessagesReference(groupId).document(messageId), data);
        batch.update(getGroupReference(groupId),
                "lastMessage", "Poll: " + question,
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageType", "text",
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commit(batch, callback);
    }

    /** A voter owns exactly one key; an empty list removes the vote. */
    public Task<Void> votePoll(String groupId, String messageId, String uid,
                               List<Integer> optionIndexes) {
        Object value = optionIndexes == null || optionIndexes.isEmpty()
                ? FieldValue.delete() : optionIndexes;
        return getMessagesReference(groupId).document(messageId).update("votes." + uid, value);
    }

    /** Writes an event and refreshes the group preview in one batch. */
    public void sendEvent(String groupId, String messageId, String senderId, String senderName,
                          String title, Long startAtMillis, Long endAtMillis, String location,
                          String note, OnCompleteListener<Void> callback) {
        Map<String, Object> data;
        try {
            data = GroupModel.toEventMessageMap(senderId, senderName, title, startAtMillis,
                    endAtMillis, location, note, FieldValue.serverTimestamp());
        } catch (IllegalArgumentException e) {
            fail(callback, e);
            return;
        }
        WriteBatch batch = db.batch();
        batch.set(getMessagesReference(groupId).document(messageId), data);
        batch.update(getGroupReference(groupId),
                "lastMessage", "Event: " + title,
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageType", "text",
                "lastMessageTimestamp", FieldValue.serverTimestamp());
        commit(batch, callback);
    }

    /** A member owns exactly one RSVP key; null removes it. */
    public Task<Void> updateRsvp(String groupId, String messageId, String uid, String status) {
        Object value = status == null ? FieldValue.delete() : status;
        return getMessagesReference(groupId).document(messageId).update("rsvp." + uid, value);
    }

    private DocumentReference groupRead(String uid, String groupId) {
        return db.collection("users").document(uid).collection("groupReads").document(groupId);
    }

    /** Records this member's read time in their own doc, not the shared group map. */
    public void markGroupRead(String groupId, String myUid, OnCompleteListener<Void> callback) {
        if (groupId == null || myUid == null || myUid.isEmpty()) {
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("readAt", FieldValue.serverTimestamp());
        Task<Void> task = groupRead(myUid, groupId).set(data);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Resets this member's read time so the unread badge returns. */
    public void markGroupUnread(String groupId, String myUid, OnCompleteListener<Void> callback) {
        if (groupId == null || myUid == null || myUid.isEmpty()) {
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("readAt", new Timestamp(0L, 0));
        Task<Void> task = groupRead(myUid, groupId).set(data);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Successful null means missing or denied. */
    public void getOtherGroupRead(String groupId, String otherUid,
                                  OnCompleteListener<Timestamp> callback) {
        if (groupId == null || otherUid == null || otherUid.isEmpty()) {
            if (callback != null) {
                callback.onComplete(Tasks.<Timestamp>forResult(null));
            }
            return;
        }
        groupRead(otherUid, groupId).get().addOnCompleteListener(task -> {
            Timestamp value = null;
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                value = task.getResult().getTimestamp("readAt");
            }
            if (callback != null) {
                callback.onComplete(Tasks.forResult(value));
            }
        });
    }

    /** Hides every group message up to now for this member only. */
    public void clearForUser(String groupId, String userId, OnCompleteListener<Void> callback) {
        if (groupId == null || userId == null) {
            return;
        }
        Task<Void> task = getGroupReference(groupId).update("clearedAt." + userId,
                FieldValue.serverTimestamp());
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Refreshes the chat-list preview after the newest message is tombstoned. */
    public void updateLastMessageText(String groupId, String senderId, String senderName,
                                      String text, OnCompleteListener<Void> callback) {
        if (groupId == null) {
            return;
        }
        commit(db.batch().update(getGroupReference(groupId),
                "lastMessage", text,
                "lastMessageSenderId", senderId,
                "lastMessageSenderName", senderName,
                "lastMessageTimestamp", FieldValue.serverTimestamp()), callback);
    }

    /** Updates the disappearAfterSec field for disappearing messages. */
    public void updateDisappearAfterSec(String groupId, long disappearAfterSec,
                                         OnCompleteListener<Void> callback) {
        if (groupId == null || !DisappearDurations.isAllowed(disappearAfterSec)) {
            if (callback != null) {
                callback.onComplete(Tasks.forException(new IllegalArgumentException("Invalid disappearAfterSec")));
            }
            return;
        }
        Task<Void> task = getGroupReference(groupId).update("disappearAfterSec", disappearAfterSec);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Replaces a group message with a tombstone instead of removing the document. */
    public void tombstoneMessage(String groupId, String messageId, String senderId,
                                 OnCompleteListener<Void> callback) {
        getMessagesReference(groupId).document(messageId)
                .update(MessageTombstone.updates(senderId))
                .addOnCompleteListener(callback);
    }

    /** Writes only this member's reaction key; null removes it. */
    public void updateReaction(String groupId, String messageId, String userId,
                               String emoji, OnCompleteListener<Void> callback) {
        if (groupId == null || userId == null || userId.isEmpty()) {
            return;
        }
        Object value = emoji == null ? FieldValue.delete() : emoji;
        getMessagesReference(groupId).document(messageId)
                .update("reactions." + userId, value)
                .addOnCompleteListener(callback);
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

    /** Admin-only description edit; null clears it. */
    public void updateGroupDescription(String groupId, String description,
                                       OnCompleteListener<Void> callback) {
        try {
            GroupModel.validateDescription(description);
        } catch (IllegalArgumentException e) {
            fail(callback, e);
            return;
        }
        commit(db.batch().update(getGroupReference(groupId), "description", description), callback);
    }

    /** Admin-only group photo; passing null removes it. */
    public void updateGroupPhoto(String groupId, String photoPath,
                                 OnCompleteListener<Void> callback) {
        if (photoPath != null && !photoPath.trim().isEmpty()
                && !GroupPhotoPaths.isPath(photoPath)) {
            fail(callback, new IllegalArgumentException("Invalid group photo path"));
            return;
        }
        Object value = photoPath == null || photoPath.trim().isEmpty()
                ? FieldValue.delete() : photoPath;
        commit(db.batch().update(getGroupReference(groupId), "photoUrl", value), callback);
    }

    /** Admin-only restricted-sending toggle; Firestore rules reject non-admins. */
    public void setAdminsOnly(String groupId, boolean adminsOnly,
                              OnCompleteListener<Void> callback) {
        commit(db.batch().update(getGroupReference(groupId), "adminsOnly", adminsOnly), callback);
    }

    /** Admin-only pin; null clears the bar. Rules verify the message is in this group. */
    public void setPinnedMessage(String groupId, String messageId,
                                 OnCompleteListener<Void> callback) {
        commit(db.batch().update(getGroupReference(groupId), "pinnedMessageId", messageId), callback);
    }

    /** Admin-only role change; rules keep the caller admin and require an existing member. */
    public void setMemberRole(String groupId, String adminId, String targetUserId,
                              boolean makeAdmin, OnCompleteListener<Void> callback) {
        withGroup(groupId, callback, (group, snapshot) -> {
            List<String> nextAdmins = nextAdminList(group, adminId, targetUserId, makeAdmin);
            commit(db.batch().update(getGroupReference(groupId), "admins", nextAdmins), callback);
        });
    }

    public static List<String> nextAdminList(GroupModel group, String adminId, String targetUserId,
                                             boolean makeAdmin) {
        requireGroup(group);
        if (!group.isAdmin(adminId)) {
            throw new IllegalArgumentException("Only admins can change roles");
        }
        if (adminId.equals(targetUserId)) {
            throw new IllegalArgumentException("Admins cannot change their own role");
        }
        if (!group.isMember(targetUserId)) {
            throw new IllegalArgumentException("Target must be a group member");
        }
        List<String> nextAdmins = new ArrayList<>(group.getAdmins());
        if (makeAdmin) {
            if (!nextAdmins.contains(targetUserId)) {
                nextAdmins.add(targetUserId);
            }
        } else {
            nextAdmins.remove(targetUserId);
        }
        if (nextAdmins.isEmpty()) {
            throw new IllegalArgumentException("Group must keep at least one admin");
        }
        return nextAdmins;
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

    private static void failReference(OnCompleteListener<DocumentReference> callback,
                                      Exception exception) {
        if (callback != null) {
            callback.onComplete(Tasks.<DocumentReference>forException(exception));
        }
    }

    private static void fail(OnCompleteListener<Void> callback, Exception exception) {
        if (callback != null) {
            callback.onComplete(Tasks.<Void>forException(exception));
        }
    }
}
