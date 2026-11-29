"use strict";

// Pure helpers for keeping avatarAccess.allowedUids in step with 1:1 contacts.
const MAX_ALLOWED_UIDS = 200;

function validUid(value) {
  return typeof value === "string" && value.length > 0;
}

function roomUsers(room) {
  const ids = room && Array.isArray(room.userIds)
    ? [...new Set(room.userIds.filter(validUid))]
    : [];
  return ids.length === 2 ? ids : null;
}

function roomHasUsers(room, a, b) {
  const ids = roomUsers(room);
  return Boolean(ids && ids.includes(a) && ids.includes(b) && a !== b);
}

function accessPairs(room) {
  const ids = roomUsers(room);
  if (!ids) {
    return [];
  }
  return [
    { ownerUid: ids[0], otherUid: ids[1] },
    { ownerUid: ids[1], otherUid: ids[0] },
  ];
}

function blockPairs(ownerUid, blockedUid) {
  if (!validUid(ownerUid) || !validUid(blockedUid) || ownerUid === blockedUid) {
    return [];
  }
  return [
    { ownerUid, otherUid: blockedUid },
    { ownerUid: blockedUid, otherUid: ownerUid },
  ];
}

function isContactsAccess(access) {
  return Boolean(
    access
    && validUid(access.ownerUid)
    && access.audience === "contacts"
  );
}

function normalizeAllowed(ownerUid, list) {
  const source = Array.isArray(list) ? list : [];
  const seen = new Set();
  const result = [];
  for (const uid of source) {
    if (!validUid(uid) || uid === ownerUid || seen.has(uid)) {
      continue;
    }
    seen.add(uid);
    result.push(uid);
  }
  return result;
}

function addAllowed(ownerUid, list, otherUid, max = MAX_ALLOWED_UIDS) {
  const current = normalizeAllowed(ownerUid, list);
  if (!validUid(ownerUid) || !validUid(otherUid) || ownerUid === otherUid) {
    return current;
  }
  if (current.includes(otherUid) || current.length >= max) {
    return current;
  }
  return [...current, otherUid];
}

function removeAllowed(ownerUid, list, otherUid) {
  return normalizeAllowed(ownerUid, list).filter((uid) => uid !== otherUid);
}

function changed(before, after) {
  return before.length !== after.length
         || before.some((uid, index) => uid !== after[index]);
}

module.exports = {
  MAX_ALLOWED_UIDS,
  validUid,
  roomUsers,
  roomHasUsers,
  accessPairs,
  blockPairs,
  isContactsAccess,
  normalizeAllowed,
  addAllowed,
  removeAllowed,
  changed,
};
