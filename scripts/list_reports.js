#!/usr/bin/env node
/*
 * Read-only report reviewer. Prints the newest reports/{reportId} documents;
 * it never writes, deletes or updates anything.
 *
 * Usage:
 *   node scripts/list_reports.js --project YOUR_PROJECT_ID \
 *     --service-account ./service-account.json [--limit 50]
 *
 * With Application Default Credentials (e.g. `gcloud auth application-default login`):
 *   node scripts/list_reports.js --project YOUR_PROJECT_ID
 *
 * Local emulator:
 *   node scripts/list_reports.js --project demo-easychat \
 *     --emulator http://127.0.0.1:8080 --limit 50
 *
 * Uses the firebase-admin dependency already installed under functions/.
 * Keep service-account keys OUTSIDE version control.
 */
'use strict';

const admin = require('../functions/node_modules/firebase-admin');

function usage(message) {
  if (message) console.error('ERROR: ' + message);
  console.error(`Usage: node scripts/list_reports.js
  --project <firebase-project-id>
  --service-account <path-to-service-account.json>   (optional with ADC)
  --emulator <url>                                   (optional, local only)
  --limit <n>                                        (optional, default 20)`);
  process.exit(message ? 2 : 0);
}

function parseArgs(argv) {
  const out = { limit: 20 };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--help' || arg === '-h') usage();
    if (!['--project', '--service-account', '--emulator', '--limit'].includes(arg)
        || i + 1 >= argv.length) {
      usage('Bad or incomplete argument: ' + arg);
    }
    out[arg.slice(2)] = argv[++i];
  }
  if (!out.project) usage('--project is required');
  out.limit = Number(out.limit);
  if (!Number.isInteger(out.limit) || out.limit < 1 || out.limit > 200) {
    usage('--limit must be between 1 and 200');
  }
  return out;
}

async function main() {
  const options = parseArgs(process.argv.slice(2));
  const credentials = options['service-account']
    ? admin.credential.cert(require(options['service-account']))
    : admin.credential.applicationDefault();
  const app = admin.initializeApp({ projectId: options.project, credential: credentials });
  if (options.emulator) {
    process.env.FIRESTORE_EMULATOR_HOST = options.emulator.replace(/^https?:\/\//, '');
  }

  try {
    const snapshot = await admin.firestore(app).collection('reports')
      .orderBy('createdAt', 'desc')
      .limit(options.limit)
      .get();
    if (snapshot.empty) {
      console.log('No reports found.');
      return;
    }
    console.log(`Recent reports (${snapshot.size}):`);
    for (const doc of snapshot.docs) {
      const data = doc.data();
      console.log(JSON.stringify({
        id: doc.id,
        reporterId: data.reporterId,
        reportedUserId: data.reportedUserId,
        reason: data.reason,
        note: data.note || null,
        chatroomId: data.chatroomId || null,
        groupId: data.groupId || null,
        messageId: data.messageId || null,
        messageText: data.messageText || null,
        createdAt: data.createdAt && data.createdAt.toDate
          ? data.createdAt.toDate().toISOString() : null,
      }));
    }
  } finally {
    await app.delete();
  }
}

main().catch((error) => {
  console.error('Failed to list reports: ' + error.message);
  process.exitCode = 1;
});
