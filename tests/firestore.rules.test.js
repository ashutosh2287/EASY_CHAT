const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const { serverTimestamp } = require("firebase/firestore");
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

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES },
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

test("messages: update fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(MESSAGE).set({ message: "edited" }, { merge: true }));
});

test("messages: delete fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(alice.doc(MESSAGE).delete());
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