package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;
import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.DisappearDurations;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.utils.UnreadCounts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatroomRepository {

    private static final String TAG = "ChatroomRepository";
    private final FirebaseFirestore db;

    public ChatroomRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public DocumentReference getChatroomReference(String chatroomId) {
        return db.collection("chatrooms").document(chatroomId);
    }

    public CollectionReference getChatroomMessageReference(String chatroomId) {
        return getChatroomReference(chatroomId).collection("chats");
    }

    public CollectionReference getAllChatrooms() {
        return db.collection("chatrooms");
    }

    /**
     * Resolves the room for two participants inside one transaction, then creates
     * the canonical document only if no canonical/legacy room exists. The given
     * model is updated with the resolved document id so listeners, messages and
     * read receipts all use the same room.
     */
    public void createChatroomSafely(ChatroomModel model, OnCompleteListener<DocumentSnapshot> callback) {
        validateChatroomModel(model);
        List<String> userIds = validatedUserIds(model.getUserIds());
        final String canonicalId = ChatroomIdGenerator.getChatroomId(userIds.get(0), userIds.get(1));
        DocumentReference canonicalRef = getChatroomReference(canonicalId);
        // The only legacy id accepted by the existing chatroom rules is the
        // reversed participant permutation. Both documents are read in the same
        // transaction so a concurrent first open cannot create two rooms.
        DocumentReference legacyRef = getChatroomReference(
                userIds.get(1) + "_" + userIds.get(0));

        boolean hasFullMetadata = model.hasOtherUserMetadata(userIds.get(0))
                && model.hasOtherUserMetadata(userIds.get(1));
        final Map<String, String> otherUserNames = hasFullMetadata ? model.getOtherUserNames() : null;
        final Map<String, String> otherUserProfilePics = hasFullMetadata ? model.getOtherUserProfilePics() : null;

        db.runTransaction((Transaction.Function<DocumentSnapshot>) transaction -> {
            try {
                DocumentSnapshot canonicalSnapshot = transaction.get(canonicalRef);
                DocumentSnapshot legacySnapshot = !legacyRef.getId().equals(canonicalId)
                        ? transaction.get(legacyRef) : null;

                List<ChatroomResolver.Room> legacyRooms = new ArrayList<>();
                if (legacySnapshot != null && legacySnapshot.exists()) {
                    legacyRooms.add(roomFrom(legacySnapshot));
                }
                ChatroomResolver.Room canonicalRoom = canonicalSnapshot.exists()
                        ? roomFrom(canonicalSnapshot) : null;
                ChatroomResolver.Resolution resolution = ChatroomResolver.resolve(
                        canonicalId, userIds, canonicalRoom, legacyRooms);

                if (resolution.shouldCreateCanonical()) {
                    ChatroomModel initialized = new ChatroomModel();
                    initialized.setChatroomId(canonicalId);
                    initialized.setUserIds(userIds);
                    initialized.setLastMessage("");
                    initialized.setLastMessageSenderId("");

                    if (hasFullMetadata) {
                        initialized.setOtherUserNames(otherUserNames);
                        initialized.setOtherUserProfilePics(otherUserProfilePics);
                    } else {
                        populateDisplayMetadata(transaction, initialized, userIds);
                    }

                    Map<String, Object> data = new HashMap<>();
                    data.put("chatroomId", initialized.getChatroomId());
                    data.put("userIds", initialized.getUserIds());
                    data.put("lastMessage", initialized.getLastMessage());
                    data.put("lastMessageSenderId", initialized.getLastMessageSenderId());
                    data.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                    data.put("otherUserNames", initialized.getOtherUserNames());
                    data.put("otherUserProfilePics", initialized.getOtherUserProfilePics());
                    transaction.set(canonicalRef, data);
                    return null;
                }

                if (hasFullMetadata && ChatroomIdGenerator.isValidIdForParticipants(
                        resolution.getResolvedId(), userIds.get(0), userIds.get(1))) {
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("otherUserNames", otherUserNames);
                    updates.put("otherUserProfilePics", otherUserProfilePics);
                    transaction.update(getChatroomReference(resolution.getResolvedId()), updates);
                }
                // Do not populate metadata for an existing room: reading the other
                // user document can be denied by rules. The UI fetches on demand.
                return canonicalId.equals(resolution.getResolvedId())
                        ? canonicalSnapshot : legacySnapshot;
            } catch (FirebaseFirestoreException e) {
                throw new IllegalStateException(e);
            }
        }).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                DocumentSnapshot snapshot = task.getResult();
                model.setChatroomId(snapshot != null && snapshot.exists()
                        ? snapshot.getId() : canonicalId);
            }
            if (callback != null) {
                callback.onComplete(task);
            }
        }).addOnFailureListener(e -> Log.e(TAG, "Chatroom resolution failed", e));
    }

    private static ChatroomResolver.Room roomFrom(DocumentSnapshot snapshot) {
        ChatroomModel model = ChatroomModel.from(snapshot);
        return new ChatroomResolver.Room(snapshot.getId(), model.getUserIds(),
                model.getLastMessage(), model.getLastMessageTimestamp());
    }

    public void updateChatroomAfterMessage(ChatroomModel model, String message, String senderId,
                                           OnCompleteListener<Void> callback) {
        updateChatroomAfterMessage(model, message, senderId, "text", 0, callback);
    }

    public void updateChatroomAfterMessage(ChatroomModel model, String message, String senderId,
                                           String messageType, long durationMs,
                                           OnCompleteListener<Void> callback) {
        validateChatroomModel(model);
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender ID is required");
        }

        DocumentReference ref = getChatroomReference(model.getChatroomId());
        List<String> userIds = validatedUserIds(model.getUserIds());
        final String otherUserId = userIds.get(0).equals(senderId) ? userIds.get(1) : userIds.get(0);

        boolean hasFullMetadata = model.hasOtherUserMetadata(userIds.get(0))
                && model.hasOtherUserMetadata(userIds.get(1));
        final Map<String, String> otherUserNames = hasFullMetadata ? model.getOtherUserNames() : null;
        final Map<String, String> otherUserProfilePics = hasFullMetadata ? model.getOtherUserProfilePics() : null;

        db.runTransaction(new Transaction.Function<Void>() {
            @Override
            public Void apply(Transaction transaction) {
                try {
                    DocumentSnapshot snapshot = transaction.get(ref);
                    if (!snapshot.exists()) {
                        ChatroomModel initialized = new ChatroomModel();
                        initialized.setChatroomId(model.getChatroomId());
                        initialized.setUserIds(userIds);
                        initialized.setLastMessage(message);
                        initialized.setLastMessageSenderId(senderId);

                        if (hasFullMetadata) {
                            initialized.setOtherUserNames(otherUserNames);
                            initialized.setOtherUserProfilePics(otherUserProfilePics);
                        } else {
                            populateDisplayMetadata(transaction, initialized, userIds);
                        }

                        Map<String, Object> data = new HashMap<>();
                        data.put("chatroomId", initialized.getChatroomId());
                        data.put("userIds", initialized.getUserIds());
                        data.put("lastMessage", initialized.getLastMessage());
                        data.put("lastMessageSenderId", initialized.getLastMessageSenderId());
                        data.put("lastMessageType", messageType);
                        data.put("lastMessageDurationMs", durationMs);
                        data.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                        data.put("otherUserNames", initialized.getOtherUserNames());
                        data.put("otherUserProfilePics", initialized.getOtherUserProfilePics());
                        Map<String, Long> unreadCounts = new HashMap<>();
                        unreadCounts.put(otherUserId, 1L);
                        data.put("unreadCounts", unreadCounts);
                        transaction.set(ref, data);
                        return null;
                    }

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("lastMessage", message);
                    updates.put("lastMessageSenderId", senderId);
                    updates.put("lastMessageType", messageType);
                    updates.put("lastMessageDurationMs", durationMs);
                    updates.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                    updates.put("unreadCounts", incrementedUnreadCounts(snapshot, otherUserId));
                    transaction.update(ref, updates);
                    return null;
                } catch (FirebaseFirestoreException e) {
                    throw new IllegalStateException(e);
                }
            }
        }).addOnCompleteListener(callback)
                .addOnFailureListener(e -> Log.e(TAG, "Chatroom metadata update failed", e));
    }

    /** Returns a copy of the chatroom's unreadCounts with {@code userId} incremented by one. */
    private Map<String, Object> incrementedUnreadCounts(DocumentSnapshot snapshot, String userId) {
        Map<String, Object> counts = new HashMap<>();
        Object existing = snapshot.get("unreadCounts");
        if (existing instanceof Map) {
            counts.putAll((Map<String, Object>) existing);
        }
        Object current = counts.get(userId);
        long count = current instanceof Number ? ((Number) current).longValue() : 0L;
        counts.put(userId, UnreadCounts.increment(count));
        return counts;
    }

    /** Resets the user's unread counter and records a read receipt timestamp. */
    public void markChatroomRead(String chatroomId, String userId, OnCompleteListener<Void> callback) {
        if (chatroomId == null || userId == null) {
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update(
                "unreadCounts." + userId, 0,
                "lastRead." + userId, FieldValue.serverTimestamp());
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Restores the unread badge without changing the read receipt. */
    public void markChatroomUnread(String chatroomId, String userId,
                                   OnCompleteListener<Void> callback) {
        if (chatroomId == null || userId == null) {
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update(
                "unreadCounts." + userId, 1L);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Hides every message up to now for this user only. */
    public void clearForUser(String chatroomId, String userId, OnCompleteListener<Void> callback) {
        if (chatroomId == null || userId == null) {
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update(
                "clearedAt." + userId, FieldValue.serverTimestamp());
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    public void updateLastMessageText(String chatroomId, String text, OnCompleteListener<Void> callback) {
        if (chatroomId == null) {
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update("lastMessage", text);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Updates the disappearAfterSec field for disappearing messages. */
    public void updateDisappearAfterSec(String chatroomId, long disappearAfterSec,
                                         OnCompleteListener<Void> callback) {
        if (chatroomId == null || !DisappearDurations.isAllowed(disappearAfterSec)) {
            if (callback != null) {
                callback.onComplete(Tasks.forException(new IllegalArgumentException("Invalid disappearAfterSec")));
            }
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update("disappearAfterSec", disappearAfterSec);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /**
     * Deletes a chatroom and its messages. Message deletions are chunked to stay
     * under Firestore's 500-writes-per-batch limit.
     */
    public void deleteChatroom(String chatroomId, OnCompleteListener<Void> callback) {
        if (chatroomId == null) {
            return;
        }
        getChatroomMessageReference(chatroomId).get()
                .addOnSuccessListener(snapshot -> {
                    List<DocumentReference> messageRefs = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        messageRefs.add(document.getReference());
                    }
                    deleteMessageBatch(messageRefs, 0, chatroomId, callback);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load messages for deletion", e);
                    if (callback != null) {
                        callback.onComplete(Tasks.forException(e));
                    }
                });
    }

    private void deleteMessageBatch(List<DocumentReference> messageRefs, int start,
                                    String chatroomId, OnCompleteListener<Void> callback) {
        if (start >= messageRefs.size()) {
            Task<Void> deleteTask = getChatroomReference(chatroomId).delete();
            if (callback != null) {
                deleteTask.addOnCompleteListener(callback);
            }
            return;
        }
        int end = Math.min(start + 450, messageRefs.size());
        WriteBatch batch = db.batch();
        for (int i = start; i < end; i++) {
            batch.delete(messageRefs.get(i));
        }
        batch.commit().addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                deleteMessageBatch(messageRefs, end, chatroomId, callback);
            } else if (callback != null) {
                callback.onComplete(Tasks.forException(
                        task.getException() != null ? task.getException()
                                : new IllegalStateException("Failed to delete messages")));
            }
        });
    }

    public Query getChatroomsByUser(String userId) {
        return getAllChatrooms().whereArrayContains("userIds", userId)
                .orderBy("lastMessageTimestamp", Query.Direction.DESCENDING);
    }

    public void getChatroom(String chatroomId, OnCompleteListener<DocumentSnapshot> callback) {
        getChatroomReference(chatroomId).get().addOnCompleteListener(callback);
    }

    /**
     * Observes the chatroom document (used by ChatActivity to show the other
     * user's typing indicator and last-message updates).
     */
    public ListenerRegistration observeChatroom(String chatroomId,
                                                 EventListener<DocumentSnapshot> listener) {
        return getChatroomReference(chatroomId).addSnapshotListener(listener);
    }

    private DocumentReference readReceipt(String uid, String chatId) {
        return db.collection("users").document(uid).collection("readReceipts").document(chatId);
    }

    private DocumentReference typingDocument(String uid, String chatId) {
        return db.collection("users").document(uid).collection("typing").document(chatId);
    }

    /** Records this user's read time in their own doc, not the shared chatroom map. */
    public void markChatRead(String chatId, String myUid, OnCompleteListener<Void> callback) {
        if (chatId == null || myUid == null) {
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("readAt", FieldValue.serverTimestamp());
        Task<Void> task = readReceipt(myUid, chatId).set(data);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Clears only the badge counter; no receipt is written when receipts are off. */
    public void resetUnreadCount(String chatroomId, String userId, OnCompleteListener<Void> callback) {
        if (chatroomId == null || userId == null) {
            return;
        }
        Task<Void> task = getChatroomReference(chatroomId).update(
                "unreadCounts." + userId, 0);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Restores the unread badge with an earlier timestamp. */
    public void markChatUnread(String chatId, String myUid, OnCompleteListener<Void> callback) {
        if (chatId == null || myUid == null) {
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("readAt", new Timestamp(0L, 0));
        Task<Void> task = readReceipt(myUid, chatId).set(data);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Writes typing state in the owner-only typing doc. */
    public void setTyping(String chatId, String myUid, boolean typing,
                          OnCompleteListener<Void> callback) {
        if (chatId == null || myUid == null) {
            return;
        }
        DocumentReference ref = typingDocument(myUid, chatId);
        Task<Void> task;
        if (typing) {
            Map<String, Object> data = new HashMap<>();
            data.put("typingAt", FieldValue.serverTimestamp());
            task = ref.set(data);
        } else {
            task = ref.delete();
        }
        if (callback != null) {
            task.addOnCompleteListener(callback);
        } else {
            task.addOnFailureListener(e -> Log.d(TAG, "Typing update skipped: " + e.getMessage()));
        }
    }

    /** Successful null means missing or denied. */
    public void getOtherLastRead(String chatId, String otherUid,
                                 OnCompleteListener<Timestamp> callback) {
        if (chatId == null || otherUid == null) {
            if (callback != null) {
                callback.onComplete(Tasks.<Timestamp>forResult(null));
            }
            return;
        }
        readReceipt(otherUid, chatId).get().addOnCompleteListener(task -> {
            Timestamp value = null;
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                value = task.getResult().getTimestamp("readAt");
            }
            if (callback != null) {
                callback.onComplete(Tasks.forResult(value));
            }
        });
    }

    /** False whenever the typing doc is missing, denied, or cleared. */
    public ListenerRegistration observeOtherTyping(String chatId, String otherUid,
                                                   EventListener<Boolean> listener) {
        return typingDocument(otherUid, chatId).addSnapshotListener((snapshot, error) -> {
            boolean typing = error == null && snapshot != null && snapshot.exists()
                    && snapshot.get("typingAt") != null;
            listener.onEvent(typing, null);
        });
    }

    public void sendMessage(String chatroomId, ChatMessageModel message, OnCompleteListener<DocumentReference> callback) {
        getChatroomMessageReference(chatroomId).add(message).addOnCompleteListener(callback);
    }

    private void populateDisplayMetadata(Transaction transaction, ChatroomModel model, List<String> userIds) {
        UserModel firstUser = readUser(transaction, userIds.get(0));
        UserModel secondUser = readUser(transaction, userIds.get(1));

        Map<String, String> names = new HashMap<>();
        Map<String, String> profilePics = new HashMap<>();
        names.put(userIds.get(0), displayName(secondUser, userIds.get(1)));
        names.put(userIds.get(1), displayName(firstUser, userIds.get(0)));
        profilePics.put(userIds.get(0), secondUser.getProfilePic());
        profilePics.put(userIds.get(1), firstUser.getProfilePic());
        model.setOtherUserNames(names);
        model.setOtherUserProfilePics(profilePics);
    }

    private void populateMissingDisplayMetadata(Transaction transaction, DocumentSnapshot snapshot,
                                                 DocumentReference ref, List<String> userIds) {
        Map<String, String> names = stringMap(snapshot.get("otherUserNames"));
        Map<String, String> profilePics = stringMap(snapshot.get("otherUserProfilePics"));
        boolean missingMetadata = userIds.stream()
                .anyMatch(userId -> !names.containsKey(userId) || !profilePics.containsKey(userId));
        if (!missingMetadata) {
            return;
        }

        UserModel firstUser = readUser(transaction, userIds.get(0));
        UserModel secondUser = readUser(transaction, userIds.get(1));
        names.put(userIds.get(0), displayName(secondUser, userIds.get(1)));
        names.put(userIds.get(1), displayName(firstUser, userIds.get(0)));
        profilePics.put(userIds.get(0), secondUser.getProfilePic());
        profilePics.put(userIds.get(1), firstUser.getProfilePic());

        Map<String, Object> updates = new HashMap<>();
        updates.put("otherUserNames", names);
        updates.put("otherUserProfilePics", profilePics);
        transaction.update(ref, updates);
    }

    private UserModel readUser(Transaction transaction, String userId) {
        try {
            DocumentSnapshot snapshot = transaction.get(db.collection("users").document(userId));
            UserModel user = snapshot.exists() ? snapshot.toObject(UserModel.class) : null;
            if (user == null) {
                user = new UserModel();
                user.setUserId(userId);
            }
            return user;
        } catch (FirebaseFirestoreException e) {
            throw new IllegalStateException(e);
        }
    }

    static String displayName(UserModel user, String fallback) {
        String username = user.getUsername();
        return username == null || username.isEmpty() ? fallback : username;
    }

    static Map<String, String> stringMap(Object value) {
        Map<String, String> result = new HashMap<>();
        if (!(value instanceof Map)) {
            return result;
        }
        for (Object entryObject : ((Map<?, ?>) value).entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) entryObject;
            if (entry.getKey() instanceof String && entry.getValue() instanceof String) {
                result.put((String) entry.getKey(), (String) entry.getValue());
            }
        }
        return result;
    }

    static void validateChatroomModel(ChatroomModel model) {
        if (model == null || model.getChatroomId() == null || model.getChatroomId().isEmpty()) {
            throw new IllegalArgumentException("Chatroom ID is required");
        }
        List<String> userIds = validatedUserIds(model.getUserIds());
        if (!ChatroomIdGenerator.isValidIdForParticipants(
                model.getChatroomId(), userIds.get(0), userIds.get(1))) {
            throw new IllegalArgumentException("Chatroom ID does not match its participants");
        }
    }

    static List<String> validatedUserIds(List<String> userIds) {
        if (userIds == null || userIds.size() != 2) {
            throw new IllegalArgumentException("A chatroom must have exactly two participants");
        }
        List<String> result = new ArrayList<>(userIds);
        if (result.get(0) == null || result.get(0).isEmpty()
                || result.get(1) == null || result.get(1).isEmpty()
                || result.get(0).equals(result.get(1))) {
            throw new IllegalArgumentException("Chatroom participants must be two distinct user IDs");
        }
        Collections.sort(result);
        return result;
    }
}
