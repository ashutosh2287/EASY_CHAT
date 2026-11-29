"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const avatar = require("../src/avatarAccessLogic");

test("one-to-one chatrooms yield both contact directions", () => {
  assert.deepEqual(avatar.roomUsers({ userIds: ["alice", "bob"] }), ["alice", "bob"]);
  assert.deepEqual(avatar.accessPairs({ userIds: ["bob", "alice"] }), [
    { ownerUid: "bob", otherUid: "alice" },
    { ownerUid: "alice", otherUid: "bob" },
  ]);
  assert.equal(avatar.roomHasUsers({ userIds: ["bob", "alice"] }, "alice", "bob"), true);
});

test("invalid chatrooms yield no access updates", () => {
  assert.equal(avatar.roomUsers(null), null);
  assert.equal(avatar.roomUsers({ userIds: ["alice"] }), null);
  assert.equal(avatar.roomUsers({ userIds: ["alice", "bob", "carol"] }), null);
  assert.equal(avatar.roomUsers({ userIds: ["alice", "alice"] }), null);
  assert.deepEqual(avatar.accessPairs({ userIds: ["alice"] }), []);
});

test("blocks remove both directions and reject self-blocks", () => {
  assert.deepEqual(avatar.blockPairs("alice", "bob"), [
    { ownerUid: "alice", otherUid: "bob" },
    { ownerUid: "bob", otherUid: "alice" },
  ]);
  assert.deepEqual(avatar.blockPairs("alice", "alice"), []);
  assert.deepEqual(avatar.blockPairs("", "bob"), []);
});

test("allowedUids stay deduplicated, self-free and capped", () => {
  assert.deepEqual(avatar.normalizeAllowed("alice", ["bob", "bob", "alice", "", "carol"]),
    ["bob", "carol"]);
  assert.deepEqual(avatar.addAllowed("alice", ["bob", "bob", "alice"], "bob"), ["bob"]);
  assert.deepEqual(avatar.addAllowed("alice", ["bob", "alice"], "carol"), ["bob", "carol"]);
  assert.deepEqual(avatar.addAllowed("alice", ["bob"], "alice"), ["bob"]);
  assert.deepEqual(
    avatar.addAllowed("alice", Array.from({ length: 200 }, (_, i) => `u${i}`), "bob").length,
    200);
});

test("removal and change detection are order-stable", () => {
  assert.deepEqual(avatar.removeAllowed("alice", ["bob", "carol", "bob"], "bob"), ["carol"]);
  assert.equal(avatar.changed(["bob", "carol"], ["bob", "carol"]), false);
  assert.equal(avatar.changed(["bob", "carol"], ["carol", "bob"]), true);
  assert.equal(avatar.changed(["bob"], ["bob", "carol"]), true);
});

test("only contacts-audience access docs are maintained", () => {
  assert.equal(avatar.isContactsAccess({ ownerUid: "alice", audience: "contacts" }), true);
  assert.equal(avatar.isContactsAccess({ ownerUid: "alice", audience: "everyone" }), false);
  assert.equal(avatar.isContactsAccess({ ownerUid: "alice", audience: "nobody" }), false);
  assert.equal(avatar.isContactsAccess({ audience: "contacts" }), false);
  assert.equal(avatar.isContactsAccess(null), false);
});
