package com.chatterbox.easychat.repository;

import android.util.Log;

import com.chatterbox.easychat.model.ChatroomModel;
import com.chatterbox.easychat.model.StatusItem;
import com.chatterbox.easychat.model.StatusReaction;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Text-only 24-hour statuses. Reads are scoped to chat contacts: the client first
 * resolves contact UIDs from existing chatrooms, then queries each owner's status
 * items directly. Firestore rules independently enforce the same restriction.
 */
public class StatusRepository {

    private static final String TAG = "StatusRepository";
    private static final int MAX_STATUSES_PER_USER = 10;

    /** Denormalized contact info taken from the existing chatroom document. */
    public static class Contact {
        public final String userId;
        public final String name;
        public final String profilePic;
        public final String chatroomId;

        public Contact(String userId, String name, String profilePic, String chatroomId) {
            this.userId = userId;
            this.name = name;
            this.profilePic = profilePic;
            this.chatroomId = chatroomId;
        }
    }

    private final FirebaseFirestore db;
    private final AuthRepository authRepository;
    private final ChatroomRepository chatroomRepository;

    public StatusRepository() {
        db = FirebaseFirestore.getInstance();
        authRepository = new AuthRepository();
        chatroomRepository = new ChatroomRepository();
    }

    public String currentUserId() {
        return authRepository.currentUserId();
    }

    private CollectionReference items(String ownerId) {
        return db.collection("statuses").document(ownerId).collection("items");
    }

    private DocumentReference viewRef(String ownerId, String statusId, String viewerId) {
        return items(ownerId).document(statusId).collection("views").document(viewerId);
    }

    /** Posts a status owned by the signed-in user, expiring exactly 24 hours later. */
    public Task<DocumentReference> postStatus(String text, String backgroundToken) {
        String ownerId = currentUserId();
        if (ownerId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        if (!StatusItem.isValidText(text)) {
            return Tasks.forException(new IllegalArgumentException("Invalid status text"));
        }
        if (!StatusItem.isValidBackground(backgroundToken)) {
            return Tasks.forException(new IllegalArgumentException("Invalid status background"));
        }

        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", ownerId);
        data.put("kind", StatusItem.KIND_TEXT);
        data.put("text", text.trim());
        data.put("backgroundToken", backgroundToken);
        data.put("createdAt", new Timestamp(new Date(now)));
        data.put("expiresAt", new Timestamp(new Date(StatusItem.expiryFor(now))));
        return items(ownerId).add(data);
    }

    /** Posts an image status owned by the signed-in user, expiring exactly 24 hours later. */
    public Task<Void> postStatusImage(String statusId, String imagePath,
                                                   String thumbPath, int width, int height,
                                                   String caption) {
        String ownerId = currentUserId();
        if (ownerId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        if (!StatusItem.isValidImageStatus(imagePath, thumbPath, width, height, caption,
                ownerId, statusId)) {
            return Tasks.forException(new IllegalArgumentException("Invalid image status"));
        }

        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("ownerId", ownerId);
        data.put("kind", StatusItem.KIND_IMAGE);
        data.put("imagePath", imagePath);
        data.put("thumbPath", thumbPath);
        data.put("width", width);
        data.put("height", height);
        if (caption != null) {
            data.put("caption", caption);
        }
        data.put("createdAt", new Timestamp(new Date(now)));
        data.put("expiresAt", new Timestamp(new Date(StatusItem.expiryFor(now))));
        return items(ownerId).document(statusId).set(data);
    }

    /** Owners may remove their own status; nobody else has a client write path. */
    public Task<Void> deleteStatus(String statusId) {
        String ownerId = currentUserId();
        if (ownerId == null || statusId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return items(ownerId).document(statusId).delete();
    }

    /**
     * A single inequality filter needs only Firestore's automatic single-field index,
     * so E1 avoids a composite-index deployment. Results are sorted on the client.
     */
    public Task<QuerySnapshot> activeStatuses(String ownerId, long nowMillis) {
        if (ownerId == null) {
            return Tasks.forException(new IllegalStateException("Missing status owner"));
        }
        return items(ownerId)
                .whereGreaterThan("expiresAt", new Timestamp(new Date(nowMillis)))
                .limit(MAX_STATUSES_PER_USER)
                .get();
    }

    public Task<DocumentSnapshot> getView(String ownerId, String statusId, String viewerId) {
        if (ownerId == null || statusId == null || viewerId == null) {
            return Tasks.forException(new IllegalStateException("Missing status view key"));
        }
        return viewRef(ownerId, statusId, viewerId).get();
    }

    /** Records that the signed-in user opened a status; the doc ID is the viewer UID. */
    public Task<Void> markViewed(String ownerId, String statusId) {
        String viewerId = currentUserId();
        if (viewerId == null || ownerId == null || statusId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("viewerId", viewerId);
        data.put("seenAt", new Timestamp(new Date()));
        return viewRef(ownerId, statusId, viewerId).set(data);
    }

    /** Gets the viewer's reaction for a status (if any). */
    public Task<StatusReaction> getReaction(String ownerId, String statusId) {
        String viewerId = currentUserId();
        if (viewerId == null || ownerId == null || statusId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return viewRef(ownerId, statusId, viewerId).get()
                .continueWith(task -> {
                    if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                        return null;
                    }
                    return task.getResult().toObject(StatusReaction.class);
                });
    }

    /** Sets or removes the viewer's reaction on a status. */
    public Task<Void> setReaction(String ownerId, String statusId, String emojiKey) {
        String viewerId = currentUserId();
        if (viewerId == null || ownerId == null || statusId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        if (!StatusReaction.isValidEmoji(emojiKey)) {
            return Tasks.forException(new IllegalArgumentException("Invalid emoji"));
        }
        DocumentReference ref = viewRef(ownerId, statusId, viewerId);
        if (emojiKey == null || emojiKey.isEmpty()) {
            return ref.delete();
        }
        Map<String, Object> data = new HashMap<>();
        data.put("reaction", emojiKey);
        data.put("reactedAt", new Timestamp(new Date()));
        return ref.set(data);
    }

    /** Gets all viewers with their reactions for a status (owner only). */
    public Task<QuerySnapshot> getViewersWithReactions(String ownerId, String statusId) {
        String viewerId = currentUserId();
        if (viewerId == null || ownerId == null || statusId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return items(ownerId).document(statusId).collection("views").get();
    }

    /** Resolves chat contacts from existing chatrooms, keeping legacy reversed IDs. */
    public Task<List<Contact>> chatContacts() {
        String currentUserId = currentUserId();
        if (currentUserId == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return chatroomRepository.getChatroomsByUser(currentUserId).get().continueWith(task -> {
            List<Contact> contacts = new ArrayList<>();
            if (!task.isSuccessful() || task.getResult() == null) {
                Log.e(TAG, "Failed to load chat contacts: " + task.getException());
                return contacts;
            }
            for (DocumentSnapshot snapshot : task.getResult().getDocuments()) {
                ChatroomModel room = ChatroomModel.from(snapshot);
                if (room == null || room.getUserIds() == null) {
                    continue;
                }
                String otherId = null;
                for (String id : room.getUserIds()) {
                    if (!currentUserId.equals(id)) {
                        otherId = id;
                        break;
                    }
                }
                if (otherId == null) {
                    continue;
                }
                String name = room.getOtherUserName(currentUserId);
                if (name == null || name.trim().isEmpty()) {
                    name = otherId;
                }
                contacts.add(new Contact(otherId, name,
                        room.getOtherUserProfilePic(currentUserId), snapshot.getId()));
            }
            return contacts;
        });
    }
}
