const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const { deleteField, serverTimestamp } = require("firebase/firestore");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-easychat";
const RULES = fs.readFileSync("app/firestore.rules", "utf8");
const ALICE = "alice";
const BOB = "bob";
const GROUP = "groups/pingroup";

let testEnv;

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
    for (const uid of [ALICE, BOB]) {
      await db.doc(`users/${uid}`).set({ userId: uid, username: uid });
    }
    await db.doc(GROUP).set({
      name: "Squad",
      createdBy: ALICE,
      createdAt: new Date(),
      members: [ALICE, BOB],
      admins: [ALICE],
      lastMessage: "",
      lastMessageSenderId: ALICE,
      lastMessageSenderName: ALICE,
      lastMessageTimestamp: new Date(),
    });
    await db.doc(`${GROUP}/messages/m1`).set({
      senderId: ALICE,
      senderName: ALICE,
      timestamp: new Date(),
      type: "text",
      text: "hello",
    });
  });
});

const updateGroup = (uid, data) =>
  testEnv.authenticatedContext(uid).firestore().doc(GROUP).update(data);

const sendText = (uid, id) =>
  testEnv.authenticatedContext(uid).firestore().doc(`${GROUP}/messages/${id}`).set({
    senderId: uid,
    senderName: uid,
    timestamp: serverTimestamp(),
    type: "text",
    text: "hi",
  });

test("pinning: admins may pin only an existing message and may clear the pin", async () => {
  await assertSucceeds(updateGroup(ALICE, { pinnedMessageId: "m1" }));
  await assertFails(updateGroup(ALICE, { pinnedMessageId: "missing" }));
  await assertFails(updateGroup(ALICE, { pinnedMessageId: 1 }));
  await assertFails(updateGroup(BOB, { pinnedMessageId: "m1" }));
  await assertSucceeds(updateGroup(ALICE, { pinnedMessageId: null }));
  await assertSucceeds(updateGroup(ALICE, { pinnedMessageId: deleteField() }));
});

test("description: admins may edit up to 200 characters; members may not", async () => {
  await assertSucceeds(updateGroup(ALICE, { description: "Weekend plans" }));
  await assertFails(updateGroup(ALICE, { description: "x".repeat(201) }));
  await assertFails(updateGroup(ALICE, { description: 7 }));
  await assertFails(updateGroup(BOB, { description: "intruder" }));
  await assertSucceeds(updateGroup(ALICE, { description: null }));
});

test("roles: admins promote and demote members but cannot demote themselves", async () => {
  await assertFails(updateGroup(BOB, { admins: [ALICE, BOB] }));
  await assertFails(updateGroup(ALICE, { admins: [BOB] }));
  await assertFails(updateGroup(ALICE, { admins: [ALICE, "intruder"] }));
  await assertSucceeds(updateGroup(ALICE, { admins: [ALICE, BOB] }));
  await assertSucceeds(updateGroup(BOB, { description: "promoted" }));
  await assertSucceeds(updateGroup(ALICE, { admins: [ALICE] }));
});

test("adminsOnly: only admins toggle it, and then only admins post content", async () => {
  await assertFails(updateGroup(BOB, { adminsOnly: true }));
  await assertFails(updateGroup(ALICE, { adminsOnly: "yes" }));
  await assertSucceeds(updateGroup(ALICE, { adminsOnly: true }));

  await assertSucceeds(sendText(ALICE, "from-admin"));
  await assertFails(sendText(BOB, "from-member"));
  await assertFails(testEnv.authenticatedContext(BOB).firestore()
    .doc(`${GROUP}/messages/spoofed-system`).set({
      senderId: BOB,
      senderName: BOB,
      timestamp: serverTimestamp(),
      type: "system",
      systemEvent: "added",
      targetUserId: BOB,
    }));

  // A standalone "left" message is no longer enough: the same batch must remove
  // the author from the group.
  await assertFails(testEnv.authenticatedContext(BOB).firestore()
    .doc(`${GROUP}/messages/fake-leave`).set({
      senderId: BOB,
      senderName: BOB,
      timestamp: serverTimestamp(),
      type: "system",
      systemEvent: "left",
      targetUserId: BOB,
    }));

  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const leaveBatch = bobDb.batch();
  leaveBatch.update(bobDb.doc(GROUP), { members: [ALICE] });
  leaveBatch.set(bobDb.doc(`${GROUP}/messages/real-leave`), {
    senderId: BOB,
    senderName: BOB,
    timestamp: serverTimestamp(),
    type: "system",
    systemEvent: "left",
    targetUserId: BOB,
  });
  await assertSucceeds(leaveBatch.commit());

  // Restore membership for the rest of the assertions.
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(GROUP).update({ members: [ALICE, BOB] });
  });

  await assertSucceeds(updateGroup(ALICE, { adminsOnly: false }));
  await assertSucceeds(sendText(BOB, "after-off"));
});
