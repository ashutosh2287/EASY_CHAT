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
  });
});

const starDoc = (uid, id, data) =>
  testEnv.authenticatedContext(uid).firestore().doc(`users/${uid}/starred/${id}`).set(data);

const readStarred = (uid) =>
  testEnv.authenticatedContext(uid).firestore().collection(`users/${uid}/starred`).get();

test("starred: owner can create with valid fields and server timestamp", async () => {
  const now = Date.now();
  await assertSucceeds(starDoc("alice", "chatroom1_msg1", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello world",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: owner can create with group kind", async () => {
  await assertSucceeds(starDoc("alice", "group1_msg1", {
    conversationId: "groups/group1",
    kind: "group",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "image",
    preview: "Photo",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: non-owner cannot create", async () => {
  await assertFails(starDoc("bob", "alice_star1", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "alice",
    senderName: "Alice",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: unauthenticated create fails", async () => {
  await assertFails(
    testEnv.unauthenticatedContext().firestore().doc("users/alice/starred/test1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: serverTimestamp(),
      starredAt: serverTimestamp(),
    })
  );
});

test("starred: owner can read own starred", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertSucceeds(
    testEnv.authenticatedContext("alice").firestore().doc("users/alice/starred/s1").get()
  );
});

test("starred: non-owner cannot read", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertFails(
    testEnv.authenticatedContext("bob").firestore().doc("users/alice/starred/s1").get()
  );
});

test("starred: owner can list own starred", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertSucceeds(readStarred("alice"));
});

test("starred: non-owner cannot list", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertFails(readStarred("bob"));
});

test("starred: owner can delete own starred", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertSucceeds(
    testEnv.authenticatedContext("alice").firestore().doc("users/alice/starred/s1").delete()
  );
});

test("starred: non-owner cannot delete", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertFails(
    testEnv.authenticatedContext("bob").firestore().doc("users/alice/starred/s1").delete()
  );
});

test("starred: update is forbidden", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc("users/alice/starred/s1").set({
      conversationId: "chatrooms/alice_bob",
      kind: "chatroom",
      messageId: "msg1",
      senderId: "bob",
      senderName: "Bob",
      type: "text",
      preview: "Hello",
      timestamp: new Date(),
      starredAt: new Date(),
    });
  });
  await assertFails(
    testEnv.authenticatedContext("alice").firestore().doc("users/alice/starred/s1").update({
      preview: "Changed",
    })
  );
});

test("starred: extra field is rejected", async () => {
  await assertFails(starDoc("alice", "bad1", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
    extraField: "not allowed",
  }));
});

test("starred: missing required field is rejected", async () => {
  await assertFails(starDoc("alice", "bad2", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    // missing timestamp and starredAt
  }));
});

test("starred: oversized preview is rejected", async () => {
  await assertFails(starDoc("alice", "bad3", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "x".repeat(201),
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: oversized conversationId is rejected", async () => {
  await assertFails(starDoc("alice", "bad4", {
    conversationId: "x".repeat(129),
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: oversized messageId is rejected", async () => {
  await assertFails(starDoc("alice", "bad5", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "x".repeat(129),
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: invalid kind is rejected", async () => {
  await assertFails(starDoc("alice", "bad6", {
    conversationId: "chatrooms/alice_bob",
    kind: "invalid",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: serverTimestamp(),
  }));
});

test("starred: client-chosen starredAt is rejected", async () => {
  await assertFails(starDoc("alice", "bad7", {
    conversationId: "chatrooms/alice_bob",
    kind: "chatroom",
    messageId: "msg1",
    senderId: "bob",
    senderName: "Bob",
    type: "text",
    preview: "Hello",
    timestamp: serverTimestamp(),
    starredAt: new Date("2020-01-01"), // not serverTimestamp()
  }));
});