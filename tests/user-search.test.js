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
const AYUSH_UID = "user-ayush";
const LEGACY_UID = "user-legacy";

let testEnv;
let aliceDb;

// Every test below is read-only, so seed once and share a single
// authenticated context instead of creating a Firebase app per call.
before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES, host: "127.0.0.1", port: 8080 },
  });

  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${AYUSH_UID}`).set({
      username: "Ayush",
      usernameLower: "ayush",
      userId: AYUSH_UID,
      usernameDiscoverable: true,
    });
    // A user created before usernameLower existed: no usernameLower field.
    await db.doc(`users/${LEGACY_UID}`).set({
      username: "Ayush Legacy",
      userId: LEGACY_UID,
      usernameDiscoverable: true,
    });
  });

  aliceDb = testEnv.authenticatedContext(ALICE).firestore();
});

after(async () => {
  await testEnv.cleanup();
});

// Mirrors the exact query shape UserRepository.searchUsers() builds.
function searchUsersQuery(db, searchTerm) {
  const lower = searchTerm.toLowerCase();
  return query(
    collection(db, "users"),
    where("usernameLower", ">=", lower),
    where("usernameLower", "<", lower + "\uf8ff"),
    where("usernameDiscoverable", "==", true),
    limit(20)
  );
}

async function searchUsernames(searchTerm) {
  const snapshot = await assertSucceeds(getDocs(searchUsersQuery(aliceDb, searchTerm)));
  return snapshot.docs.map((doc) => doc.data().username);
}

test('search "Ayush" matches stored username "Ayush"', async () => {
  assert.deepStrictEqual(await searchUsernames("Ayush"), ["Ayush"]);
});

test('search "ayush" matches stored username "Ayush"', async () => {
  assert.deepStrictEqual(await searchUsernames("ayush"), ["Ayush"]);
});

test('search "AYUSH" matches stored username "Ayush"', async () => {
  assert.deepStrictEqual(await searchUsernames("AYUSH"), ["Ayush"]);
});

test('prefix search "Ayu" matches stored username "Ayush"', async () => {
  assert.deepStrictEqual(await searchUsernames("Ayu"), ["Ayush"]);
});

test('search "Zara" returns no results', async () => {
  assert.deepStrictEqual(await searchUsernames("Zara"), []);
});

test('search result preserves the original username for display', async () => {
  const snapshot = await assertSucceeds(
    getDocs(searchUsersQuery(aliceDb, "ayush"))
  );

  assert.strictEqual(snapshot.docs.length, 1);
  const data = snapshot.docs[0].data();
  assert.strictEqual(data.username, "Ayush");
  assert.strictEqual(data.usernameLower, "ayush");
});

test('user without usernameLower is not matched until backfilled', async () => {
  const snapshot = await assertSucceeds(
    getDocs(
      query(
        collection(aliceDb, "users"),
        where("usernameLower", ">=", "ayush legacy"),
        where("usernameLower", "<", "ayush legacy\uf8ff"),
        where("usernameDiscoverable", "==", true),
        limit(20)
      )
    )
  );

  assert.deepStrictEqual(snapshot.docs.map((d) => d.data().username), []);
});

test('authenticated users can read the users collection', async () => {
  await assertSucceeds(getDocs(query(
    collection(aliceDb, "users"),
    where("usernameDiscoverable", "==", true),
    limit(20)
  )));
});

test('unauthenticated search is denied', async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assert.rejects(() => getDocs(searchUsersQuery(db, "ayush")));
});
