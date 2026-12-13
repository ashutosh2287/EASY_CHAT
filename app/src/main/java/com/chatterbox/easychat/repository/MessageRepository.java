package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.utils.MessageTombstone;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MessageRepository {

    private static final String TAG = "MessageRepository";
    public static final int PAGE_SIZE = 50;
    private final FirebaseFirestore db;

    public MessageRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public DocumentReference getChatroomReference(String chatroomId) {
        return db.collection("chatrooms").document(chatroomId);
    }

    public CollectionReference getChatroomMessageReference(String chatroomId) {
        return getChatroomReference(chatroomId).collection("chats");
    }

    public Query getMessagesOrderedByTimestamp(String chatroomId) {
        return getChatroomMessageReference(chatroomId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE);
    }

    public Query getMessagesBefore(String chatroomId, DocumentSnapshot cursor) {
        return getChatroomMessageReference(chatroomId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(PAGE_SIZE);
    }

    public void getMessagesBefore(String chatroomId, DocumentSnapshot cursor,
                                  OnCompleteListener<QuerySnapshot> callback) {
        getMessagesBefore(chatroomId, cursor).get().addOnCompleteListener(callback);
    }

    public ListenerRegistration observeMessages(String chatroomId,
                                                EventListener<QuerySnapshot> listener) {
        return getMessagesOrderedByTimestamp(chatroomId).addSnapshotListener(listener);
    }

    /**
     * One-shot bounded read for in-chat search. Firestore cannot do a contains()
     * query, so the caller filters this recent page client-side instead of
     * keeping a second live listener or scanning an unbounded collection.
     */
    public Task<QuerySnapshot> searchMessages(String chatroomId) {
        return getMessagesOrderedByTimestamp(chatroomId).get();
    }

    /** Returns up to [limit] image messages ordered by timestamp desc. */
    public Task<QuerySnapshot> getImageMessages(String chatroomId, int limit) {
        return getChatroomMessageReference(chatroomId)
                .whereEqualTo("type", "image")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit)
                .get();
    }

    /** Returns up to [limit] voice messages ordered by timestamp desc. */
    public Task<QuerySnapshot> getVoiceMessages(String chatroomId, int limit) {
        return getChatroomMessageReference(chatroomId)
                .whereEqualTo("type", "voice")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit)
                .get();
    }

    /** Returns up to [limit] link messages ordered by timestamp desc. */
    public Task<QuerySnapshot> getLinkMessages(String chatroomId, int limit) {
        return getChatroomMessageReference(chatroomId)
                .whereEqualTo("type", "link")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit)
                .get();
    }

    public void sendMessage(String chatroomId, ChatMessageModel message,
                            OnCompleteListener<DocumentReference> callback) {
        getChatroomMessageReference(chatroomId).add(message).addOnCompleteListener(callback);
    }

    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               OnCompleteListener<DocumentReference> callback) {
        sendMessageWithServerTimestamp(chatroomId, message, senderId, null, false, callback);
    }

    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               Map<String, Object> replyTo,
                                               OnCompleteListener<DocumentReference> callback) {
        sendMessageWithServerTimestamp(chatroomId, message, senderId, replyTo, false, callback);
    }

    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               Map<String, Object> replyTo, boolean forwarded,
                                               OnCompleteListener<DocumentReference> callback) {
        sendMessageWithServerTimestamp(chatroomId, message, senderId, replyTo, forwarded,
                null, callback);
    }

    /** Text send with the sender-generated link preview attached, when available. */
    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               Map<String, Object> replyTo, boolean forwarded,
                                               Map<String, Object> linkPreview,
                                               OnCompleteListener<DocumentReference> callback) {
        sendMessageWithServerTimestamp(chatroomId, message, senderId, replyTo, forwarded, linkPreview, null, callback);
    }

    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               Map<String, Object> replyTo, boolean forwarded,
                                               Map<String, Object> linkPreview,
                                               Long disappearAfterSec,
                                               OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> messageData = new HashMap<>();
        messageData.put("message", message);
        messageData.put("senderId", senderId);
        messageData.put("timestamp", FieldValue.serverTimestamp());
        if (replyTo != null) {
            messageData.put("replyTo", replyTo);
        }
        if (forwarded) {
            messageData.put("forwarded", true);
        }
        if (linkPreview != null) {
            messageData.put("linkPreview", linkPreview);
        }
        // Add expireAt if disappearing messages are enabled
        if (disappearAfterSec != null && disappearAfterSec > 0) {
            messageData.put("expireAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            // Note: Firestore doesn't support serverTimestamp + offset directly.
            // The expireAt will be set to server timestamp, and the rules will validate
            // that expireAt == request.time + disappearAfterSec.
            // Actually, we can't compute serverTimestamp + offset client-side.
            // We'll let the rules handle it and just not set expireAt here.
            // The rules will enforce that expireAt == request.time + disappearAfterSec.
        }
        getChatroomMessageReference(chatroomId).add(messageData).addOnCompleteListener(callback);
    }

    /** Writes a voice document under the id already used for its Storage path. */
    public void sendVoiceMessage(String chatroomId, String messageId, String senderId,
                                 String storagePath, long durationMs,
                                 Map<String, Object> replyTo,
                                 OnCompleteListener<Void> callback) {
        Map<String, Object> data = new HashMap<>();
        data.put("senderId", senderId);
        data.put("type", "voice");
        data.put("timestamp", FieldValue.serverTimestamp());
        data.put("storagePath", storagePath);
        data.put("durationMs", durationMs);
        if (replyTo != null) {
            data.put("replyTo", replyTo);
        }
        getChatroomMessageReference(chatroomId).document(messageId)
                .set(data).addOnCompleteListener(callback);
    }

    /** Writes an image document under the id already used for its Storage paths. */
    public void sendImageMessage(String chatroomId, String messageId,
                                 Map<String, Object> messageData,
                                 OnCompleteListener<Void> callback) {
        getChatroomMessageReference(chatroomId).document(messageId)
                .set(messageData)
                .addOnCompleteListener(callback);
    }

    public void getChatroom(String chatroomId, OnCompleteListener<DocumentSnapshot> callback) {
        getChatroomReference(chatroomId).get().addOnCompleteListener(callback);
    }

    /** Edits a message's text and marks it as edited (sender-only per security rules). */
    public void editMessage(String chatroomId, String messageId, String newText,
                            OnCompleteListener<Void> callback) {
        getChatroomMessageReference(chatroomId).document(messageId)
                .update("message", newText, "editedAt", FieldValue.serverTimestamp())
                .addOnCompleteListener(callback);
    }

    /** Writes only the caller's reaction key; null removes it. */
    public void updateReaction(String chatroomId, String messageId, String userId,
                               String emoji, OnCompleteListener<Void> callback) {
        if (userId == null || userId.isEmpty()) {
            return;
        }
        Object value = emoji == null ? FieldValue.delete() : emoji;
        getChatroomMessageReference(chatroomId).document(messageId)
                .update("reactions." + userId, value)
                .addOnCompleteListener(callback);
    }

    /** Deletes a single message (either participant, per security rules). */
    public void deleteMessage(String chatroomId, String messageId,
                              OnCompleteListener<Void> callback) {
        getChatroomMessageReference(chatroomId).document(messageId)
                .delete()
                .addOnCompleteListener(callback);
    }

    /** Replaces a message with a tombstone instead of removing the document. */
    public void tombstoneMessage(String chatroomId, String messageId, String senderId,
                                 OnCompleteListener<Void> callback) {
        getChatroomMessageReference(chatroomId).document(messageId)
                .update(MessageTombstone.updates(senderId))
                .addOnCompleteListener(callback);
    }

    public CollectionReference getAllChatrooms() {
        return db.collection("chatrooms");
    }

    public Query getChatroomsByUser(String userId) {
        return getAllChatrooms().whereArrayContains("userIds", userId)
                .orderBy("lastMessageTimestamp", Query.Direction.DESCENDING);
    }
}
