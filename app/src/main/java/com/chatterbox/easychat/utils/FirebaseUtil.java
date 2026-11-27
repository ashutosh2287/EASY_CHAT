package com.chatterbox.easychat.utils;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Minimal Firebase utility class - only pure helpers that don't belong in repositories.
 * All auth/user/chatroom operations have been migrated to their respective repositories.
 */
public class FirebaseUtil {

    // Gets the other user from a chatroom by the user IDs
    public static DocumentReference getOtherUserFromChatroom(List<String> userIds) {
        if (userIds == null || userIds.size() != 2) {
            Log.e("FirebaseUtil", "Chatroom must have exactly two participants");
            return null;
        }
        String currentUserId = getCurrentUserIdInternal();
        if (currentUserId == null) {
            Log.e("FirebaseUtil", "Current user is not authenticated, cannot fetch other user");
            return null;
        }
        if (userIds.get(0).equals(currentUserId)) {
            return getAllUsersInternal().document(userIds.get(1));
        } else {
            return getAllUsersInternal().document(userIds.get(0));
        }
    }

    // ✅ Pure helper: Converts a timestamp to a string (formatted as HH:mm), returns empty if null/invalid
    public static String timestampToString(Timestamp timestamp) {
        if (timestamp == null) return ""; // Prevents crash if timestamp is null
        try {
            Date date = timestamp.toDate();
            if (date == null) return "";
            return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(date);
        } catch (Exception e) {
            Log.w("FirebaseUtil", "Invalid timestamp, returning empty string", e);
            return "";
        }
    }

    // Internal helpers for the pure methods above - not for external use
    private static String getCurrentUserIdInternal() {
        com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            return user.getUid();
        } else {
            Log.e("FirebaseUtil", "User not authenticated");
            return null;
        }
    }

    private static CollectionReference getAllUsersInternal() {
        return FirebaseFirestore.getInstance().collection("users");
    }
}