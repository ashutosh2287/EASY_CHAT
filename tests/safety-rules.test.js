const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const {
  collection,
  getDocs,
  serverTimestamp,
} = require("firebase/firestore");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-easychat";
const RULES = fs.readFileSync("app/firestore.rules", "utf8");

const ALICE = "alice";
const BOB = "bob";
const MALLORY = "mallory";
const CHATROOM = `chatrooms/${ALICE}_${BOB}`;
const STATUS_ALICE = `statuses/${ALICE}/items/s1`;
const BLOCK = `users/${ALICE}/blocked/${BOB}`;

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
    for (const uid of [ALICE, BOB, MALLORY]) {
      await db.doc(`users/${uid}`).set({ userId: uid, username: uid });
    }
    await db.doc(CHATROOM).set({ userIds: [ALICE, BOB], lastMessage: "" });
    await db.doc(STATUS_ALICE).set({
      ownerId: ALICE,
      kind: "text",
      text: "hello status",
      backgroundToken: "primaryContainer",
      createdAt: new Date(),
      expiresAt: new Date(Date.now() + 60 * 60 * 1000),
    });
  });
});

const blockData = (blockedUid) => ({ blockedUid, createdAt: serverTimestamp() });

// ---------------- Block list ----------------

test("block: owner can create, list, get and delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(BLOCK).set(blockData(BOB)));
  await assertSucceeds(alice.doc(BLOCK).get());
  await assertSucceeds(getDocs(collection(alice, `users/${ALICE}/blocked`)));
  await assertSucceeds(alice.doc(BLOCK).delete());
});

test("block: non-owner cannot read, create or delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(BLOCK).set(blockData(BOB)));
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(BLOCK).get());
  await assertFails(getDocs(collection(bob, `users/${ALICE}/blocked`)));
  await assertFails(bob.doc(`users/${ALICE}/blocked/${MALLORY}`).set(blockData(MALLORY)));
  await assertFails(bob.doc(BLOCK).delete());
});

test("block: strict shape and no self-block or update", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(BLOCK).set({ blockedUid: BOB }));
  await assertFails(alice.doc(BLOCK).set({ blockedUid: MALLORY, createdAt: serverTimestamp() }));
  await assertFails(alice.doc(`users/${ALICE}/blocked/${ALICE}`).set(blockData(ALICE)));
  await assertFails(alice.doc(BLOCK).set({ blockedUid: BOB, createdAt: serverTimestamp(), extra: 1 }));

  await assertSucceeds(alice.doc(BLOCK).set(blockData(BOB)));
  await assertFails(alice.doc(BLOCK).set({ blockedUid: BOB, createdAt: serverTimestamp() }));
});

// ---------------- Reports ----------------

const REPORT = `reports/${ALICE}_${BOB}`;
const reportData = (overrides = {}) => ({
  reporterId: ALICE,
  reportedUserId: BOB,
  reason: "spam",
  createdAt: serverTimestamp(),
  ...overrides,
});

test("report: valid create succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(REPORT).set(reportData({
    note: "x".repeat(500),
    chatroomId: CHATROOM,
    messageId: "m1",
    messageText: "y".repeat(1000),
  })));
});

test("report: spoofed reporter and bad shapes are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc("reports/spoofed").set(reportData({ reporterId: BOB })));
  await assertFails(alice.doc("reports/self").set(reportData({ reportedUserId: ALICE })));
  await assertFails(alice.doc("reports/badreason").set(reportData({ reason: "rude" })));
  await assertFails(alice.doc("reports/longnote").set(reportData({ note: "x".repeat(501) })));
  await assertFails(alice.doc("reports/longtext").set(reportData({
    messageId: "m1", messageText: "x".repeat(1001),
  })));
  await assertFails(alice.doc("reports/textwithoutid").set(reportData({ messageText: "hi" })));
  await assertFails(alice.doc("reports/bothids").set(reportData({
    chatroomId: CHATROOM, groupId: "g1",
  })));
  await assertFails(alice.doc("reports/extra").set(reportData({ secret: 1 })));
});

test("report: clients cannot read, update or delete", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(REPORT).set(reportData());
  });
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(REPORT).get());
  await assertFails(getDocs(collection(alice, "reports")));
  await assertFails(alice.doc(REPORT).set(reportData({ note: "changed" })));
  await assertFails(alice.doc(REPORT).delete());
});

test("report: unauthenticated create fails", async () => {
  const anon = testEnv.unauthenticatedContext().firestore();
  await assertFails(anon.doc(REPORT).set(reportData({ reporterId: ALICE })));
});

// ---------------- Status visibility after block ----------------

test("status: blocked viewer sees no status and cannot mark a view", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(BLOCK).set(blockData(BOB)));

  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bob.doc(STATUS_ALICE).get());
  await assertFails(bob.doc(`${STATUS_ALICE}/views/${BOB}`).set({
    viewerId: BOB, seenAt: new Date(),
  }));
  await assertSucceeds(alice.doc(STATUS_ALICE).get());
});

test("status: unblock restores visibility", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(BLOCK).set(blockData(BOB)));
  await assertSucceeds(alice.doc(BLOCK).delete());

  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
});

test("status: blocking someone else does not affect other contacts", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.doc(`users/${ALICE}/blocked/${MALLORY}`).set(blockData(MALLORY)));
  const bob = testEnv.authenticatedContext(BOB).firestore();
  await assertSucceeds(bob.doc(STATUS_ALICE).get());
});
