"use strict";

const { onDocumentCreated, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");

const logic = require("./src/notificationLogic");
const deletion = require("./src/deleteAccountLogic");
const avatar = require("./src/avatarAccessLogic");
const expiry = require("./src/statusExpiryLogic");
const disappearing = require("./src/disappearingMessagesLogic");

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
// avatarAccess.allowedUids sync (Admin SDK; Firestore rules stay owner-only).
// ---------------------------------------------------------------------------

const avatarRef = (ownerUid) => db.doc(`avatarAccess/${ownerUid}.jpg`);
const blockRef = (ownerUid, blockedUid) =>
  db.doc(`users/${ownerUid}/blocked/${blockedUid}`);

async function applyAvatarContactUpdates(updates) {
  const valid = updates.filter((update) =>
    avatar.validUid(update.ownerUid)
    && avatar.validUid(update.otherUid)
    && update.ownerUid !== update.otherUid
    && (update.action === "add" || update.action === "remove"));

  for (const update of valid) {
    await db.runTransaction(async (transaction) => {
      const ref = avatarRef(update.ownerUid);
      const snapshot = await transaction.get(ref);
      if (!snapshot.exists) {
        return;
      }
      const access = snapshot.data();
      if (!avatar.isContactsAccess(access)) {
        return;
      }

      const before = avatar.normalizeAllowed(update.ownerUid, access.allowedUids);
      let after = before;
      if (update.action === "add") {
        if ((await transaction.get(blockRef(update.ownerUid, update.otherUid))).exists) {
          return;
        }
        after = avatar.addAllowed(update.ownerUid, before, update.otherUid);
      } else {
        after = avatar.removeAllowed(update.ownerUid, before, update.otherUid);
      }

      if (avatar.changed(before, after)) {
        transaction.update(ref, {
          allowedUids: after,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });
  }
}

async function hasSharedChatroom(a, b) {
  if (!avatar.validUid(a) || !avatar.validUid(b) || a === b) {
    return false;
  }
  const sorted = [a, b].sort();
  const snapshots = await db.getAll(
    db.doc(`chatrooms/${sorted[0]}_${sorted[1]}`),
    db.doc(`chatrooms/${sorted[1]}_${sorted[0]}`));
  return snapshots.some((snapshot) =>
    snapshot.exists && avatar.roomHasUsers(snapshot.data(), a, b));
}

function roomContactUpdates(snapshot, action) {
  const room = snapshot && snapshot.data ? snapshot.data() : null;
  return avatar.accessPairs(room).map((pair) => ({ ...pair, action }));
}

exports.onChatroomCreatedForAvatarAccess = onDocumentCreated(
  "chatrooms/{chatroomId}",
  async (event) => applyAvatarContactUpdates(roomContactUpdates(event.data, "add"))
);

exports.onChatroomDeletedForAvatarAccess = onDocumentDeleted(
  "chatrooms/{chatroomId}",
  async (event) => applyAvatarContactUpdates(roomContactUpdates(event.data, "remove"))
);

exports.onBlockCreatedForAvatarAccess = onDocumentCreated(
  "users/{ownerId}/blocked/{blockedUid}",
  async (event) => applyAvatarContactUpdates(
    avatar.blockPairs(event.params.ownerId, event.params.blockedUid)
      .map((pair) => ({ ...pair, action: "remove" })))
);

exports.onBlockDeletedForAvatarAccess = onDocumentDeleted(
  "users/{ownerId}/blocked/{blockedUid}",
  async (event) => {
    const { ownerId, blockedUid } = event.params;
    if (!(await hasSharedChatroom(ownerId, blockedUid))) {
      return;
    }
    await applyAvatarContactUpdates(
      avatar.blockPairs(ownerId, blockedUid).map((pair) => ({ ...pair, action: "add" })));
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

async function deleteStatusMedia(uid) {
  try {
    const [files] = await getStorage().bucket().getFiles({
      prefix: `statusMedia/${uid}/`,
    });
    for (const file of files) {
      try {
        await file.delete({ ignoreNotFound: true });
      } catch (error) {
        logger.warn("Could not delete expired status media file", {
          uid, file: file.name, error: String(error),
        });
      }
    }
  } catch (error) {
    logger.warn("Could not list status media files during account deletion", {
      uid, error: String(error),
    });
  }
}

async function deleteAccountData(uid) {
  const writes = [];
  await collectAccountDeletes(writes, uid);
  await collectConversationUpdates(writes, uid);
  await commitWrites(writes);
  await deleteProfilePhoto(uid);
  await deleteStatusMedia(uid);
  await deletion.deleteStarredCollection(db, uid);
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

// ---------------------------------------------------------------------------
// Delete message Storage files when a message document is deleted.
// Handles disappearing messages cleanup and manual deletions.
// ---------------------------------------------------------------------------

async function deleteMessageStorageFiles(messageData) {
  const filesToDelete = [];
  
  // Image files
  if (messageData.storagePath) {
    filesToDelete.push(messageData.storagePath);
  }
  if (messageData.thumbPath) {
    filesToDelete.push(messageData.thumbPath);
  }
  
  // Voice files
  if (messageData.storagePath && messageData.type === "voice") {
    filesToDelete.push(messageData.storagePath);
  }
  
  if (filesToDelete.length > 0) {
    await disappearing.deleteStorageFiles(filesToDelete);
  }
}

exports.onChatMessageDeleted = onDocumentDeleted(
  "chatrooms/{chatroomId}/chats/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    await deleteMessageStorageFiles(message);
  }
);

exports.onGroupMessageDeleted = onDocumentDeleted(
  "groups/{groupId}/messages/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    await deleteMessageStorageFiles(message);
  }
);

// ---------------------------------------------------------------------------
// System message helper for disappearing messages setting changes.
// ---------------------------------------------------------------------------

function sendDisappearSettingSystemMessage(chatType, chatId, actorId, actorName, disappearAfterSec) {
  const text = disappearAfterSec === 0
    ? `${actorName} turned off disappearing messages`
    : `${actorName} turned on disappearing messages (${DisappearDurations.toDisplayString(disappearAfterSec)})`;
  
  const messageData = {
    senderId: "system",
    senderName: "System",
    timestamp: FieldValue.serverTimestamp(),
    type: "system",
    systemEvent: "disappearSettingChanged",
    targetUserId: "", // Not targeting a specific user
    disappearSetting: {
      disappearAfterSec,
      changedBy: { id: actorId, name: actorName }
    }
  };
  
  if (chatType === "chatroom") {
    return db.collection("chatrooms").doc(chatId).collection("chats").add(messageData);
  } else {
    return db.collection("groups").doc(chatId).collection("messages").add(messageData);
  }
}

// ---------------------------------------------------------------------------
// Disappearing messages: set expireAt on message creation.
// Runs on message creation in chatrooms and groups with disappearAfterSec > 0.
// ---------------------------------------------------------------------------

async function setExpireAtForMessage(messageRef, disappearAfterSec) {
  if (!disappearAfterSec || disappearAfterSec <= 0) {
    return;
  }
  try {
    const expireAt = new Date(FieldValue.serverTimestamp().toMillis() + disappearAfterSec * 1000);
    // Note: FieldValue.serverTimestamp() can't be used in arithmetic directly.
    // We'll use a timestamp from the server. Since we can't get the exact server time
    // from the trigger, we'll use the current time as an approximation.
    // For exact timing, we'd need to use a transaction or a separate approach.
    // For now, we'll set expireAt to a timestamp calculated from the current time.
    // This is an approximation; the exact time will be within milliseconds of the server time.
    const now = Date.now();
    const expireAtMs = now + disappearAfterSec * 1000;
    await messageRef.update({ expireAt: new Date(expireAtMs) });
    logger.info("Set expireAt for disappearing message", {
      messageId: messageRef.id,
      disappearAfterSec,
      expireAtMs
    });
  } catch (error) {
    logger.error("Failed to set expireAt", { error: String(error) });
  }
}

exports.onChatMessageCreatedDisappearing = onDocumentCreated(
  "chatrooms/{chatroomId}/chats/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    if (message.type === "system" || message.systemEvent) {
      return;
    }

    const chatroomId = event.params.chatroomId;
    const messageId = event.params.messageId;
    const messageRef = snapshot.ref;

    const roomSnapshot = await db.doc(`chatrooms/${chatroomId}`).get();
    if (!roomSnapshot.exists) {
      return;
    }
    const room = roomSnapshot.data() || {};
    const disappearAfterSec = room.disappearAfterSec || 0;
    if (disappearAfterSec <= 0) {
      return;
    }

    // Check if expireAt is already set
    if (message.expireAt) {
      return;
    }

    // Use a transaction to set expireAt
    await db.runTransaction(async (transaction) => {
      const msgSnap = await transaction.get(messageRef);
      if (!msgSnap.exists || msgSnap.data().expireAt) {
        return;
      }
      const expireAtMs = Date.now() + disappearAfterSec * 1000;
      transaction.update(messageRef, { expireAt: new Date(expireAtMs) });
    });
  }
);

exports.onGroupMessageCreatedDisappearing = onDocumentCreated(
  "groups/{groupId}/messages/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const message = snapshot.data() || {};
    if (message.type === "system" || message.systemEvent) {
      return;
    }

    const groupId = event.params.groupId;
    const messageId = event.params.messageId;
    const messageRef = snapshot.ref;

    const groupSnapshot = await db.doc(`groups/${groupId}`).get();
    if (!groupSnapshot.exists) {
      return;
    }
    const group = groupSnapshot.data() || {};
    const disappearAfterSec = group.disappearAfterSec || 0;
    if (disappearAfterSec <= 0) {
      return;
    }

    // Check if expireAt is already set
    if (message.expireAt) {
      return;
    }

    // Use a transaction to set expireAt
    await db.runTransaction(async (transaction) => {
      const msgSnap = await transaction.get(messageRef);
      if (!msgSnap.exists || msgSnap.data().expireAt) {
        return;
      }
      const expireAtMs = Date.now() + disappearAfterSec * 1000;
      transaction.update(messageRef, { expireAt: new Date(expireAtMs) });
    });
  }
);

// ---------------------------------------------------------------------------
// Status expiry cleanup: runs every 6 hours.
// Deletes status docs with expiresAt < now, their Storage files, and views.
// ---------------------------------------------------------------------------

async function deleteStorageFiles(filePaths) {
  const bucket = getStorage().bucket();
  for (const path of filePaths) {
    try {
      await bucket.file(path).delete({ ignoreNotFound: true });
    } catch (error) {
      logger.warn("Could not delete expired status file", { path, error: String(error) });
    }
  }
}

async function deleteViewsSubcollections(statusRefs) {
  const writes = [];
  for (const ref of statusRefs) {
    const snapshot = await ref.collection("views").get();
    for (const view of snapshot.docs) {
      writes.push({ ref: view.ref, type: "delete" });
    }
  }
  for (const group of expiry.chunk(writes)) {
    const batch = db.batch();
    for (const write of group) {
      batch.delete(write.ref);
    }
    await batch.commit();
  }
}

async function deleteStatusDocs(statusRefs) {
  for (const group of expiry.chunk(statusRefs)) {
    const batch = db.batch();
    for (const ref of group) {
      batch.delete(ref);
    }
    await batch.commit();
  }
}

exports.cleanupExpiredStatuses = onSchedule(
  { schedule: "0 */6 * * *", timezone: "UTC" },
  async () => {
    const now = Date.now();
    logger.info("Starting status expiry cleanup", { now });

    // collectionGroup query across all statuses/{ownerId}/items collections.
    // Requires a composite index on `expiresAt` in the `items` collection group.
    const snapshot = await db.collectionGroup("items")
      .where("expiresAt", "<", new Date(now))
      .get();

    const expired = [];
    for (const doc of snapshot.docs) {
      if (expiry.isExpired(doc.data(), now)) {
        expired.push(doc);
      }
    }

    if (expired.length === 0) {
      logger.info("No expired statuses found", { now });
      return { deleted: 0 };
    }

    const plan = expiry.buildDeletePlan(expired);

    // Delete views subcollections first, then docs, then storage files.
    await deleteViewsSubcollections(plan.docs);
    await deleteStatusDocs(plan.docs);
    await deleteStorageFiles(plan.files);

    logger.info("Status expiry cleanup complete", {
      deleted: expired.length,
      files: plan.files.length,
    });
    return { deleted: expired.length, files: plan.files.length };
  }
);

