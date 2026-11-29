"use strict";

const { describe, test } = require("node:test");
const assert = require("node:assert/strict");

const logic = require("../src/notificationLogic");

describe("isNotifiable", () => {
  test("skips the sender", () => {
    assert.equal(logic.isNotifiable("alice", "alice", { type: "chat" }), false);
  });

  test("skips system messages", () => {
    assert.equal(logic.isNotifiable("alice", "bob", { type: "system", system: true }), false);
  });

  test("allows a distinct recipient", () => {
    assert.equal(logic.isNotifiable("alice", "bob", { type: "chat" }), true);
  });

  test("suppresses a recipient who blocked the sender", () => {
    assert.equal(logic.isNotifiable("alice", "bob", { type: "chat" }, true), false);
  });
});

describe("buildRecipients", () => {
  test("1-to-1 resolves only the other user", () => {
    const recipients = logic.buildRecipients({
      type: "chat",
      senderId: "alice",
      members: ["alice", "bob"],
      userPrefs: {
        alice: { token: "token-alice" },
        bob: { token: "token-bob" },
      },
    });

    assert.deepEqual(recipients, [
      { uid: "bob", token: "token-bob", notifyPreview: true },
    ]);
  });

  test("group with 3 members excludes the sender and de-duplicates", () => {
    const recipients = logic.buildRecipients({
      type: "group",
      senderId: "alice",
      members: ["alice", "bob", "carol", "bob"],
      userPrefs: {
        alice: { token: "token-alice" },
        bob: { token: "token-bob" },
        carol: { token: "token-carol" },
      },
    });

    assert.deepEqual(recipients.map((recipient) => recipient.uid), ["bob", "carol"]);
  });

  test("system message produces no recipients", () => {
    const recipients = logic.buildRecipients({
      type: "group",
      senderId: "alice",
      members: ["alice", "bob"],
      userPrefs: { bob: { token: "token-bob" } },
      chatMeta: { type: "group", system: true },
    });

    assert.deepEqual(recipients, []);
  });

  test("missing token is skipped", () => {
    const recipients = logic.buildRecipients({
      type: "chat",
      senderId: "alice",
      members: ["alice", "bob"],
      userPrefs: { bob: { token: "" } },
    });

    assert.deepEqual(recipients, []);
  });

  test("missing notifyPreview defaults to true", () => {
    const recipients = logic.buildRecipients({
      type: "chat",
      senderId: "alice",
      members: ["bob"],
      userPrefs: { bob: { token: "token-bob" } },
    });

    assert.equal(recipients[0].notifyPreview, true);
  });

  test("blocked recipient is skipped while other recipients stay", () => {
    const recipients = logic.buildRecipients({
      type: "group",
      senderId: "alice",
      members: ["bob", "carol"],
      userPrefs: {
        bob: { token: "token-bob", blocksSender: true },
        carol: { token: "token-carol", blocksSender: false },
      },
    });

    assert.deepEqual(recipients.map((recipient) => recipient.uid), ["carol"]);
  });
});

describe("buildPayload", () => {
  const base = {
    type: "chat",
    senderId: "alice",
    senderName: "Alice",
    chatroomId: "alice_bob",
    messageId: "m1",
    text: "hello",
  };

  test("long text is truncated to 100 characters", () => {
    const payload = logic.buildPayload({ ...base, text: "x".repeat(160) });
    assert.equal(payload.bodyPreview.length, 100);
  });

  test("notifyPreview false hides the text", () => {
    const payload = logic.buildPayload({ ...base, notifyPreview: false });
    assert.equal(payload.bodyPreview, "New message");
  });

  test("non-text messages use a type label", () => {
    assert.equal(
      logic.buildPayload({ ...base, text: "", messageType: "image" }).bodyPreview,
      "Photo"
    );
    assert.equal(
      logic.buildPayload({ ...base, text: "", messageType: "voice" }).bodyPreview,
      "Voice message"
    );
  });

  test("data values are strings and group fields are present", () => {
    const payload = logic.buildPayload({
      ...base,
      type: "group",
      chatroomId: "",
      groupId: "g1",
      groupName: "Weekend",
    });

    assert.equal(payload.type, "group");
    assert.equal(payload.chatroomId, "");
    assert.equal(payload.groupId, "g1");
    assert.equal(payload.groupName, "Weekend");
    Object.values(payload).forEach((value) => assert.equal(typeof value, "string"));
  });
});

describe("buildMessages", () => {
  test("masks preview per recipient without changing others", () => {
    const payload = logic.buildPayload({
      type: "group",
      senderId: "alice",
      senderName: "Alice",
      groupId: "g1",
      groupName: "Weekend",
      text: "secret",
      messageId: "m1",
    });
    const messages = logic.buildMessages(
      [
        { uid: "bob", token: "t1", notifyPreview: false },
        { uid: "carol", token: "t2", notifyPreview: true },
      ],
      payload
    );

    assert.equal(messages[0].data.bodyPreview, "New message");
    assert.equal(messages[1].data.bodyPreview, "secret");
    assert.equal(messages[0].android.priority, "high");
    assert.equal(messages[0].notification, undefined);
  });
});

describe("notifyPreviewFromPrivacy", () => {
  test("missing privacy doc keeps previews enabled", () => {
    assert.equal(logic.notifyPreviewFromPrivacy(null), true);
    assert.equal(logic.notifyPreviewFromPrivacy(undefined), true);
  });

  test("missing flag keeps previews enabled", () => {
    assert.equal(logic.notifyPreviewFromPrivacy({}), true);
  });

  test("honours an explicit opt-out from the privacy doc", () => {
    assert.equal(logic.notifyPreviewFromPrivacy({ notifyPreview: false }), false);
    assert.equal(logic.notifyPreviewFromPrivacy({ notifyPreview: true }), true);
  });
});

describe("batching and cleanup", () => {
  test("chunks into batches of at most 500", () => {
    const batches = logic.chunk(new Array(1001).fill("x"));
    assert.deepEqual(batches.map((batch) => batch.length), [500, 500, 1]);
  });

  test("only stale-token errors trigger cleanup", () => {
    assert.equal(
      logic.isInvalidTokenError({ code: "messaging/registration-token-not-registered" }),
      true
    );
    assert.equal(logic.isInvalidTokenError({ code: "messaging/invalid-argument" }), true);
    assert.equal(logic.isInvalidTokenError({ code: "messaging/quota-exceeded" }), false);
  });
});
