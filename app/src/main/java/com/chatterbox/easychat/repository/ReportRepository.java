package com.chatterbox.easychat.repository;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.FirebaseFirestoreException.Code;
import com.google.firebase.firestore.FieldValue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Write-only reports. Message content is copied only when the user opts in. */
public class ReportRepository {

    public static final List<String> REASONS = Arrays.asList(
            "spam", "harassment", "inappropriate", "impersonation", "other");
    public static final int MAX_NOTE = 500;
    public static final int MAX_MESSAGE_TEXT = 1000;

    /** A second report by the same reporter about the same user is a no-op. */
    public static class AlreadyReportedException extends Exception {
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public Task<Void> submit(String reportedUserId, String reason, String note,
                             String chatroomId, String groupId, String messageId,
                             String messageText) {
        var user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        if (reportedUserId == null || reportedUserId.isEmpty()
                || reportedUserId.equals(user.getUid())) {
            return Tasks.forException(new IllegalArgumentException("Invalid reported user"));
        }
        if (!REASONS.contains(reason)) {
            return Tasks.forException(new IllegalArgumentException("Invalid reason"));
        }
        if (note != null && note.length() > MAX_NOTE) {
            return Tasks.forException(new IllegalArgumentException("Note too long"));
        }
        if (messageText != null && messageText.length() > MAX_MESSAGE_TEXT) {
            return Tasks.forException(new IllegalArgumentException("Message too long"));
        }

        Map<String, Object> data = new HashMap<>();
        data.put("reporterId", user.getUid());
        data.put("reportedUserId", reportedUserId);
        data.put("reason", reason);
        data.put("createdAt", FieldValue.serverTimestamp());
        putIfPresent(data, "note", note);
        putIfPresent(data, "chatroomId", chatroomId);
        putIfPresent(data, "groupId", groupId);
        putIfPresent(data, "messageId", messageId);
        if (messageText != null && messageId != null) {
            data.put("messageText", messageText);
        }

        // Reports are not client-readable. With this deterministic id a second
        // submission is an update, which rules deny, so show "already reported".
        DocumentReference ref = db.collection("reports")
                .document(user.getUid() + "_" + reportedUserId);
        return ref.set(data).continueWith(task -> {
            if (task.isSuccessful()) {
                return null;
            }
            Exception error = task.getException();
            if (error instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) error).getCode() == Code.PERMISSION_DENIED) {
                throw new AlreadyReportedException();
            }
            throw new IllegalStateException("Failed to submit report", error);
        });
    }

    private static void putIfPresent(Map<String, Object> data, String key, String value) {
        if (value != null && !value.isEmpty()) {
            data.put(key, value);
        }
    }
}
