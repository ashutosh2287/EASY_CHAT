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
const FIRESTORE_RULES = fs.readFileSync("app/firestore.rules", "utf8");
const STORAGE_RULES = fs.readFileSync("app/storage.rules", "utf8");

const ALICE = "alice";
const BOB = "bob";
const MALLORY = "mallory";
const CHATROOM = "chatrooms/alice_bob";
const GROUP = "groups/g1";
const CHAT_PATH = "chatMedia/alice_bob/m1.jpg";
const GROUP_PATH = "chatMedia/g1/m2_thumb.jpg";
const GROUP_PHOTO = "groupPics/g1/photo.jpg";
const VOICE_PATH = "chatMedia/alice_bob/v1.m4a";

const jpeg = (size = 1024) => new Uint8Array(size);
let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: FIRESTORE_RULES, host: "127.0.0.1", port: 8080 },
    storage: { rules: STORAGE_RULES, host: "127.0.0.1", port: 9199 },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.clearStorage();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(CHATROOM).set({ userIds: [ALICE, BOB], lastMessage: "" });
    await db.doc(GROUP).set({
      name: "Group",
      members: [ALICE, BOB],
      admins: [ALICE],
      createdBy: ALICE,
      createdAt: new Date(),
      lastMessage: "",
      lastMessageSenderId: ALICE,
      lastMessageSenderName: "alice",
      lastMessageTimestamp: new Date(),
    });
  });
});

function upload(context, path, senderId, overrides = {}) {
  return new Promise((resolve, reject) => {
    const task = context.storage().ref(path).put(jpeg(overrides.size), {
      contentType: overrides.contentType || "image/jpeg",
      customMetadata: { senderId: overrides.senderId === undefined ? senderId : overrides.senderId },
    });
    task.then(resolve, reject);
  });
}

function uploadGroupPhoto(context, uploaderId, overrides = {}) {
  return new Promise((resolve, reject) => {
    const task = context.storage().ref(GROUP_PHOTO).put(jpeg(overrides.size), {
      contentType: overrides.contentType || "image/jpeg",
      customMetadata: {
        uploaderId: overrides.uploaderId === undefined ? uploaderId : overrides.uploaderId,
      },
    });
    task.then(resolve, reject);
  });
}

test("chatMedia: 1:1 participant can upload and read", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(upload(alice, CHAT_PATH, ALICE));
  await assertSucceeds(bob.storage().ref(CHAT_PATH).getDownloadURL());
});

test("chatMedia: group member can upload a thumbnail", async () => {
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(upload(bob, GROUP_PATH, BOB));
  await assertSucceeds(testEnv.authenticatedContext(ALICE).storage().ref(GROUP_PATH).getDownloadURL());
});

test("chatMedia: outsider cannot read or write", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY);
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), CHAT_PATH, ALICE));
  await assertFails(upload(mallory, "chatMedia/alice_bob/intruder.jpg", MALLORY));
  await assertFails(mallory.storage().ref(CHAT_PATH).getDownloadURL());
  await assertFails(mallory.storage().ref(CHAT_PATH).delete());
});

test("chatMedia: wrong content type and oversized file are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(upload(alice, "chatMedia/alice_bob/wrong_type.jpg", ALICE, {
    contentType: "text/plain",
  }));
  await assertFails(upload(alice, "chatMedia/alice_bob/oversize.jpg", ALICE, {
    size: 5 * 1024 * 1024,
  }));
});

test("chatMedia: custom metadata senderId must match auth uid", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(upload(alice, "chatMedia/alice_bob/spoof.jpg", BOB));
});

test("chatMedia: uploader can delete their own partial upload", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertSucceeds(upload(alice, CHAT_PATH, ALICE));
  await assertSucceeds(alice.storage().ref(CHAT_PATH).delete());
  await assert.rejects(alice.storage().ref(CHAT_PATH).getDownloadURL(),
      error => error.code === "storage/object-not-found");
});

test("chatMedia: participant can upload and read a voice clip", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(upload(alice, VOICE_PATH, ALICE, { contentType: "audio/mp4" }));
  await assertSucceeds(bob.storage().ref(VOICE_PATH).getDownloadURL());
});

test("chatMedia: group member can upload a voice clip", async () => {
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(upload(bob, "chatMedia/g1/v2.m4a", BOB, {
    contentType: "audio/mp4",
  }));
});

test("chatMedia: voice clip needs an m4a path and audio content type", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(upload(alice, "chatMedia/alice_bob/v3.mp3", ALICE, {
    contentType: "audio/mpeg",
  }));
  await assertFails(upload(alice, "chatMedia/alice_bob/v4.m4a", ALICE, {
    contentType: "text/plain",
  }));
  await assertFails(upload(alice, "chatMedia/alice_bob/v5.m4a", ALICE, {
    contentType: "audio/mp4",
    size: 3 * 1024 * 1024,
  }));
});

test("chatMedia: outsider cannot read or upload voice clips", async () => {
  const mallory = testEnv.authenticatedContext(MALLORY);
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), VOICE_PATH, ALICE, {
    contentType: "audio/mp4",
  }));
  await assertFails(mallory.storage().ref(VOICE_PATH).getDownloadURL());
  await assertFails(upload(mallory, "chatMedia/alice_bob/intruder.m4a", MALLORY, {
    contentType: "audio/mp4",
  }));
});

test("chatMedia: voice senderId metadata must match auth uid", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(upload(alice, "chatMedia/alice_bob/spoof.m4a", BOB, {
    contentType: "audio/mp4",
  }));
});

test("storage: unrelated paths stay closed", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(upload(alice, "secret/leak.jpg", ALICE));
});

// ============================================================
// Task 2A: avatar visibility via avatarAccess/{fileName}
// ============================================================

const DEFAULT_AVATAR = "profilePics/default_profile_pic.png";
const AVATAR = `profilePics/${ALICE}.jpg`;
const ACCESS = `avatarAccess/${ALICE}.jpg`;

const seedAvatarAccess = async (overrides = {}) => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(ACCESS).set({
      ownerUid: ALICE,
      audience: "contacts",
      allowedUids: [BOB],
      updatedAt: new Date(),
      ...overrides,
    });
  });
};

const seedAvatar = async (path, contentType = "image/jpeg") => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.storage().ref(path).put(jpeg(64), { contentType });
  });
};

test("avatars: the default picture is readable without auth", async () => {
  await seedAvatar(DEFAULT_AVATAR, "image/png");
  await assertSucceeds(testEnv.unauthenticatedContext().storage().ref(DEFAULT_AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(ALICE).storage().ref(DEFAULT_AVATAR).getDownloadURL());
});

test("avatars: owner can read their own file without an access doc, others cannot", async () => {
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), AVATAR, ALICE));
  await assertSucceeds(testEnv.authenticatedContext(ALICE).storage().ref(AVATAR).getDownloadURL());
  await assertFails(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertFails(testEnv.unauthenticatedContext().storage().ref(AVATAR).getDownloadURL());
});

test("avatars: everyone audience is readable by signed-in users, not anonymously", async () => {
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), AVATAR, ALICE));
  await seedAvatarAccess({ audience: "everyone", allowedUids: [] });
  await assertSucceeds(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(MALLORY).storage().ref(AVATAR).getDownloadURL());
  await assertFails(testEnv.unauthenticatedContext().storage().ref(AVATAR).getDownloadURL());
});

test("avatars: contacts audience follows allowedUids, nobody denies non-owners", async () => {
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), AVATAR, ALICE));
  await seedAvatarAccess({ audience: "contacts", allowedUids: [BOB] });
  await assertSucceeds(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertFails(testEnv.authenticatedContext(MALLORY).storage().ref(AVATAR).getDownloadURL());

  await seedAvatarAccess({ audience: "nobody", allowedUids: [BOB] });
  await assertFails(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(ALICE).storage().ref(AVATAR).getDownloadURL());
});

test("avatars: a block overrides stale allowedUids and everyone audience", async () => {
  await assertSucceeds(upload(testEnv.authenticatedContext(ALICE), AVATAR, ALICE));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE}/blocked/${BOB}`).set({
      blockedUid: BOB, createdAt: new Date(),
    });
  });

  await seedAvatarAccess({ audience: "contacts", allowedUids: [BOB, MALLORY] });
  await assertFails(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(MALLORY).storage().ref(AVATAR).getDownloadURL());

  await seedAvatarAccess({ audience: "everyone", allowedUids: [] });
  await assertFails(testEnv.authenticatedContext(BOB).storage().ref(AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(MALLORY).storage().ref(AVATAR).getDownloadURL());
  await assertSucceeds(testEnv.authenticatedContext(ALICE).storage().ref(AVATAR).getDownloadURL());
});

test("avatars: access docs are owner-only and capped at 200 uids", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const access = (uid, allowedUids) => ({
    ownerUid: uid,
    audience: "contacts",
    allowedUids,
    updatedAt: serverTimestamp(),
  });

  await assertSucceeds(alice.doc(ACCESS).set(access(ALICE, [BOB])));
  await assertFails(alice.doc(`avatarAccess/${BOB}.jpg`).set(access(BOB, [ALICE])));
  await assertFails(bob.doc(ACCESS).set(access(ALICE, [BOB])));
  await assertFails(alice.doc(`avatarAccess/${ALICE}.png`).set(access(ALICE, [BOB])));
  await assertFails(alice.doc(ACCESS).set(access(ALICE, Array.from({ length: 201 }, (_, i) => `u${i}`))));
});

// ============================================================
// Squads stage 4: group photos
// ============================================================

test("group photos: admin can upload, any member can resolve", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(uploadGroupPhoto(alice, ALICE));
  await assertSucceeds(bob.storage().ref(GROUP_PHOTO).getDownloadURL());
});

test("group photos: non-admin members cannot write or delete", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(uploadGroupPhoto(alice, ALICE));
  await assertFails(uploadGroupPhoto(bob, BOB));
  await assertFails(bob.storage().ref(GROUP_PHOTO).delete());
  await assertSucceeds(alice.storage().ref(GROUP_PHOTO).delete());
});

test("group photos: outsiders cannot read or write", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const mallory = testEnv.authenticatedContext(MALLORY);
  await assertSucceeds(uploadGroupPhoto(alice, ALICE));
  await assertFails(mallory.storage().ref(GROUP_PHOTO).getDownloadURL());
  await assertFails(uploadGroupPhoto(mallory, MALLORY));
});

test("group photos: invalid content, size, or uploader metadata is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadGroupPhoto(alice, ALICE, { contentType: "text/plain" }));
  await assertFails(uploadGroupPhoto(alice, ALICE, { size: 5 * 1024 * 1024 }));
  await assertFails(uploadGroupPhoto(alice, BOB));
});

// ============================================================
// Status media: statusMedia/{ownerId}/{fileName}
// ============================================================

const STATUS_MAIN = `statusMedia/${ALICE}/s1.jpg`;
const STATUS_THUMB = `statusMedia/${ALICE}/s1_thumb.jpg`;
const STATUS_MAIN_BOB = `statusMedia/${BOB}/s2.jpg`;

function uploadStatusMedia(context, path, ownerId, overrides = {}) {
  return new Promise((resolve, reject) => {
    const task = context.storage().ref(path).put(jpeg(overrides.size), {
      contentType: overrides.contentType || "image/jpeg",
      customMetadata: { ownerId: overrides.ownerId === undefined ? ownerId : overrides.ownerId },
    });
    task.then(resolve, reject);
  });
}

test("status media: owner can upload main image and thumb", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertSucceeds(uploadStatusMedia(alice, STATUS_MAIN, ALICE));
  await assertSucceeds(uploadStatusMedia(alice, STATUS_THUMB, ALICE, { size: 50 * 1024 }));
});

test("status media: owner can read own files, contact can read, stranger cannot", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(uploadStatusMedia(alice, STATUS_MAIN, ALICE));
  await assertSucceeds(uploadStatusMedia(alice, STATUS_THUMB, ALICE, { size: 50 * 1024 }));
  await assertSucceeds(alice.storage().ref(STATUS_MAIN).getDownloadURL());
  await assertSucceeds(bob.storage().ref(STATUS_MAIN).getDownloadURL());
  await assertFails(testEnv.authenticatedContext(MALLORY).storage().ref(STATUS_MAIN).getDownloadURL());
});

test("status media: blocked contact cannot read", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  const bob = testEnv.authenticatedContext(BOB);
  await assertSucceeds(uploadStatusMedia(alice, STATUS_MAIN, ALICE));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE}/blocked/${BOB}`).set({
      blockedUid: BOB, createdAt: new Date(),
    });
  });
  await assertFails(bob.storage().ref(STATUS_MAIN).getDownloadURL());
});

test("status media: non-owner cannot upload", async () => {
  const bob = testEnv.authenticatedContext(BOB);
  const mallory = testEnv.authenticatedContext(MALLORY);
  await assertFails(uploadStatusMedia(bob, STATUS_MAIN, ALICE));
  await assertFails(uploadStatusMedia(mallory, STATUS_MAIN_BOB, MALLORY));
});

test("status media: wrong path is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, "statusMedia/alice/s1.png", ALICE));
  await assertFails(uploadStatusMedia(alice, "statusMedia/alice/s1_thumb.png", ALICE));
  await assertFails(uploadStatusMedia(alice, "statusMedia/alice/sub/s1.jpg", ALICE));
});

test("status media: oversize main file (> 1 MiB) is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, STATUS_MAIN, ALICE, { size: 1 * 1024 * 1024 + 1 }));
});

test("status media: oversize thumb (> 100 KiB) is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, STATUS_THUMB, ALICE, { size: 100 * 1024 + 1 }));
});

test("status media: wrong content type is rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, STATUS_MAIN, ALICE, { contentType: "video/mp4" }));
  await assertFails(uploadStatusMedia(alice, STATUS_THUMB, ALICE, { contentType: "text/plain" }));
});

test("status media: metadata ownerId must match auth uid", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, STATUS_MAIN, BOB));
});

test("status media: owner can delete own file", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertSucceeds(uploadStatusMedia(alice, STATUS_MAIN, ALICE));
  await assertSucceeds(alice.storage().ref(STATUS_MAIN).delete());
});

test("status media: unrelated paths stay closed", async () => {
  const alice = testEnv.authenticatedContext(ALICE);
  await assertFails(uploadStatusMedia(alice, "secret/leak.jpg", ALICE));
});
