# EasyChat Privacy Policy

_Last updated: 28 November 2026_

EasyChat is a personal messaging app. This policy explains what data the app stores in Firebase and what happens when you delete your account.

## Data we store

- **Account:** phone number (Firebase Authentication and `users/{uid}/private_data/phone`), a display username, and a profile photo if you upload one.
- **Messages:** 1:1 and group messages, including photo paths and captions, in Cloud Firestore. Message photos are stored in Firebase Storage.
- **Statuses:** text statuses you post; they expire after 24 hours. Status view markers record who saw a status.
- **Device token:** an FCM registration token used only to deliver push notifications. You can hide message text from notification previews in Profile.
- **Safety records:** your block list and reports you submit. Reports are write-only for clients and reviewed by the app owner.

Messages in notifications are masked by default only when you turn off "Message preview"; public user documents remain readable so username search works.

## How we use data

We use this data only to run the app: sign you in, deliver messages and notifications, show profiles/statuses, and enforce safety features. We do not sell your data and we do not run advertising or analytics SDKs.

## Retention and deletion

- Statuses are removed after 24 hours (client-side expiry; you can delete your own sooner).
- Deleting a chat removes that conversation for its participants.
- **Delete account** in Profile permanently removes your Auth account, profile, phone record, block list, reports, statuses, status views, and profile photo.
- Shared conversations are kept for the other participants, but messages you authored are anonymized to "Account deleted". Deleting them entirely would erase other people's history. Already-issued Storage download URLs cannot be revoked by security rules; the profile photo object itself is deleted.

Deletion requires a recent sign-in for security. If you see that message, sign out and sign in again before retrying.

## Third parties

Firebase (Google) provides Authentication, Firestore, Storage, Cloud Functions, and Cloud Messaging. Their own privacy terms apply to those services.

## Your choices

- Turn off notification previews in Profile.
- Block or report other users from contact info, group members, or a message.
- Delete individual chats/statuses, or delete your whole account from Profile.

## Contact

Questions about this policy can be sent to the developer listed in the app's About/footer (Ashutosh Anand).

## Changes

Policy changes will be published in the app and in this repository. Continued use after a change means you accept the updated policy.
