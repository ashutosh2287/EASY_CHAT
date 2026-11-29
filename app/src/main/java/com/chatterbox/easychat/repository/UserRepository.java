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
import com.chatterbox.easychat.model.PrivacySettings;
import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.utils.TimeFormatUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class UserRepository {

    private static final String TAG = "UserRepository";
    public static final int SEARCH_MIN_LENGTH = 3;
    public static final int SEARCH_LIMIT = 20;
    public static final int MAX_AVATAR_ALLOWED_UIDS = 200;
    private final FirebaseFirestore db;
    private final PresenceRepository presenceRepository = new PresenceRepository();
    private final PrivacySettingsRepository privacySettingsRepository = new PrivacySettingsRepository();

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
        final boolean discoverableOnly;

        SearchQuerySpec(String field, String lowerBound, String upperBound,
                        Query.Direction direction, int limit, boolean discoverableOnly) {
            this.field = field;
            this.lowerBound = lowerBound;
            this.upperBound = upperBound;
            this.direction = direction;
            this.limit = limit;
            this.discoverableOnly = discoverableOnly;
        }
    }

    static SearchQuerySpec buildSearchSpec(String rawUsername) {
        String term = normalizeSearchTerm(rawUsername);
        return new SearchQuerySpec("usernameLower", term, searchEndTerm(term),
                Query.Direction.ASCENDING, SEARCH_LIMIT, true);
    }

    /**
     * Case-insensitive prefix query restricted to discoverable users. Callers filter
     * out the signed-in user themselves. The composite index is in firestore.indexes.json.
     */
    public Query buildSearchQuery(String rawUsername) {
        SearchQuerySpec spec = buildSearchSpec(rawUsername);
        return getAllUsers()
                .whereEqualTo("usernameDiscoverable", spec.discoverableOnly)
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

    /** Pure prefix check retained for callers/tests; search itself uses the index. */
    static boolean matchesSearchPrefix(String username, String normalizedTerm) {
        return normalizeSearchTerm(username).startsWith(normalizedTerm);
    }

    /**
     * Case-insensitive prefix search over discoverable users only. There is no
     * full-scan fallback: rules deny an unbounded users list. Logs only query
     * length and result counts, never typed names or user data.
     */
    public void searchUsers(String rawUsername, SearchCallback callback) {
        int queryLength = rawUsername == null ? 0 : rawUsername.trim().length();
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
            List<UserModel> results = toResults(task.getResult(), null, myUid);
            Log.d(TAG, "search success length=" + queryLength + " count=" + results.size());
            if (callback != null) {
                callback.onSuccess(results);
            }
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
     * Maps a snapshot to at most SEARCH_LIMIT users and excludes my own account.
     * The optional prefix filter is retained for pure helper callers.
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

    /**
     * Writes the avatar path and its audience to owner-only docs. {@code audience}
     * is a PrivacySettings audience; for contacts-only, pass the allowed viewers
     * (at most MAX_AVATAR_ALLOWED_UIDS) so Storage can resolve the download URL.
     */
    public void updateProfilePic(String storagePath, String audience, List<String> allowedUids,
                                 OnCompleteListener<Void> callback) {
        String uid = getCurrentUserId();
        if (uid == null || storagePath == null || storagePath.isEmpty()) {
            if (callback != null) {
                callback.onComplete(Tasks.forException(
                        new IllegalArgumentException("User and avatar path are required")));
            }
            return;
        }

        Map<String, Object> photo = new HashMap<>();
        photo.put("storagePath", storagePath);
        photo.put("updatedAt", FieldValue.serverTimestamp());

        Map<String, Object> access = new HashMap<>();
        access.put("ownerUid", uid);
        access.put("audience", audience == null ? PrivacySettings.CONTACTS : audience);
        access.put("allowedUids", normalizeAvatarAllowedUids(allowedUids));
        access.put("updatedAt", FieldValue.serverTimestamp());

        DocumentReference userRef = getUserReference(uid);
        WriteBatch batch = db.batch();
        batch.set(userRef.collection("private_data").document("profilePhoto"), photo);
        batch.set(db.collection("avatarAccess").document(uid + ".jpg"), access);
        batch.commit().addOnCompleteListener(task -> {
            if (callback != null) {
                callback.onComplete(task);
            }
        });
    }

    /** Kept for existing callers; defaults to contacts-only with no allowed viewers. */
    public void updateProfilePic(String storagePath, OnCompleteListener<Void> callback) {
        updateProfilePic(storagePath, PrivacySettings.CONTACTS, Collections.emptyList(), callback);
    }

    /** Dedupes and caps the allowed viewer list to the rules' 200-uid bound. */
    static List<String> normalizeAvatarAllowedUids(List<String> uids) {
        List<String> result = new ArrayList<>();
        if (uids == null) {
            return result;
        }
        for (String uid : uids) {
            if (uid == null || uid.isEmpty() || result.contains(uid)) {
                continue;
            }
            result.add(uid);
            if (result.size() >= MAX_AVATAR_ALLOWED_UIDS) {
                break;
            }
        }
        return result;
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
        updatePrivacyFlag(true, enabled, callback);
    }

    /** Controls whether the sender fetches link metadata before sending a message. */
    public void updateGenerateLinkPreviews(boolean enabled, OnCompleteListener<Void> callback) {
        updatePrivacyFlag(false, enabled, callback);
    }

    /** Rules require a complete, valid settings document for every write. */
    private void updatePrivacyFlag(boolean notify, boolean enabled, OnCompleteListener<Void> callback) {
        privacySettingsRepository.getMine().addOnCompleteListener(task -> {
            PrivacySettings settings = task.isSuccessful() && task.getResult() != null
                    ? task.getResult() : PrivacySettings.defaults();
            if (notify) {
                settings.setNotifyPreview(enabled);
            } else {
                settings.setLinkPreviews(enabled);
            }
            Task<Void> save = privacySettingsRepository.saveMine(settings);
            if (callback != null) {
                save.addOnCompleteListener(callback);
            }
        });
    }

    /** Updates the owner-only last-seen doc, never the public user document. */
    public void updateLastSeen(String userId, OnCompleteListener<Void> callback) {
        Task<Void> task = presenceRepository.updateLastSeen(userId);
        if (callback != null) {
            task.addOnCompleteListener(callback);
        }
    }

    /** Formats a last-seen as "Online" (recent) or the shared 12-hour clock label. */
    public static String formatLastSeen(Timestamp ts) {
        if (ts == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        long lastSeen = ts.toDate().getTime();
        if (now - lastSeen < 5 * 60 * 1000) {
            return "Online";
        }
        return TimeFormatUtils.formatTime(ts);
    }

    /** Legacy model reads keep working; new writes go to private_data/presence. */
    public static String formatLastSeen(UserModel user) {
        return user == null ? null : formatLastSeen(user.getLastSeenTimestamp());
    }

    public void createUser(String userId, String phone, String username, OnCompleteListener<Void> callback) {
        DocumentReference ref = getUserReference(userId);
        Map<String, Object> userData = new HashMap<>();
        userData.put("username", username);
        userData.put("usernameLower", normalizeUsername(username));
        userData.put("userId", userId);
        userData.put("createdTimestamp", FieldValue.serverTimestamp());
        userData.put("usernameDiscoverable", true);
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
