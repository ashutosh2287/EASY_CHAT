const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const { deleteField, serverTimestamp, writeBatch } = require("firebase/firestore");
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

test("chatrooms: non-participant cannot hijack an existing chatroom", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();
  await assertFails(
    mallory.doc(CHATROOM).set({ userIds: [MALLORY, ALICE] }, { merge: true })
  );
});

test("messages: participant read succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(MESSAGE).get());
});

test("messages: participant create succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`${CHATROOM}/chats/m2`).set(message(ALICE)));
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

const statusData = (ownerId, overrides = {}) => ({
  ownerId,
  kind: "text",
  text: "hello status",
  backgroundToken: "primaryContainer",
  createdAt: new Date(),
  expiresAt: new Date(Date.now() + 60 * 60 * 1000),
  ...overrides,
});

const seedStatus = async (path, data) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(data);
  });
};

test("statuses: owner can post a valid text status", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(STATUS_ALICE).set(statusData(ALICE)));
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
  })));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const snapshot = await ctx.firestore().doc(path).get();
    assert.deepEqual(snapshot.data().admins, [ALICE]);
    assert.deepEqual(snapshot.data().members, [ALICE, BOB]);
  });
});

test("groups: invalid create limits are rejected", async () => {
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
  await assertFails(alice.doc("groups/g_toofew").set(groupData({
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

test("groups message: member can send text with server timestamp; messages are immutable", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const path = `${GROUP}/messages/m2`;

  await assertSucceeds(alice.doc(path).set(groupTextMessage(ALICE)));
  await assertFails(alice.doc(path).set({ text: "edited" }, { merge: true }));
  await assertFails(alice.doc(path).delete());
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

test("groups: admin can add/remove members and edit the name", async () => {
  await seedGroup(GROUP);
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertSucceeds(alice.doc(GROUP).update({
    name: "Renamed group",
    members: [ALICE, BOB, MALLORY],
  }));
  await assertSucceeds(alice.doc(GROUP).update({
    members: [ALICE, MALLORY],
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

test("groups: removed member loses access immediately", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  await seedGroupMessage(GROUP_MESSAGE, groupTextMessage(ALICE));
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(GROUP).update({ members: [ALICE, BOB] }));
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
  }));
  batch.set(firestore.doc(`${path}/messages/sys1`),
    groupSystemMessage(ALICE, "created", ALICE));

  await assertSucceeds(batch.commit());
});

// Exact keys/values produced by GroupModel.toGroupCreateMap() and
// GroupModel.toSystemMessageMap() for the reported "Testing" case (creator plus
// three selected members). The committed production baseline rules
// (HEAD:app/firestore.rules) reject this with PERMISSION_DENIED because they
// have no `match /groups` block; the local rules below accept it.
const EXACT_MEMBERS = [ALICE, BOB, MALLORY, "dave"];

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
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const batch = writeBatch(firestore);

  batch.update(firestore.doc(GROUP), { members: [ALICE, BOB, MALLORY] });
  batch.set(firestore.doc(`${GROUP}/messages/a1`),
    groupSystemMessage(ALICE, "added", MALLORY));

  await assertSucceeds(batch.commit());
});

test("groups: admin remove member + system message commit in one batch", async () => {
  await seedGroup(GROUP, { members: [ALICE, BOB, MALLORY] });
  const firestore = testEnv.authenticatedContext(ALICE).firestore();
  const batch = writeBatch(firestore);

  batch.update(firestore.doc(GROUP), { members: [ALICE, BOB] });
  batch.set(firestore.doc(`${GROUP}/messages/r1`),
    groupSystemMessage(ALICE, "removed", MALLORY));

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