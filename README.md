# EasyChat

EasyChat is an Android messaging app built with **Java**, **Android Views**, and **Firebase**. It supports phone OTP sign-in, 1-to-1 and group messaging, server-sent FCM pushes with conversation grouping, contact details with privacy-scoped phone display, 24-hour text statuses, in-chat search, local notification mute, theming, and Firestore/Storage security rules with automated tests.

---

## Table of Contents

- [Overview](#overview)
- [Current Features](#current-features)
- [Tech Stack](#tech-stack)
- [App Architecture](#app-architecture)
- [Project Structure](#project-structure)
- [Core Flows](#core-flows)
- [Authentication Flow](#authentication-flow)
- [Screens & Navigation](#screens--navigation)
- [Data Models](#data-models)
- [Firebase Collections & Security](#firebase-collections--security)
- [Repositories](#repositories)
- [Adapters](#adapters)
- [Utilities](#utilities)
- [Build Configuration](#build-configuration)
- [Setup Instructions](#setup-instructions)
- [Testing](#testing)
- [Maintenance Scripts](#maintenance-scripts)
- [Known Limitations & Deferred Work](#known-limitations--deferred-work)
- [Developer](#developer)
- [License](#license)

---

## Overview

| Item | Value |
|------|-------|
| Package / application ID | `com.chatterbox.easychat` |
| Language | Java 11 source/target |
| UI | Android Views, Material 3, RecyclerView, XML layouts |
| Min SDK | 26 |
| Target / compile SDK | 35 |
| Version | `1.0` (`versionCode 1`) |
| Backend | Firebase Authentication, Cloud Firestore, Firebase Storage, Firebase Cloud Messaging, App Check |
| Gradle / AGP | Gradle `9.9.2`, Android Gradle Plugin `9.4.1` |
| Architecture | Layered MVC/MVVM-style hybrid; repositories + models + pure utilities; no Compose, no Kotlin, no Room |

The app uses Firestore listeners for live chat/group data and `SharedPreferences` for local-only settings such as theme, accent, mute state, and the one-time notification permission request flag.

---

## Current Features

### Authentication & profile

| Feature | Description |
|---------|-------------|
| Phone OTP sign-in | `LoginPhoneNumberActivity` + `LoginOtpActivity` use Firebase Phone Authentication with a 60-second resend timer. `LoginOtpViewModel` holds OTP state. |
| E.164 normalization | `PhoneNumberUtil.normalizeToE164(...)` normalizes the entered phone number before auth. |
| Username setup | `LoginUsernameActivity` enforces a minimum of 3 characters. |
| Username search | `SearchUserActivity` performs debounced, case-insensitive prefix search on `usernameLower` (`SEARCH_MIN_LENGTH = 3`, `SEARCH_LIMIT = 20`) with a read-only fallback scan for legacy accounts that lack `usernameLower`. |
| Profile editing | `ProfileFragment` updates the username and uploads a profile picture to Firebase Storage. |
| Profile picture viewer | `ProfilePicViewActivity` shows a full-screen image. |
| Online / last seen | `lastSeenTimestamp` is refreshed while the app is active and formatted by `UserRepository.formatLastSeen(...)`. |
| Message preview privacy | `ProfileFragment` toggles optional `users/{uid}.notifyPreview` (default `true`); Cloud Functions replace text with `New message` when it is `false`. |
| Logout | Clears `users/{uid}.fcmToken` while still authenticated, then signs out and returns to `SplashActivity`. |

### 1-to-1 messaging

| Feature | Description |
|---------|-------------|
| Real-time messages | Firestore listener through `MessageRepository.observeMessages(...)`; 50-message pages (`PAGE_SIZE = 50`) load older messages on scroll. |
| Deterministic chatrooms | `ChatroomIdGenerator` builds canonical IDs as sorted `uid1_uid2`; `ChatroomResolver` also understands legacy reversed IDs and prefers the room that actually holds messages. |
| Safe chatroom creation | `ChatroomRepository.createChatroomSafely(...)` uses a transaction to avoid duplicate rooms when both users open a chat at the same time. |
| Send / copy / edit / delete | Long-press actions in `ChatRecyclerAdapter`; edits add `editedAt`, deletes leave a placeholder document. |
| Read receipts | `lastRead` and `unreadCounts` are maintained per participant. |
| Typing indicator | Dynamic `typing.<uid>` data is observed and expires after 5 seconds. |
| Status reply prefill | Opening a chat from a status passes `EXTRA_STATUS_REPLY`. |
| Search in chat | `SearchInChatActivity` debounces input by 250 ms, searches a bounded recent page, filters client-side (Firestore has no `contains()` query), and returns `EXTRA_MESSAGE_ID` so `ChatActivity` scrolls to the result. |
| Contact info | Tapping the 1:1 toolbar avatar/name opens `ContactInfoActivity`. Group headers still open `GroupInfoActivity`. |

### Groups

| Feature | Description |
|---------|-------------|
| Group creation | `NewGroupActivity` validates a 1–40 character name and 2–50 members, then writes `groups/{groupId}` plus an initial `created` system message. |
| Group messaging | `ChatActivity` has a group mode backed by `GroupRepository` and `GroupMessageModel`; supports text and system rows with sender names and paging. |
| Group info | `GroupInfoActivity` shows/updates members, supports adding members, admin removal, rename, mute (Off / 8h / 7d / Always), and leave flow. |
| System events | `created`, `added`, `removed`, and `left` events are rendered by `GroupSystemMessageText`. |
| Common groups | `ContactInfoActivity` loads groups the current user is in and filters by the other user's membership using `GroupModel.isMember(...)`. Tapping a row opens the existing group conversation. |
| Unified Chats list | `ChatFragment` merges 1:1 chatrooms and groups into `ChatListEntry` rows via `ChatListMerger`, sorted client-side by last-message time. |
| Group photo field | `photoUrl` is modeled and allowed by rules; the current creation UI focuses on name and member selection. |

### Contact information & privacy

| Feature | Description |
|---------|-------------|
| Phone display | `UserRepository.getContactPhone(...)` performs a narrow exact `get` on `users/{otherUid}/private_data/phone`. List queries are denied by rules. |
| Visibility rule | Phone is readable by the owner or by a user sharing an existing **1-to-1** chatroom. Group membership alone does not grant phone access. |
| Copy phone | `ContactInfoActivity` copies the formatted number to the clipboard. |
| Graceful fallback | Missing/unavailable phone shows `Not available`; no public/unrestricted phone field is written. |
| Local mute | `MuteDurations` offers Off, 8 hours, 7 days, and Always. `ChatNotificationPrefs` stores `muted_until_<key>` locally: sender UID for 1:1 pushes and `muted_until_<groupId>` for groups. `FCMNotificationService` suppresses display only on this device. |

### Statuses

| Feature | Description |
|---------|-------------|
| Text-only statuses | `StatusComposerDialog` posts up to 500 characters to `statuses/{ownerId}/items/{statusId}`. |
| 24-hour lifetime | `expiresAt` is exactly 24 hours after `createdAt`. |
| Contact-only visibility | Reads are scoped to contacts resolved from existing chatrooms; rules enforce the same restriction. |
| Viewer | `StatusViewerActivity` has 5-second auto-advance, tap/swipe navigation, progress UI, viewed markers, own-status deletion, and reply-in-chat prefill. |
| Theme tokens | Backgrounds use `surface`, `primaryContainer`, or `secondaryContainer` tokens, not stored hex colors. |

### UI, notifications & integrity

| Feature | Description |
|---------|-------------|
| Bottom navigation | `MainActivity` hosts Chat and Profile tabs; icons are vertically centered, equal-sized, and keep purple selected/unselected colors in a 64dp bar. |
| Theme & accents | `ThemeManager` persists `system` / `light` / `dark` and six accents: Indigo, Violet, Azure, Teal, Rose, Forest. `BaseActivity` applies them before `super.onCreate()` to avoid a flash. |
| Material 3 + edge-to-edge | `Theme.Material3.DayNight.NoActionBar`, insets handling, RTL support, dark theme, rounded avatars/cards, and purple/lavender accents. |
| FCM receive & deep link | Channel `easychat_chat_channel`; data-only payloads are parsed by `FcmNotificationPayload`. Taps open `SplashActivity` with `userId` (1:1) or `EXTRA_GROUP_ID` / `EXTRA_GROUP_NAME` (group), then route to the matching chat. New tokens update `users/{uid}.fcmToken`; logout deletes it. |
| Conversation grouping | Notifications are stacked by `chatroom:<id>` or `group:<id>` with a summary notification; the same conversation open in `ChatActivity` suppresses duplicate display via `ChatForegroundTracker`. |
| Notification settings | Profile row opens the system app notification settings; message-preview privacy is controlled separately by `notifyPreview`. |
| App Check | Debug builds use the debug provider; release builds use Play Integrity. Initialized in `EasyChatApplication`. |
| Notification permission | One-time `POST_NOTIFICATIONS` request tracked in `easychat_prefs`. |

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 11 |
| UI | Android Views, XML layouts, Material 3, RecyclerView |
| Navigation | Intents + `BottomNavigationView`; no Navigation Component |
| Local state | `SharedPreferences`, `LiveData` in ViewModels |
| Auth | Firebase Authentication (Phone OTP) |
| Database | Cloud Firestore with live listeners and cursor pagination |
| Storage | Firebase Storage for profile pictures |
| Push | Firebase Cloud Messaging (data-only receive/display) + Cloud Functions sender (Node 20, plain JavaScript) |
| Integrity | Firebase App Check (debug provider / Play Integrity) |
| Image loading | Glide `4.16.0` |
| Country picker | CountryCodePicker `2.7.3` |
| Testing | JUnit 4, Robolectric, AndroidX test/Espresso, `@firebase/rules-unit-testing`, Node built-in `node:test` |

### Main dependencies

From `app/build.gradle.kts` and `gradle/libs.versions.toml`:

```text
Firebase BOM 34.19.0
  firebase-firestore 26.6.0
  firebase-auth 24.2.0
  firebase-storage 22.0.2
  firebase-messaging 25.1.3
  firebase-ui-firestore 9.1.1
  firebase-appcheck 18.0.1 (+ debug / playintegrity variants)

AndroidX / Material
  appcompat 1.8.0
  material 1.14.0
  activity 1.10.0
  constraintlayout 2.2.2

Other
  ccp 2.7.3
  glide 4.16.0 (+ compiler 4.15.1)
  integrity 1.6.0

Test
  junit 4.13.2
  robolectric 4.17
  arch-core-testing 2.2.0
  espresso-core 3.7.0
```

---

## App Architecture

```text
┌────────────────────────────────────────────────────────────┐
│ UI Layer                                                   │
│ Activities, Fragments, BottomSheetDialog, XML layouts      │
│ Splash / Login / Main / Chat / ContactInfo / Groups /      │
│ Search / Status / ProfilePic viewer                        │
├────────────────────────────────────────────────────────────┤
│ ViewModel Layer (partial)                                  │
│ ChatViewModel, LoginOtpViewModel (LiveData + state)         │
├────────────────────────────────────────────────────────────┤
│ Adapter Layer                                              │
│ Plain RecyclerView adapters; one legacy FirebaseUI adapter │
├────────────────────────────────────────────────────────────┤
│ Repository Layer                                           │
│ Auth / User / Chatroom / Message / Group / Status + pure   │
│ ChatroomResolver                                           │
├────────────────────────────────────────────────────────────┤
│ Model & Utility Layer                                      │
│ POJOs, DisplayMessage, ChatListEntry, ID generator,         │
│ formatters, merge logic, mute prefs                        │
├────────────────────────────────────────────────────────────┤
│ Firebase Backend                                           │
│ Auth, Firestore, Storage, FCM, App Check, Cloud Functions   │
└────────────────────────────────────────────────────────────┘
```

**Design notes**

- UI classes stay thin where possible: they call repositories and render through adapters.
- Most list data comes from Firestore listeners; the chats list merges two Firestore queries client-side to avoid a new composite index.
- Pure logic (`ChatroomResolver`, `ChatListMerger`, ID generation, formatters, FCM payload parsing) is Firebase-free and JVM-testable.
- Theme, accent, mute, and the notification-permission flag are local-only `SharedPreferences` state.
- Cloud Functions are the only FCM sender; the app only registers tokens, receives data payloads, and suppresses local display when muted or in the foreground.

---

## Project Structure

```text
EasyChat/
├── app/
│   ├── build.gradle.kts                 # App plugin, SDKs, dependencies
│   ├── google-services.json             # Firebase Android config
│   ├── firestore.rules                  # Firestore security rules
│   ├── storage.rules                    # Storage security rules
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Activities + FCMNotificationService
│       │   ├── java/com/chatterbox/easychat/
│       │   │   ├── EasyChatApplication.java
│       │   │   ├── BaseActivity.java
│       │   │   ├── ThemeManager.java
│       │   │   ├── ChatroomIdGenerator.java
│       │   │   ├── SplashActivity.java
│       │   │   ├── LoginPhoneNumberActivity.java
│       │   │   ├── LoginOtpActivity.java
│       │   │   ├── LoginOtpViewModel.java
│       │   │   ├── LoginUsernameActivity.java
│       │   │   ├── MainActivity.java
│       │   │   ├── ChatFragment.java
│       │   │   ├── ProfileFragment.java
│       │   │   ├── ChatActivity.java
│       │   │   ├── ChatViewModel.java
│       │   │   ├── ContactInfoActivity.java
│       │   │   ├── NewGroupActivity.java
│       │   │   ├── GroupInfoActivity.java
│       │   │   ├── SearchUserActivity.java
│       │   │   ├── SearchInChatActivity.java
│       │   │   ├── StatusComposerDialog.java
│       │   │   ├── StatusViewerActivity.java
│       │   │   ├── ProfilePicViewActivity.java
│       │   │   ├── FCMNotificationService.java
│       │   │   ├── adapter/              # 9 RecyclerView adapters
│       │   │   ├── model/                # 8 models/view models
│       │   │   ├── repository/           # 7 repositories/resolvers
│       │   │   └── utils/                # 12 helpers (incl. FCM payload + foreground tracker)
│       │   └── res/                      # layouts, drawables, values, menus
│       ├── debug/java/.../AppCheckInitializer.java     # Debug provider
│       ├── release/java/.../AppCheckInitializer.java   # Play Integrity
│       ├── test/java/...                 # 179 JVM unit tests
│       └── androidTest/java/...          # 1 instrumented smoke test
├── tests/
│   ├── firestore.rules.test.js          # 83 rules tests (incl. notifyPreview)
│   └── user-search.test.js              # 9 search tests
├── functions/
│   ├── index.js                         # onDocumentCreated FCM triggers
│   ├── src/notificationLogic.js         # pure recipient/payload decisions
│   ├── test/notificationLogic.test.js   # 15 node:test tests
│   ├── package.json                     # Node 20, firebase-admin/functions only
│   └── .gitignore
├── scripts/
│   ├── backfill_username_lower.js       # One-time usernameLower backfill
│   ├── merge_duplicate_chatrooms.js     # One-time duplicate-room cleanup
│   ├── README-backfill.md
│   └── README-duplicate-chatrooms.md
├── firebase.json                        # Rules paths, functions source + emulators
├── .firebaserc                          # Default Firebase project
├── package.json / package-lock.json     # Node rules-test harness
├── gradle/libs.versions.toml            # Version catalog
├── build.gradle.kts / settings.gradle.kts
├── gradlew / gradlew.bat
└── README.md
```

---

## Core Flows

### Send a 1-to-1 message

```text
ChatActivity
  → MessageRepository.sendMessageWithServerTimestamp(...)
  → chatrooms/{id}/chats/{messageId}
  → ChatroomRepository.updateChatroomAfterMessage(...)
  → live listener updates ChatRecyclerAdapter
  → Cloud Function onChatMessageCreated sends FCM to the other participant
```

### Send an FCM push

```text
New message document
  → Cloud Function (onChatMessageCreated / onGroupMessageCreated)
  → one chatroom/group get + batched user prefs get (no listeners)
  → exclude sender/system messages/missing tokens
  → per-recipient bodyPreview (notifyPreview=false becomes "New message")
  → sendEach in batches of 500, data-only, android priority high
  → app parses payload, checks mute + foreground, then displays stacked notification
```

### Open a group conversation

```text
ChatFragment merged row (GroupModel)
  → ChatActivity with EXTRA_GROUP_ID / EXTRA_GROUP_NAME
  → GroupRepository.observeMessages(...)
  → ChatRecyclerAdapter renders text + system rows
```

### Open contact information

```text
ChatActivity 1:1 toolbar avatar/name
  → ContactInfoActivity(EXTRA_USER_ID, EXTRA_USERNAME, EXTRA_CHATROOM_ID)
  → UserRepository.getContactPhone(...)
  → GroupRepository.getGroupsForUser(...) filtered by GroupModel.isMember(otherUid)
  → CommonGroupsAdapter
```

### Search inside a chat

```text
ChatActivity 1:1 toolbar search icon
  → SearchInChatActivity
  → MessageRepository.searchMessages(chatroomId)  // most recent PAGE_SIZE only
  → client-side text filter
  → result tap returns EXTRA_MESSAGE_ID
  → ChatActivity scrolls via ChatRecyclerAdapter.adapterPositionForDocumentId(...)
```

### Post a status

```text
StatusComposerDialog
  → StatusRepository.createStatus(...)
  → statuses/{ownerId}/items/{statusId}
  → StatusAdapter on Chats tab
  → StatusViewerActivity (auto-advance, viewed marker, delete own, reply prefill)
```

---

## Authentication Flow

```text
SplashActivity
├── logged in ──> MainActivity
└── not logged in
    └── LoginPhoneNumberActivity
        └── LoginOtpActivity (60s resend timer)
            └── LoginUsernameActivity (min 3 chars)
                └── MainActivity
```

**Notification deep link**

```text
FCM tap → SplashActivity
        ├── 1:1: extra "userId" → fetch UserModel → MainActivity → ChatActivity
        └── group: extra EXTRA_GROUP_ID / EXTRA_GROUP_NAME → MainActivity → ChatActivity (group mode)
```

---

## Screens & Navigation

```text
SplashActivity (LAUNCHER, exported)
├── [Logged In] → MainActivity
│   ├── Bottom nav: Chats → ChatFragment
│   │   ├── Status tray → StatusComposerDialog / StatusViewerActivity
│   │   ├── 1:1 row → ChatActivity
│   │   └── group row → ChatActivity (group mode)
│   ├── Bottom nav: Profile → ProfileFragment
│   │   ├── Update username
│   │   ├── Upload profile picture
│   │   ├── Notification settings (system) + message preview toggle
│   │   └── Logout → SplashActivity (token cleared first)
│   └── Search button → SearchUserActivity → ChatActivity
│
├── [Not Logged In] → LoginPhoneNumberActivity → LoginOtpActivity
│                     → LoginUsernameActivity → MainActivity
│
└── [FCM deep link] → SplashActivity → MainActivity → ChatActivity

ChatActivity
├── Toolbar: back, name/avatar, contact info (1:1) or group info (group), search (1:1)
├── Message list: text + date separators + system rows
└── Composer: send, status-reply prefill

ContactInfoActivity (1:1 only)
├── Avatar + username
├── Phone (when authorized) + copy action
├── Common groups
├── Message action
├── Search-in-chat action
└── Mute dialog (Off / 8h / 7d / Always)

NewGroupActivity → GroupInfoActivity (mute dialog) ↔ ChatActivity (group mode)
StatusViewerActivity ↔ ChatActivity (reply prefill)
ProfilePicViewActivity (full-screen image)
```

### Manifest components

| Component | Exported | Purpose |
|-----------|----------|---------|
| `SplashActivity` | `true` | Launcher and FCM deep-link entry |
| `MainActivity` | `false` | Home with bottom navigation |
| `LoginPhoneNumberActivity` | `false` | Phone input |
| `LoginOtpActivity` | `false` | OTP verification |
| `LoginUsernameActivity` | `false` | Username setup |
| `ChatActivity` | `false` | 1:1 or group chat |
| `ContactInfoActivity` | `false` | 1:1 contact details |
| `NewGroupActivity` | `false` | Group creation |
| `GroupInfoActivity` | `false` | Group details/members |
| `SearchUserActivity` | `false` | User search |
| `SearchInChatActivity` | `false` | In-chat message search |
| `StatusViewerActivity` | `false` | Status viewer |
| `ProfilePicViewActivity` | `false` | Full-screen avatar |
| `FCMNotificationService` | `false` | FCM receive/display + token refresh |

### Intent extras

| Extra | Used by | Meaning |
|-------|---------|---------|
| `EXTRA_CHATROOM_ID` | `ChatActivity`, `SearchInChatActivity`, `StatusViewerActivity` | 1:1 chatroom ID |
| `EXTRA_GROUP_ID` / `EXTRA_GROUP_NAME` | `ChatActivity` | Group conversation identity |
| `EXTRA_MESSAGE_ID` | `ChatActivity` | Search result to scroll to |
| `EXTRA_STATUS_REPLY` | `ChatActivity` | Prefilled reply text from a status |
| `EXTRA_USER_ID` / `EXTRA_USERNAME` | `ContactInfoActivity`, `SearchInChatActivity` | Other participant identity |
| `EXTRA_MY_USER_ID` | `SearchInChatActivity` | Current user ID |
| `EXTRA_LEFT_GROUP` / `EXTRA_UPDATED_NAME` | `GroupInfoActivity` | Leave/rename result flags |
| `EXTRA_OWNER_ID` / `EXTRA_OWNER_NAME` / `EXTRA_OWNER_PIC` | `StatusViewerActivity` | Status owner identity |
| `EXTRA_IS_MINE` / `EXTRA_START_INDEX` | `StatusViewerActivity` | Own-status flag and start position |
| `"phone"` | Login flow | Phone number passed to OTP step |
| `"userId"` | `SplashActivity` | 1:1 FCM deep-link sender ID |
| `EXTRA_GROUP_ID` / `EXTRA_GROUP_NAME` | `SplashActivity`, `ChatActivity` | Group FCM deep-link conversation identity |

---

## Data Models

### `UserModel` — `users/{userId}`

| Field | Type | Notes |
|-------|------|-------|
| `username` | String | Display name, min 3 chars |
| `usernameLower` | String | Search index |
| `userId` | String | Firebase Auth UID |
| `fcmToken` | String? | Updated by `FCMNotificationService`, deleted on logout, cleared by functions on stale-token errors |
| `notifyPreview` | Boolean? | Optional; missing means `true`. Owner-only write; `false` masks push text as `New message` |
| `profilePic` | String? | Defaults to `profilePics/default_profile_pic.png` |
| `createdTimestamp` | Timestamp | Account creation |
| `lastSeenTimestamp` | Timestamp | Presence display |
| `phone` | String? | Model field for compatibility; **public document writes of `phone` are forbidden by rules**. Authoritative phone data is in `private_data/phone`. |

### `ChatroomModel` — `chatrooms/{chatroomId}`

| Field | Type | Notes |
|-------|------|-------|
| `chatroomId` | String | Canonical sorted `uid1_uid2` |
| `userIds` | List\<String\> | Exactly two participants |
| `lastMessage` | String | Preview text |
| `lastMessageSenderId` | String | Sender of last message |
| `lastMessageTimestamp` | Timestamp | List ordering |
| `otherUserNames` / `otherUserProfilePics` | Map | Per-participant cached display data |
| `otherUserName` / `otherUserProfilePic` | String? | Legacy singular fields tolerated by parser |
| `unreadCounts` | Map | `uid -> count` |
| `lastRead` | Map | `uid -> Timestamp` |

Typing is stored as dynamic `typing.<uid>` data by `ChatroomRepository`; it is not an explicit Java field.

### `ChatMessageModel` — `chatrooms/{chatroomId}/chats/{messageId}`

| Field | Type | Notes |
|-------|------|-------|
| `documentId` | String | `@DocumentId` message ID |
| `message` | String | Text, max 5000 |
| `senderId` | String | Must equal `auth.uid` on create |
| `timestamp` | Timestamp | Required |
| `editedAt` | Timestamp? | Set when sender edits |

### `GroupModel` — `groups/{groupId}`

| Field | Type | Notes |
|-------|------|-------|
| `groupId` | String | `@DocumentId` |
| `name` | String | 1–40 chars |
| `photoUrl` | String? | Modeled/allowed; creation UI is name + members |
| `createdBy` | String | Creator UID |
| `createdAt` | Timestamp | Server timestamp |
| `members` | List\<String\> | 2–50 UIDs |
| `admins` | List\<String\> | Subset of `members` |
| `lastMessage` / `lastMessageSenderId` / `lastMessageSenderName` | String | Group preview |
| `lastMessageTimestamp` | Timestamp | List ordering |

Constants: `MIN_MEMBERS = 2`, `MAX_MEMBERS = 50`, `MAX_NAME_LENGTH = 40`, `MAX_MESSAGE_LENGTH = 5000`.

### `GroupMessageModel` — `groups/{groupId}/messages/{messageId}`

| Field | Type | Notes |
|-------|------|-------|
| `messageId` | String | `@DocumentId` |
| `senderId` / `senderName` | String | Author identity |
| `text` | String | 1–5000 after trim for text messages |
| `timestamp` | Timestamp | Required |
| `type` | String | `text` or `system` |
| `systemEvent` | String? | `created`, `added`, `removed`, `left` |
| `targetUserId` | String? | Affected user for system events |

Group messages are immutable in v1.

### `StatusItem` — `statuses/{ownerId}/items/{statusId}`

| Field | Type | Notes |
|-------|------|-------|
| `statusId` | String | `@DocumentId` |
| `ownerId` | String | Author UID |
| `kind` | String | `text` |
| `text` | String | Non-blank, max 500 |
| `backgroundToken` | String | `surface`, `primaryContainer`, `secondaryContainer` |
| `createdAt` / `expiresAt` | Timestamp | `expiresAt = createdAt + 24h` |

Views are stored at `statuses/{ownerId}/items/{statusId}/views/{viewerId}` with `viewerId` and `seenAt`.

### UI-only models

| Class | Purpose |
|-------|---------|
| `ChatListEntry` | One merged Chats row; kind is `CHATROOM` or `GROUP`. |
| `DisplayMessage` | Common interface for 1:1 and group messages used by `ChatRecyclerAdapter`. |

---

## Firebase Collections & Security

```text
Firestore
├── users/{userId}
│   ├── username, usernameLower, userId, fcmToken, notifyPreview,
│   │   profilePic, createdTimestamp, lastSeenTimestamp
│   └── private_data/phone        # exact doc ID "phone", field "phone"
│
├── chatrooms/{chatroomId}
│   ├── userIds[], lastMessage*, otherUserNames, otherUserProfilePics,
│   │   unreadCounts, lastRead, typing.<uid>
│   └── chats/{messageId}         # message, senderId, timestamp, editedAt
│
├── groups/{groupId}
│   ├── name, photoUrl, createdBy, createdAt, members[], admins[],
│   │   lastMessage*, lastMessageTimestamp
│   └── messages/{messageId}      # text or system message
│
└── statuses/{ownerId}
    └── items/{statusId}          # text status
        └── views/{viewerId}      # viewed marker

Firebase Storage
├── profilePics/default_profile_pic.png   # public read, no write
└── profilePics/{userId}.jpg              # authenticated read, owner write,
                                          # < 5 MiB, contentType image/*
```

### Firestore rules summary (`app/firestore.rules`)

| Area | Guarantee |
|------|-----------|
| Users | Any authenticated user may read; only the UID owner may create/update; writes are key-whitelisted so a public `phone` field cannot be reintroduced. Optional `notifyPreview` must be a boolean and is owner-only. No user delete. |
| Private phone | Exact `get` allowed for owner or a user sharing a 1-to-1 chatroom (canonical and legacy IDs checked, membership verified). `list: if false`. Writes owner-only. Group membership does not grant access. |
| Chatrooms | Read/delete only by participants. Create requires exactly two distinct participants, caller included, and canonical sorted ID. Update cannot change `userIds` (legacy reversed IDs tolerated). |
| 1:1 messages | Parent membership required. Create requires `senderId == auth.uid`, non-null timestamp, string message ≤ 5000. Only the original sender may edit, and only `message` / `editedAt`. Either participant may delete. |
| Groups | Read only for members. Create validates name 1–40, 2–50 members, creator admin/member, admins subset of members, timestamps, and last-message fields. Updates are limited to admin edit, member leave, or last-message refresh. Delete is false. |
| Group messages | Members only. Strict text/system shapes, text ≤ 5000, immutable (no client edit/delete). |
| Statuses | Owner or 1-to-1 chat contact may read; owner-only create/delete; strict key/type/token/24h expiry validation. Views are viewer-only writes and readable only by owner or that viewer. |

### Storage rules summary (`app/storage.rules`)

- Default avatar is public-read and immutable.
- User avatars are authenticated-read; only the owner can write, with `< 5 MiB` and `image/*` content type.
- All other paths are authenticated-read with no client writes.
- Tokenized download URLs stored on user documents cannot be revoked by Storage rules alone.

### Cloud Functions (FCM sender)

| Item | Behavior |
|------|----------|
| Triggers | `onDocumentCreated` for `chatrooms/{chatroomId}/chats/{messageId}` and `groups/{groupId}/messages/{messageId}`; system messages and messages with no sender are skipped. |
| Reads per message | One parent document (`chatroom` or `group`) plus one batched `getAll` over member `users` documents. No listeners and no message-history queries. |
| Recipients | Deduplicated members excluding the sender, system events, and users without `fcmToken`. |
| Payload | Data-only Android message with `type`, `senderId`, `senderName`, `chatroomId` or `groupId`, `groupName`, `bodyPreview` (max 100 characters), and `messageId`; `android.priority = high`. |
| Privacy | `notifyPreview === false` produces `bodyPreview = "New message"` for that recipient only; missing field defaults to `true`. |
| Sending | `sendEach` in batches of 500. Stale tokens are cleared only for `messaging/registration-token-not-registered` or `messaging/invalid-argument`, and only when the stored token still matches. |
| Runtime | Node 20, plain JavaScript, only `firebase-admin` and `firebase-functions` runtime dependencies. Deploying requires a Blaze project; the assistant never deploys. |

---

## Repositories

| Repository | Responsibility |
|------------|----------------|
| `AuthRepository` | Current UID, login state, sign-out, phone auth calls. |
| `UserRepository` | User CRUD, username search with legacy fallback, last-seen formatting, FCM token updates/clear, `notifyPreview` toggle, private phone lookup. |
| `ChatroomRepository` | Transactional chatroom creation, canonical/legacy resolution, last-message metadata, typing, read receipts, deletion in 450-write batches. |
| `ChatroomResolver` | Pure, Firebase-free choice of which 1:1 room is authoritative for opening and list merging. |
| `MessageRepository` | 1:1 message paging, live listener, bounded search, send/edit/delete. |
| `GroupRepository` | Groups and group messages, membership/admin changes, add/remove/leave, system messages, paging. |
| `StatusRepository` | Text statuses, contact-scoped reads, viewed markers, own deletion. |

---

## Adapters

| Adapter | Base | Data / behavior |
|---------|------|-----------------|
| `RecentChatsAdapter` | `RecyclerView.Adapter` | Effective merged Chats list; renders 1:1 and group rows plus last-seen text. |
| `RecentChatRecyclerAdapter` | `FirestoreRecyclerAdapter` | Legacy FirebaseUI chats adapter; still contains unread-badge display logic. |
| `ChatRecyclerAdapter` | `RecyclerView.Adapter` | 1:1/group messages, date headers, left/right bubbles, sender names, system rows, edited labels, `Seen`, and search-result position mapping. |
| `ChatSearchAdapter` | `RecyclerView.Adapter` | In-chat search results. |
| `SearchUserRecyclerAdapter` | `RecyclerView.Adapter` | User search results; marks self as `(Me)`. |
| `CommonGroupsAdapter` | `RecyclerView.Adapter` | Contact's common groups. |
| `GroupMembersAdapter` | `RecyclerView.Adapter` | Group member list and add/remove actions. |
| `StatusAdapter` | `RecyclerView.Adapter` | Status tray on the Chats tab. |

---

## Utilities

| Utility | Purpose |
|---------|---------|
| `AndroidUtil` | Toasts, intents, `UserModel` handoff between activities. |
| `FirebaseUtil` | Firestore/Firebase helpers. |
| `ChatroomIdGenerator` | Canonical sorted 1:1 IDs; legacy ID validation. |
| `ChatListMerger` | Merge/deduplicate/sort chatroom and group rows. |
| `ChatForegroundTracker` | In-memory key of the conversation currently open; suppresses duplicate notifications. |
| `FcmNotificationPayload` | Pure parser for data-only FCM payloads; derives title, text, mute key, and foreground key. |
| `ChatNotificationPrefs` | Local mute state keyed by sender UID (1:1) or group ID. |
| `MuteDurations` | Mute options: Off / 8h / 7d / Always. |
| `PhoneFormatter` | Phone display formatting for contact info. |
| `PhoneNumberUtil` | E.164 normalization/validation. |
| `TimeFormatUtils` | Relative/last-seen formatting. |
| `GroupSystemMessageText` | Human-readable group event text. |

---

## Build Configuration

### Gradle

```kotlin
// app/build.gradle.kts
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

android {
    namespace = "com.chatterbox.easychat"
    compileSdk = 35
    minSdk = 26
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
    // Java 11 source/target compatibility
}
```

App Check source sets:

- `app/src/debug/java/.../AppCheckInitializer.java` → `DebugAppCheckProviderFactory`
- `app/src/release/java/.../AppCheckInitializer.java` → `PlayIntegrityAppCheckProviderFactory`

---

## Setup Instructions

### Prerequisites

- Android Studio compatible with AGP `9.4.1` / Gradle `9.9.2`
- JDK 17 for Gradle (app source/target is Java 11)
- Node.js **20** for Cloud Functions (the rules tests also need Node 20+; local Node 24 emits an `EBADENGINE` warning but tests pass)
- Firebase CLI for rules/functions deployment and the Firestore emulator
- A Firebase project with:
  - Phone Authentication enabled
  - Cloud Firestore created
  - Storage bucket created
  - Cloud Messaging enabled
  - App Check configured

### Firebase setup

1. Register the Android app with package `com.chatterbox.easychat`.
2. Place `google-services.json` in `app/`.
3. Enable **Authentication → Sign-in method → Phone** and **Cloud Messaging**.
4. Create Firestore and Storage.
5. Put the Firebase project on the **Blaze** plan and set a billing budget/alert before deploying functions.
6. Install and test the Cloud Functions dependencies (run from the repo root):

   ```bash
   cd functions
   npm install
   npm test
   cd ..
   ```

7. Deploy from the repo root (user-run only; the assistant does not deploy):

   ```bash
   firebase deploy --only functions
   firebase deploy --only firestore:rules,storage
   ```

8. For App Check debug builds, add the debug token from logcat in **Firebase Console → App Check → Apps → Manage debug tokens**.
9. Read function logs after sending a message:

   ```bash
   firebase functions:log
   ```

> Production rules and functions must be deployed after any related change. Stale rules cause `PERMISSION_DENIED`, especially for group creation and private phone reads; without deployed functions, no push is sent.

### Build

```bash
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

Install the debug APK on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Testing

### JVM unit tests

```bash
.\gradlew.bat testDebugUnitTest
```

Current suite: **179 tests**, 0 failures (21 test classes). Coverage includes models, chatroom ID/resolution, chat list merging, group rules builders, phone formatting, mute durations, time formatting, FCM payload parsing/grouping keys, user repository validation, and view models.

### Firestore rules tests

Run from the repo root because the tests read `app/firestore.rules` relative to the working directory. The one-shot command starts and stops the emulator automatically:

```bash
firebase emulators:exec --only firestore --project demo-easychat "npm test"
```

Current suite: **92 tests** (83 rules + 9 user-search). Coverage includes users, chatrooms, messages, 5000-char limits, public-phone rejection/legacy migration, private-phone contact access, optional `notifyPreview` (valid/spoof/non-member cases), canonical/legacy room IDs, statuses/views, groups/batch atomicity, and username prefix search.

### Cloud Functions unit tests

```bash
cd functions
npm test
```

Current suite: **15 tests** using Node's built-in `node:test`; no extra test dependency. Coverage includes sender/system skipping, 1:1 and group recipients, missing tokens, missing `notifyPreview`, 100-character truncation, preview masking, 500-message batching, and stale-token error codes.

`firebase.json` declares the Functions emulator on port 5001, but current tests exercise the Firestore rules emulator and pure logic only; no Storage/Auth emulator is configured.

### Instrumented test

```bash
.\gradlew.bat connectedAndroidTest
```

There is 1 instrumented smoke assertion (`ExampleInstrumentedTest`).

### Not covered

- Phone-auth end-to-end flows (require a real phone number/OTP).
- Storage rules tests.
- Full UI flow automation.
- Live FCM delivery from deployed Cloud Functions (needs deployed functions and two phones).
- Cloud Functions emulator integration; only pure notification logic is unit-tested.

---

## Maintenance Scripts

One-time admin utilities live in `scripts/` and default to **dry-run**. Use `--apply` only after backup and review.

| Script | Purpose | Docs |
|--------|---------|------|
| `backfill_username_lower.js` | Backfill only `users/{uid}.usernameLower` for legacy accounts via Firestore REST `updateMask`. | `scripts/README-backfill.md` |
| `merge_duplicate_chatrooms.js` | Merge duplicate 1:1 rooms by participant pair, preserving message IDs and fields, with signature verification before source deletion. | `scripts/README-duplicate-chatrooms.md` |

Both support `--project`, `--service-account`, `--limit`, and local emulator flags; see their READMEs before running.

---

## Known Limitations & Deferred Work

- **FCM sending is server-side only.** The app registers tokens and displays data-only notifications; pushes are sent by `functions/`. Until those functions are deployed on a Blaze project, messages do not generate pushes.
- **Mute is local-only.** It suppresses notification display on this device; it does not stop delivery or mute other devices.
- **Preview privacy affects future pushes only.** `notifyPreview = false` masks text in Cloud Function payloads; it does not edit stored messages or notifications already shown.
- **Push delivery is best-effort.** Function cold starts, FCM quotas, and device battery state can delay or drop notifications; there is no delivery receipt in v1.
- **In-chat search is bounded.** It searches only the most recent `MessageRepository.PAGE_SIZE` (50) messages and filters client-side; it is not a full-history search.
- **Phone display is intentionally narrow.** It requires an exact private document and an existing 1-to-1 chatroom; missing data shows `Not available`. Group membership does not grant phone access.
- **Unread badge caveat.** Unread counts are tracked in chatroom data and shown by the legacy FirebaseUI adapter; the current merged `RecentChatsAdapter` path does not populate the badge.
- **Statuses are text-only.** No image/video statuses.
- **Chat messages are text-only.** No media, documents, or link previews in chat.
- **Group messages are immutable.** No client edit/delete, and group deletion is disabled in v1.
- **Not implemented:** voice/video calls, block/unblock, per-user clear chat, wallpaper, and media/links/documents browsing.
- **Chat deletion is batched client-side.** It reads message IDs and deletes in batches of up to 450 writes; very large conversations should move to a recursive Cloud Function.
- **Stale-token cleanup is conservative.** Only `registration-token-not-registered` and `invalid-argument` clear `fcmToken`, and only when the stored token still matches; other send errors are logged, not auto-fixed.
- **Notification stacking is per conversation on this device.** It groups by `chatroom:<id>` or `group:<id>`; it is not a server-managed inbox with cross-app or cross-device summary state.
- **Automated coverage is partial.** Phone OTP, live FCM delivery, and full UI journeys need manual device testing.

---

## Developer

Developed by Ashutosh Anand

- LinkedIn: https://www.linkedin.com/in/ashutosh-anand-1651841b6/
- GitHub: https://github.com/ashutosh2287

---

## License

MIT License.
