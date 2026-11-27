package com.chatterbox.easychat.utils;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.List;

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

    /**
     * Backwards-compatible helper for callers that still use it. All UI formatting now goes
     * through {@link TimeFormatUtils}, which owns the single 12-hour formatter.
     */
    public static String timestampToString(Timestamp timestamp) {
        return TimeFormatUtils.formatTime(timestamp);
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