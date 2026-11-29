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
const GROUP = "groups/eventgroup";
const EVENT = `${GROUP}/messages/e1`;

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

const start = new Date(Date.now() + 24 * 60 * 60 * 1000);
const event = (overrides = {}) => ({
  senderId: ALICE,
  senderName: ALICE,
  timestamp: serverTimestamp(),
  type: "event",
  title: "Saturday hike",
  startAt: start,
  location: "Park gate",
  note: "Bring water",
  ...overrides,
});

const seedEvent = async (path, overrides = {}) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(event(overrides));
  });
};

test("events: valid create succeeds and shape limits are enforced", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  await assertSucceeds(alice.doc(EVENT).set(event()));
  await assertFails(mallory.doc(`${GROUP}/messages/e2`).set(event()));
  await assertFails(alice.doc(`${GROUP}/messages/e3`).set(event({ title: "  " })));
  await assertFails(alice.doc(`${GROUP}/messages/e4`).set(event({ title: "x".repeat(101) })));
  await assertFails(alice.doc(`${GROUP}/messages/e5`).set(event({ startAt: "tomorrow" })));
  await assertFails(alice.doc(`${GROUP}/messages/e6`).set(event({
    endAt: new Date(start.getTime() - 1000),
  })));
  await assertFails(alice.doc(`${GROUP}/messages/e7`).set(event({ location: "x".repeat(101) })));
  await assertFails(alice.doc(`${GROUP}/messages/e8`).set(event({ note: "x".repeat(501) })));
  await assertFails(alice.doc(`${GROUP}/messages/e9`).set(event({
    rsvp: { [ALICE]: "going" },
  })));
  await assertFails(alice.doc(`${GROUP}/messages/e10`).set(event({ extra: true })));
  await assertSucceeds(alice.doc(`${GROUP}/messages/e11`).set(event({
    location: "", note: "", endAt: new Date(start.getTime() + 3600000),
  })));
});

test("events: a member may change only their own RSVP and never the event details", async () => {
  await seedEvent(EVENT);
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY).firestore();

  for (const status of ["going", "maybe", "no"]) {
    await assertSucceeds(alice.doc(EVENT).update({ [`rsvp.${ALICE}`]: status }));
  }
  await assertSucceeds(bob.doc(EVENT).update({ [`rsvp.${BOB}`]: "no" }));
  await assertSucceeds(alice.doc(EVENT).update({ [`rsvp.${ALICE}`]: deleteField() }));

  await assertFails(alice.doc(EVENT).update({ [`rsvp.${BOB}`]: "going" }));
  await assertFails(mallory.doc(EVENT).update({ [`rsvp.${MALLORY}`]: "going" }));
  await assertFails(alice.doc(EVENT).update({ [`rsvp.${ALICE}`]: "yes" }));
  await assertFails(alice.doc(EVENT).update({ [`rsvp.${ALICE}`]: 1 }));
  await assertFails(alice.doc(EVENT).update({ title: "changed" }));
  await assertFails(alice.doc(EVENT).update({ startAt: new Date() }));
  await assertFails(alice.doc(EVENT).update({ location: "elsewhere" }));
  await assertFails(alice.doc(EVENT).update({ note: "new note" }));
  await assertFails(alice.doc(EVENT).update({ type: "text" }));
  await assertFails(alice.doc(EVENT).update({ [`votes.${ALICE}`]: [0] }));
});
