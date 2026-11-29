const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const { serverTimestamp, deleteField } = require("firebase/firestore");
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
const GROUP = "groups/pollgroup";
const POLL = `${GROUP}/messages/p1`;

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
  });
});

const poll = (overrides = {}) => ({
  senderId: ALICE,
  senderName: ALICE,
  timestamp: serverTimestamp(),
  type: "poll",
  question: "Which day works?",
  options: ["Saturday", "Sunday"],
  multiChoice: false,
  anonymous: false,
  ...overrides,
});

const seedPoll = async (path, overrides = {}) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(poll(overrides));
  });
};

test("polls: valid create succeeds and shape limits are enforced", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(POLL).set(poll()));
  await assertFails(mallory.doc(`${GROUP}/messages/p2`).set(poll()));
  await assertFails(alice.doc(`${GROUP}/messages/p3`).set(poll({ question: "x".repeat(201) })));
  await assertFails(alice.doc(`${GROUP}/messages/p4`).set(poll({ question: "   " })));
  await assertFails(alice.doc(`${GROUP}/messages/p5`).set(poll({ options: ["only one"] })));
  await assertFails(alice.doc(`${GROUP}/messages/p6`).set(poll({
    options: ["1", "2", "3", "4", "5", "6", "7"],
  })));
  await assertFails(alice.doc(`${GROUP}/messages/p7`).set(poll({ options: ["ok", "x".repeat(61)] })));
  await assertFails(alice.doc(`${GROUP}/messages/p8`).set(poll({ options: ["ok", "  "] })));
  await assertFails(alice.doc(`${GROUP}/messages/p9`).set(poll({ closesAt: new Date(Date.now() - 1000) })));
  await assertFails(alice.doc(`${GROUP}/messages/p10`).set(poll({ votes: { [ALICE]: [0] } })));
  await assertFails(alice.doc(`${GROUP}/messages/p11`).set(poll({ extra: true })));
  await assertFails(alice.doc(`${GROUP}/messages/p12`).set(poll({ multiChoice: null })));
});

test("polls: a member may change only their own vote and never the poll content", async () => {
  await seedPoll(POLL);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(POLL).update({ [`votes.${ALICE}`]: [0] }));
  await assertSucceeds(bob.doc(POLL).update({ [`votes.${BOB}`]: [1] }));
  await assertSucceeds(alice.doc(POLL).update({ [`votes.${ALICE}`]: [1] }));
  await assertSucceeds(alice.doc(POLL).update({ [`votes.${ALICE}`]: deleteField() }));

  await assertFails(alice.doc(POLL).update({ [`votes.${BOB}`]: [0] }));
  await assertFails(mallory.doc(POLL).update({ [`votes.${MALLORY}`]: [0] }));
  await assertFails(alice.doc(POLL).update({ question: "changed" }));
  await assertFails(alice.doc(POLL).update({ options: ["a", "b", "c"] }));
  await assertFails(alice.doc(POLL).update({ multiChoice: true }));
  await assertFails(alice.doc(POLL).update({ type: "text" }));
});

test("polls: vote shapes respect single/multi choice, indexes and duplicates", async () => {
  await seedPoll(POLL);
  await seedPoll(`${GROUP}/messages/multi`, { multiChoice: true, options: ["a", "b", "c"] });
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [0, 1] }));
  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [2] }));
  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [-1] }));
  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [] }));
  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [0, 0] }));
  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: ["0"] }));

  await assertSucceeds(alice.doc(`${GROUP}/messages/multi`).update({ [`votes.${ALICE}`]: [0, 2] }));
  await assertFails(alice.doc(`${GROUP}/messages/multi`).update({ [`votes.${ALICE}`]: [0, 0] }));
  await assertFails(alice.doc(`${GROUP}/messages/multi`).update({ [`votes.${ALICE}`]: [3] }));
});

test("polls: voting closes at closesAt and anonymous polls store the same votes", async () => {
  await seedPoll(POLL, { closesAt: new Date(Date.now() - 1000) });
  await seedPoll(`${GROUP}/messages/anon`, { anonymous: true });
  const alice = testEnv.authenticatedContext(ALICE).firestore();

  await assertFails(alice.doc(POLL).update({ [`votes.${ALICE}`]: [0] }));
  await assertSucceeds(alice.doc(`${GROUP}/messages/anon`).update({ [`votes.${ALICE}`]: [0] }));
  const snapshot = await assertSucceeds(alice.doc(`${GROUP}/messages/anon`).get());
  assert.equal(snapshot.data().anonymous, true);
  assert.deepEqual(snapshot.data().votes[ALICE], [0]);
});
