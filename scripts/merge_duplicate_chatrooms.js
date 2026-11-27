#!/usr/bin/env node
/*
 * One-time admin cleanup for duplicate 1-to-1 chatrooms. No npm dependencies.
 *
 * Dry-run by default. Nothing is written unless --apply is passed explicitly.
 * It never deletes a room that contains messages unless every message has first
 * been copied to the surviving room and verified there (sender ids, text and
 * timestamps are copied verbatim; identical messages are skipped).
 *
 * Usage:
 *   node scripts/merge_duplicate_chatrooms.js \
 *     --project easychat-backend-6d90c --service-account ./service-account.json
 *
 *   node scripts/merge_duplicate_chatrooms.js \
 *     --project easychat-backend-6d90c --service-account ./service-account.json --apply
 *
 * Local emulator first:
 *   node scripts/merge_duplicate_chatrooms.js --project demo-easychat \
 *     --emulator http://127.0.0.1:8080 [--apply]
 *
 * BACKUP BEFORE --apply (run with your own authenticated gcloud CLI):
 *   gsutil mb gs://YOUR_BACKUP_BUCKET
 *   gcloud firestore export gs://YOUR_BACKUP_BUCKET/easychat-YYYYMMDD-HHMM \
 *     --project=easychat-backend-6d90c
 *
 * The service account needs Firestore Data Viewer + Firestore Data Editor.
 * Keep the JSON key OUTSIDE version control and delete it after use.
 */
'use strict';

const fs = require('fs');
const http = require('http');
const https = require('https');
const crypto = require('crypto');

function usage(message) {
  if (message) console.error('ERROR: ' + message);
  console.error(`Usage: node scripts/merge_duplicate_chatrooms.js
  --project <firebase-project-id>
  --service-account <path-to-service-account.json>   (omit with --emulator)
  --emulator <url>                                   (optional, local only)
  --token <bearer-token>                             (optional; emulator test only)
  --apply                                            (optional; default is dry-run)
  --limit <n>                                        (optional safety cap on rooms)`);
  process.exit(message ? 2 : 0);
}

function parseArgs(argv) {
  const out = { apply: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--apply') { out.apply = true; continue; }
    if (arg === '--help' || arg === '-h') usage();
    const needsValue = ['--project', '--service-account', '--emulator', '--token', '--limit'];
    if (!needsValue.includes(arg) || i + 1 >= argv.length) usage('Bad or incomplete argument: ' + arg);
    out[arg.slice(2)] = argv[++i];
  }
  if (!out.project) usage('--project is required');
  if (!out.emulator && !out['service-account']) usage('--service-account is required unless --emulator is used');
  if (out.limit !== undefined) {
    out.limit = Number(out.limit);
    if (!Number.isInteger(out.limit) || out.limit < 1) usage('--limit must be a positive integer');
  }
  return out;
}

function base64url(input) {
  return Buffer.from(input).toString('base64')
    .replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function serviceAccountJwt(account) {
  if (!account.client_email || !account.private_key) {
    usage('Service account JSON must contain client_email and private_key');
  }
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const payload = base64url(JSON.stringify({
    iss: account.client_email,
    scope: 'https://www.googleapis.com/auth/datastore',
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3600,
  }));
  const signed = header + '.' + payload;
  const signature = crypto.createSign('RSA-SHA256').update(signed).sign(account.private_key);
  return signed + '.' + base64url(signature);
}

function request(url, method, body, headers) {
  return new Promise((resolve, reject) => {
    const client = url.protocol === 'https:' ? https : http;
    const req = client.request(url, { method, headers }, res => {
      let data = '';
      res.setEncoding('utf8');
      res.on('data', chunk => { data += chunk; });
      res.on('end', () => {
        if (res.statusCode >= 400) {
          const error = new Error(`${method} ${url.pathname} failed: HTTP ${res.statusCode} ${data.slice(0, 500)}`);
          error.status = res.statusCode;
          reject(error);
          return;
        }
        resolve(data ? JSON.parse(data) : {});
      });
    });
    req.on('error', reject);
    if (body) req.write(body);
    req.end();
  });
}

async function getAccessToken(account) {
  const body = new URLSearchParams({
    grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
    assertion: serviceAccountJwt(account),
  }).toString();
  const response = await request(
    new URL('https://oauth2.googleapis.com/token'), 'POST', body,
    { 'Content-Type': 'application/x-www-form-urlencoded' });
  if (!response.access_token) throw new Error('Token response had no access_token');
  return response.access_token;
}

function documentsUrl(base, projectId, path) {
  const encoded = path.split('/').map(encodeURIComponent).join('/');
  return new URL(`${base}/v1/projects/${encodeURIComponent(projectId)}` +
    `/databases/(default)/documents/${encoded}`);
}

function authHeaders(token) {
  const headers = {};
  if (token) headers.Authorization = 'Bearer ' + token;
  return headers;
}

async function listAll(base, project, token, path) {
  const documents = [];
  let pageToken = null;
  do {
    const url = documentsUrl(base, project, path);
    url.searchParams.set('pageSize', '1000');
    if (pageToken) url.searchParams.set('pageToken', pageToken);
    const response = await request(url, 'GET', null, authHeaders(token));
    documents.push(...(response.documents || []));
    pageToken = response.nextPageToken || null;
  } while (pageToken);
  return documents;
}

async function getDocument(base, project, token, path) {
  try {
    return await request(documentsUrl(base, project, path), 'GET', null, authHeaders(token));
  } catch (error) {
    if (error.status === 404) return null;
    throw error;
  }
}

async function patchDocument(base, project, token, path, fields) {
  const headers = Object.assign({ 'Content-Type': 'application/json' }, authHeaders(token));
  return request(documentsUrl(base, project, path), 'PATCH',
    JSON.stringify({ fields }), headers);
}

async function deleteDocument(base, project, token, path) {
  return request(documentsUrl(base, project, path), 'DELETE', null, authHeaders(token));
}

function docId(document) {
  return document.name.split('/').pop();
}

function plainValue(value) {
  if (!value) return null;
  if ('stringValue' in value) return value.stringValue;
  if ('integerValue' in value) return Number(value.integerValue);
  if ('doubleValue' in value) return Number(value.doubleValue);
  if ('booleanValue' in value) return value.booleanValue;
  if ('timestampValue' in value) return value.timestampValue;
  if ('nullValue' in value) return null;
  if ('arrayValue' in value) {
    return (value.arrayValue.values || []).map(plainValue);
  }
  if ('mapValue' in value) return stable(value.mapValue.fields || {});
  return stable(value);
}

function stable(value) {
  if (Array.isArray(value)) return '[' + value.map(stable).join(',') + ']';
  if (value && typeof value === 'object') {
    return '{' + Object.keys(value).sort().map(k => JSON.stringify(k) + ':' + stable(value[k])).join(',') + '}';
  }
  return JSON.stringify(value);
}

function userIds(fields) {
  const ids = plainValue(fields && fields.userIds);
  return Array.isArray(ids) && ids.length === 2 ? ids.map(String).sort() : null;
}

function messageTime(document) {
  const fields = document.fields || {};
  const timestamp = fields.timestamp || fields.lastMessageTimestamp;
  return plainValue(timestamp) || 'none';
}

function canonicalId(ids) {
  return ids[0] + '_' + ids[1];
}

async function roomWithMessages(base, project, token, room) {
  const messages = await listAll(base, project, token, `chatrooms/${room.id}/chats`);
  const signatures = new Map();
  for (const message of messages) {
    signatures.set(stable(message.fields || {}), message);
  }
  const times = messages.map(messageTime).filter(t => t !== 'none').sort();
  return Object.assign({}, room, {
    messages,
    signatures,
    messageCount: messages.length,
    lastTime: times.length ? times[times.length - 1]
      : (plainValue((room.fields || {}).lastMessageTimestamp) || 'none'),
  });
}

function printPair(ids, rooms) {
  console.log(`\nPair ${ids[0]} | ${ids[1]}`);
  for (const room of rooms) {
    const preview = plainValue((room.fields || {}).lastMessage) || '';
    console.log(`  ${room.id}: messages=${room.messageCount} lastTime=${room.lastTime} lastMessage=${JSON.stringify(preview)}`);
  }
}

async function copyAndVerify(base, project, token, target, source, options, changes) {
  let safeToDelete = true;
  const targetPath = `chatrooms/${target.id}/chats`;

  for (const [signature, message] of source.signatures) {
    const messageId = docId(message);
    const destination = `${targetPath}/${messageId}`;
    const existing = await getDocument(base, project, token, destination);

    if (existing) {
      if (stable(existing.fields || {}) === signature) {
        console.log(`  skip duplicate ${source.id}/${messageId} (already in ${target.id})`);
        continue;
      }
      console.log(`  CONFLICT ${destination} exists with different content; keeping ${source.id}`);
      safeToDelete = false;
      continue;
    }

    if (options.apply) {
      await patchDocument(base, project, token, destination, message.fields || {});
      const copied = await getDocument(base, project, token, destination);
      if (!copied || stable(copied.fields || {}) !== signature) {
        throw new Error(`Verification failed for ${destination}; refusing to delete ${source.id}`);
      }
      console.log(`  copied ${source.id}/${messageId} -> ${destination}`);
      changes.push(`copy ${source.id}/${messageId} -> ${destination}`);
    } else {
      console.log(`  [dry-run] would copy ${source.id}/${messageId} -> ${destination}`);
      changes.push(`[dry-run] copy ${source.id}/${messageId} -> ${destination}`);
    }
  }

  if (!safeToDelete) {
    return false;
  }
  if (options.apply) {
    const verified = await listAll(base, project, token, targetPath);
    const verifiedSignatures = new Set(verified.map(m => stable(m.fields || {})));
    for (const signature of source.signatures.keys()) {
      if (!verifiedSignatures.has(signature)) {
        throw new Error(`Message missing from ${target.id}; refusing to delete ${source.id}`);
      }
    }
  }
  return true;
}

async function deleteRoom(base, project, token, room, options, changes, reason) {
  if (room.messageCount > 0 && reason !== 'merged') {
    throw new Error(`Refusing to delete ${room.id}: it still has ${room.messageCount} messages`);
  }
  for (const message of room.messages || []) {
    const path = `chatrooms/${room.id}/chats/${docId(message)}`;
    if (options.apply) {
      await deleteDocument(base, project, token, path);
      console.log(`  deleted message ${path}`);
    } else {
      console.log(`  [dry-run] would delete message ${path}`);
    }
  }
  const path = `chatrooms/${room.id}`;
  if (options.apply) {
    await deleteDocument(base, project, token, path);
    console.log(`  deleted room ${path}`);
  } else {
    console.log(`  [dry-run] would delete room ${path}`);
  }
  changes.push(`${options.apply ? '' : '[dry-run] '}delete ${room.id} (${reason})`);
}

async function main() {
  const options = parseArgs(process.argv.slice(2));
  const account = options['service-account']
    ? JSON.parse(fs.readFileSync(options['service-account'], 'utf8')) : null;
  const token = options.token || (account ? await getAccessToken(account) : null);
  const base = options.emulator
    ? options.emulator.replace(/\/$/, '')
    : 'https://firestore.googleapis.com';

  console.log(`Project: ${options.project}`);
  console.log(`Mode: ${options.apply ? 'APPLY' : 'DRY-RUN'}`);
  if (!options.apply) {
    console.log('Nothing will be written. Pass --apply only after a Firestore export backup.');
  }

  let roomDocs = await listAll(base, options.project, token, 'chatrooms');
  if (options.limit) roomDocs = roomDocs.slice(0, options.limit);

  const byParticipants = new Map();
  for (const document of roomDocs) {
    const ids = userIds(document.fields);
    if (!ids) continue;
    const key = ids.join('\u0000');
    if (!byParticipants.has(key)) byParticipants.set(key, []);
    byParticipants.get(key).push({ id: docId(document), fields: document.fields || {} });
  }

  const duplicates = Array.from(byParticipants.entries()).filter(([, rooms]) => rooms.length > 1);
  if (!duplicates.length) {
    console.log('\nNo duplicate 1-to-1 chatrooms found.');
    return;
  }

  const changes = [];
  for (const [key, rawRooms] of duplicates) {
    const ids = key.split('\u0000');
    const rooms = [];
    for (const room of rawRooms) {
      rooms.push(await roomWithMessages(base, options.project, token, room));
    }
    printPair(ids, rooms);

    const withMessages = rooms.filter(room => room.messageCount > 0);
    const empty = rooms.filter(room => room.messageCount === 0);
    const preferred = canonicalId(ids);
    const target = withMessages.length
      ? withMessages.slice().sort((a, b) => b.lastTime.localeCompare(a.lastTime)
          || (a.id === preferred ? -1 : b.id === preferred ? 1 : a.id.localeCompare(b.id)))[0]
      : (rooms.find(room => room.id === preferred) || rooms[0]);

    console.log(`  survivor: ${target.id}`);

    for (const room of empty) {
      if (room.id === target.id) continue;
      await deleteRoom(base, options.project, token, room, options, changes, 'empty');
    }

    for (const source of withMessages) {
      if (source.id === target.id) continue;
      const safeToDelete = await copyAndVerify(
        base, options.project, token, target, source, options, changes);
      if (safeToDelete) {
        await deleteRoom(base, options.project, token, source, options, changes, 'merged');
      } else {
        console.log(`  kept ${source.id} because not every message could be verified in ${target.id}`);
      }
    }
  }

  console.log(`\nSummary: ${duplicates.length} duplicate participant pair(s), ${changes.length} planned/applied change(s).`);
  if (!options.apply) {
    console.log('Dry-run only. Re-run with --apply to execute after backup.');
  }
}

main().catch(error => {
  console.error('FAILED: ' + error.message);
  process.exit(1);
});
