# Stage 1 privacy migration

`migrate_privacy.js` copies the legacy public profile fields into the Stage 1 privacy documents. It uses `firebase-admin`, is **idempotent**, commits at most **400 writes per batch**, and is **dry-run by default**. Only these public fields are ever deleted: `lastSeenTimestamp`, `profilePic`, `notifyPreview`, `generateLinkPreviews`. `usernameLower`, `username`, `userId`, FCM tokens and private data are never deleted or rewritten (except the `usernameDiscoverable` flag).

Requires `firebase-admin` in `node_modules` (`npm install firebase-admin --no-save`). Use a service account with **Firestore Data Viewer + Firestore Data Editor**; keep the JSON key outside version control and delete it after use.

## 1. Dry run (writes nothing)

```powershell
node scripts/migrate_privacy.js --project YOUR_PROJECT_ID --service-account D:\secure\service-account.json
```

The summary reports `usersScanned`, `settingsCreated`, `discoverabilityFlagsWritten`, `presenceDocsCreated`, `avatarAccessDocsCreated`, `legacyFieldsPendingDeletion`, `legacyFieldsDeleted`, `invalidValues` and `errors`. Check `invalidValues=0 errors=0` before applying. Add `--limit 10` for a staged rollout.

## 2. Apply

```powershell
node scripts/migrate_privacy.js --project YOUR_PROJECT_ID --service-account D:\secure\service-account.json --apply
```

Re-run the dry run and then `--apply` until `settingsCreated=0`, `discoverabilityFlagsWritten=0`, `presenceDocsCreated=0`, `avatarAccessDocsCreated=0` and `legacyFieldsDeleted=0`. A second `--apply` performs zero writes.

## 3. Local emulator verification (no service account)

```powershell
firebase emulators:start --project demo-easychat
node scripts/migrate_privacy.js --project demo-easychat --emulator http://127.0.0.1:8080
node scripts/migrate_privacy.js --project demo-easychat --emulator http://127.0.0.1:8080 --apply
```

## What is written

- `users/{uid}/settings/privacy`: `lastSeen=contacts`, `profilePhoto=contacts`, `status=contacts`, `statusUids=[]`, `readReceipts=true`, `addToGroups=contacts`, `findByUsername=everyone`, `linkPreviews=true`, `notifyPreview=true`. Legacy `generateLinkPreviews` and `notifyPreview` override those two booleans when present. Existing privacy docs are never overwritten.
- `users/{uid}.usernameDiscoverable`: `true` for the default `findByUsername=everyone`, `false` when an existing privacy doc says `nobody`. This keeps search working for legacy users during the compat window.
- `users/{uid}/private_data/presence`: copies a valid legacy `lastSeenTimestamp`; no doc is created when the legacy value is absent or not a timestamp.
- `avatarAccess/{uid}.jpg`: only when a custom avatar is indicated (public `profilePic` is non-default, or a private `profilePhoto` doc exists). `audience` comes from `profilePhoto`; `allowedUids` are the other members of chatrooms whose `userIds` array-contains the uid, capped at 200. The default profile picture needs no access doc.

Limit: the script does **not** check whether the avatar object actually exists in Storage. It creates the access doc when legacy/private data indicates a custom avatar; verify avatar URLs in the console if a stale `profilePic` value is suspected.

A legacy public `profilePic` is deleted only when `users/{uid}/private_data/profilePhoto` already exists. The script never creates that doc, so such fields stay in `legacyFieldsPendingDeletion` until the app (or a separate migration) writes the private doc.

## Compatibility window

Keep `app/firestore.rules` accepting writes to legacy public fields (`lastSeenTimestamp`, `profilePic`, `notifyPreview`, `generateLinkPreviews`, `usernameDiscoverable`) until every app version has shipped the new privacy screens and the migration reports no pending legacy fields. Do not cut over those public fields yet:

1. Run the dry run, then `--apply`, during a maintenance window.
2. Confirm emulator/full rules suite passes with `npm test` (requires the Firestore + Storage emulators on ports 8080/9199).
3. Keep the public fields writable for old clients; new clients read the privacy docs and `private_data/*`.
4. Only after all clients are upgraded and the migration is clean, remove legacy acceptance from the rules and clean up any remaining pending fields deliberately.

Never deploy rules or indexes from this step; this migration only touches Firestore data.
