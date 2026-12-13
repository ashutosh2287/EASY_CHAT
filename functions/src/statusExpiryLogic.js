"use strict";

// Pure expiry-cleanup decisions for status media.
// No Firebase imports here so node:test can cover every branch without an
// emulator or credentials. The Admin SDK side (index.js) calls these and
// performs the actual deletes.

const BATCH_SIZE = 450;
const EXPIRY_MS = 24 * 60 * 60 * 1000;

/** True when a status document's expiresAt is strictly before now. */
function isExpired(data, nowMs) {
  const expiresAt = data && data.expiresAt;
  if (expiresAt == null) {
    return false;
  }
  const ms = expiresAt && typeof expiresAt.toMillis === "function"
    ? expiresAt.toMillis()
    : Number(expiresAt);
  return Number.isFinite(ms) && ms < nowMs;
}

/** Given expired status docs, build a plan of what to delete:
 *  - each status doc itself
 *  - its views subcollection
 *  - its image + thumb Storage files
 * Returns { docs, files, views } arrays keyed for the Admin SDK caller.
 */
function buildDeletePlan(docs) {
  const plan = { docs: [], files: [], views: [] };
  for (const doc of docs) {
    const data = doc.data() || {};
    plan.docs.push(doc.ref);
    const imagePath = data.imagePath;
    const thumbPath = data.thumbPath;
    if (typeof imagePath === "string" && imagePath.length > 0) {
      plan.files.push(imagePath);
    }
    if (typeof thumbPath === "string" && thumbPath.length > 0) {
      plan.files.push(thumbPath);
    }
    plan.views.push(doc.ref.collection("views"));
  }
  return plan;
}

/** Splits an array into batches of at most size. */
function chunk(items, size = BATCH_SIZE) {
  const list = Array.isArray(items) ? items : [];
  const limit = Number.isInteger(size) && size > 0 ? size : BATCH_SIZE;
  const batches = [];
  for (let index = 0; index < list.length; index += limit) {
    batches.push(list.slice(index, index + limit));
  }
  return batches;
}

module.exports = {
  BATCH_SIZE,
  EXPIRY_MS,
  isExpired,
  buildDeletePlan,
  chunk,
};
