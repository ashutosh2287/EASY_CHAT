"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const logic = require("../src/deleteAccountLogic");

test("recent auth gate rejects stale, missing and future times", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isRecentAuth(now / 1000 - 60, now), true);
  assert.equal(logic.isRecentAuth(now / 1000 - 6 * 60, now), false);
  assert.equal(logic.isRecentAuth(undefined, now), false);
  assert.equal(logic.isRecentAuth(now / 1000 + 120, now), false);
});

test("chat messages lose content and image fields", () => {
  const result = logic.anonymizeChatMessage({
    type: "image", message: "private", storagePath: "chatMedia/a/m.jpg",
    caption: "private caption", editedAt: new Date(),
  });
  assert.deepEqual(result.set, {
    senderId: logic.DELETED_USER_ID,
    type: "text",
    message: logic.DELETED_TEXT,
    deletedAccount: true,
  });
  assert.deepEqual(result.delete,
    ["editedAt", "storagePath", "thumbPath", "width", "height", "caption"]);
});

test("group messages lose sender name and system payload", () => {
  const result = logic.anonymizeGroupMessage({
    type: "image", text: "private", senderName: "Alice", targetUserId: "bob",
    systemEvent: "added", caption: "private caption",
  });
  assert.equal(result.set.senderName, logic.DELETED_LABEL);
  assert.equal(result.set.text, logic.DELETED_TEXT);
  assert.ok(result.delete.includes("targetUserId"));
});

test("deletion keeps tombstones deleted instead of restoring text", () => {
  const chat = logic.anonymizeChatMessage({
    type: "deleted", deletedBy: "alice", message: "stale",
  });
  assert.equal(chat.set.type, "deleted");
  assert.equal(chat.set.deletedBy, logic.DELETED_USER_ID);
  assert.equal(chat.set.message, undefined);
  assert.ok(chat.delete.includes("message"));

  const group = logic.anonymizeGroupMessage({
    type: "deleted", deletedBy: "alice", text: "stale",
  });
  assert.equal(group.set.type, "deleted");
  assert.equal(group.set.deletedBy, logic.DELETED_USER_ID);
  assert.equal(group.set.text, undefined);
  assert.ok(group.delete.includes("text"));
});

test("uid-keyed chatroom maps are removed without dropping other users", () => {
  const result = logic.cleanUidMaps({
    unreadCounts: { alice: 2, bob: 4 },
    lastRead: { alice: new Date(), bob: new Date() },
    clearedAt: { alice: new Date(), bob: new Date() },
    lastMessageSenderId: "alice",
  }, "alice");
  assert.deepEqual(result.unreadCounts, { bob: 4 });
  assert.deepEqual(Object.keys(result.lastRead), ["bob"]);
  assert.deepEqual(Object.keys(result.clearedAt), ["bob"]);
  assert.equal(result.lastMessage, logic.DELETED_TEXT);
  assert.equal(result.lastMessageSenderId, logic.DELETED_USER_ID);
});

test("group membership removal promotes another admin", () => {
  const result = logic.removeGroupMembership({
    members: ["alice", "bob", "carol"],
    admins: ["alice"],
    lastRead: { alice: new Date(), bob: new Date() },
  }, "alice");
  assert.deepEqual(result.members, ["bob", "carol"]);
  assert.deepEqual(result.admins, ["bob"]);
  assert.deepEqual(Object.keys(result.lastRead), ["bob"]);
});

test("deleteStarredCollection is exported and callable", () => {
  assert.ok(typeof logic.deleteStarredCollection === "function");
});
