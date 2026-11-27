#!/usr/bin/env node
/*
 * One-time, admin-run backfill for legacy users/{uid} documents that predate
 * the `usernameLower` search key. No npm dependencies: Node built-ins only.
 *
 * Dry-run by default. Nothing is written unless --apply is passed explicitly.
 * Only the single field `usernameLower` is patched (via updateMask); usernames,
 * phone numbers, FCM tokens and private_data are never read back or written.
 *
 * Usage:
 *   node scripts/backfill_username_lower.js \
 *     --project YOUR_PROJECT_ID --service-account ./service-account.json
 *
 *   node scripts/backfill_username_lower.js \
 *     --project YOUR_PROJECT_ID --service-account ./service-account.json --apply
 *
 * Against the local emulator (no service account required):
 *   node scripts/backfill_username_lower.js --project demo-easychat \
 *     --emulator http://127.0.0.1:8080 [--apply]
 *
 * The service account needs Firestore Data Viewer + Firestore Data Editor.
 * Keep the JSON key file OUTSIDE version control and delete it after use.
 */
'use strict';

const fs = require('fs');
const http = require('http');
const https = require('https');
const crypto = require('crypto');

function usage(message) {
  if (message) console.error('ERROR: ' + message);
  console.error(`Usage: node scripts/backfill_username_lower.js
  --project <firebase-project-id>
  --service-account <path-to-service-account.json>   (omit with --emulator)
  --emulator <url>                                   (optional, local only)
  --token <bearer-token>                             (optional; emulator test only)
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
          reject(new Error(`${method} ${url.pathname} failed: HTTP ${res.statusCode} ${data.slice(0, 500)}`));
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

function docUrl(base, projectId, suffix) {
  const url = new URL(`${base}/v1/projects/${encodeURIComponent(projectId)}` +
    `/databases/(default)/documents/${suffix}`);
  return url;
}

async function listUsers(base, projectId, token, pageToken) {
  const url = docUrl(base, projectId, 'users');
  url.searchParams.set('pageSize', '1000');
  if (pageToken) url.searchParams.set('pageToken', pageToken);
  const headers = token ? { Authorization: 'Bearer ' + token } : {};
  return request(url, 'GET', null, headers);
}

async function patchUsernameLower(base, projectId, token, uid, value) {
  const url = docUrl(base, projectId, 'users/' + encodeURIComponent(uid));
  url.searchParams.append('updateMask.fieldPaths', 'usernameLower');
  const body = JSON.stringify({ fields: { usernameLower: { stringValue: value } } });
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = 'Bearer ' + token;
  return request(url, 'PATCH', body, headers);
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const base = (args.emulator || 'https://firestore.googleapis.com').replace(/\/+$/, '');
  if (args.emulator && !/^http:\/\/(127\.0\.0\.1|localhost)/.test(args.emulator)) {
    usage('--emulator must be a local http://127.0.0.1 or localhost URL');
  }
  const account = args.emulator ? null : JSON.parse(fs.readFileSync(args['service-account'], 'utf8'));
  const token = args.token || (account ? await getAccessToken(account) : null);

  let pageToken = null;
  let scanned = 0;
  let missing = 0;
  let updated = 0;
  console.log(`MODE: ${args.apply ? 'APPLY' : 'DRY-RUN'}  project=${args.project}  target=${base}`);

  do {
    const page = await listUsers(base, args.project, token, pageToken);
    const documents = page.documents || [];
    for (const document of documents) {
      const uid = document.name.split('/').pop();
      scanned++;
      const fields = document.fields || {};
      const username = fields.username && fields.username.stringValue;
      const existing = fields.usernameLower && fields.usernameLower.stringValue;
      if (!username || existing) continue;

      const normalized = String(username).trim().toLowerCase();
      if (!normalized) continue;
      missing++;
      if (args.limit && updated >= args.limit) {
        console.log(`STOP: reached --limit ${args.limit} before uid=${uid}`);
        console.log(`scanned=${scanned} missing=${missing} updated=${updated}`);
        return;
      }
      if (args.apply) {
        await patchUsernameLower(base, args.project, token, uid, normalized);
        updated++;
        console.log(`APPLIED uid=${uid} usernameLower=${normalized}`);
      } else {
        console.log(`DRY-RUN uid=${uid} would set usernameLower=${normalized}`);
      }
    }
    pageToken = page.nextPageToken || null;
  } while (pageToken);

  console.log(`DONE scanned=${scanned} missing=${missing} ${args.apply ? 'updated=' + updated : '(dry-run, nothing written)'}`);
  if (!args.apply && missing > 0) {
    console.log('Re-run with --apply to write only the missing usernameLower fields.');
  }
}

main().catch(error => {
  console.error('FAILED: ' + error.message);
  process.exit(1);
});
