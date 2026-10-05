package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.chatterbox.easychat.ChatroomIdGenerator;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.UserModel;

import java.util.ArrayList;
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

    public void createChatroomSafely(ChatroomModel model, OnCompleteListener<DocumentSnapshot> callback) {
        validateChatroomModel(model);
        DocumentReference ref = getChatroomReference(model.getChatroomId());
        List<String> userIds = validatedUserIds(model.getUserIds());

        db.runTransaction((Transaction.Function<DocumentSnapshot>) transaction -> {
            try {
                DocumentSnapshot snapshot = transaction.get(ref);
                if (!snapshot.exists()) {
                    ChatroomModel initialized = new ChatroomModel();
                    initialized.setChatroomId(model.getChatroomId());
                    initialized.setUserIds(userIds);
                    initialized.setLastMessage("");
                    initialized.setLastMessageSenderId("");
                    populateDisplayMetadata(transaction, initialized, userIds);

                    Map<String, Object> data = new HashMap<>();
                    data.put("chatroomId", initialized.getChatroomId());
                    data.put("userIds", initialized.getUserIds());
                    data.put("lastMessage", initialized.getLastMessage());
                    data.put("lastMessageSenderId", initialized.getLastMessageSenderId());
                    data.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                    data.put("otherUserNames", initialized.getOtherUserNames());
                    data.put("otherUserProfilePics", initialized.getOtherUserProfilePics());
                    transaction.set(ref, data);
                    return null;
                }

                populateMissingDisplayMetadata(transaction, snapshot, ref, userIds);
                return snapshot;
            } catch (FirebaseFirestoreException e) {
                throw new IllegalStateException(e);
            }
        }).addOnCompleteListener(callback)
                .addOnFailureListener(e -> Log.e(TAG, "Chatroom creation failed", e));
    }

    public void updateChatroomAfterMessage(ChatroomModel model, String message, String senderId,
                                           OnCompleteListener<Void> callback) {
        validateChatroomModel(model);
        if (senderId == null || senderId.isEmpty()) {
            throw new IllegalArgumentException("Sender ID is required");
        }

        DocumentReference ref = getChatroomReference(model.getChatroomId());
        List<String> userIds = validatedUserIds(model.getUserIds());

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
                        populateDisplayMetadata(transaction, initialized, userIds);

                        Map<String, Object> data = new HashMap<>();
                        data.put("chatroomId", initialized.getChatroomId());
                        data.put("userIds", initialized.getUserIds());
                        data.put("lastMessage", initialized.getLastMessage());
                        data.put("lastMessageSenderId", initialized.getLastMessageSenderId());
                        data.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                        data.put("otherUserNames", initialized.getOtherUserNames());
                        data.put("otherUserProfilePics", initialized.getOtherUserProfilePics());
                        transaction.set(ref, data);
                        return null;
                    }

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("lastMessage", message);
                    updates.put("lastMessageSenderId", senderId);
                    updates.put("lastMessageTimestamp", FieldValue.serverTimestamp());
                    transaction.update(ref, updates);
                    return null;
                } catch (FirebaseFirestoreException e) {
                    throw new IllegalStateException(e);
                }
            }
        }).addOnCompleteListener(callback)
                .addOnFailureListener(e -> Log.e(TAG, "Chatroom metadata update failed", e));
    }

    public Query getChatroomsByUser(String userId) {
        return getAllChatrooms().whereArrayContains("userIds", userId)
                .orderBy("lastMessageTimestamp", Query.Direction.DESCENDING);
    }

    public void getChatroom(String chatroomId, OnCompleteListener<DocumentSnapshot> callback) {
        getChatroomReference(chatroomId).get().addOnCompleteListener(callback);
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
        String expectedChatroomId = ChatroomIdGenerator.getChatroomId(userIds.get(0), userIds.get(1));
        if (!model.getChatroomId().equals(expectedChatroomId)) {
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
        return result;
    }
}
