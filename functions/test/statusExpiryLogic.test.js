"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const logic = require("../src/statusExpiryLogic");

// Minimal Firestore Timestamp-like stub with toMillis().
function timestamp(ms) {
  return { toMillis: () => ms };
}

function makeDoc(data) {
  return {
    data: () => data,
    ref: { collection: (name) => ({ get: async () => ({ docs: [] }) }) },
  };
}

test("isExpired: true when expiresAt is strictly before now", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isExpired({ expiresAt: timestamp(now - 1) }, now), true);
  assert.equal(logic.isExpired({ expiresAt: timestamp(now - 86_400_000) }, now), true);
});

test("isExpired: false when expiresAt is now or later", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isExpired({ expiresAt: timestamp(now) }, now), false);
  assert.equal(logic.isExpired({ expiresAt: timestamp(now + 1) }, now), false);
  assert.equal(logic.isExpired({ expiresAt: timestamp(now + 86_400_000) }, now), false);
});

test("isExpired: false when expiresAt is missing", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isExpired({}, now), false);
  assert.equal(logic.isExpired(null, now), false);
  assert.equal(logic.isExpired({ text: "hello" }, now), false);
});

test("isExpired: handles plain number expiresAt", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isExpired({ expiresAt: now - 1 }, now), true);
  assert.equal(logic.isExpired({ expiresAt: now }, now), false);
});

test("isExpired: rejects non-finite values", () => {
  const now = 1_700_000_000_000;
  assert.equal(logic.isExpired({ expiresAt: timestamp(NaN) }, now), false);
  assert.equal(logic.isExpired({ expiresAt: timestamp(Infinity) }, now), false);
});

test("buildDeletePlan: collects docs, image/thumb files, and views collections", () => {
  const now = 1_700_000_000_000;
  const doc1 = makeDoc({
    expiresAt: timestamp(now - 1),
    imagePath: "statusMedia/alice/s1.jpg",
    thumbPath: "statusMedia/alice/s1_thumb.jpg",
  });
  const doc2 = makeDoc({
    expiresAt: timestamp(now - 1),
    imagePath: "statusMedia/bob/s2.jpg",
    // no thumb
  });

  const plan = logic.buildDeletePlan([doc1, doc2]);

  assert.equal(plan.docs.length, 2);
  assert.equal(plan.docs[0], doc1.ref);
  assert.equal(plan.docs[1], doc2.ref);
  assert.deepEqual(plan.files, [
    "statusMedia/alice/s1.jpg",
    "statusMedia/alice/s1_thumb.jpg",
    "statusMedia/bob/s2.jpg",
  ]);
  assert.equal(plan.views.length, 2);
});

test("buildDeletePlan: skips missing or empty paths", () => {
  const doc = makeDoc({
    expiresAt: timestamp(Date.now() - 1),
    imagePath: "",
    thumbPath: null,
  });
  const plan = logic.buildDeletePlan([doc]);
  assert.deepEqual(plan.files, []);
});

test("chunk: splits into batches of at most size", () => {
  const items = [1, 2, 3, 4, 5];
  assert.deepEqual(logic.chunk(items, 2), [[1, 2], [3, 4], [5]]);
  assert.deepEqual(logic.chunk(items, 10), [[1, 2, 3, 4, 5]]);
  assert.deepEqual(logic.chunk([], 5), []);
});

test("chunk: defaults to BATCH_SIZE (450)", () => {
  const items = Array.from({ length: 901 }, (_, i) => i);
  const batches = logic.chunk(items);
  assert.equal(batches.length, 3);
  assert.equal(batches[0].length, 450);
  assert.equal(batches[1].length, 450);
  assert.equal(batches[2].length, 1);
});

test("exports: BATCH_SIZE is 450", () => {
  assert.equal(logic.BATCH_SIZE, 450);
});
