"use strict";

/**
 * Pure notification decisions. No Firebase imports here so the rules can be
 * unit-tested without an emulator or credentials. Phase 0C can add block checks
 * to isNotifiable without touching the triggers.
 */

const MAX_PREVIEW_LENGTH = 100;
const MAX_BATCH_SIZE = 500;
const DEFAULT_PREVIEW = "New message";

const TYPE_LABELS = Object.freeze({
  image: "Photo",
  photo: "Photo",
  audio: "Voice message",
  voice: "Voice message",
  video: "Video",
  file: "Document",
  document: "Document",
});

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-argument",
]);

function asString(value) {
  return typeof value === "string" ? value : "";
}

function truncate(value, maxLength = MAX_PREVIEW_LENGTH) {
  const text = asString(value);
  return text.length <= maxLength ? text : text.slice(0, maxLength);
}

/** Text wins; otherwise use a label for non-text message types. */
function previewFor(text, messageType) {
  const trimmed = asString(text).trim();
  if (trimmed) {
    return truncate(trimmed);
  }
  const label = TYPE_LABELS[asString(messageType).toLowerCase()];
  return label || DEFAULT_PREVIEW;
}

/** The single place that decides whether a recipient may be notified. */
function isNotifiable(sender, recipient, chatMeta, blocksSender = false) {
  const from = asString(sender);
  const to = asString(recipient);
  if (!from || !to || from === to) {
    return false;
  }
  if (chatMeta && (chatMeta.system === true || chatMeta.type === "system")) {
    return false;
  }
  // A block is invisible to the sender: the write succeeds, only the push stops.
  if (blocksSender === true) {
    return false;
  }
  return true;
}

function buildRecipients({
  type,
  senderId,
  members = [],
  userPrefs = {},
  chatMeta = null,
} = {}) {
  const prefs = userPrefs && typeof userPrefs === "object" ? userPrefs : {};
  const meta = chatMeta || { type };
  const seen = new Set();
  const recipients = [];

  for (const candidate of Array.isArray(members) ? members : []) {
    const uid = asString(candidate);
    if (!uid || seen.has(uid)) {
      continue;
    }
    seen.add(uid);

    const pref = prefs[uid] || {};
    if (!isNotifiable(senderId, uid, meta, pref.blocksSender === true)) {
      continue;
    }

    const token = asString(pref.token);
    if (!token) {
      continue;
    }

    recipients.push({
      uid,
      token,
      notifyPreview: pref.notifyPreview !== false,
    });
  }

  return recipients;
}

/** One base payload; per-recipient previews are applied in buildMessages. */
function buildPayload({
  type,
  senderId,
  senderName,
  chatroomId,
  groupId,
  groupName,
  text,
  messageId,
  notifyPreview = true,
  messageType = "text",
} = {}) {
  return {
    type: type === "group" ? "group" : "chat",
    senderId: asString(senderId),
    senderName: asString(senderName) || asString(senderId),
    chatroomId: asString(chatroomId),
    groupId: asString(groupId),
    groupName: asString(groupName),
    bodyPreview: notifyPreview === false
      ? DEFAULT_PREVIEW
      : previewFor(text, messageType),
    messageId: asString(messageId),
  };
}

/** Data-only Android messages, one per recipient, at most 500 per sendEach. */
function buildMessages(recipients, payload) {
  return (Array.isArray(recipients) ? recipients : []).map((recipient) => {
    const data = Object.assign({}, payload, {
      bodyPreview: recipient.notifyPreview === false
        ? DEFAULT_PREVIEW
        : asString(payload && payload.bodyPreview),
    });
    return {
      token: recipient.token,
      data,
      android: { priority: "high" },
    };
  });
}

function chunk(items, size = MAX_BATCH_SIZE) {
  const list = Array.isArray(items) ? items : [];
  const limit = Number.isInteger(size) && size > 0 ? size : MAX_BATCH_SIZE;
  const batches = [];
  for (let index = 0; index < list.length; index += limit) {
    batches.push(list.slice(index, index + limit));
  }
  return batches;
}

function isInvalidTokenError(error) {
  return Boolean(error && INVALID_TOKEN_CODES.has(error.code));
}

/**
 * notifyPreview lives in users/{uid}/settings/privacy, never the public user doc.
 * A missing privacy doc (or flag) keeps the legacy default: previews are on.
 */
function notifyPreviewFromPrivacy(privacy) {
  return !privacy || privacy.notifyPreview !== false;
}

module.exports = {
  notifyPreviewFromPrivacy,
  DEFAULT_PREVIEW,
  MAX_BATCH_SIZE,
  MAX_PREVIEW_LENGTH,
  asString,
  truncate,
  previewFor,
  isNotifiable,
  buildRecipients,
  buildPayload,
  buildMessages,
  chunk,
  isInvalidTokenError,
};
