"use strict";

const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { logger } = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

const logic = require("./src/notificationLogic");

initializeApp();

const db = getFirestore();
const messaging = getMessaging();
const USERS = "users";

/** One-shot batched reads; no listeners and no query on message history. */
async function readUserPrefs(uids) {
  const unique = [...new Set((uids || []).map(logic.asString).filter(Boolean))];
  const prefs = {};

  for (const ids of logic.chunk(unique)) {
    const refs = ids.map((uid) => db.collection(USERS).doc(uid));
    const snapshots = await db.getAll(...refs);
    snapshots.forEach((snapshot, index) => {
      if (!snapshot.exists) {
        return;
      }
      const data = snapshot.data() || {};
      prefs[ids[index]] = {
        token: typeof data.fcmToken === "string" ? data.fcmToken : "",
        notifyPreview: data.notifyPreview !== false,
      };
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

    const prefs = await readUserPrefs(members);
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

    const prefs = await readUserPrefs(members);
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
