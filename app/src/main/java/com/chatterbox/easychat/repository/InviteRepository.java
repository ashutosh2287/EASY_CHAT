package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.UserModel;
import com.chatterbox.easychat.utils.InviteLink;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/** Owner-only invite capability plus strict code-to-user lookup. */
public class InviteRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final AuthRepository authRepository = new AuthRepository();

    public Task<String> myCode() {
        String uid = currentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return pointer(uid).get().continueWithTask(task -> {
            if (!task.isSuccessful()) {
                return Tasks.forException(task.getException());
            }
            DocumentSnapshot snapshot = task.getResult();
            String code = snapshot == null ? null : snapshot.getString("code");
            if (InviteLink.isValidCode(code)) {
                return Tasks.forResult(code);
            }
            return create(uid, null);
        });
    }

    /** Rotating a code deletes the old capability in the same batch. */
    public Task<String> resetMyCode() {
        String uid = currentUid();
        if (uid == null) {
            return Tasks.forException(new IllegalStateException("Not signed in"));
        }
        return pointer(uid).get().continueWithTask(task -> {
            if (!task.isSuccessful()) {
                return Tasks.forException(task.getException());
            }
            DocumentSnapshot snapshot = task.getResult();
            String oldCode = snapshot == null ? null : snapshot.getString("code");
            return create(uid, oldCode);
        });
    }

    /** Resolves a full link or bare code with two exact gets, never a list query. */
    public Task<UserModel> resolve(String raw) {
        InviteLink.Parsed parsed = InviteLink.parse(raw);
        if (parsed == null) {
            return Tasks.forException(invalidInvite());
        }
        return db.collection("invites").document(parsed.code).get().continueWithTask(task -> {
            if (!task.isSuccessful()) {
                return Tasks.forException(task.getException());
            }
            DocumentSnapshot invite = task.getResult();
            if (invite == null || !invite.exists()) {
                return Tasks.forException(invalidInvite());
            }
            String owner = invite.getString("ownerUid");
            if (!InviteLink.isValidUid(owner)
                    || (parsed.uid != null && !parsed.uid.equals(owner))) {
                return Tasks.forException(invalidInvite());
            }
            return db.collection("users").document(owner).get().continueWith(userTask -> {
                if (!userTask.isSuccessful()) {
                    throw userTask.getException();
                }
                DocumentSnapshot userDoc = userTask.getResult();
                if (userDoc == null || !userDoc.exists()) {
                    throw invalidInvite();
                }
                UserModel model = userDoc.toObject(UserModel.class);
                if (model == null || !owner.equals(model.getUserId())) {
                    throw invalidInvite();
                }
                return model;
            });
        });
    }

    private Task<String> create(String uid, String oldCode) {
        String code = InviteLink.generateCode();
        WriteBatch batch = db.batch();
        if (InviteLink.isValidCode(oldCode)) {
            batch.delete(db.collection("invites").document(oldCode));
        }
        batch.set(pointer(uid), pointerData(code));
        batch.set(db.collection("invites").document(code), inviteData(uid));
        return batch.commit().continueWith(task -> {
            if (!task.isSuccessful()) {
                throw task.getException();
            }
            return code;
        });
    }

    private DocumentReference pointer(String uid) {
        return db.collection("users").document(uid).collection("private_data").document("invite");
    }

    private static Map<String, Object> pointerData(String code) {
        Map<String, Object> data = new HashMap<>();
        data.put("code", code);
        data.put("updatedAt", FieldValue.serverTimestamp());
        return data;
    }

    private static Map<String, Object> inviteData(String uid) {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", uid);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }

    private static IllegalArgumentException invalidInvite() {
        return new IllegalArgumentException("Invalid invite");
    }

    private String currentUid() {
        return authRepository.currentUserId();
    }
}
