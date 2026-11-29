#!/usr/bin/env node
/*
 * Admin-run, idempotent migration from public profile fields to the Stage 1
 * privacy documents. Dry-run by default; nothing is written without --apply.
 *
 * Uses firebase-admin, loaded only by the CLI so this module can be unit-tested
 * with a fake Firestore. Mirrors scripts/backfill_username_lower.js flags.
 *
 * Usage:
 *   node scripts/migrate_privacy.js --project YOUR_PROJECT_ID --service-account ./service-account.json
 *   node scripts/migrate_privacy.js --project YOUR_PROJECT_ID --service-account ./service-account.json --apply
 *
 * Local emulator:
 *   node scripts/migrate_privacy.js --project demo-easychat --emulator http://127.0.0.1:8080 --apply
 */
'use strict';

const fs = require('fs');

const DEFAULT_PRIVACY = Object.freeze({
  lastSeen: 'contacts',
  profilePhoto: 'contacts',
  status: 'contacts',
  statusUids: [],
  readReceipts: true,
  addToGroups: 'contacts',
  findByUsername: 'everyone',
  linkPreviews: true,
  notifyPreview: true,
});

const LEGACY_FIELDS = [
  'lastSeenTimestamp', 'profilePic', 'notifyPreview', 'generateLinkPreviews',
];
const BATCH_SIZE = 400; // Firestore Admin SDK limit is 500 writes per batch.

function usage(message) {
  if (message) console.error('ERROR: ' + message);
  console.error(`Usage: node scripts/migrate_privacy.js
  --project <firebase-project-id>
  --service-account <path-to-service-account.json>   (omit with --emulator)
  --emulator <url>                                   (optional, local only)
  --apply                                            (optional; default is dry-run)
  --limit <n>                                        (optional safety cap)`);
  process.exit(message ? 2 : 0);
}

function parseArgs(argv) {
  const out = { apply: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--apply') { out.apply = true; continue; }
    if (arg === '--help' || arg === '-h') usage();
    if (!['--project', '--service-account', '--emulator', '--limit'].includes(arg)
        || i + 1 >= argv.length) usage('Bad or incomplete argument: ' + arg);
    out[arg.slice(2)] = argv[++i];
  }
  if (!out.project) usage('--project is required');
  if (!out.emulator && !out['service-account']) {
    usage('--service-account is required unless --emulator is used');
  }
  if (out.limit !== undefined) {
    out.limit = Number(out.limit);
    if (!Number.isInteger(out.limit) || out.limit < 1) usage('--limit must be a positive integer');
  }
  return out;
}

const isTimestamp = (value) => value instanceof Date
  || (value != null && typeof value.toMillis === 'function');

function countInvalidPrivacy(data) {
  if (!data) return 0;
  let invalid = 0;
  const enums = {
    lastSeen: ['everyone', 'contacts', 'nobody'],
    profilePhoto: ['everyone', 'contacts', 'nobody'],
    status: ['contacts', 'selected', 'except'],
    addToGroups: ['everyone', 'contacts'],
    findByUsername: ['everyone', 'nobody'],
  };
  for (const [key, allowed] of Object.entries(enums)) {
    if (data[key] !== undefined && !allowed.includes(data[key])) invalid++;
  }
  if (data.statusUids !== undefined) {
    if (!Array.isArray(data.statusUids) || data.statusUids.length > 50
        || new Set(data.statusUids).size !== data.statusUids.length) invalid++;
  }
  for (const key of ['readReceipts', 'linkPreviews', 'notifyPreview']) {
    if (data[key] !== undefined && typeof data[key] !== 'boolean') invalid++;
  }
  return invalid;
}

function hasCustomAvatar(publicData, privateAvatar) {
  if (privateAvatar) return true;
  const url = publicData.profilePic;
  return typeof url === 'string' && url.trim().length > 0
         && !url.includes('default_profile_pic');
}

async function runMigration(db, args, deps = {}) {
  const apply = Boolean(args.apply);
  const timestamp = deps.timestamp || (() => new Date());
  const deleteField = deps.deleteField || (() => null);
  const log = deps.log || console.log;
  const stats = {
    usersScanned: 0,
    settingsCreated: 0,
    discoverabilityFlagsWritten: 0,
    presenceDocsCreated: 0,
    avatarAccessDocsCreated: 0,
    legacyFieldsPendingDeletion: 0,
    legacyFieldsDeleted: 0,
    invalidValues: 0,
    errors: 0,
  };
  const writes = [];
  const deletes = [];

  const users = await db.collection('users').get();
  for (const user of users.docs) {
    if (args.limit && stats.usersScanned >= args.limit) {
      log(`STOP: reached --limit ${args.limit}`);
      break;
    }
    const uid = user.id;
    const publicData = user.data() || {};
    stats.usersScanned++;

    try {
      const userRef = db.collection('users').doc(uid);
      const privacyRef = userRef.collection('settings').doc('privacy');
      const presenceRef = userRef.collection('private_data').doc('presence');
      const privateAvatarRef = userRef.collection('private_data').doc('profilePhoto');
      const avatarAccessRef = db.collection('avatarAccess').doc(`${uid}.jpg`);

      const [privacySnap, presenceSnap, privateAvatarSnap, avatarAccessSnap] = await Promise.all([
        privacyRef.get(), presenceRef.get(), privateAvatarRef.get(), avatarAccessRef.get(),
      ]);
      const privacyExists = privacySnap.exists;
      const existingPrivacy = privacyExists ? privacySnap.data() || {} : null;
      stats.invalidValues += countInvalidPrivacy(existingPrivacy);

      // Legacy flags map to the corresponding privacy keys; missing flags keep
      // the rule defaults (true). Never overwrite an existing privacy doc.
      let privacy;
      let privacyPlanned = false;
      let presencePlanned = false;
      if (privacyExists) {
        privacy = existingPrivacy;
      } else {
        privacy = {
          ...DEFAULT_PRIVACY,
          linkPreviews: typeof publicData.generateLinkPreviews === 'boolean'
            ? publicData.generateLinkPreviews : DEFAULT_PRIVACY.linkPreviews,
          notifyPreview: typeof publicData.notifyPreview === 'boolean'
            ? publicData.notifyPreview : DEFAULT_PRIVACY.notifyPreview,
          updatedAt: timestamp(),
        };
        writes.push({ type: 'set', ref: privacyRef, data: privacy });
        privacyPlanned = true;
        stats.settingsCreated++;
      }

      // A legacy user with no privacy doc keeps the default findByUsername
      // 'everyone'; an explicit 'nobody' hides them from list/search queries.
      const wantDiscoverable = privacy.findByUsername !== 'nobody';
      if (publicData.usernameDiscoverable !== wantDiscoverable) {
        writes.push({
          type: 'set',
          ref: userRef,
          data: { usernameDiscoverable: wantDiscoverable },
          merge: true,
        });
        stats.discoverabilityFlagsWritten++;
      }

      const legacyLastSeen = publicData.lastSeenTimestamp;
      if (!presenceSnap.exists && isTimestamp(legacyLastSeen)) {
        writes.push({
          type: 'set',
          ref: presenceRef,
          data: { lastSeenTimestamp: legacyLastSeen, updatedAt: timestamp() },
        });
        presencePlanned = true;
        stats.presenceDocsCreated++;
      } else if (publicData.lastSeenTimestamp !== undefined && !isTimestamp(legacyLastSeen)) {
        stats.invalidValues++;
      }

      // Only custom avatars need a companion access doc. The default picture
      // is readable by the storage rules without one.
      if (!avatarAccessSnap.exists && hasCustomAvatar(publicData, privateAvatarSnap.exists)) {
        const audience = ['everyone', 'contacts', 'nobody'].includes(privacy.profilePhoto)
          ? privacy.profilePhoto : 'contacts';
        const rooms = await db.collection('chatrooms')
          .where('userIds', 'array-contains', uid).get();
        const allowedUids = [];
        for (const room of rooms.docs) {
          for (const member of (room.data().userIds || [])) {
            if (member !== uid && !allowedUids.includes(member)) allowedUids.push(member);
          }
        }
        writes.push({
          type: 'set',
          ref: avatarAccessRef,
          data: {
            ownerUid: uid,
            audience,
            allowedUids: allowedUids.slice(0, 200),
            updatedAt: timestamp(),
          },
        });
        stats.avatarAccessDocsCreated++;
      }

      // Only delete a legacy field once its replacement exists. A profilePic
      // needs the private profilePhoto doc, which this migration never creates.
      const replacements = {
        lastSeenTimestamp: presenceSnap.exists || presencePlanned,
        profilePic: privateAvatarSnap.exists,
        notifyPreview: privacyExists || privacyPlanned,
        generateLinkPreviews: privacyExists || privacyPlanned,
      };
      for (const field of LEGACY_FIELDS) {
        if (publicData[field] === undefined) continue;
        if (!replacements[field]) {
          stats.legacyFieldsPendingDeletion++;
          continue;
        }
        if (apply) {
          deletes.push({ type: 'update', ref: userRef, data: { [field]: deleteField() } });
          stats.legacyFieldsDeleted++;
        } else {
          stats.legacyFieldsPendingDeletion++;
        }
      }
    } catch (error) {
      stats.errors++;
      log(`ERROR uid=${uid}: ${error.message}`);
    }
  }

  const commit = async (ops) => {
    for (let i = 0; i < ops.length; i += BATCH_SIZE) {
      const batch = db.batch();
      for (const op of ops.slice(i, i + BATCH_SIZE)) {
        if (op.type === 'set') {
          if (op.merge) batch.set(op.ref, op.data, { merge: true });
          else batch.set(op.ref, op.data);
        } else {
          batch.update(op.ref, op.data);
        }
      }
      await batch.commit();
    }
  };

  if (apply) {
    // Replacements must exist before any legacy field is deleted.
    await commit(writes);
    await commit(deletes);
  } else {
    log('DRY-RUN: no writes performed');
  }
  log(`usersScanned=${stats.usersScanned} settingsCreated=${stats.settingsCreated} `
      + `discoverabilityFlagsWritten=${stats.discoverabilityFlagsWritten} `
      + `presenceDocsCreated=${stats.presenceDocsCreated} `
      + `avatarAccessDocsCreated=${stats.avatarAccessDocsCreated} `
      + `legacyFieldsPendingDeletion=${stats.legacyFieldsPendingDeletion} `
      + `legacyFieldsDeleted=${stats.legacyFieldsDeleted} `
      + `invalidValues=${stats.invalidValues} errors=${stats.errors}`);
  return stats;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const base = (args.emulator || '').replace(/\/+$/, '');
  if (args.emulator && !/^http:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/.test(base)) {
    usage('--emulator must be a local http://127.0.0.1 or localhost URL');
  }
  if (args.emulator) {
    const hostPort = base.replace(/^http:\/\//, '') || '127.0.0.1:8080';
    process.env.FIRESTORE_EMULATOR_HOST = hostPort.includes(':') ? hostPort : `${hostPort}:8080`;
  }
  const admin = require('firebase-admin');
  if (!admin.apps.length) {
    const options = { projectId: args.project };
    if (!args.emulator) {
      const account = JSON.parse(fs.readFileSync(args['service-account'], 'utf8'));
      options.credential = admin.credential.cert(account);
    }
    admin.initializeApp(options);
  }

  console.log(`MODE: ${args.apply ? 'APPLY' : 'DRY-RUN'} project=${args.project} `
              + `target=${args.emulator || 'firestore.googleapis.com'}`);
  await runMigration(admin.firestore(), args, {
    timestamp: () => admin.firestore.FieldValue.serverTimestamp(),
    deleteField: () => admin.firestore.FieldValue.delete(),
  });
}

if (require.main === module) {
  main().catch((error) => {
    console.error('FAILED: ' + error.message);
    process.exit(1);
  });
}

module.exports = { runMigration, DEFAULT_PRIVACY, LEGACY_FIELDS, BATCH_SIZE, parseArgs };
