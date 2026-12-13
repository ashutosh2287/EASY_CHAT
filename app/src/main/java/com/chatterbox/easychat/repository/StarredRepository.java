package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.StarredMessage;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

/** Writes and reads starred messages under users/{me}/starred/{conversationId}_{messageId}. */
public class StarredRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private String myUid() {
        return FirebaseAuth.getInstance().getCurrentUser() == null
                ? null : FirebaseAuth.getInstance().getCurrentUser().getUid();
    }

    /** Star a message. Creates (or overwrites) the viewer's own star document. */
    public Task<Void> star(String conversationId, String kind, String messageId,
                           String senderId, String senderName, String type,
                           String preview, Timestamp timestamp) {
        String uid = myUid();
        if (uid == null || conversationId == null || messageId == null) {
            return null;
        }
        String docId = conversationId + "_" + messageId;
        StarredMessage entry = new StarredMessage(
                conversationId, kind, messageId, senderId, senderName, type,
                preview, timestamp, Timestamp.now());
        return db.collection("users").document(uid)
                .collection("starred").document(docId).set(entry);
    }

    /** Unstar a message. Deletes the viewer's own star document. */
    public Task<Void> unstar(String conversationId, String messageId) {
        String uid = myUid();
        if (uid == null || conversationId == null || messageId == null) {
            return null;
        }
        String docId = conversationId + "_" + messageId;
        return db.collection("users").document(uid)
                .collection("starred").document(docId).delete();
    }

    /** Check whether a message is starred by the viewer. */
    public Task<Boolean> isStarred(String conversationId, String messageId) {
        String uid = myUid();
        if (uid == null || conversationId == null || messageId == null) {
            return null;
        }
        String docId = conversationId + "_" + messageId;
        return db.collection("users").document(uid)
                .collection("starred").document(docId).get()
                .continueWith(task -> task.isSuccessful()
                        && task.getResult() != null
                        && task.getResult().exists());
    }

    /** Paged list of the viewer's starred messages, newest starredAt first, limit 30. */
    public Task<List<StarredMessage>> getStarred(int pageSize) {
        String uid = myUid();
        if (uid == null) {
            return null;
        }
        return db.collection("users").document(uid)
                .collection("starred")
                .orderBy("starredAt", Query.Direction.DESCENDING)
                .limit(pageSize)
                .get()
                .continueWith(task -> {
                    List<StarredMessage> result = new ArrayList<>();
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (QueryDocumentSnapshot doc : task.getResult()) {
                            StarredMessage m = doc.toObject(StarredMessage.class);
                            if (m != null) {
                                result.add(m);
                            }
                        }
                    }
                    return result;
                });
    }
}
