# Duplicate 1-to-1 chatroom cleanup

`merge_duplicate_chatrooms.js` is an admin-only, standalone Node script. It is
outside `app/src`, so it is not shipped in the APK. It uses Node built-ins only.

## Back up first

Run these from your own authenticated shell (the app/assistant does not run
production commands):

```powershell
gsutil mb gs://YOUR_BACKUP_BUCKET
gcloud firestore export gs://YOUR_BACKUP_BUCKET/easychat-YYYYMMDD-HHMM `
  --project=easychat-backend-6d90c
```

Verify that the export completed in the Cloud Storage bucket before continuing.

## Dry run (default)

```powershell
node scripts/merge_duplicate_chatrooms.js `
  --project easychat-backend-6d90c `
  --service-account ./service-account.json
```

The report lists every duplicated participant pair with both document IDs, the
message count in each room, the last message time, and the last-message text.
It proposes deleting only rooms with zero messages, or merging rooms that both
contain messages into the room with the newest message.

## Apply

```powershell
node scripts/merge_duplicate_chatrooms.js `
  --project easychat-backend-6d90c `
  --service-account ./service-account.json --apply
```

During a merge, every source message is written to the surviving room with its
original document ID and exact `fields` (sender id, text and timestamp are not
regenerated). Identical messages are skipped. A non-empty source room is deleted
only after all of its message signatures are verified in the survivor. Conflicts
are printed and the source room is kept.

## Local emulator test

```powershell
node scripts/merge_duplicate_chatrooms.js --project demo-easychat `
  --emulator http://127.0.0.1:8080
```

Add `--apply` to exercise the write path against emulator data only.

## Safety notes

- Default is dry-run; `--apply` is required for any write.
- The service account needs Firestore Data Viewer and Firestore Data Editor.
- Keep `service-account.json` outside version control and remove it afterwards.
- The script does not touch group documents or production rules.
