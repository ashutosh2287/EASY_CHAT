const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const { serverTimestamp } = require("firebase/firestore");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-easychat";
const RULES = fs.readFileSync("../app/firestore.rules", "utf8");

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
    await db.doc("users/alice").set({ userId: "alice", username: "alice" });
    await db.doc("users/bob").set({ userId: "bob", username: "bob" });
    await db.doc("users/charlie").set({ userId: "charlie", username: "charlie" });
  });
});

const viewDoc = (owner, statusId, viewer, data) =>
  testEnv.authenticatedContext(viewer).firestore().doc(`statuses/${owner}/items/${statusId}/views/${viewer}`).set(data);

const createStatus = (owner, statusId, kind = "text") =>
  testEnv.withSecurityRulesDisabled(async (ctx) => {
    const data = {
      ownerId: owner,
      kind,
      createdAt: serverTimestamp(),
      expiresAt: serverTimestamp(),
    };
    if (kind === "text") {
      data.text = "Hello world";
      data.backgroundToken = "surface";
    } else {
      data.imagePath = `statusMedia/${owner}/${statusId}.jpg`;
      data.thumbPath = `statusMedia/${owner}/${statusId}_thumb.jpg`;
      data.width = 800;
      data.height = 600;
    }
    await ctx.firestore().doc(`statuses/${owner}/items/${statusId}`).set(data);
  });

test("status reactions: viewer can add reaction to viewable status", async () => {
  await createStatus("alice", "status1", "text");
  await assertSucceeds(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "heart",
    reactedAt: serverTimestamp(),
  }));
});

test("status reactions: viewer can remove reaction (set to null)", async () => {
  await createStatus("alice", "status1", "text");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("statuses/alice/items/status1/views/bob").set({
      viewerId: "bob",
      seenAt: serverTimestamp(),
      reaction: "heart",
      reactedAt: serverTimestamp(),
    });
  });
  await assertSucceeds(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: null,
    reactedAt: null,
  }));
});

test("status reactions: viewer can change reaction", async () => {
  await createStatus("alice", "status1", "text");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("statuses/alice/items/status1/views/bob").set({
      viewerId: "bob",
      seenAt: serverTimestamp(),
      reaction: "heart",
      reactedAt: serverTimestamp(),
    });
  });
  await assertSucceeds(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "laugh",
    reactedAt: serverTimestamp(),
  }));
});

test("status reactions: owner cannot react to own status", async () => {
  await createStatus("alice", "status1", "text");
  await assertFails(viewDoc("alice", "status1", "alice", {
    viewerId: "alice",
    seenAt: serverTimestamp(),
    reaction: "heart",
    reactedAt: serverTimestamp(),
  }));
});

test("status reactions: non-viewer cannot add reaction to unviewable status", async () => {
  // Charlie is not a contact of Alice, so cannot view her status
  await createStatus("alice", "status1", "text");
  await assertFails(viewDoc("alice", "status1", "charlie", {
    viewerId: "charlie",
    seenAt: serverTimestamp(),
    reaction: "heart",
    reactedAt: serverTimestamp(),
  }));
});

test("status reactions: viewer cannot modify seenAt", async () => {
  await createStatus("alice", "status1", "text");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("statuses/alice/items/status1/views/bob").set({
      viewerId: "bob",
      seenAt: serverTimestamp(),
      reaction: "heart",
      reactedAt: serverTimestamp(),
    });
  });
  // Try to update with different seenAt
  await assertFails(
    testEnv.authenticatedContext("bob").firestore()
      .doc("statuses/alice/items/status1/views/bob")
      .update({ seenAt: serverTimestamp(), reaction: "laugh", reactedAt: serverTimestamp() })
  );
});

test("status reactions: viewer cannot modify viewerId", async () => {
  await createStatus("alice", "status1", "text");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("statuses/alice/items/status1/views/bob").set({
      viewerId: "bob",
      seenAt: serverTimestamp(),
      reaction: "heart",
      reactedAt: serverTimestamp(),
    });
  });
  await assertFails(
    testEnv.authenticatedContext("bob").firestore()
      .doc("statuses/alice/items/status1/views/bob")
      .update({ viewerId: "charlie", reaction: "laugh", reactedAt: serverTimestamp() })
  );
});

test("status reactions: invalid emoji is rejected", async () => {
  await createStatus("alice", "status1", "text");
  await assertFails(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "invalid_emoji",
    reactedAt: serverTimestamp(),
  }));
});

test("status reactions: extra fields are rejected", async () => {
  await createStatus("alice", "status1", "text");
  await assertFails(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "heart",
    reactedAt: serverTimestamp(),
    extraField: "not allowed",
  }));
});

test("status reactions: client-chosen reactedAt is rejected", async () => {
  await createStatus("alice", "status1", "text");
  await assertFails(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "heart",
    reactedAt: new Date("2020-01-01"),
  }));
});

test("status reactions: viewer can remove reaction by setting empty", async () => {
  await createStatus("alice", "status1", "text");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("statuses/alice/items/status1/views/bob").set({
      viewerId: "bob",
      seenAt: serverTimestamp(),
      reaction: "heart",
      reactedAt: serverTimestamp(),
    });
  });
  await assertSucceeds(viewDoc("alice", "status1", "bob", {
    viewerId: "bob",
    seenAt: serverTimestamp(),
    reaction: "",
    reactedAt: null,
  }));
});