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

    public void sendMessage(String chatroomId, ChatMessageModel message,
                            OnCompleteListener<DocumentReference> callback) {
        getChatroomMessageReference(chatroomId).add(message).addOnCompleteListener(callback);
    }

    public void sendMessageWithServerTimestamp(String chatroomId, String message, String senderId,
                                               OnCompleteListener<DocumentReference> callback) {
        Map<String, Object> messageData = new HashMap<>();
        messageData.put("message", message);
        messageData.put("senderId", senderId);
        messageData.put("timestamp", FieldValue.serverTimestamp());
        getChatroomMessageReference(chatroomId).add(messageData).addOnCompleteListener(callback);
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

    /** Deletes a single message (either participant, per security rules). */
    public void deleteMessage(String chatroomId, String messageId,
                              OnCompleteListener<Void> callback) {
        getChatroomMessageReference(chatroomId).document(messageId)
                .delete()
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
