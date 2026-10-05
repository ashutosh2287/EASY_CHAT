package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.chatterbox.easychat.model.UserModel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UserRepository {

    private static final String TAG = "UserRepository";
    private final FirebaseFirestore db;

    public UserRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public DocumentReference getUserReference(String userId) {
        return db.collection("users").document(userId);
    }

    public DocumentReference getCurrentUserDetails() {
        String userId = FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : null;
        if (userId == null) {
            Log.e(TAG, "User not authenticated");
            return null;
        }
        return getUserReference(userId);
    }

    public String getCurrentUserId() {
        String userId = FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : null;
        return userId;
    }

    public CollectionReference getAllUsers() {
        return db.collection("users");
    }

    public Query searchUsers(String username) {
        String searchTerm = username.toLowerCase();
        String endTerm = searchTerm + "\uf8ff";
        return getAllUsers()
                .whereGreaterThanOrEqualTo("username", searchTerm)
                .whereLessThan("username", endTerm);
    }

    public void getUser(String userId, OnCompleteListener<DocumentSnapshot> callback) {
        getUserReference(userId).get().addOnCompleteListener(callback);
    }

    public void updateUser(String userId, UserModel user, OnCompleteListener<Void> callback) {
        getUserReference(userId).set(user).addOnCompleteListener(callback);
    }

    public void updateUsername(String newUsername, OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref != null) {
            ref.update("username", newUsername).addOnCompleteListener(callback);
        }
    }

    public void updateProfilePic(String imageUrl, OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref != null) {
            ref.update("profilePic", imageUrl).addOnCompleteListener(callback);
        }
    }

    public void updateFcmToken(String token, OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref != null) {
            ref.update("fcmToken", token).addOnCompleteListener(callback);
        }
    }

    public void createUser(String userId, String phone, String username, OnCompleteListener<Void> callback) {
        DocumentReference ref = getUserReference(userId);
        Map<String, Object> userData = new HashMap<>();
        userData.put("phone", phone);
        userData.put("username", username);
        userData.put("userId", userId);
        userData.put("createdTimestamp", FieldValue.serverTimestamp());
        userData.put("profilePic", "profilePics/default_profile_pic.png");
        ref.set(userData).addOnCompleteListener(callback);
    }

    public Query getUsersByUsernames(List<String> usernames) {
        return getAllUsers().whereIn("username", usernames);
    }
}
