package com.chatterbox.easychat.repository;

import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.utils.TimeFormatUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class UserRepository {

    private static final String TAG = "UserRepository";
    public static final int SEARCH_MIN_LENGTH = 3;
    public static final int SEARCH_LIMIT = 20;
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

    /** Pure input normalization shared by search and stored key writes. */
    static String normalizeSearchTerm(String raw) {
        String normalized = normalizeUsername(raw);
        return normalized == null ? "" : normalized;
    }

    public static boolean isValidSearchTerm(String raw) {
        return normalizeSearchTerm(raw).length() >= SEARCH_MIN_LENGTH;
    }

    /** Inclusive prefix bound. \uf8ff is the highest common private-use character. */
    static String searchEndTerm(String normalizedTerm) {
        return normalizedTerm + "\uf8ff";
    }

    /** Testable description of the Firestore query without needing a live Firestore. */
    static final class SearchQuerySpec {
        final String field;
        final String lowerBound;
        final String upperBound;
        final Query.Direction direction;
        final int limit;

        SearchQuerySpec(String field, String lowerBound, String upperBound,
                        Query.Direction direction, int limit) {
            this.field = field;
            this.lowerBound = lowerBound;
            this.upperBound = upperBound;
            this.direction = direction;
            this.limit = limit;
        }
    }

    static SearchQuerySpec buildSearchSpec(String rawUsername) {
        String term = normalizeSearchTerm(rawUsername);
        return new SearchQuerySpec("usernameLower", term, searchEndTerm(term),
                Query.Direction.ASCENDING, SEARCH_LIMIT);
    }

    /**
     * Case-insensitive prefix query. Uses only usernameLower and the document ID, so
     * no composite index is needed. Callers filter out the signed-in user themselves.
     */
    public Query buildSearchQuery(String rawUsername) {
        SearchQuerySpec spec = buildSearchSpec(rawUsername);
        return getAllUsers()
                .whereGreaterThanOrEqualTo(spec.field, spec.lowerBound)
                .whereLessThanOrEqualTo(spec.field, spec.upperBound)
                .orderBy(spec.field, spec.direction)
                .limit(spec.limit);
    }

    /** Search results are returned without exposing raw document snapshots to the UI. */
    public interface SearchCallback {
        void onSuccess(List<UserModel> users);
        void onFailure(Exception error);
    }

    /** Pure prefix check used by the legacy fallback filter. */
    static boolean matchesSearchPrefix(String username, String normalizedTerm) {
        return normalizeSearchTerm(username).startsWith(normalizedTerm);
    }

    /**
     * Case-insensitive prefix search with a read-only fallback for legacy accounts
     * that have no `usernameLower` field. The fallback only reads public user docs
     * already allowed by the current rules; it writes nothing and loosens no rules.
     * Logs only query length and result counts, never typed names or user data.
     */
    public void searchUsers(String rawUsername, SearchCallback callback) {
        int queryLength = rawUsername == null ? 0 : rawUsername.trim().length();
        String term = normalizeSearchTerm(rawUsername);
        String myUid = getCurrentUserId();
        Log.d(TAG, "search started length=" + queryLength);

        buildSearchQuery(rawUsername).get().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                logSearchFailure(queryLength, task.getException());
                if (callback != null) {
                    callback.onFailure(task.getException());
                }
                return;
            }
            List<UserModel> indexed = toResults(task.getResult(), null, myUid);
            if (!indexed.isEmpty()) {
                Log.d(TAG, "search success length=" + queryLength + " count=" + indexed.size()
                        + " source=index");
                if (callback != null) {
                    callback.onSuccess(indexed);
                }
                return;
            }

            // Legacy docs are invisible to the indexed query; scan public docs once.
            Log.d(TAG, "index empty, fallback scan length=" + queryLength);
            getAllUsers().get().addOnCompleteListener(fallback -> {
                if (!fallback.isSuccessful()) {
                    logSearchFailure(queryLength, fallback.getException());
                    if (callback != null) {
                        callback.onFailure(fallback.getException());
                    }
                    return;
                }
                List<UserModel> results = toResults(fallback.getResult(), term, myUid);
                Log.d(TAG, "search success length=" + queryLength + " count=" + results.size()
                        + " source=fallback");
                if (callback != null) {
                    callback.onSuccess(results);
                }
            });
        });
    }

    private void logSearchFailure(int queryLength, Exception error) {
        String code = error instanceof FirebaseFirestoreException
                ? ((FirebaseFirestoreException) error).getCode().name() : "NONE";
        String type = error == null ? "null" : error.getClass().getSimpleName();
        String message = error == null ? "null" : error.getMessage();
        Log.e(TAG, "search failed length=" + queryLength + " type=" + type
                + " code=" + code + " message=" + message);
    }

    /**
     * Maps a snapshot to at most SEARCH_LIMIT users, excludes my own account, and
     * optionally applies a client-side prefix filter for the legacy fallback.
     */
    static List<UserModel> toResults(QuerySnapshot snapshot, String fallbackTerm, String myUid) {
        List<UserModel> results = new ArrayList<>();
        if (snapshot == null) {
            return results;
        }
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            UserModel user = document.toObject(UserModel.class);
            if (user == null || user.getUserId() == null) {
                continue;
            }
            if (myUid != null && Objects.equals(myUid, user.getUserId())) {
                continue;
            }
            if (fallbackTerm != null && !matchesSearchPrefix(user.getUsername(), fallbackTerm)) {
                continue;
            }
            results.add(user);
            if (results.size() >= SEARCH_LIMIT) {
                break;
            }
        }
        return results;
    }

    public void getUser(String userId, OnCompleteListener<DocumentSnapshot> callback) {
        getUserReference(userId).get().addOnCompleteListener(callback);
    }

    public void updateUser(String userId, UserModel user, OnCompleteListener<Void> callback) {
        if (user != null && user.getUsername() != null) {
            user.setUsernameLower(normalizeUsername(user.getUsername()));
        }
        getUserReference(userId).set(user).addOnCompleteListener(callback);
    }

    /** Coarse failure category used by the UI to show an actionable message. */
    public enum UpdateFailureKind {
        PERMISSION_DENIED, UNAUTHENTICATED, UNAVAILABLE, OTHER
    }

    /**
     * Legacy accounts have a public `phone` field that the current rules reject on
     * any further public-profile write. Pass the value read from the public document
     * so it can be moved to the owner-only subdocument in the same batch. New
     * accounts pass {@code null} and keep the simple update path.
     */
    public void updateUsername(String newUsername, String legacyPublicPhone,
                               OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref == null) {
            Log.e(TAG, "updateUsername: user not authenticated");
            if (callback != null) {
                callback.onComplete(Tasks.forException(
                        new IllegalStateException("Not signed in")));
            }
            return;
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("username", newUsername);
        updates.put("usernameLower", normalizeUsername(newUsername));

        WriteBatch batch = db.batch();
        boolean hasLegacyPhone = legacyPublicPhone != null && !legacyPublicPhone.trim().isEmpty();
        if (hasLegacyPhone) {
            Map<String, Object> privatePhone = new HashMap<>();
            privatePhone.put("phone", legacyPublicPhone);
            batch.set(ref.collection("private_data").document("phone"), privatePhone);
            updates.put("phone", FieldValue.delete());
        }
        batch.update(ref, updates);
        batch.commit().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                Log.e(TAG, "updateUsername failed: " + describeFailure(task.getException()),
                        task.getException());
            }
            if (callback != null) {
                callback.onComplete(task);
            }
        });
    }

    public void updateUsername(String newUsername, OnCompleteListener<Void> callback) {
        updateUsername(newUsername, null, callback);
    }

    /** Classifies Firestore write failures without depending on message text. */
    public static UpdateFailureKind classifyFailure(Exception exception) {
        if (!(exception instanceof FirebaseFirestoreException)) {
            return UpdateFailureKind.OTHER;
        }
        FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) exception).getCode();
        if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return UpdateFailureKind.PERMISSION_DENIED;
        }
        if (code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
            return UpdateFailureKind.UNAUTHENTICATED;
        }
        if (code == FirebaseFirestoreException.Code.UNAVAILABLE
                || code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED) {
            return UpdateFailureKind.UNAVAILABLE;
        }
        return UpdateFailureKind.OTHER;
    }

    /** Stable, loggable description including the Firestore error code when present. */
    public static String describeFailure(Exception exception) {
        if (exception == null) {
            return "unknown error";
        }
        if (exception instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException firestoreException = (FirebaseFirestoreException) exception;
            return firestoreException.getCode() + ": " + firestoreException.getMessage();
        }
        return exception.getClass().getSimpleName() + ": " + exception.getMessage();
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

    public void clearFcmToken(OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref != null) {
            ref.update("fcmToken", FieldValue.delete()).addOnCompleteListener(callback);
        }
    }

    /** Controls whether Cloud Functions include message text in push payloads. */
    public void updateNotifyPreview(boolean enabled, OnCompleteListener<Void> callback) {
        DocumentReference ref = getCurrentUserDetails();
        if (ref != null) {
            ref.update("notifyPreview", enabled).addOnCompleteListener(callback);
        }
    }

    /** Updates the user's last-seen timestamp (used for "online" status). */
    public void updateLastSeen(String userId, OnCompleteListener<Void> callback) {
        DocumentReference ref = getUserReference(userId);
        if (ref != null) {
            Task<Void> task = ref.update("lastSeenTimestamp", FieldValue.serverTimestamp());
            if (callback != null) {
                task.addOnCompleteListener(callback);
            }
        }
    }

    /** Formats a user's last-seen as "Online" (recent) or the shared 12-hour clock label. */
    public static String formatLastSeen(UserModel user) {
        if (user == null || user.getLastSeenTimestamp() == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        long lastSeen = user.getLastSeenTimestamp().toDate().getTime();
        if (now - lastSeen < 5 * 60 * 1000) {
            return "Online";
        }
        return TimeFormatUtils.formatTime(user.getLastSeenTimestamp());
    }

    public void createUser(String userId, String phone, String username, OnCompleteListener<Void> callback) {
        DocumentReference ref = getUserReference(userId);
        Map<String, Object> userData = new HashMap<>();
        userData.put("username", username);
        userData.put("usernameLower", normalizeUsername(username));
        userData.put("userId", userId);
        userData.put("createdTimestamp", FieldValue.serverTimestamp());
        userData.put("profilePic", "profilePics/default_profile_pic.png");
        ref.set(userData).addOnCompleteListener(callback);
        // Phone number is stored in an owner-only subcollection
        // (see users/{userId}/private_data/phone in app/firestore.rules).
        if (phone != null) {
            Map<String, Object> privateData = new HashMap<>();
            privateData.put("phone", phone);
            ref.collection("private_data").document("phone").set(privateData);
        }
    }

    /**
     * Fetches the calling user's own private data (phone). Per firestore.rules,
     * the users/{userId} document is readable by any authenticated user, while
     * private_data/phone is owner-only.
     */
    public void getOwnerPhone(String userId, OnCompleteListener<DocumentSnapshot> callback) {
        getUserReference(userId).collection("private_data").document("phone").get().addOnCompleteListener(callback);
    }

    /**
     * Reads another user's phone only through the exact private document path.
     * Firestore rules allow this single-document get only when the caller shares
     * a 1-to-1 chatroom with that user; list queries on private_data are denied.
     */
    public void getContactPhone(String currentUserId, String otherUserId,
                                OnCompleteListener<DocumentSnapshot> callback) {
        if (currentUserId == null || currentUserId.isEmpty()
                || otherUserId == null || otherUserId.isEmpty()) {
            callback.onComplete(Tasks.forException(
                    new IllegalArgumentException("Both user ids are required")));
            return;
        }
        getUserReference(otherUserId).collection("private_data").document("phone")
                .get().addOnCompleteListener(callback);
    }

    /**
     * Case-insensitive, trimmed search key. Locale.ROOT keeps normalization
     * deterministic across devices regardless of the user's locale.
     */
    static String normalizeUsername(String username) {
        return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * One-time backfill for users created before {@code usernameLower} existed.
     * Writes only {@code usernameLower}, and only when it is missing; it never
     * touches {@code username} or any other field. Safe to call on every app
     * start: once the field is present this is a read-only no-op.
     */
    public void backfillUsernameLowerIfNeeded(String userId) {
        if (userId == null) {
            return;
        }
        getUserReference(userId).get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null) {
                return;
            }
            DocumentSnapshot snapshot = task.getResult();
            if (!snapshot.exists() || snapshot.contains("usernameLower")) {
                return;
            }
            String username = snapshot.getString("username");
            if (username == null) {
                return;
            }

            Map<String, Object> update = new HashMap<>();
            update.put("usernameLower", normalizeUsername(username));
            getUserReference(userId).update(update)
                    .addOnSuccessListener(unused ->
                            Log.d(TAG, "Backfilled usernameLower for " + userId))
                    .addOnFailureListener(e ->
                            Log.w(TAG, "Backfill failed for " + userId, e));
        });
    }
}
