"use strict";

const DELETED_USER_ID = "deleted_user";
const DELETED_LABEL = "Deleted account";
const DELETED_TEXT = "Account deleted";
const RECENT_LOGIN_MS = 5 * 60 * 1000;

function isRecentAuth(authTimeSeconds, nowMs = Date.now()) {
  const authTime = Number(authTimeSeconds);
  if (!Number.isFinite(authTime) || authTime <= 0) return false;
  const age = nowMs - authTime * 1000;
  return age >= -60 * 1000 && age <= RECENT_LOGIN_MS;
}

function asArray(value) {
  return Array.isArray(value) ? value : [];
}

const TOMBSTONE_CONTENT_KEYS = ["message", "text", "caption", "storagePath", "thumbPath",
  "width", "height", "replyTo", "forwarded", "editedAt", "reactions", "linkPreview", "durationMs"];

function anonymizeChatMessage(data) {
  if (data && data.type === "deleted") {
    return {
      set: {
        senderId: DELETED_USER_ID,
        type: "deleted",
        deletedBy: DELETED_USER_ID,
        deletedAccount: true,
      },
      delete: TOMBSTONE_CONTENT_KEYS,
    };
  }
  return {
    set: {
      senderId: DELETED_USER_ID,
      type: "text",
      message: DELETED_TEXT,
      deletedAccount: true,
    },
    delete: ["editedAt", "storagePath", "thumbPath", "width", "height", "caption"],
  };
}

function anonymizeGroupMessage(data) {
  if (data && data.type === "deleted") {
    return {
      set: {
        senderId: DELETED_USER_ID,
        senderName: DELETED_LABEL,
        type: "deleted",
        deletedBy: DELETED_USER_ID,
        deletedAccount: true,
      },
      delete: TOMBSTONE_CONTENT_KEYS,
    };
  }
  return {
    set: {
      senderId: DELETED_USER_ID,
      senderName: DELETED_LABEL,
      type: "text",
      text: DELETED_TEXT,
      deletedAccount: true,
    },
    delete: ["systemEvent", "targetUserId", "storagePath", "thumbPath",
      "width", "height", "caption"],
  };
}

function cleanUidMaps(data, uid) {
  const updates = {};
  const keys = ["unreadCounts", "lastRead", "typing", "clearedAt", "otherUserNames",
    "otherUserProfilePics"];
  for (const key of keys) {
    const value = data && data[key];
    if (value && typeof value === "object" && !Array.isArray(value)
        && Object.prototype.hasOwnProperty.call(value, uid)) {
      const copy = { ...value };
      delete copy[uid];
      updates[key] = copy;
    }
  }
  if (data && data.lastMessageSenderId === uid) {
    updates.lastMessage = DELETED_TEXT;
    updates.lastMessageSenderId = DELETED_USER_ID;
    updates.lastMessageSenderName = DELETED_LABEL;
  }
  return updates;
}

function removeGroupMembership(data, uid) {
  const members = asArray(data && data.members).filter((member) => member !== uid);
  const admins = asArray(data && data.admins).filter((admin) => admin !== uid);
  if (admins.length === 0 && members.length > 0) {
    admins.push(members[0]);
  }
  return {
    members,
    admins,
    ...cleanUidMaps(data, uid),
  };
}

/** Deletes the user's starred messages collection in batches. */
async function deleteStarredCollection(db, uid) {
  const collRef = db.collection("users").doc(uid).collection("starred");
  const snapshots = await collRef.get();
  if (snapshots.empty) {
    return;
  }
  const batch = db.batch();
  let count = 0;
  for (const doc of snapshots.docs) {
    batch.delete(doc.ref);
    count++;
    if (count === 500) {
      await batch.commit();
      count = 0;
    }
  }
  if (count > 0) {
    await batch.commit();
  }
}

module.exports = {
  DELETED_USER_ID,
  DELETED_LABEL,
  DELETED_TEXT,
  RECENT_LOGIN_MS,
  isRecentAuth,
  anonymizeChatMessage,
  anonymizeGroupMessage,
  cleanUidMaps,
  removeGroupMembership,
  deleteStarredCollection,
};
