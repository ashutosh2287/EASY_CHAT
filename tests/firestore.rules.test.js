const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const {
  collection,
  deleteField,
  getCountFromServer,
  getDocs,
  limit,
  query,
  serverTimestamp,
  where,
  writeBatch,
} = require("firebase/firestore");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-easychat";
const RULES = fs.readFileSync("app/firestore.rules", "utf8");

let testEnv;

const ALICE = "alice";
const BOB = "bob";
const MALLORY = "mallory";
const CHATROOM = "chatrooms/alice_bob";
const MESSAGE = `${CHATROOM}/chats/m1`;
const LEGACY_CHATROOM = "chatrooms/bob_alice"; // reversed legacy ID
const LEGACY_MESSAGE = `${LEGACY_CHATROOM}/chats/m1`;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES, host: "127.0.0.1", port: 8080 },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE}`).set({ userId: ALICE, username: "alice" });
    await db.doc(`users/${BOB}`).set({ userId: BOB, username: "bob" });
    await db.doc(`users/${MALLORY}`).set({ userId: MALLORY, username: "mallory" });
    await db.doc(CHATROOM).set({
      chatroomId: "alice_bob",
      userIds: [ALICE, BOB],
      lastMessage: "",
      lastMessageSenderId: "",
    });
    await db.doc(MESSAGE).set({
      message: "hello",
      senderId: ALICE,
      timestamp: new Date(),
    });
    await db.doc(LEGACY_CHATROOM).set({
      chatroomId: "bob_alice",
      userIds: [ALICE, BOB],
      lastMessage: "legacy hello",
      lastMessageSenderId: BOB,
    });
    await db.doc(LEGACY_MESSAGE).set({
      message: "legacy hello",
      senderId: BOB,
      timestamp: new Date(),
    });
  });
});

const message = (senderId) => ({
  message: "hi",
  senderId,
  timestamp: new Date(),
});

const chatImageMessage = (senderId, messageId, overrides = {}) => ({
  senderId,
  type: "image",
  timestamp: serverTimestamp(),
  storagePath: `chatMedia/alice_bob/${messageId}.jpg`,
  thumbPath: `chatMedia/alice_bob/${messageId}_thumb.jpg`,
  width: 1200,
  height: 800,
  ...overrides,
});

const linkPreview = (overrides = {}) => ({
  url: "https://example.com/story",
  title: "A story",
  siteName: "example.com",
  ...overrides,
});

const chatVoiceMessage = (senderId, messageId, overrides = {}) => ({
  senderId,
  type: "voice",
  timestamp: serverTimestamp(),
  storagePath: `chatMedia/alice_bob/${messageId}.m4a`,
  durationMs: 4200,
  ...overrides,
});

const groupVoiceMessage = (senderId, messageId, overrides = {}) => ({
  senderId,
  senderName: senderId,
  type: "voice",
  timestamp: serverTimestamp(),
  storagePath: `chatMedia/g1/${messageId}.m4a`,
  durationMs: 4200,
  ...overrides,
});

const replyTo = (overrides = {}) => ({
  messageId: "m1",
  senderId: ALICE,
  senderName: "alice",
  preview: "hello",
  type: "text",
  ...overrides,
});

const tombstoneUpdate = (senderId) => ({
  type: "deleted",
  deletedBy: senderId,
  deletedAt: serverTimestamp(),
  message: deleteField(),
  text: deleteField(),
  caption: deleteField(),
  storagePath: deleteField(),
  thumbPath: deleteField(),
  width: deleteField(),
  height: deleteField(),
  replyTo: deleteField(),
  forwarded: deleteField(),
  editedAt: deleteField(),
  reactions: deleteField(),
  linkPreview: deleteField(),
  durationMs: deleteField(),
});

test("users: authenticated read succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`users/${BOB}`).get());
});

test("users: unauthenticated read fails", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.doc(`users/${ALICE}`).get());
});

test("users: owner write succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`users/${ALICE}`).set({ username: "alice2" }));
});

test("users: non-owner write fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`users/${BOB}`).set({ username: "hijacked" }));
});

test("notifyPreview: owner can hide and restore message previews", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(`users/${ALICE}`);
  await assertSucceeds(ref.set({ notifyPreview: false }, { merge: true }));
  assert.equal((await ref.get()).data().notifyPreview, false);
  await assertSucceeds(ref.set({ notifyPreview: true }, { merge: true }));
  assert.equal((await ref.get()).data().notifyPreview, true);
});

test("notifyPreview: legacy user without the field can still update", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(`users/${ALICE}`);
  assert.equal((await ref.get()).data().notifyPreview, undefined);
  await assertSucceeds(ref.set({ username: "renamed" }, { merge: true }));
  assert.equal((await ref.get()).data().notifyPreview, undefined);
});

test("notifyPreview: non-boolean value is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(`users/${ALICE}`).set({ notifyPreview: "false" }, { merge: true })
  );
});

test("notifyPreview: spoof by another authenticated user is rejected", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(
    mallory.doc(`users/${BOB}`).set({ notifyPreview: false }, { merge: true })
  );
});

const chatPref = (overrides = {}) => ({
  pinned: false,
  archived: false,
  mutedUntil: null,
  updatedAt: serverTimestamp(),
  ...overrides,
});

test("chatPrefs: owner can create and read own preferences", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(`users/${ALICE}/chatPrefs/chatroom`);
  await assertSucceeds(ref.set(chatPref({ pinned: true })));
  const data = (await ref.get()).data();
  assert.equal(data.pinned, true);
  assert.equal(data.archived, false);
  await assertSucceeds(alice.collection(`users/${ALICE}/chatPrefs`).get());
});

test("chatPrefs: another user cannot read or write", async () => {
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(`users/${ALICE}/chatPrefs/chatroom`).get());
  await assertFails(bob.doc(`users/${ALICE}/chatPrefs/chatroom`).set(chatPref()));
});

test("chatPrefs: strict shape and server timestamp are enforced", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`users/${ALICE}/chatPrefs/chatroom`)
    .set({ archived: true, updatedAt: serverTimestamp() }));
  await assertFails(alice.doc(`users/${ALICE}/chatPrefs/chatroom`)
    .set(chatPref({ extra: true })));
  await assertFails(alice.doc(`users/${ALICE}/chatPrefs/chatroom`)
    .set(chatPref({ mutedUntil: "tomorrow" })));
  await assertFails(alice.doc(`users/${ALICE}/chatPrefs/chatroom`)
    .set(chatPref({ updatedAt: new Date() })));
});

test("chatPrefs: overlong ids are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`users/${ALICE}/chatPrefs/${"x".repeat(129)}`).set(chatPref()));
});

test("notifyPreview: group non-member cannot change a member's preference", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("groups/g1").set({
      name: "Weekend plan",
      createdBy: ALICE,
      createdAt: new Date(),
      members: [ALICE, BOB],
      admins: [ALICE],
      lastMessage: "",
      lastMessageSenderId: ALICE,
      lastMessageSenderName: "alice",
      lastMessageTimestamp: new Date(),
    });
  });
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc("groups/g1").get());
  await assertFails(
    mallory.doc(`users/${BOB}`).set({ notifyPreview: false }, { merge: true })
  );
});

test("chatrooms: participant read succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(CHATROOM).get());
});

test("chatrooms: participant write succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(CHATROOM).set({ lastMessage: "hi" }, { merge: true }));
});

test("chatrooms: non-participant read fails", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(CHATROOM).get());
});

test("chatrooms: non-participant write fails", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(CHATROOM).set({ lastMessage: "intruder" }, { merge: true }));
});

test("chatrooms: participant can reset own unread count and last read", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(CHATROOM);
  await assertSucceeds(ref.set({ "unreadCounts.alice": 4 }, { merge: true }));
  await assertSucceeds(ref.update({
    "unreadCounts.alice": 0,
    "lastRead.alice": serverTimestamp(),
  }));
  const data = (await ref.get()).data();
  assert.equal(data.unreadCounts.alice, 0);
});

test("chatrooms: non-participant cannot reset unread counts", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(CHATROOM).update({ "unreadCounts.alice": 0 }));
});

test("chatrooms: non-participant cannot hijack an existing chatroom", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(
    mallory.doc(CHATROOM).set({ userIds: [MALLORY, ALICE] }, { merge: true })
  );
});

test("chatrooms: participant can write only their own clearedAt", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(CHATROOM).set({ clearedAt: { [BOB]: new Date(1000) } },
      { merge: true });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(CHATROOM).update({
    [`clearedAt.${ALICE}`]: serverTimestamp(),
  }));
  const data = (await alice.doc(CHATROOM).get()).data();
  assert.ok(data.clearedAt[BOB]);
});

test("chatrooms: participant cannot change another user's clearedAt", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(CHATROOM).update({
    [`clearedAt.${BOB}`]: serverTimestamp(),
  }));
});

test("chatrooms: client-chosen clearedAt timestamp is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(CHATROOM).update({
    [`clearedAt.${ALICE}`]: new Date(0),
  }));
});

test("messages: participant read succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(MESSAGE).get());
});

test("messages: participant create succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/m2`).set(message(ALICE)));
});

test("messages: participant can send an image with paths tied to the message id", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/img_ok`)
    .set(chatImageMessage(ALICE, "img_ok", { caption: "Trip" })));
});

test("messages: image with a wrong path or oversized caption is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`${CHATROOM}/chats/img_bad_path`)
    .set(chatImageMessage(ALICE, "img_bad_path", {
      storagePath: "chatMedia/alice_bob/someone_else.jpg",
    })));
  await assertFails(alice.doc(`${CHATROOM}/chats/img_long_caption`)
    .set(chatImageMessage(ALICE, "img_long_caption", {
      caption: "x".repeat(1001),
    })));
  await assertFails(alice.doc(`${CHATROOM}/chats/img_missing_thumb`)
    .set({ senderId: ALICE, type: "image", timestamp: serverTimestamp(),
      storagePath: "chatMedia/alice_bob/img_missing_thumb.jpg",
      width: 1200, height: 800 }));
});

test("messages: image senderId cannot be spoofed and outsiders cannot send images", async () => {
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(bob.doc(`${CHATROOM}/chats/img_spoof`)
    .set(chatImageMessage(ALICE, "img_spoof")));
  await assertFails(mallory.doc(`${CHATROOM}/chats/img_intruder`)
    .set(chatImageMessage(MALLORY, "img_intruder")));
});

test("messages: unknown type is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`${CHATROOM}/chats/type_unknown`)
    .set({ message: "x", senderId: ALICE, timestamp: serverTimestamp(), type: "video" }));
});

test("messages: valid replyTo shape is accepted on text and image creates", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/reply_text`)
    .set({ ...message(ALICE), replyTo: replyTo() }));
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/reply_image`)
    .set(chatImageMessage(ALICE, "reply_image", {
      replyTo: replyTo({ preview: "Photo", type: "image" }),
    })));
});

test("messages: forwarded flag is allowed only as a boolean on text and image creates", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/forward_text`)
    .set({ ...message(ALICE), forwarded: true }));
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/forward_image`)
    .set(chatImageMessage(ALICE, "forward_image", { forwarded: true })));
  await assertFails(alice.doc(`${CHATROOM}/chats/forward_bad`)
    .set({ ...message(ALICE), forwarded: "yes" }));
});

test("messages: bounded link preview is accepted on text sends", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/link_ok`)
    .set({ ...message(ALICE), linkPreview: linkPreview({ imageUrl: "https://example.com/i.png" }) }));
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/link_min`)
    .set({ ...message(ALICE), linkPreview: linkPreview() }));
});

test("messages: unsafe or malformed link previews are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const send = (id, preview) => alice.doc(`${CHATROOM}/chats/${id}`)
    .set({ ...message(ALICE), linkPreview: preview });

  await assertFails(send("link_http", linkPreview({ url: "http://example.com" })));
  await assertFails(send("link_extra", linkPreview({ secret: "x" })));
  await assertFails(send("link_long_title", linkPreview({ title: "x".repeat(121) })));
  await assertFails(send("link_missing_site", { url: "https://x.test", title: "t" }));
  await assertFails(send("link_http_image", linkPreview({ imageUrl: "http://x.test/i.png" })));
  await assertFails(send("link_not_map", "https://example.com"));
});

test("messages: voice documents require a matching .m4a path and bounded duration", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(`${CHATROOM}/chats/voice_ok`)
    .set(chatVoiceMessage(ALICE, "voice_ok")));
  await assertFails(alice.doc(`${CHATROOM}/chats/voice_wrong_path`)
    .set(chatVoiceMessage(ALICE, "voice_ok")));
  await assertFails(alice.doc(`${CHATROOM}/chats/voice_long`)
    .set(chatVoiceMessage(ALICE, "voice_long", { durationMs: 300_001 })));
  await assertFails(alice.doc(`${CHATROOM}/chats/voice_zero`)
    .set(chatVoiceMessage(ALICE, "voice_zero", { durationMs: 0 })));
  await assertFails(bob.doc(`${CHATROOM}/chats/voice_spoof`)
    .set(chatVoiceMessage(ALICE, "voice_spoof")));
  await assertFails(mallory.doc(`${CHATROOM}/chats/voice_intruder`)
    .set(chatVoiceMessage(MALLORY, "voice_intruder")));
});

test("messages: sender can tombstone a recent message and content is stripped", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(MESSAGE).update(tombstoneUpdate(ALICE)));
  const data = (await alice.doc(MESSAGE).get()).data();
  assert.equal(data.type, "deleted");
  assert.equal(data.deletedBy, ALICE);
  assert.equal(data.senderId, ALICE);
  assert.equal(data.message, undefined);
});

test("messages: non-sender cannot tombstone another person's message", async () => {
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(MESSAGE).update(tombstoneUpdate(BOB)));
});

test("messages: sender cannot tombstone a message older than two days", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(MESSAGE).set({
      message: "old",
      senderId: ALICE,
      timestamp: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000),
    });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(MESSAGE).update(tombstoneUpdate(ALICE)));
});

test("messages: tombstone cannot smuggle extra fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(MESSAGE).update({
    ...tombstoneUpdate(ALICE),
    secret: "x",
  }));
});

test("messages: malformed or oversized replyTo is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const send = (id, quote) => alice.doc(`${CHATROOM}/chats/${id}`)
    .set({ ...message(ALICE), replyTo: quote });

  const missing = replyTo();
  delete missing.preview;
  await assertFails(send("reply_missing", missing));
  await assertFails(send("reply_extra", replyTo({ secret: "x" })));
  await assertFails(send("reply_long_preview", replyTo({ preview: "x".repeat(101) })));
  await assertFails(send("reply_long_name", replyTo({ senderName: "x".repeat(51) })));
  await assertFails(send("reply_bad_type", replyTo({ type: "video" })));
  await assertFails(send("reply_not_map", "not a map"));
});

test("messages: participant create with serverTimestamp transform succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(
    alice.doc(`${CHATROOM}/chats/m7`).set({
      message: "server stamped",
      senderId: ALICE,
      timestamp: serverTimestamp(),
    })
  );
});

test("messages: create without any timestamp fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(`${CHATROOM}/chats/m8`).set({ message: "no stamp", senderId: ALICE })
  );
});

test("messages: senderId must match auth uid", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(`${CHATROOM}/chats/m3`).set(message(BOB)));
});

test("messages: non-participant create fails", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(`${CHATROOM}/chats/m4`).set(message(MALLORY)));
});

test("messages: sender can edit their own message", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(
    alice.doc(MESSAGE).set({ message: "edited", editedAt: new Date() }, { merge: true })
  );
});

test("messages: sender cannot change senderId while editing", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(MESSAGE).set({ message: "edited", senderId: BOB }, { merge: true })
  );
});

test("messages: other participant cannot edit someone else's message", async () => {
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(MESSAGE).set({ message: "hijacked" }, { merge: true }));
});

test("messages: sender can delete their own message", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(MESSAGE).delete());
});

test("messages: participant can delete a message in their chatroom", async () => {
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(bob.doc(MESSAGE).delete());
});

test("messages: non-participant cannot delete a message", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(MESSAGE).delete());
});

test("messages: each participant can react with only their own key", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(alice.doc(MESSAGE).update({ [`reactions.${ALICE}`]: "👍" }));
  await assertSucceeds(bob.doc(MESSAGE).update({ [`reactions.${BOB}`]: "❤️" }));
  await assertFails(alice.doc(MESSAGE).update({ [`reactions.${BOB}`]: "😂" }));
  await assertFails(alice.doc(MESSAGE).update({ [`reactions.${ALICE}`]: "nope" }));
});

test("messages: reaction update cannot touch message text", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(MESSAGE).update({
    [`reactions.${ALICE}`]: "👍",
    message: "hijacked",
  }));
});

test("messages: non-participant cannot react", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(MESSAGE).update({ [`reactions.${MALLORY}`]: "👍" }));
});

test("messages: caller can remove their own reaction", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(MESSAGE).update({ [`reactions.${ALICE}`]: "👍" });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(MESSAGE).update({ [`reactions.${ALICE}`]: deleteField() }));
});

test("chatrooms: participant can delete the chatroom", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(CHATROOM).delete());
});

test("chatrooms: non-participant cannot delete the chatroom", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(CHATROOM).delete());
});

test("invalid data: invalid participant count fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc("chatrooms/three").set({ userIds: [ALICE, BOB, MALLORY] })
  );
  await assertFails(alice.doc("chatrooms/one").set({ userIds: [ALICE] }));
});

test("invalid data: missing participants fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc("chatrooms/empty").set({ lastMessage: "no users" }));
});

test("invalid data: invalid senderId fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(`${CHATROOM}/chats/m5`).set({ message: "hi", timestamp: new Date() })
  );
});

test("invalid data: unauthenticated requests fail", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.doc(`${CHATROOM}/chats/m6`).set(message(ALICE)));
  await assertFails(anon.doc(CHATROOM).set({ userIds: [ALICE, BOB] }, { merge: true }));
  await assertFails(anon.doc("chatrooms/new").set({ userIds: [ALICE, BOB] }));
});

test("messages: 5000 characters is allowed, 5001 is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const atLimit = { message: "x".repeat(5000), senderId: ALICE, timestamp: new Date() };
  const overLimit = { message: "x".repeat(5001), senderId: ALICE, timestamp: new Date() };
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/limit_ok`).set(atLimit));
  await assertFails(alice.doc(`${CHATROOM}/chats/limit_over`).set(overLimit));
});

test("users: owner cannot add a phone field to the public document", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(`users/${ALICE}`).set({ phone: "+911234567890" }, { merge: true })
  );
});

test("legacy user: username update fails while public phone remains", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE}`).set({
      userId: ALICE,
      username: "legacy alice",
      phone: "+911234567890",
    });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(`users/${ALICE}`).set({ username: "new alice" }, { merge: true })
  );
});

test("legacy user: batch moves phone private and updates username", async () => {
  const legacyPhone = "+911234567890";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE}`).set({
      userId: ALICE,
      username: "legacy alice",
      phone: legacyPhone,
    });
  });

  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const batch = alice.batch();
  batch.set(alice.doc(`users/${ALICE}/private_data/phone`), { phone: legacyPhone });
  batch.set(alice.doc(`users/${ALICE}`), {
    username: "new alice",
    usernameLower: "new alice",
    phone: deleteField(),
  }, { merge: true });
  await assertSucceeds(batch.commit());

  await assertSucceeds(alice.doc(`users/${ALICE}/private_data/phone`).get());
  const updated = await alice.doc(`users/${ALICE}`).get();
  if (updated.data().phone !== undefined) {
    throw new Error("public phone field was not removed");
  }
});

test("phone: a 1-to-1 chat contact can read the exact private phone document", async () => {
  const phoneDoc = `users/${ALICE}/private_data/phone`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(phoneDoc).set({ phone: "+911234567890" });
  });

  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(bob.doc(phoneDoc).get());
});

test("phone: a non-contact, anonymous caller, and list queries are denied", async () => {
  const phoneDoc = `users/${ALICE}/private_data/phone`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(phoneDoc).set({ phone: "+911234567890" });
  });

  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  const anonymous = testEnv.unauthenticatedContext().firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertFails(mallory.doc(phoneDoc).get());
  await assertFails(anonymous.doc(phoneDoc).get());
  await assertFails(bob.collection(`users/${ALICE}/private_data`).get());
});

test("phone: owner still reads and writes only their own private phone", async () => {
  const phoneDoc = `users/${ALICE}/private_data/phone`;
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(alice.doc(phoneDoc).set({ phone: "+911234567890" }));
  await assertSucceeds(alice.doc(phoneDoc).get());
  await assertFails(bob.doc(phoneDoc).set({ phone: "spoofed" }));
});

test("chatrooms: id must be the canonical sorted form", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(
    alice.doc("chatrooms/alice_mallory").set({ userIds: [MALLORY, ALICE] })
  );
  await assertFails(
    alice.doc("chatrooms/mallory_alice").set({ userIds: [ALICE, MALLORY] })
  );
});

test("legacy chatroom: participant can read it and its messages", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(LEGACY_CHATROOM).get());
  await assertSucceeds(alice.doc(LEGACY_MESSAGE).get());
});

test("legacy chatroom: participant can update metadata", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(
    alice.doc(LEGACY_CHATROOM).set({ lastMessage: "updated" }, { merge: true })
  );
  await assertSucceeds(
    alice.doc(LEGACY_CHATROOM).set({ "typing.alice": new Date() }, { merge: true })
  );
});

test("legacy chatroom: non-participant cannot update metadata", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(
    mallory.doc(LEGACY_CHATROOM).set({ lastMessage: "intruder" }, { merge: true })
  );
});

test("chatrooms: authenticated transaction can get a non-existent document", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc("chatrooms/alice_carol").get());
});

test("chatrooms: unauthenticated get of a non-existent document fails", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.doc("chatrooms/alice_carol").get());
});

// ============================================================
// Statuses: text-only, 24 hours, chat-contacts-only
// ============================================================
const STATUS_ALICE = `statuses/${ALICE}/items/s1`;
const STATUS_BOB = `statuses/${BOB}/items/s1`;

const statusData = (ownerId, overrides = {}) => {
  const now = new Date();
  return {
    ownerId,
    kind: "text",
    text: "hello status",
    backgroundToken: "primaryContainer",
    createdAt: now,
    expiresAt: new Date(now.getTime() + 24 * 60 * 60 * 1000),
    ...overrides,
  };
};

const seedStatus = async (path, data) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(data);
  });
};

// Creates a status with fresh timestamps on each attempt, retrying until the
// emulator's request.time aligns with Date.now() (same millisecond).
async function postStatus(alice, path, dataBuilder, maxRetries = 500) {
  let lastErr;
  for (let i = 0; i < maxRetries; i++) {
    try {
      await assertSucceeds(alice.doc(path).set(dataBuilder()));
      return;
    } catch (e) {
      lastErr = e;
      if (i < maxRetries - 1) await new Promise((r) => setTimeout(r, 2));
    }
  }
  throw lastErr;
}

test("statuses: owner can post a valid text status", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await postStatus(alice, STATUS_ALICE, () => statusData(ALICE));
});

test("statuses: non-owner cannot post", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(STATUS_ALICE).set(statusData(ALICE)));
});

test("statuses: ownerId must match the path", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(STATUS_ALICE).set(statusData(BOB)));
});

test("statuses: blank and overlong text are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc("statuses/alice/items/empty").set(statusData(ALICE, { text: "" })));
  await assertFails(alice.doc("statuses/alice/items/blank").set(statusData(ALICE, { text: "   " })));
  await assertFails(alice.doc("statuses/alice/items/long").set(statusData(ALICE, { text: "x".repeat(501) })));
});

test("statuses: unknown background token and extra keys are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc("statuses/alice/items/badtoken").set(statusData(ALICE, { backgroundToken: "#FFFFFF" })));
  await assertFails(alice.doc("statuses/alice/items/extra").set(statusData(ALICE, { secret: "nope" })));
});

test("statuses: expiry beyond 24 hours or in the past is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc("statuses/alice/items/toofar").set(statusData(ALICE, {
    expiresAt: new Date(Date.now() + 25 * 60 * 60 * 1000),
  })));
  await assertFails(alice.doc("statuses/alice/items/expired").set(statusData(ALICE, {
    expiresAt: new Date(Date.now() - 60 * 1000),
  })));
});

test("statuses: owner and chat contact can read, non-contact cannot", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertSucceeds(alice.doc(STATUS_ALICE).get());
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
  await assertFails(mallory.doc(STATUS_ALICE).get());
});

test("statuses: a legacy reversed chatroom still grants read access", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(CHATROOM).delete();
  });
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(STATUS_ALICE).get());
});

test("statuses: posted text is immutable and only the owner can delete", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(alice.doc(STATUS_ALICE).set({ text: "edited" }, { merge: true }));
  await assertFails(bob.doc(STATUS_ALICE).delete());
  await assertSucceeds(alice.doc(STATUS_ALICE).delete());
});

test("statuses: a viewer can mark a readable status as seen", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const view = `${STATUS_ALICE}/views/${BOB}`;
  await assertSucceeds(bob.doc(view).set({ viewerId: BOB, seenAt: new Date() }));
  await assertSucceeds(bob.doc(view).get());
});

test("statuses: a viewer cannot write someone else's view", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(
    bob.doc(`${STATUS_ALICE}/views/${MALLORY}`).set({ viewerId: MALLORY, seenAt: new Date() })
  );
});

test("statuses: non-contact cannot write a view", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(
    mallory.doc(`${STATUS_ALICE}/views/${MALLORY}`).set({ viewerId: MALLORY, seenAt: new Date() })
  );
});

test("statuses: owner can read all views, viewer only their own", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  await seedStatus(`${STATUS_ALICE}/views/${BOB}`, { viewerId: BOB, seenAt: new Date() });

  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertSucceeds(alice.doc(`${STATUS_ALICE}/views/${BOB}`).get());
  await assertSucceeds(bob.doc(`${STATUS_ALICE}/views/${BOB}`).get());
  await assertFails(mallory.doc(`${STATUS_ALICE}/views/${BOB}`).get());
});

test("statuses: unauthenticated reads and writes fail", async () => {
  await seedStatus(STATUS_ALICE, statusData(ALICE));
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.doc(STATUS_ALICE).get());
  await assertFails(anon.doc(STATUS_ALICE).set(statusData(ALICE)));
});

// ============================================================
// Statuses: image kind
// ============================================================

const imageStatusData = (ownerId, overrides = {}) => {
  const now = Date.now();
  const statusId = "s1";
  return {
    ownerId,
    kind: "image",
    imagePath: `statusMedia/${ownerId}/${statusId}.jpg`,
    thumbPath: `statusMedia/${ownerId}/${statusId}_thumb.jpg`,
    width: 800,
    height: 600,
    caption: "a caption",
    createdAt: new Date(now),
    expiresAt: new Date(now + 24 * 60 * 60 * 1000),
    ...overrides,
  };
};

test("statuses: owner can post a valid image status", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await postStatus(alice, STATUS_ALICE, () => imageStatusData(ALICE));
});

test("statuses: non-owner cannot post image status", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(STATUS_ALICE).set(imageStatusData(ALICE)));
});

test("statuses: image ownerId must match path", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(BOB)));
});

test("statuses: image wrong imagePath is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { imagePath: "statusMedia/bob/s1.jpg" }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { imagePath: "chatMedia/alice/s1.jpg" }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { imagePath: "statusMedia/alice/s1.png" }))
  );
});

test("statuses: image wrong thumbPath is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { thumbPath: "statusMedia/alice/s1.jpg" }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { thumbPath: "statusMedia/bob/s1_thumb.jpg" }))
  );
});

test("statuses: image dimensions out of range are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { width: 0 })));
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { height: 0 })));
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { width: 1601 })));
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { height: 1601 })));
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { width: null })));
  await assertFails(alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { height: null })));
});

test("statuses: image caption over limit is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { caption: "x".repeat(201) }))
  );
});

test("statuses: image missing required keys or extra keys are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { width: null }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { secret: "nope" }))
  );
});

test("statuses: image createdAt must equal request time", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { createdAt: new Date(Date.now() - 60 * 60 * 1000) }))
  );
});

test("statuses: image expiresAt must equal createdAt + 24h", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { expiresAt: new Date(Date.now() + 60 * 60 * 1000) }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { expiresAt: new Date(Date.now() + 25 * 60 * 60 * 1000) }))
  );
});

test("statuses: image text/backgroundToken keys are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { text: "hello" }))
  );
  await assertFails(
    alice.doc(STATUS_ALICE).set(imageStatusData(ALICE, { backgroundToken: "surface" }))
  );
});

test("statuses: owner and chat contact can read image status", async () => {
  await seedStatus(STATUS_ALICE, imageStatusData(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertSucceeds(alice.doc(STATUS_ALICE).get());
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
  await assertFails(mallory.doc(STATUS_ALICE).get());
});

test("statuses: legacy text status without kind still validates as text", async () => {
  // Seed a legacy text status (no kind field) bypassing rules, then verify it reads back.
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const now = new Date();
    await ctx.firestore().doc(STATUS_ALICE).set({
      ownerId: ALICE,
      text: "legacy status",
      createdAt: now,
      expiresAt: new Date(now.getTime() + 24 * 60 * 60 * 1000),
    });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(alice.doc(STATUS_ALICE).get());
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
});

// ============================================================
// Groups: separate collection; 1-to-1 behavior stays untouched
// ============================================================
const GROUP = "groups/g1";
const GROUP_MESSAGE = `${GROUP}/messages/m1`;

const groupData = (overrides = {}) => ({
  name: "Weekend plan",
  createdBy: ALICE,
  createdAt: new Date(),
  members: [ALICE, BOB],
  admins: [ALICE],
  lastMessage: "",
  lastMessageSenderId: ALICE,
  lastMessageSenderName: "alice",
  lastMessageTimestamp: new Date(),
  ...overrides,
});

const seedGroup = async (path, overrides = {}) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(groupData(overrides));
  });
};

const groupTextMessage = (senderId, overrides = {}) => ({
  senderId,
  senderName: senderId,
  text: "hello group",
  timestamp: serverTimestamp(),
  type: "text",
  ...overrides,
});

const groupImageMessage = (senderId, messageId, overrides = {}) => ({
  senderId,
  senderName: senderId,
  type: "image",
  timestamp: serverTimestamp(),
  storagePath: `chatMedia/g1/${messageId}.jpg`,
  thumbPath: `chatMedia/g1/${messageId}_thumb.jpg`,
  width: 1200,
  height: 800,
  ...overrides,
});

const groupSystemMessage = (senderId, systemEvent, targetUserId, overrides = {}) => ({
  senderId,
  senderName: senderId,
  timestamp: serverTimestamp(),
  type: "system",
  systemEvent,
  targetUserId,
  ...overrides,
});

const seedGroupMessage = async (path, data) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(data);
  });
};

test("groups: creator can create with server timestamps and becomes admin", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const path = "groups/g2";
  await assertSucceeds(alice.doc(path).set(groupData({
    createdAt: serverTimestamp(),
    lastMessageTimestamp: serverTimestamp(),
    members: [ALICE],
  })));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const snapshot = await ctx.firestore().doc(path).get();
    assert.deepEqual(snapshot.data().admins, [ALICE]);
    assert.deepEqual(snapshot.data().members, [ALICE]);
  });
});

test("groups: invalid create fields are rejected; one-member create is allowed", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  const stamped = { createdAt: serverTimestamp(), lastMessageTimestamp: serverTimestamp() };

  await assertFails(mallory.doc("groups/g_badcreator").set(groupData({
    ...stamped,
    createdBy: ALICE,
    members: [ALICE, MALLORY],
    admins: [ALICE],
  })));
  await assertFails(alice.doc("groups/g_creatornotadmin").set(groupData({
    ...stamped,
    admins: [BOB],
  })));
  await assertSucceeds(alice.doc("groups/g_creator_only").set(groupData({
    ...stamped,
    members: [ALICE],
    admins: [ALICE],
  })));
  await assertFails(alice.doc("groups/g_longname").set(groupData({
    ...stamped,
    name: "x".repeat(41),
  })));
});

test("groups: member reads group and messages; non-member denied", async () => {
  await seedGroup(GROUP);
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(GROUP).get());
  await assertSucceeds(bob.doc(GROUP_MESSAGE).get());
  await assertFails(mallory.doc(GROUP).get());
  await assertFails(mallory.doc(GROUP_MESSAGE).get());
});

test("groups message: sender can tombstone a recent message and content is stripped", async () => {
  await seedGroup(GROUP);
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(GROUP_MESSAGE).update(tombstoneUpdate(ALICE)));
  const data = (await alice.doc(GROUP_MESSAGE).get()).data();
  assert.equal(data.type, "deleted");
  assert.equal(data.deletedBy, ALICE);
  assert.equal(data.senderId, ALICE);
  assert.equal(data.text, undefined);
});

test("groups message: non-sender cannot tombstone another person's message", async () => {
  await seedGroup(GROUP);
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE));
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(GROUP_MESSAGE).update(tombstoneUpdate(BOB)));
});

test("groups message: sender cannot tombstone a message older than two days", async () => {
  await seedGroup(GROUP);
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE, {
    timestamp: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000),
  }));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(GROUP_MESSAGE).update(tombstoneUpdate(ALICE)));
});

test("groups: member can mark own lastRead read or unread", async () => {
  await seedGroup(GROUP, { lastRead: { [BOB]: new Date(1000) } });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(GROUP).update({ [`lastRead.${ALICE}`]: serverTimestamp() }));
  await assertSucceeds(alice.doc(GROUP).update({ [`lastRead.${ALICE}`]: new Date(0) }));
  await assertFails(alice.doc(GROUP).update({ [`lastRead.${ALICE}`]: new Date(Date.now() + 60000) }));
  const data = (await alice.doc(GROUP).get()).data();
  assert.equal(data.lastRead[BOB].toMillis ? data.lastRead[BOB].toMillis() : data.lastRead[BOB].getTime(), 1000);
});

test("groups: member cannot change another member's lastRead", async () => {
  await seedGroup(GROUP, { lastRead: { [BOB]: new Date(1000) } });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(GROUP).update({ [`lastRead.${BOB}`]: serverTimestamp() }));
});

test("groups: non-member cannot write lastRead", async () => {
  await seedGroup(GROUP);
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(GROUP).update({ [`lastRead.${MALLORY}`]: serverTimestamp() }));
});

test("groups: future lastRead timestamp is rejected", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(GROUP).update({
    [`lastRead.${ALICE}`]: new Date(Date.now() + 60_000),
  }));
});

test("groups: member can write only their own clearedAt with a server timestamp", async () => {
  await seedGroup(GROUP, { clearedAt: { [BOB]: new Date(1000) } });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(GROUP).update({
    [`clearedAt.${ALICE}`]: serverTimestamp(),
  }));
  const data = (await alice.doc(GROUP).get()).data();
  assert.ok(data.clearedAt[BOB]);
});

test("groups: member cannot change another member's clearedAt", async () => {
  await seedGroup(GROUP, { clearedAt: { [BOB]: new Date(1000) } });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(GROUP).update({
    [`clearedAt.${BOB}`]: serverTimestamp(),
  }));
});

test("groups: client-chosen clearedAt timestamp is rejected", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(GROUP).update({
    [`clearedAt.${ALICE}`]: new Date(0),
  }));
});

test("groups: members can run capped unread count queries, outsiders cannot", async () => {
  await seedGroup(GROUP);
  await seedGroupMessage(`${GROUP}/messages/m1`, groupTextMessage(ALICE));
  await seedGroupMessage(`${GROUP}/messages/m2`, groupTextMessage(BOB));
  const buildCount = (db, uid) => getCountFromServer(query(
    collection(db, `${GROUP}/messages`),
    where("timestamp", ">", new Date(0)),
    where("senderId", "!=", uid),
    limit(100)
  ));
  await assertSucceeds(buildCount(testEnv.authenticatedContext(ALICE).firestore(), ALICE));
  await assertFails(buildCount(testEnv.authenticatedContext(MALLORY).firestore(), MALLORY));
});

test("groups message: spoofed senderId denied", async () => {
  await seedGroup(GROUP);
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(`${GROUP}/messages/spoof`).set(groupTextMessage(ALICE)));
});

test("groups message: non-member create denied", async () => {
  await seedGroup(GROUP);
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(mallory.doc(`${GROUP}/messages/intruder`).set(groupTextMessage(MALLORY)));
});

test("groups message: member can send an image with deterministic paths", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${GROUP}/messages/img_ok`)
    .set(groupImageMessage(ALICE, "img_ok", { caption: "Sunset" })));
});

test("groups message: image spoof, outsider, wrong path and long caption are rejected", async () => {
  await seedGroup(GROUP);
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(bob.doc(`${GROUP}/messages/img_spoof`)
    .set(groupImageMessage(ALICE, "img_spoof")));
  await assertFails(mallory.doc(`${GROUP}/messages/img_intruder`)
    .set(groupImageMessage(MALLORY, "img_intruder")));
  await assertFails(testEnv.authenticatedContext(ALICE).firestore()
    .doc(`${GROUP}/messages/img_bad_path`)
    .set(groupImageMessage(ALICE, "img_bad_path", {
      thumbPath: "chatMedia/g1/someone_else_thumb.jpg",
    })));
  await assertFails(testEnv.authenticatedContext(ALICE).firestore()
    .doc(`${GROUP}/messages/img_long_caption`)
    .set(groupImageMessage(ALICE, "img_long_caption", {
      caption: "x".repeat(1001),
    })));
});

test("groups message: member can send text with server timestamp; messages are immutable", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const path = `${GROUP}/messages/m2`;

  await assertSucceeds(alice.doc(path).set(groupTextMessage(ALICE)));
  await assertFails(alice.doc(path).set({ text: "edited" }, { merge: true }));
  await assertFails(alice.doc(path).delete());
});

test("groups message: valid replyTo shape is accepted on text and image creates", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${GROUP}/messages/reply_text`)
    .set(groupTextMessage(ALICE, { replyTo: replyTo() })));
  await assertSucceeds(alice.doc(`${GROUP}/messages/reply_image`)
    .set(groupImageMessage(ALICE, "reply_image", {
      replyTo: replyTo({ preview: "Voice message", type: "voice" }),
    })));
});

test("groups message: forwarded flag is allowed only as a boolean on text and image creates", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${GROUP}/messages/forward_text`)
    .set(groupTextMessage(ALICE, { forwarded: true })));
  await assertSucceeds(alice.doc(`${GROUP}/messages/forward_image`)
    .set(groupImageMessage(ALICE, "forward_image", { forwarded: true })));
  await assertFails(alice.doc(`${GROUP}/messages/forward_bad`)
    .set(groupTextMessage(ALICE, { forwarded: "yes" })));
});

test("groups message: bounded link previews are accepted and unsafe ones rejected", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${GROUP}/messages/link_ok`)
    .set(groupTextMessage(ALICE, { linkPreview: linkPreview() })));
  await assertFails(alice.doc(`${GROUP}/messages/link_http`)
    .set(groupTextMessage(ALICE, {
      linkPreview: linkPreview({ url: "http://example.com" }),
    })));
  await assertFails(alice.doc(`${GROUP}/messages/link_extra`)
    .set(groupTextMessage(ALICE, { linkPreview: linkPreview({ extra: "x" }) })));
});

test("groups message: voice docs require a matching .m4a path and bounded duration", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertSucceeds(alice.doc(`${GROUP}/messages/voice_ok`)
    .set(groupVoiceMessage(ALICE, "voice_ok")));
  await assertFails(alice.doc(`${GROUP}/messages/voice_wrong_path`)
    .set(groupVoiceMessage(ALICE, "other")));
  await assertFails(alice.doc(`${GROUP}/messages/voice_long`)
    .set(groupVoiceMessage(ALICE, "voice_long", { durationMs: 300_001 })));
  await assertFails(mallory.doc(`${GROUP}/messages/voice_intruder`)
    .set(groupVoiceMessage(MALLORY, "voice_intruder")));
});

test("groups message: malformed replyTo is rejected", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const extra = replyTo();
  extra.note = "forged";
  await assertFails(alice.doc(`${GROUP}/messages/reply_extra`)
    .set(groupTextMessage(ALICE, { replyTo: extra })));
  await assertFails(alice.doc(`${GROUP}/messages/reply_long`)
    .set(groupTextMessage(ALICE, {
      replyTo: replyTo({ preview: "x".repeat(101) }),
    })));
  await assertFails(alice.doc(`${GROUP}/messages/system_reply`)
    .set(groupSystemMessage(ALICE, "created", BOB, { replyTo: replyTo() })));
});

test("groups message: member can react with only their own key", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const path = `${GROUP}/messages/react_m1`;
  await assertSucceeds(alice.doc(path).set(groupTextMessage(ALICE)));

  await assertSucceeds(alice.doc(path).update({ [`reactions.${ALICE}`]: "👍" }));
  await assertSucceeds(bob.doc(path).update({ [`reactions.${BOB}`]: "❤️" }));
  await assertFails(alice.doc(path).update({ [`reactions.${BOB}`]: "😂" }));
  await assertFails(alice.doc(path).update({ [`reactions.${ALICE}`]: "nope" }));
  await assertFails(alice.doc(path).update({
    [`reactions.${ALICE}`]: "😂",
    text: "hijacked",
  }));
});

test("groups message: non-member cannot react", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  const path = `${GROUP}/messages/react_m2`;
  await assertSucceeds(alice.doc(path).set(groupTextMessage(ALICE)));

  await assertFails(mallory.doc(path).update({ [`reactions.${MALLORY}`]: "👍" }));
});

test("groups message: member can remove their own reaction", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const path = `${GROUP}/messages/react_m3`;
  await assertSucceeds(alice.doc(path).set(groupTextMessage(ALICE)));
  await assertSucceeds(alice.doc(path).update({ [`reactions.${ALICE}`]: "👍" }));

  await assertSucceeds(alice.doc(path).update({ [`reactions.${ALICE}`]: deleteField() }));
});

test("groups message: only valid system events are accepted", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertSucceeds(alice.doc(`${GROUP}/messages/sys_ok`)
    .set(groupSystemMessage(ALICE, "created", BOB)));
  await assertFails(alice.doc(`${GROUP}/messages/sys_bad_event`)
    .set(groupSystemMessage(ALICE, "unknown", BOB)));
  await assertFails(alice.doc(`${GROUP}/messages/sys_free_text`)
    .set(groupSystemMessage(ALICE, "added", BOB, { text: "free text" })));
});

test("groups: admin can add members and edit the name; member can leave", async () => {
  await seedGroup(GROUP, { members: [ALICE], admins: [ALICE] });
  await seedPrivacy(MALLORY, { addToGroups: "everyone" });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(alice.doc(GROUP).update({ members: [ALICE, BOB] }));
  await assertSucceeds(alice.doc(GROUP).update({ members: [ALICE, BOB, MALLORY] }));
  await assertSucceeds(alice.doc(GROUP).update({ name: "Renamed group" }));
  await assertSucceeds(bob.doc(GROUP).update({
    members: [ALICE, MALLORY],
    admins: [ALICE],
  }));
});

test("groups: normal member cannot edit members, admins or name", async () => {
  await seedGroup(GROUP);
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertFails(bob.doc(GROUP).update({ name: "hijacked" }));
  await assertFails(bob.doc(GROUP).update({ members: [ALICE, BOB, MALLORY] }));
  await assertFails(bob.doc(GROUP).update({ admins: [ALICE, BOB] }));
});

test("groups: member can leave and admins stay valid", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(bob.doc(GROUP).update({
    members: [ALICE, MALLORY],
    admins: [ALICE],
  }));
});

test("groups: last admin cannot leave without promoting another member", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertFails(alice.doc(GROUP).update({ members: [BOB], admins: [] }));
  await assertSucceeds(alice.doc(GROUP).update({ members: [BOB], admins: [BOB] }));
});

test("groups: member who leaves loses access immediately", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE));
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(mallory.doc(GROUP).update({
    members: [ALICE, BOB],
    admins: [ALICE],
  }));
  await assertFails(mallory.doc(GROUP).get());
  await assertFails(mallory.doc(GROUP_MESSAGE).get());
});

test("groups: last-message refresh requires caller as sender", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(alice.doc(GROUP).update({
    lastMessage: "new last",
    lastMessageSenderId: ALICE,
    lastMessageSenderName: "alice",
    lastMessageTimestamp: serverTimestamp(),
  }));
  await assertFails(bob.doc(GROUP).update({
    lastMessage: "spoofed last",
    lastMessageSenderId: ALICE,
    lastMessageSenderName: "alice",
    lastMessageTimestamp: serverTimestamp(),
  }));
});

// Batch shapes used by GroupRepository: every group write and its message
// must be accepted atomically under the same rules.
test("groups: create + created system message commit in one batch", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const path = "groups/g_batch_create";
  const batch = writeBatch(firestore);

  batch.set(firestore.doc(path), groupData({
    createdAt: serverTimestamp(),
    lastMessageTimestamp: serverTimestamp(),
    members: [ALICE],
  }));
  batch.set(firestore.doc(`${path}/messages/sys1`),
    groupSystemMessage(ALICE, "created", ALICE));

  await assertSucceeds(batch.commit());
});

// Exact keys/values produced by GroupModel.toGroupCreateMap() and
// GroupModel.toSystemMessageMap(). Group creation is creator-only: additional
// members are added in later single-member writes.
const EXACT_MEMBERS = [ALICE];

const exactGroupPayload = (overrides = {}) => ({
  name: "Testing",
  createdBy: ALICE,
  createdAt: serverTimestamp(),
  members: EXACT_MEMBERS,
  admins: [ALICE],
  lastMessage: "",
  lastMessageSenderId: ALICE,
  lastMessageSenderName: "alice",
  lastMessageTimestamp: serverTimestamp(),
  ...overrides,
});

const exactCreatedMessage = (overrides = {}) => ({
  senderId: ALICE,
  senderName: "alice",
  timestamp: serverTimestamp(),
  type: "system",
  systemEvent: "created",
  targetUserId: ALICE,
  ...overrides,
});

const exactCreateBatch = (firestore, path, groupOverrides = {}, messageOverrides = {}) => {
  const batch = writeBatch(firestore);
  batch.set(firestore.doc(path), exactGroupPayload(groupOverrides));
  batch.set(firestore.doc(`${path}/messages/m_created`), exactCreatedMessage(messageOverrides));
  return batch;
};

test("groups: exact GroupRepository.createGroup payload commits in one batch", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(exactCreateBatch(firestore, "groups/g_exact_repository_payload")
    .commit());
});

test("groups: exact payload fails when createdBy is not auth.uid", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(exactCreateBatch(firestore, "groups/g_exact_bad_creator", {
    createdBy: BOB,
  }).commit());
});

test("groups: exact payload fails when creator is not an admin", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(exactCreateBatch(firestore, "groups/g_exact_bad_admin", {
    admins: [BOB],
  }).commit());
});

test("groups: exact payload fails when the first message spoofs senderId", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(exactCreateBatch(firestore, "groups/g_exact_spoofed_sender", {},
    { senderId: BOB }).commit());
});

test("groups: exact payload fails when multiple members are added at create", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(exactCreateBatch(firestore, "groups/g_exact_multi_member", {
    members: [ALICE, BOB, MALLORY, "dave"],
  }).commit());
});

test("groups: exact payload fails over the 50-member limit", async () => {
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const tooMany = [ALICE, ...Array.from({ length: 50 }, (_, index) => `u${index}`)];
  await assertFails(exactCreateBatch(firestore, "groups/g_exact_too_many", {
    members: tooMany,
  }).commit());
});

test("groups: text message + last-message refresh commit in one batch", async () => {
  await seedGroup(GROUP);
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const batch = writeBatch(firestore);

  batch.set(firestore.doc(`${GROUP}/messages/b1`),
    groupTextMessage(ALICE, { text: "batched hello" }));
  batch.update(firestore.doc(GROUP), {
    lastMessage: "batched hello",
    lastMessageSenderId: ALICE,
    lastMessageSenderName: "alice",
    lastMessageTimestamp: serverTimestamp(),
  });

  await assertSucceeds(batch.commit());
});

test("groups: admin add member + system message commit in one batch", async () => {
  await seedGroup(GROUP);
  await seedPrivacy(MALLORY, { addToGroups: "everyone" });
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const batch = writeBatch(firestore);

  batch.update(firestore.doc(GROUP), { members: [ALICE, BOB, MALLORY] });
  batch.set(firestore.doc(`${GROUP}/messages/a1`),
    groupSystemMessage(ALICE, "added", MALLORY));

  await assertSucceeds(batch.commit());
});

test("groups: member self-removal + system message commit in one batch", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  const firestore = testEnv.authenticatedContext(MALLORY).firestore();
  const batch = writeBatch(firestore);

  batch.update(firestore.doc(GROUP), { members: [ALICE, BOB], admins: [ALICE] });
  batch.set(firestore.doc(`${GROUP}/messages/r1`),
    groupSystemMessage(MALLORY, "removed", MALLORY));

  await assertSucceeds(batch.commit());
});

test("groups: member leave + system message commit in one batch", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  const firestore = testEnv.authenticatedContext(BOB).firestore();
  const batch = writeBatch(firestore);

  batch.update(firestore.doc(GROUP), { members: [ALICE, MALLORY], admins: [ALICE] });
  batch.set(firestore.doc(`${GROUP}/messages/l1`),
    groupSystemMessage(BOB, "left", BOB));

  await assertSucceeds(batch.commit());
});

test("groups: 1-to-1 rules remain unchanged", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(CHATROOM).get());
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/m2`).set({
    message: "still works",
    senderId: ALICE,
    timestamp: serverTimestamp(),
  }));
  await assertFails(mallory.doc(CHATROOM).get());
});

// ============================================================
// Task 2A: privacy settings and protected profile data
// ============================================================

const PRIVACY_PATH = `users/${ALICE}/settings/privacy`;

const privacyDefaults = (overrides = {}) => ({
  lastSeen: "contacts",
  profilePhoto: "contacts",
  status: "contacts",
  statusUids: [],
  readReceipts: true,
  addToGroups: "contacts",
  findByUsername: "everyone",
  linkPreviews: true,
  notifyPreview: true,
  updatedAt: serverTimestamp(),
  ...overrides,
});

const seedPrivacy = async (uid, overrides = {}) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${uid}/settings/privacy`).set({
      ...privacyDefaults(overrides),
      updatedAt: new Date(),
    });
  });
};

const seedBlock = async (ownerId, viewerId) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ownerId}/blocked/${viewerId}`).set({
      blockedUid: viewerId,
      createdAt: new Date(),
    });
  });
};

const seedProtectedDoc = async (path, data) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set({ ...data, updatedAt: new Date() });
  });
};

test("privacy settings: owner can read and write, others cannot", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(alice.doc(PRIVACY_PATH).set(privacyDefaults({ lastSeen: "nobody" })));
  assert.equal((await alice.doc(PRIVACY_PATH).get()).data().lastSeen, "nobody");
  await assertSucceeds(alice.doc(PRIVACY_PATH).set(privacyDefaults({ readReceipts: false })));

  await assertFails(bob.doc(PRIVACY_PATH).get());
  await assertFails(bob.doc(PRIVACY_PATH).set(privacyDefaults()));
  await assertFails(anon.doc(PRIVACY_PATH).get());
});

test("privacy settings: invalid enums, 51/duplicate statusUids and delete are denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(PRIVACY_PATH);

  await assertFails(ref.set(privacyDefaults({ lastSeen: "sometimes" })));
  await assertFails(ref.set(privacyDefaults({ profilePhoto: "friends" })));
  await assertFails(ref.set(privacyDefaults({ status: "everyone" })));
  await assertFails(ref.set(privacyDefaults({ addToGroups: "nobody" })));
  await assertFails(ref.set(privacyDefaults({ findByUsername: "contacts" })));
  await assertFails(ref.set(privacyDefaults({ statusUids: Array.from({ length: 51 }, (_, i) => `u${i}`) })));
  await assertFails(ref.set(privacyDefaults({ statusUids: ["alice", "alice"] })));
  await assertFails(ref.set(privacyDefaults({ updatedAt: new Date() })));
  await assertFails(ref.set(privacyDefaults({ extra: true })));

  await assertSucceeds(ref.set(privacyDefaults()));
  await assertFails(ref.delete());
});

const protectedAudienceMatrix = [
  { audience: "everyone", contact: true, stranger: true, blocked: false },
  { audience: "contacts", contact: true, stranger: false, blocked: false },
  { audience: "nobody", contact: false, stranger: false, blocked: false },
];

for (const { path, data, setting } of [
  {
    path: `users/${ALICE}/private_data/presence`,
    data: { lastSeenTimestamp: new Date() },
    setting: "lastSeen",
  },
  {
    path: `users/${ALICE}/private_data/profilePhoto`,
    data: { storagePath: "profilePics/alice.jpg" },
    setting: "profilePhoto",
  },
]) {
  test(`${setting}: audience matrix honours everyone/contacts/nobody and blocks`, async () => {
    await seedProtectedDoc(path, data);
    const owner = testEnv.authenticatedContext(ALICE).firestore();
    const contact = testEnv.authenticatedContext(BOB).firestore();
    const stranger = testEnv.authenticatedContext(MALLORY).firestore();

    for (const row of protectedAudienceMatrix) {
      await seedPrivacy(ALICE, { [setting]: row.audience });
      await assertSucceeds(owner.doc(path).get());
      if (row.contact) await assertSucceeds(contact.doc(path).get());
      else await assertFails(contact.doc(path).get());
      if (row.stranger) await assertSucceeds(stranger.doc(path).get());
      else await assertFails(stranger.doc(path).get());

      await seedBlock(ALICE, BOB);
      await assertFails(contact.doc(path).get());
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await ctx.firestore().doc(`users/${ALICE}/blocked/${BOB}`).delete();
      });
    }
  });

  test(`${setting}: list denied and only the owner may write`, async () => {
    const owner = testEnv.authenticatedContext(ALICE).firestore();
    const contact = testEnv.authenticatedContext(BOB).firestore();
    const stranger = testEnv.authenticatedContext(MALLORY).firestore();
    const write = (db) => db.doc(path).set({
      ...data,
      updatedAt: serverTimestamp(),
    });

    await assertSucceeds(write(owner));
    await assertFails(write(contact));
    await assertFails(write(stranger));
    await assertFails(contact.collection(`users/${ALICE}/private_data`).get());
    await assertFails(owner.collection(`users/${ALICE}/private_data`).get());
  });
}

// ---------------- Statuses with explicit audiences ----------------

test("status: selected audience allows listed uids, not shared-chat contacts", async () => {
  await seedPrivacy(ALICE, { status: "selected", statusUids: [MALLORY] });
  await seedStatus(STATUS_ALICE, statusData(ALICE));

  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertSucceeds(alice.doc(STATUS_ALICE).get());
  await assertFails(bob.doc(STATUS_ALICE).get());
  await assertSucceeds(mallory.doc(STATUS_ALICE).get());
});

test("status: except audience hides listed uids and blocks override selection", async () => {
  await seedPrivacy(ALICE, { status: "except", statusUids: [BOB] });
  await seedStatus(STATUS_ALICE, statusData(ALICE));

  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(bob.doc(STATUS_ALICE).get());
  await assertSucceeds(mallory.doc(STATUS_ALICE).get());

  await seedPrivacy(ALICE, { status: "selected", statusUids: [BOB, MALLORY] });
  await seedBlock(ALICE, BOB);
  await assertFails(bob.doc(STATUS_ALICE).get());
  await assertSucceeds(mallory.doc(STATUS_ALICE).get());
});

// ---------------- Read receipts ----------------

const receiptData = () => ({ readAt: new Date() });
const seedReceipt = async (path) => seedProtectedDoc(path, receiptData());

test("read receipts: owner writes only while their own receipts are enabled", async () => {
  await seedPrivacy(ALICE, { readReceipts: true });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`users/${ALICE}/readReceipts/alice_bob`).set(receiptData()));
  await assertFails(alice.doc(`users/${ALICE}/readReceipts/bad`).set({ readAt: new Date(), extra: 1 }));

  await seedPrivacy(ALICE, { readReceipts: false });
  await assertFails(alice.doc(`users/${ALICE}/readReceipts/alice_bob_off`).set(receiptData()));
});

test("read receipts: other participant needs both flags, a shared chat and no block", async () => {
  const receipt = `users/${ALICE}/readReceipts/alice_bob`;
  await seedReceipt(receipt);
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await seedPrivacy(ALICE, { readReceipts: true });
  await seedPrivacy(BOB, { readReceipts: true });
  await assertSucceeds(bob.doc(receipt).get());
  await assertFails(mallory.doc(`users/${ALICE}/readReceipts/alice_mallory`).get());

  await seedPrivacy(BOB, { readReceipts: false });
  await assertFails(bob.doc(receipt).get());
  await seedPrivacy(BOB, { readReceipts: true });
  await seedPrivacy(ALICE, { readReceipts: false });
  await assertFails(bob.doc(receipt).get());

  await seedPrivacy(ALICE, { readReceipts: true });
  await seedBlock(ALICE, BOB);
  await assertFails(bob.doc(receipt).get());
  await assertFails(bob.collection(`users/${ALICE}/readReceipts`).get());
});

test("group reads: same privacy rules through users/{uid}/groupReads/{groupId}", async () => {
  const groupRead = `users/${ALICE}/groupReads/g1`;
  await seedGroup(GROUP);
  await seedReceipt(groupRead);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await seedPrivacy(ALICE, { readReceipts: true });
  await seedPrivacy(BOB, { readReceipts: true });
  await assertSucceeds(alice.doc(groupRead).get());
  await assertSucceeds(bob.doc(groupRead).get());
  await assertFails(mallory.doc(groupRead).get());

  await seedPrivacy(BOB, { readReceipts: false });
  await assertFails(bob.doc(groupRead).get());
  await seedPrivacy(BOB, { readReceipts: true });
  await seedBlock(ALICE, BOB);
  await assertFails(bob.doc(groupRead).get());
  await assertFails(bob.collection(`users/${ALICE}/groupReads`).get());
});

// ---------------- Add to groups ----------------

test("add to groups: everyone and contacts with a chat are allowed", async () => {
  await seedGroup(GROUP, { members: [ALICE], admins: [ALICE] });
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await seedPrivacy(BOB, { addToGroups: "contacts" });
  await assertSucceeds(alice.doc(GROUP).update({ members: [ALICE, BOB] }));

  await seedPrivacy(MALLORY, { addToGroups: "everyone" });
  await assertSucceeds(alice.doc(GROUP).update({ members: [ALICE, BOB, MALLORY] }));
});

test("add to groups: strangers, blocked users and multi-adds are denied", async () => {
  await seedGroup(GROUP, { members: [ALICE], admins: [ALICE] });
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await seedPrivacy(MALLORY, { addToGroups: "contacts" });
  await assertFails(alice.doc(GROUP).update({ members: [ALICE, MALLORY] }));

  await seedPrivacy(BOB, { addToGroups: "everyone" });
  await seedBlock(BOB, ALICE);
  await assertFails(alice.doc(GROUP).update({ members: [ALICE, BOB] }));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${BOB}/blocked/${ALICE}`).delete();
  });
  await seedPrivacy(BOB, { addToGroups: "everyone" });
  await seedPrivacy(MALLORY, { addToGroups: "everyone" });
  await assertFails(alice.doc(GROUP).update({ members: [ALICE, BOB, MALLORY] }));
});

test("add to groups: non-admins cannot add members", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB], admins: [BOB] });
  await seedPrivacy(MALLORY, { addToGroups: "everyone" });
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertFails(alice.doc(GROUP).update({ members: [ALICE, BOB, MALLORY] }));
});

test("groups: create is creator-only", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(alice.doc("groups/created").set(groupData({
    members: [ALICE], admins: [ALICE],
    createdAt: serverTimestamp(), lastMessageTimestamp: serverTimestamp(),
  })));
  await assertFails(bob.doc("groups/spoofed").set(groupData({
    createdBy: ALICE, members: [ALICE], admins: [ALICE],
    createdAt: serverTimestamp(), lastMessageTimestamp: serverTimestamp(),
  })));
});

// ---------------- Username discovery and invites ----------------

test("find by username: hidden users are excluded from capped discoverable queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc("users/visible").set({
      userId: "visible", username: "Visible", usernameLower: "visible",
      usernameDiscoverable: true,
    });
    await db.doc("users/hidden").set({
      userId: "hidden", username: "Hidden", usernameLower: "hidden",
      usernameDiscoverable: false,
    });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const discoverable = query(
    collection(alice, "users"),
    where("usernameDiscoverable", "==", true),
    limit(20)
  );
  const results = await assertSucceeds(getDocs(discoverable));
  assert.ok(results.docs.some((doc) => doc.id === "visible"));
  assert.ok(!results.docs.some((doc) => doc.id === "hidden"));

  const search = query(
    collection(alice, "users"),
    where("usernameDiscoverable", "==", true),
    where("usernameLower", "==", "hidden"),
    limit(20)
  );
  assert.equal((await assertSucceeds(getDocs(search))).size, 0);
  await assertSucceeds(alice.doc("users/hidden").get());
});

test("find by username: unfiltered, unlimited and >20 queries are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/visible").set({
      userId: "visible", username: "Visible", usernameDiscoverable: true,
    });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const discoverable = where("usernameDiscoverable", "==", true);

  await assertFails(getDocs(collection(alice, "users")));
  await assertFails(getDocs(query(collection(alice, "users"), discoverable)));
  await assertFails(getDocs(query(collection(alice, "users"), discoverable, limit(21))));
  await assertSucceeds(getDocs(query(collection(alice, "users"), discoverable, limit(20))));
});

test("invites: exact code get allowed; list, short codes and bad owners denied", async () => {
  const code = "ABCDEF1234567890abcdef";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`invites/${code}`).set({ ownerUid: ALICE, createdAt: new Date() });
  });
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertSucceeds(bob.doc(`invites/${code}`).get());
  await assertFails(getDocs(collection(alice, "invites")));
  await assertFails(bob.doc("invites/short").set({
    ownerUid: ALICE, createdAt: serverTimestamp(),
  }));
  await assertFails(alice.doc("invites/BADOWNER1234567890abcd").set({
    ownerUid: BOB, createdAt: serverTimestamp(),
  }));
  await assertSucceeds(alice.doc("invites/ABCDEFGHIJKLMNOPQRSTUV").set({
    ownerUid: ALICE, createdAt: serverTimestamp(),
  }));
  await assertFails(bob.doc(`invites/${code}`).delete());
});

test("invites: pointer is owner-only and rotation deletes the old capability", async () => {
  const oldCode = "ABCDEF1234567890abcdef";
  const newCode = "ZYXWVU0987654321fedcba";
  const pointer = `users/${ALICE}/private_data/invite`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`invites/${oldCode}`).set({ ownerUid: ALICE, createdAt: new Date() });
    await db.doc(pointer).set({ code: oldCode, updatedAt: new Date() });
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(alice.doc(pointer).get());
  await assertFails(bob.doc(pointer).get());
  await assertFails(getDocs(collection(alice, `users/${ALICE}/private_data`)));
  await assertFails(bob.doc(pointer).set({ code: newCode, updatedAt: serverTimestamp() }));

  const batch = writeBatch(alice);
  batch.delete(alice.doc(`invites/${oldCode}`));
  batch.set(alice.doc(pointer), { code: newCode, updatedAt: serverTimestamp() });
  batch.set(alice.doc(`invites/${newCode}`), { ownerUid: ALICE, createdAt: serverTimestamp() });
  await assertSucceeds(batch.commit());

  const oldSnap = await assertSucceeds(bob.doc(`invites/${oldCode}`).get());
  assert.equal(oldSnap.exists, false);
  await assertSucceeds(bob.doc(`invites/${newCode}`).get());
});

// ---------------- Compatibility window ----------------

test("compatibility: legacy public profile fields remain writable by the owner", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const ref = alice.doc(`users/${ALICE}`);
  await assertSucceeds(ref.set({
    lastSeenTimestamp: new Date(),
    profilePic: "https://example.com/avatar.jpg",
    notifyPreview: false,
    generateLinkPreviews: false,
  }, { merge: true }));
  assert.equal((await ref.get()).data().notifyPreview, false);
  await assertFails(testEnv.authenticatedContext(BOB).firestore().doc(`users/${ALICE}`)
    .set({ notifyPreview: true }, { merge: true }));
});