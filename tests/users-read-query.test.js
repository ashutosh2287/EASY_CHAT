const { test, before, after } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const { collection, getDocs, limit, query, where } = require("firebase/firestore");
const {
  initializeTestEnvironment,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-easychat";
const RULES = fs.readFileSync("app/firestore.rules", "utf8");
const ALICE = "alice";
const OWNER = "user-block-experiment";

let testEnv;
let aliceDb;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES, host: "127.0.0.1", port: 8080 },
  });

  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${OWNER}`).set({
      username: "Block Experiment",
      usernameLower: "block experiment",
      userId: OWNER,
      usernameDiscoverable: true,
    });
    // OWNER has blocked ALICE. Public user reads must still work so that
    // search/list/whereIn queries cannot be broken or biased by a block doc.
    await db.doc(`users/${OWNER}/blocked/${ALICE}`).set({
      blockedUid: ALICE,
      createdAt: new Date(),
    });
  });

  aliceDb = testEnv.authenticatedContext(ALICE).firestore();
});

after(async () => {
  await testEnv.cleanup();
});

test("prefix query on users is not rejected when a result has blocked the viewer", async () => {
  const results = await assertSucceeds(getDocs(query(
    collection(aliceDb, "users"),
    where("usernameLower", ">=", "block"),
    where("usernameLower", "<", "block\uf8ff"),
    where("usernameDiscoverable", "==", true),
    limit(20)
  )));
  assert.ok(results.docs.some((d) => d.id === OWNER));
});

test("users list query is not rejected when a document has blocked the viewer", async () => {
  const results = await assertSucceeds(getDocs(query(
    collection(aliceDb, "users"),
    where("usernameDiscoverable", "==", true),
    limit(20)
  )));
  assert.ok(results.docs.some((d) => d.id === OWNER));
});

test("whereIn query on users is not rejected when a result has blocked the viewer", async () => {
  const results = await assertSucceeds(getDocs(query(
    collection(aliceDb, "users"),
    where("userId", "in", [OWNER]),
    where("usernameDiscoverable", "==", true),
    limit(20)
  )));
  assert.ok(results.docs.some((d) => d.id === OWNER));
});
