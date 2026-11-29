package com.chatterbox.easychat.utils;

import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestoreException;

/** Keeps a missing composite index from breaking or looping the Chats list. */
public final class GroupUnreadFallback {

    private GroupUnreadFallback() {
    }

    /** Failed counts show no badge; a missing index is logged once with code and message. */
    public static long count(boolean successful, Long count, Exception error, String tag) {
        if (successful && count != null) {
            return UnreadCounts.cap(count);
        }
        if (isMissingIndex(error)) {
            FirebaseFirestoreException firestoreError = (FirebaseFirestoreException) error;
            Log.e(tag, firestoreError.getCode().name() + ": " + firestoreError.getMessage());
        }
        return 0L;
    }

    private static boolean isMissingIndex(Exception error) {
        return error instanceof FirebaseFirestoreException
               && ((FirebaseFirestoreException) error).getCode()
                  == FirebaseFirestoreException.Code.FAILED_PRECONDITION;
    }
}
