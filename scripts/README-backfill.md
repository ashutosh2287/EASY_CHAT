# One-time `usernameLower` backfill

User search uses the index field `users/{uid}.usernameLower`. Accounts created before that field existed are invisible to search until the field is added. The app only backfills the **currently signed-in** account on launch; it must not rewrite other users' documents.

`backfill_username_lower.js` is an admin-run, idempotent helper. It has **no npm dependencies** (Node built-ins only), writes **only** `usernameLower` via a Firestore `updateMask`, and is **dry-run by default**.

## Check data in Firebase Console first

Open Firestore Database → `users`, and inspect 2–3 documents (yours, Ayush, Divyansh, Test user1). For each:

- Is `usernameLower` present?
- Is it exactly `username` lowercased and trimmed (no leading/trailing spaces)?
- Is the display `username` still correctly capitalized? (Do not edit it.)

If `usernameLower` is missing or stale on other users, run the script below using a service account with **Firestore Data Viewer + Firestore Data Editor**. Keep the key file outside the repo and delete it afterwards.

## Dry run (prints, writes nothing)

```powershell
node scripts/backfill_username_lower.js --project YOUR_PROJECT_ID --service-account D:\secure\service-account.json
```

## Apply

```powershell
node scripts/backfill_username_lower.js --project YOUR_PROJECT_ID --service-account D:\secure\service-account.json --apply
```

Safer rollout: add `--limit 10`, rerun until the dry-run reports `missing=0`.

## Local emulator verification (no service account)

```powershell
node scripts/backfill_username_lower.js --project demo-easychat --emulator http://127.0.0.1:8080 --token owner
node scripts/backfill_username_lower.js --project demo-easychat --emulator http://127.0.0.1:8080 --token owner --apply --limit 1
```

`--token` exists only for local emulator testing; production runs use the service account's OAuth2 token.

## New accounts and renames

No backfill is needed for new data: signup (`LoginUsernameActivity` → `UserRepository.createUser`) and both rename paths (`LoginUsernameActivity` and `ProfileFragment` → `UserRepository.updateUsername`) already write `usernameLower` from the trimmed username.
