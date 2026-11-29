"use strict";

const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");

const logic = require("./src/notificationLogic");
const deletion = require("./src/deleteAccountLogic");

initializeApp();

const db = getFirestore();
const messaging = getMessaging();
const USERS = "users";

/** One-shot batched reads; no listeners and no query on message history. */
async function readUserPrefs(uids, senderId) {
  const unique = [...new Set((uids || []).map(logic.asString).filter(Boolean))];
  const sender = logic.asString(senderId);
  const prefs = {};

  for (const ids of logic.chunk(unique)) {
    const refs = ids.map((uid) => db.collection(USERS).doc(uid));
    const blockRefs = sender
      ? ids.map((uid) => db.collection(USERS).doc(uid).collection("blocked").doc(sender))
      : [];
    const snapshots = await db.getAll(...refs, ...blockRefs);
    snapshots.slice(0, ids.length).forEach((snapshot, index) => {
      if (!snapshot.exists) {
        return;
      }
      const data = snapshot.data() || {};
      prefs[ids[index]] = {
        token: typeof data.fcmToken === "string" ? data.fcmToken : "",
        notifyPreview: data.notifyPreview !== false,
        blocksSender: sender ? snapshots[ids.length + index].exists : false,
      };
    });
  }

  // Legacy public notifyPreview is only a fallback; the settings doc is authoritative.
  for (const ids of logic.chunk(unique, 100)) {
    const privacyRefs = ids.map((uid) =>
      db.collection(USERS).doc(uid).collection("settings").doc("privacy"));
    const privacySnapshots = await db.getAll(...privacyRefs);
    privacySnapshots.forEach((snapshot, index) => {
      if (!prefs[ids[index]]) {
        return;
      }
      prefs[ids[index]].notifyPreview = logic.notifyPreviewFromPrivacy(
        snapshot.exists ? snapshot.data() : null);
    });
  }

  return prefs;
}

/** Admin SDK bypasses rules; still compare-and-clear so a newer token survives. */
async function clearStaleToken(uid, token) {
  const ref = db.collection(USERS).doc(uid);
  await db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(ref);
    if (!snapshot.exists || snapshot.get("fcmToken") !== token) {
      return;
    }
    transaction.update(ref, { fcmToken: FieldValue.delete() });
  });
}

async function deliver(recipients, basePayload) {
  const entries = recipients.map((recipient) => ({
    recipient,
    message: logic.buildMessages([recipient], basePayload)[0],
  }));

  for (const batch of logic.chunk(entries)) {
    const response = await messaging.sendEach(batch.map((entry) => entry.message));
    for (let index = 0; index < response.responses.length; index += 1) {
      const result = response.responses[index];
      if (result.success) {
        continue;
      }
      const { recipient } = batch[index];
      if (logic.isInvalidTokenError(result.error)) {
        try {
          await clearStaleToken(recipient.uid, recipient.token);
          logger.warn("Cleared stale FCM token", { uid: recipient.uid });
        } catch (error) {
          logger.warn("Could not clear stale FCM token", {
            uid: recipient.uid,
            error: String(error),
          });
        }
      } else {
        logger.warn("FCM send failed", {
          uid: recipient.uid,
          code: result.error && result.error.code,
        });
      }
    }
  }
}

function isSystemMessage(message) {
  return message.type === "system" || Boolean(message.systemEvent);
}

exports.onChatMessageCreated = onDocumentCreated(
  "chatrooms/{chatroomId}/chats/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    if (isSystemMessage(message)) {
      return;
    }

    const chatroomId = event.params.chatroomId;
    const roomSnapshot = await db.doc(`chatrooms/${chatroomId}`).get();
    if (!roomSnapshot.exists) {
      logger.warn("Chatroom not found for message", { chatroomId });
      return;
    }

    const room = roomSnapshot.data() || {};
    const members = Array.isArray(room.userIds) ? room.userIds : [];
    const senderId = logic.asString(message.senderId);
    const names = room.otherUserNames && typeof room.otherUserNames === "object"
      ? room.otherUserNames
      : {};
    const senderName = logic.asString(names[senderId]) || senderId;

    const prefs = await readUserPrefs(members, senderId);
    const recipients = logic.buildRecipients({
      type: "chat",
      senderId,
      members,
      userPrefs: prefs,
      chatMeta: { type: "chat", chatroomId, system: false },
    });
    if (recipients.length === 0) {
      return;
    }

    const payload = logic.buildPayload({
      type: "chat",
      senderId,
      senderName,
      chatroomId,
      text: message.message,
      messageId: snapshot.id,
      messageType: message.type || "text",
    });
    await deliver(recipients, payload);
  }
);

exports.onGroupMessageCreated = onDocumentCreated(
  "groups/{groupId}/messages/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    if (isSystemMessage(message)) {
      return;
    }

    const groupId = event.params.groupId;
    const groupSnapshot = await db.doc(`groups/${groupId}`).get();
    if (!groupSnapshot.exists) {
      logger.warn("Group not found for message", { groupId });
      return;
    }

    const group = groupSnapshot.data() || {};
    const members = Array.isArray(group.members) ? group.members : [];
    const senderId = logic.asString(message.senderId);
    const senderName = logic.asString(message.senderName) || senderId;

    const prefs = await readUserPrefs(members, senderId);
    const recipients = logic.buildRecipients({
      type: "group",
      senderId,
      members,
      userPrefs: prefs,
      chatMeta: { type: "group", groupId, system: false },
    });
    if (recipients.length === 0) {
      return;
    }

    const payload = logic.buildPayload({
      type: "group",
      senderId,
      senderName,
      groupId,
      groupName: group.name,
      text: message.text,
      messageId: snapshot.id,
      messageType: message.type || "text",
    });
    await deliver(recipients, payload);
  }
);

// ---------------------------------------------------------------------------
// Account deletion (Admin SDK only; client rules are deliberately unchanged).
// ---------------------------------------------------------------------------

function deleteWrite(writes, ref) {
  writes.push({ ref, type: "delete" });
}

function updateWrite(writes, ref, data) {
  if (data && Object.keys(data).length > 0) {
    writes.push({ ref, type: "update", data });
  }
}

function patchWrite(writes, ref, patch) {
  const data = { ...patch.set };
  for (const key of patch.delete) {
    data[key] = FieldValue.delete();
  }
  updateWrite(writes, ref, data);
}

async function addSubcollectionDeletes(writes, parentRef, collectionName) {
  const snapshot = await parentRef.collection(collectionName).get();
  for (const doc of snapshot.docs) {
    deleteWrite(writes, doc.ref);
  }
}

async function commitWrites(writes) {
  for (const group of logic.chunk(writes)) {
    const batch = db.batch();
    for (const write of group) {
      if (write.type === "delete") {
        batch.delete(write.ref);
      } else {
        batch.update(write.ref, write.data);
      }
    }
    await batch.commit();
  }
}

async function collectAccountDeletes(writes, uid) {
  const userRef = db.collection(USERS).doc(uid);
  await addSubcollectionDeletes(writes, userRef, "private_data");
  await addSubcollectionDeletes(writes, userRef, "blocked");
  await addSubcollectionDeletes(writes, userRef, "chatPrefs");
  deleteWrite(writes, userRef);

  const ownedStatuses = await db.collection("statuses").doc(uid)
    .collection("items").get();
  for (const status of ownedStatuses.docs) {
    await addSubcollectionDeletes(writes, status.ref, "views");
    deleteWrite(writes, status.ref);
  }

  const statusViews = await db.collectionGroup("views")
    .where("viewerId", "==", uid).get();
  for (const view of statusViews.docs) {
    deleteWrite(writes, view.ref);
  }

  const blockEntries = await db.collectionGroup("blocked")
    .where("blockedUid", "==", uid).get();
  for (const block of blockEntries.docs) {
    deleteWrite(writes, block.ref);
  }

  for (const field of ["reporterId", "reportedUserId"]) {
    const reports = await db.collection("reports").where(field, "==", uid).get();
    for (const report of reports.docs) {
      deleteWrite(writes, report.ref);
    }
  }
}

async function collectConversationUpdates(writes, uid) {
  const rooms = await db.collection("chatrooms").where("userIds", "array-contains", uid).get();
  for (const room of rooms.docs) {
    updateWrite(writes, room.ref, deletion.cleanUidMaps(room.data(), uid));
    const messages = await room.ref.collection("chats").where("senderId", "==", uid).get();
    for (const message of messages.docs) {
      patchWrite(writes, message.ref, deletion.anonymizeChatMessage(message.data()));
    }
  }

  const groups = await db.collection("groups").where("members", "array-contains", uid).get();
  for (const group of groups.docs) {
    updateWrite(writes, group.ref, deletion.removeGroupMembership(group.data(), uid));
    const messages = await group.ref.collection("messages").where("senderId", "==", uid).get();
    for (const message of messages.docs) {
      patchWrite(writes, message.ref, deletion.anonymizeGroupMessage(message.data()));
    }
  }
}

async function deleteProfilePhoto(uid) {
  try {
    await getStorage().bucket().file(`profilePics/${uid}.jpg`)
      .delete({ ignoreNotFound: true });
  } catch (error) {
    logger.warn("Could not delete profile photo during account deletion", {
      uid,
      error: String(error),
    });
  }
}

async function deleteAccountData(uid) {
  const writes = [];
  await collectAccountDeletes(writes, uid);
  await collectConversationUpdates(writes, uid);
  await commitWrites(writes);
  await deleteProfilePhoto(uid);
}

exports.deleteAccount = onCall(
  { timeoutSeconds: 300 },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError("unauthenticated", "Sign in again to delete your account.");
    }
    const uid = request.auth.uid;
    const authToken = request.auth.token || {};
    if (!deletion.isRecentAuth(authToken.auth_time, Date.now())) {
      throw new HttpsError("permission-denied",
        "Sign in again recently before deleting your account.");
    }

    try {
      await deleteAccountData(uid);
      await getAuth().deleteUser(uid);
      logger.info("Deleted account", { uid });
      return { deleted: true };
    } catch (error) {
      logger.error("Account deletion failed", { uid, error: String(error) });
      throw new HttpsError("internal", "Could not delete the account. Please try again.");
    }
  }
);
