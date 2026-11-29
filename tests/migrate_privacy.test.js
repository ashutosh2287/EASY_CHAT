const { test } = require("node:test");
const assert = require("node:assert");
const { runMigration, DEFAULT_PRIVACY } = require("../scripts/migrate_privacy.js");

const DELETE = "__DELETE__";
const STAMP = new Date("2026-01-01T00:00:00Z");

// Minimal Firestore stand-in: only the reads/writes migrate_privacy.js uses.
class FakeDb {
  constructor(seed) {
    this.docs = new Map(Object.entries(seed).map(([path, data]) => [path, structuredClone(data)]));
    this.writes = 0;
    this.batchSizes = [];
  }

  collection(path) { return new FakeCollection(this, path); }

  batch() {
    const ops = [];
    const db = this;
    return {
      set(ref, data, options) { ops.push({ type: "set", ref, data, options }); },
      update(ref, data) { ops.push({ type: "update", ref, data }); },
      async commit() {
        db.batchSizes.push(ops.length);
        for (const op of ops) {
          const before = db.docs.get(op.ref.path);
          if (op.type === "set") {
            db.docs.set(op.ref.path, op.options && op.options.merge
              ? { ...before, ...structuredClone(op.data) }
              : structuredClone(op.data));
          } else {
            const after = { ...before };
            for (const [key, value] of Object.entries(op.data)) {
              if (value === DELETE) delete after[key];
              else after[key] = structuredClone(value);
            }
            db.docs.set(op.ref.path, after);
          }
          db.writes++;
        }
      },
    };
  }
}

class FakeRef {
  constructor(db, path) { this.db = db; this.path = path; }

  collection(name) { return new FakeCollection(this.db, `${this.path}/${name}`); }

  async get() {
    const data = this.db.docs.get(this.path);
    return { exists: data !== undefined, data: () => structuredClone(data) };
  }
}

class FakeCollection {
  constructor(db, path) { this.db = db; this.path = path; }

  doc(id) { return new FakeRef(this.db, `${this.path}/${id}`); }

  where(field, op, value) {
    const docs = this.snapshot().filter((doc) => op === "array-contains"
      && Array.isArray(doc.data()[field]) && doc.data()[field].includes(value));
    return { get: async () => ({ docs }) };
  }

  async get() { return { docs: this.snapshot() }; }

  snapshot() {
    const prefix = `${this.path}/`;
    return [...this.db.docs.entries()]
      .filter(([path]) => path.startsWith(prefix) && !path.slice(prefix.length).includes("/"))
      .map(([path, data]) => ({
        id: path.slice(prefix.length),
        data: () => structuredClone(data),
      }));
  }
}

const seed = () => ({
  "users/u1": {
    username: "u1",
    notifyPreview: false,
    generateLinkPreviews: false,
    lastSeenTimestamp: STAMP,
    profilePic: "https://example.com/u1.jpg",
  },
  "chatrooms/c1": { userIds: ["u1", "u2"] },
  "users/u1/private_data/profilePhoto": { storagePath: "profilePics/u1.jpg", updatedAt: STAMP },
});

const deps = {
  timestamp: () => "server-time",
  deleteField: () => DELETE,
  log: () => {},
};

test("migration dry-run makes zero writes but reports the work", async () => {
  const db = new FakeDb(seed());
  const stats = await runMigration(db, { project: "demo-easychat" }, deps);

  assert.equal(db.writes, 0);
  assert.equal(stats.usersScanned, 1);
  assert.equal(stats.settingsCreated, 1);
  assert.equal(stats.discoverabilityFlagsWritten, 1);
  assert.equal(stats.presenceDocsCreated, 1);
  assert.equal(stats.avatarAccessDocsCreated, 1);
  assert.equal(stats.legacyFieldsPendingDeletion, 4);
  assert.equal(stats.errors, 0);
});

test("migration --apply is idempotent and keeps legacy fields until replacements exist", async () => {
  const db = new FakeDb(seed());
  const first = await runMigration(db, { project: "demo-easychat", apply: true }, deps);

  assert.equal(first.legacyFieldsDeleted, 4);
  assert.ok(db.batchSizes.every((size) => size <= 400));
  assert.equal(db.docs.get("users/u1/settings/privacy").notifyPreview, false);
  assert.equal(db.docs.get("users/u1/settings/privacy").linkPreviews, false);
  for (const [key, value] of Object.entries(DEFAULT_PRIVACY)) {
    if (key !== "linkPreviews" && key !== "notifyPreview") {
      assert.deepEqual(db.docs.get("users/u1/settings/privacy")[key], value);
    }
  }
  assert.equal(db.docs.get("users/u1").usernameDiscoverable, true);
  assert.equal(db.docs.get("avatarAccess/u1.jpg").audience, "contacts");
  assert.deepEqual(db.docs.get("avatarAccess/u1.jpg").allowedUids, ["u2"]);
  assert.equal(db.docs.get("users/u1").notifyPreview, undefined);
  assert.equal(db.docs.get("users/u1").username, "u1");

  const writesAfterFirst = db.writes;
  const second = await runMigration(db, { project: "demo-easychat", apply: true }, deps);
  assert.equal(db.writes, writesAfterFirst);
  assert.equal(second.settingsCreated, 0);
  assert.equal(second.legacyFieldsDeleted, 0);
  assert.equal(second.errors, 0);
});

test("migration applies existing nobody privacy doc without deleting unbacked legacy fields", async () => {
  const data = seed();
  data["users/u1/settings/privacy"] = {
    ...DEFAULT_PRIVACY, findByUsername: "nobody", profilePhoto: "everyone", updatedAt: STAMP,
  };
  delete data["users/u1/private_data/profilePhoto"];
  const db = new FakeDb(data);

  await runMigration(db, { project: "demo-easychat", apply: true }, deps);

  assert.equal(db.docs.get("users/u1").usernameDiscoverable, false);
  assert.equal(db.docs.get("avatarAccess/u1.jpg").audience, "everyone");
  assert.equal(db.docs.get("users/u1").profilePic, "https://example.com/u1.jpg");
  assert.equal(db.docs.get("users/u1").lastSeenTimestamp, undefined);
});
