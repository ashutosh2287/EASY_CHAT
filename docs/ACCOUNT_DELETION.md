# Account deletion design (Stage 2)

## Decision

Deletion runs in one Admin SDK callable, `deleteAccount`, and deletes the **Auth user last**. Client security rules are intentionally unchanged: clients still cannot delete users, reports, status views, group messages, or other users' data.

Private, UID-owned data is deleted. Shared conversations are preserved for the other participants, but the deleted user's own message content is anonymized so the account is not recoverable from chat history.

## What is deleted

- `users/{uid}` and its `private_data/phone` and `blocked/*` subcollections.
- `statuses/{uid}/items/*` (including their `views/*`).
- The deleted user's `views/{uid}` documents under other users' statuses, and block entries in other users' lists that point at the deleted UID.
- `reports/{reporterId_reportedUserId}` where the reporter **or** the reported user is the deleted UID.
- `profilePics/{uid}.jpg` (the default avatar is shared and kept).

## What is preserved, but anonymized

Deleting whole 1:1 rooms or groups would destroy other people's history. Instead:

- 1:1 message documents authored by the UID keep their timestamp and room, but become text messages with `message = "Account deleted"`, `senderId = "deleted_user"`, and image fields cleared.
- Group messages authored by the UID become text messages with `text = "Account deleted"`, `senderId = "deleted_user"`, `senderName = "Deleted account"`, and image fields cleared.
- UID-keyed maps (`unreadCounts`, `lastRead`, `typing`, `lastMessageSenderId`, `lastMessageSenderName`, `otherUserNames`, `otherUserProfilePics`) are cleaned.
- The UID is removed from `groups.members` and `groups.admins`; another remaining admin is promoted when possible. The UID stays in `chatrooms.userIds` because removing it would break the surviving participant's read access and the two-member room rules.
- Chat media uploaded by the UID is **not** blanket-deleted: old messages may still be visible to other participants. Profile photo is deleted because it is owned by the account. Tokenized download URLs already issued cannot be revoked by Rules.

## Safety gates

- `request.auth` is required; the callable never trusts a UID supplied by the client.
- `request.auth.token.auth_time` must be within 5 minutes. The client also checks `FirebaseUser.getMetadata().getLastSignInTimestamp()` and asks the user to sign in again when stale.
- Auth deletion happens only after all cleanup batches succeed. A failure leaves partial cleanup; the operation is idempotent and can be retried, but there is no rollback.
- The client signs out immediately after success and clears in-memory block state so a stale session cannot recreate `users/{uid}.fcmToken`.

## Deployment

Requires deploying the new function and the collection-group `views`/`blocked` indexes:

```bash
firebase deploy --only firestore:indexes --project easychat-backend-6d90c
firebase deploy --only functions:deleteAccount --project easychat-backend-6d90c
```

No rules deployment is needed for Stage 2.
