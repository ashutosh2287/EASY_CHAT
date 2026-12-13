# EasyChat

EasyChat is an Android messaging app built with **Java**, **Android Views**, and **Firebase**. It supports phone OTP sign-in, 1-to-1 and group messaging with photos, voice clips, and privacy-first sender-only link previews, server-sent FCM pushes with conversation grouping, contact details with privacy-scoped phone display, 24-hour statuses (text and images), in-chat search, chat pin/archive/mute, theming, and Firestore/Storage security rules with automated tests.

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
- [Design Documents](#design-documents)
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

The app uses Firestore listeners for live chat/group data, Firestore `users/{uid}/chatPrefs` for per-user pin/mute/archive state, and `SharedPreferences` for theme, accent, and one-time flags.

---

## Current Features

### Authentication & profile

| Feature | Description |
|---------|-------------|
| Phone OTP sign-in | `LoginPhoneNumberActivity` collects a themed phone number, `LoginOtpActivity` verifies with a 6-box OTP input, and `LoginUsernameActivity` completes setup. `LoginOtpViewModel` holds OTP state; a 60-second resend timer is shown. |
| Login UI | Auth screens share edge-to-edge insets, 24dp side margins, a centered 420dp content column, and `adjustResize` keyboard handling. The phone field uses theme-aware CountryCodePicker colors and a single outlined row; OTP uses one hidden input with six display boxes for typing, paste, autofill and TalkBack. |
| E.164 normalization | `PhoneNumberUtil.normalizeToE164(...)` normalizes the entered phone number before auth. |
| Username setup | `LoginUsernameActivity` uses a compact outlined field with external helper/counter text and enforces a 3–20 character username. |
| Username search | `SearchUserActivity` performs debounced, case-insensitive prefix search on `usernameLower` (`SEARCH_MIN_LENGTH = 3`, `SEARCH_LIMIT = 20`) with a read-only fallback scan for legacy accounts that lack `usernameLower`. |
| Profile editing | The Profile tab shows the avatar, username and phone, plus a Username row and Settings row. `ProfileFragment` updates the username and the avatar badge uploads a profile picture to Firebase Storage. |
| Profile picture viewer | `ProfilePicViewActivity` shows a full-screen image. |
| Online / last seen | `lastSeenTimestamp` is refreshed while the app is active and formatted by `UserRepository.formatLastSeen(...)`. |
| Message preview privacy | The Settings screen (ProfileFragment in settings mode) toggles optional `users/{uid}.notifyPreview` (default `true`); Cloud Functions replace text with `New message` when it is `false`. |
| Logout | Settings → Account row clears `users/{uid}.fcmToken` while still authenticated, then signs out and returns to `SplashActivity`. |
| Delete account | Settings → Account row calls the Admin SDK `deleteAccount` callable after a confirmation and recent-login check. Private data is deleted; shared messages are anonymized. See [the deletion design](docs/ACCOUNT_DELETION.md). |
| Legal documents | Privacy policy and terms are bundled in the app, linked from the phone sign-in screen and Settings → Legal, with canonical Markdown at the repository root. |

### 1-to-1 messaging

| Feature | Description |
|---------|-------------|
| Real-time messages | Firestore listener through `MessageRepository.observeMessages(...)`; 50-message pages (`PAGE_SIZE = 50`) load older messages on scroll. |
| Deterministic chatrooms | `ChatroomIdGenerator` builds canonical IDs as sorted `uid1_uid2`; `ChatroomResolver` also understands legacy reversed IDs and prefers the room that actually holds messages. |
| Safe chatroom creation | `ChatroomRepository.createChatroomSafely(...)` uses a transaction to avoid duplicate rooms when both users open a chat at the same time. |
| Send / reply / react / forward / copy / edit / delete / clear | Swipe right or long-press Reply to quote a message; the reply bar shows sender and one-line preview, and quote cards jump back to the original. Long-press React picks one of six emoji; each user has one key in `reactions`, and tapping the same emoji removes it. Long-press Forward selects up to five 1:1/group conversations and writes a copy with `forwarded: true`; text and photos are supported. Copy/edit remain long-press actions; edits add `editedAt`. Within two days the sender can delete for everyone, leaving a `deleted` tombstone with all content stripped; any participant can clear the chat for themselves with a private `clearedAt` cutoff. |
| Read receipts | `lastRead` and `unreadCounts` are maintained per participant; opening a chat resets this user's count and writes a server timestamp. |
| Typing indicator | Dynamic `typing.<uid>` data is observed and expires after 5 seconds. |
| Status reply prefill | Opening a chat from a status passes `EXTRA_STATUS_REPLY`. |
| Search in chat | `SearchInChatActivity` debounces input by 250 ms, searches a bounded recent page, filters client-side (Firestore has no `contains()` query), and returns `EXTRA_MESSAGE_ID` so `ChatActivity` scrolls to the result. |
| Contact info | Tapping the 1:1 toolbar avatar/name opens `ContactInfoActivity`. Group headers still open `GroupInfoActivity`. |

### Chat list organisation

| Feature | Description |
|---------|-------------|
| Pin / archive | Long-press a chat row for Pin (maximum three), Archive, Mute, or Mark read/unread. Pinned rows group at the top; archived rows move to a dedicated Archived screen state with its own toolbar title/back arrow, and return to the main list on a new incoming message. |
| Firestore-backed prefs | `ChatPrefsRepository` stores pin, archive, and mute per conversation under `users/{uid}/chatPrefs`. Legacy local mutes migrate once on first use; `ChatListMerger` applies the prefs to ordering and visibility. |

### Groups

| Feature | Description |
|---------|-------------|
| Group creation | `NewGroupActivity` validates a 1–40 character name and 2–50 members, then writes `groups/{groupId}` plus an initial `created` system message. |
| Group messaging | `ChatActivity` has a group mode backed by `GroupRepository` and `GroupMessageModel`; supports text and system rows with sender names, paging, replies, reactions, forwarding text/photos to other conversations, sender tombstones, and per-member clear-for-me. |
| Group info | `GroupInfoActivity` shows/updates members, supports adding members, admin removal, rename, mute (Off / 8h / 7d / Always), and leave flow. |
| System events | `created`, `added`, `removed`, and `left` events are rendered by `GroupSystemMessageText`. |
| Common groups | `ContactInfoActivity` loads groups the current user is in and filters by the other user's membership using `GroupModel.isMember(...)`. Tapping a row opens the existing group conversation. |
| Unified Chats list | `ChatFragment` merges 1:1 chatrooms and groups into `ChatListEntry` rows via `ChatListMerger`, sorted client-side by last-message time. Unread badges use the stored 1:1 count; groups use a capped `count()` of messages after the member's `lastRead`. Opening a group records that member's own `lastRead`. |
| Group photo | Admins can set or remove a group photo at creation and in Group info. The compressed JPEG is stored at `groupPics/{groupId}/photo.jpg`; only members can resolve its URL and only admins can write it. Chats list, chat header, common groups, and Group info show it. |

### Photo messages

| Feature | Description |
|---------|-------------|
| Picker and encoding | `ActivityResultContracts.PickVisualMedia` needs no storage permission. Images are decoded with `inSampleSize`, downscaled to 1600 px on the long side, then JPEG-compressed at quality 80/70/60/50 and, if still over 1 MB, at 1280 px and 1024 px. EXIF is stripped and a ~320 px thumbnail is created. Anything still above 4.5 MiB is rejected with `This image is too large to send`. |
| Upload and recovery | Full image and thumbnail upload to deterministic `chatMedia/{conversationId}/{messageId}.jpg` paths with `senderId` metadata. The chat bubble shows combined progress, cancel, and retry; the Firestore message is written only after both uploads succeed. |
| Display | Rounded bubbles reserve the image aspect ratio, captions are limited to 1000 characters, and thumbnails are resolved with `getDownloadUrl()` into an in-memory cache before Glide loads them. Messages store paths, never tokenized URLs. Chats list and push previews show `Photo`; photo replies quote `Photo`; forwarded copies show a `Forwarded` label. |
| Viewer | `ImageViewerActivity` reuses the full-screen/toolbar pattern, adds pinch zoom via `ScaleGestureDetector`, and saves/shares through `MediaStore` on API 29+ without a storage permission. |

### Link previews & voice messages

| Feature | Description |
|---------|-------------|
| Sender-only link previews | `LinkPreviewFetcher` fetches the first URL on the sender's device with `HttpURLConnection`: HTTPS only, 5-second timeout, at most three redirects, first 100 KB, and careful Open Graph parsing. Settings toggle `generateLinkPreviews` defaults on; the stored `{url, title, siteName, imageUrl?}` map is bounded and rule-validated. Receivers never fetch, and tapping the card opens the URL with `ACTION_VIEW`. |
| Voice recording | With an empty composer, the send button switches to a mic. Hold to record, slide left to cancel, and release to send: AAC/m4a mono at 32 kbps, one-second minimum, five-minute maximum. The clip uploads to `chatMedia/{conversationId}/{messageId}.m4a` with `senderId` metadata; Firestore stores `type: "voice"`, `storagePath`, and `durationMs`. |
| Voice playback | Voice bubbles show play/pause, a seek bar, duration, and 1x/1.5x/2x speed. One shared `MediaPlayer` plays at a time, requests audio focus, stops on noisy output or when leaving the chat, and push/chat-list previews show `Voice message` with a mic icon and duration. |

### Contact information & privacy

| Feature | Description |
|---------|-------------|
| Phone display | `UserRepository.getContactPhone(...)` performs a narrow exact `get` on `users/{otherUid}/private_data/phone`. List queries are denied by rules. |
| Visibility rule | Phone is readable by the owner or by a user sharing an existing **1-to-1** chatroom. Group membership alone does not grant phone access. |
| Copy phone | `ContactInfoActivity` copies the formatted number to the clipboard. |
| Graceful fallback | Missing/unavailable phone shows `Not available`; no public/unrestricted phone field is written. |
| Per-chat mute | `MuteDurations` offers Off, 8 hours, 7 days, and Always. `ChatPrefsRepository` stores the duration in `users/{uid}/chatPrefs` keyed by conversation or group ID, with legacy `SharedPreferences` mutes migrated once. `FCMNotificationService` suppresses display only on this device. |

### Safety: block & report

| Feature | Description |
|---------|-------------|
| Block list | `users/{me}/blocked/{otherUid}` is owner-only (get/list/create/delete, no update) with strict `blockedUid`/server-time shape. `BlockedUsersRepository` keeps an in-memory set from a snapshot listener and clears it on logout. |
| Invisible blocking | Blocking never deletes data or rejects the other person's writes. Their 1:1 chat row and messages are hidden from the blocker client-side, and Cloud Functions skip their pushes via `isNotifiable(..., blocksSender)`. Messages written while blocked reappear after unblocking (v1 behavior). The blocked person gets no error and no "blocked" label. |
| Entry points | Block/Unblock with confirmation from 1:1 contact info and group member rows. Report is available from contact info, group member rows, and 1:1/group message long-press (text and images). |
| Reports | `reports/{reporterId_reportedUserId}` is create-only for authenticated clients with `reporterId == auth.uid`, a fixed reason enum, optional note (500), optional single conversation id + `messageId`, and optional copied `messageText` (1000) only when the reporter ticks "include this message". Clients cannot read/update/delete reports; a second report about the same user is a no-op ("You already reported this user"). |
| Review | Use the Firebase console (Firestore → `reports`, filter by `reason`/`createdAt`) or `node scripts/list_reports.js --project <id>` (read-only, Admin SDK). |

### Statuses

| Feature | Description |
|---------|-------------|
| Text and image statuses | `StatusComposerActivity` posts up to 500 characters of text, or a photo with optional caption, to `statuses/{ownerId}/items/{statusId}`. Images upload as `{statusId}.jpg` plus a `{statusId}_thumb.jpg` under `statusMedia/{ownerId}/`. |
| 24-hour lifetime | `expiresAt` is exactly 24 hours after `createdAt`. |
| Contact-only visibility | Reads are scoped to contacts resolved from existing chatrooms; rules also deny a viewer who was blocked by the status owner. A blocked viewer gets "no status" silently, with no toast or "blocked" label. |
| Viewer | `StatusViewerActivity` has 5-second auto-advance, tap/swipe navigation, progress UI, viewed markers, own-status deletion, and reply-in-chat prefill. |
| Theme tokens | Backgrounds use `surface`, `primaryContainer`, or `secondaryContainer` tokens, not stored hex colors. |
| Missing kind defaults to text | Legacy documents without a `kind` field load and render as text statuses. |

### UI, notifications & integrity

| Feature | Description |
|---------|-------------|
| Bottom navigation | `MainActivity` hosts Chat and Profile tabs; icons are vertically centered, equal-sized, and keep purple selected/unselected colors in a 64dp bar. Archived is a Chats toolbar state, not a third tab. |
| Theme & accents | `ThemeManager` persists `system` / `light` / `dark` and six accents: Indigo, Violet, Azure, Teal, Rose, Forest. `BaseActivity` applies them before `super.onCreate()` to avoid a flash. |
| Material 3 + edge-to-edge | `Theme.Material3.DayNight.NoActionBar`, RTL support, dark theme, rounded avatars/cards, and purple/lavender accents. `BaseActivity` owns insets once: toolbar gets top inset, bottom bar gets bottom inset, root/pager stay full width except for cutouts. Auth screens use the same inset owner through `R.id.auth_content`. |
| Brand assets | The two-overlapping-bubbles mark is authored inside the central 66dp of the 108dp adaptive-icon viewport with matched tails and a clear overlap gap. Launcher, monochrome, splash, OTP badge and notification vectors use the same mark; see [brand assets](docs/brand-assets.md). |
| FCM receive & deep link | Channel `easychat_chat_channel`; data-only payloads are parsed by `FcmNotificationPayload`. Taps open `SplashActivity` with `userId` (1:1) or `EXTRA_GROUP_ID` / `EXTRA_GROUP_NAME` (group), then route to the matching chat. New tokens update `users/{uid}.fcmToken`; logout deletes it. |
| Conversation grouping | Notifications are stacked by `chatroom:<id>` or `group:<id>` with a summary notification; the same conversation open in `ChatActivity` suppresses duplicate display via `ChatForegroundTracker`. |
| Notification settings | Settings → Notifications row opens the system app notification settings; message-preview and link-preview toggles are controlled separately. |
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
| Storage | Firebase Storage for profile pictures and participant-scoped chat media |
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
- Most list data comes from Firestore listeners; the chats list merges two Firestore queries client-side. 1:1 badges come from already-listened chatroom data (no extra reads); groups cost one aggregate `count()` read per changed group row per list load, capped at 100 (`99+` in the UI). The group query (`senderId != me`, `timestamp > my lastRead`) needs the `senderId ASC, timestamp ASC` composite index in `firestore.indexes.json`; if it is missing or building, the app logs `FAILED_PRECONDITION` and shows no badge instead of retrying.
- Chat photos upload before their Firestore document is created, so rules can bind the document and Storage metadata to the same message id and `senderId`.
- Pure logic (`ChatroomResolver`, `ChatListMerger`, ID generation, formatters, image sizing, FCM payload parsing) is Firebase-free and JVM-testable.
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
│       │   │   ├── StatusComposerActivity.java
│   │   │   ├── StatusViewerActivity.java
│       │   │   ├── ProfilePicViewActivity.java
│       │   │   ├── FCMNotificationService.java
│       │   │   ├── adapter/              # 8 RecyclerView adapters
│       │   │   ├── model/                # 12 models/view models
│       │   │   ├── repository/           # 11 repositories/resolvers
│       │   │   └── utils/                # helpers (incl. FCM payload, foreground tracker, replies, reactions, forwarding)
│       │   └── res/                      # layouts, drawables, values, menus
│       ├── debug/java/.../AppCheckInitializer.java     # Debug provider
│       ├── release/java/.../AppCheckInitializer.java   # Play Integrity
│       ├── test/java/...                 # 251 JVM unit tests
│       └── androidTest/java/...          # 1 instrumented smoke test
├── tests/
│   ├── firestore.rules.test.js          # rules tests (incl. pin/archive, link previews, voice, notifyPreview, replyTo, reactions, forwarding, tombstones, clearedAt)
│   ├── storage.rules.test.js            # photo and .m4a upload rules
│   └── user-search.test.js              # 9 search tests
├── functions/
│   ├── index.js                         # onDocumentCreated FCM triggers + onSchedule expiry cleanup
│   ├── src/notificationLogic.js         # pure recipient/payload decisions
│   ├── src/deleteAccountLogic.js        # pure account-anonymization helpers
│   ├── src/avatarAccessLogic.js         # pure avatarAccess allowed-Uids helpers
│   ├── src/statusExpiryLogic.js         # pure expiry-cleanup decisions (isExpired, buildDeletePlan, chunk)
│   ├── test/notificationLogic.test.js   # 15 node:test tests
│   ├── test/deleteAccountLogic.test.js  # 8 node:test tests
│   ├── test/avatarAccessLogic.test.js   # avatarAccess pure-helper tests
│   ├── test/statusExpiryLogic.test.js   # 10 node:test tests for expiry logic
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

### Send a photo

```text
ChatActivity attach button
  → PickVisualMedia (no storage permission) + optional caption
  → ChatImageCompressor (1600→1280→1024 px, JPEG 80→50, ~320 px thumbnail, no EXIF)
  → ChatImageUploader (full + thumbnail, progress/cancel/retry)
  → MessageRepository / GroupRepository image write with preview "Photo"
  → ChatRecyclerAdapter resolves getDownloadUrl() and loads the thumbnail with Glide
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
  → ChatRecyclerAdapter renders text + photo + system rows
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
StatusComposerActivity
  → StatusRepository.postStatus(...) or postStatusImage(...)
  → statuses/{ownerId}/items/{statusId} (+ statusMedia/{ownerId}/* files)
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
│   │   ├── Archived → toolbar title/back; hides tray, search, chips and FAB
│   │   ├── Status tray → StatusComposerActivity / StatusViewerActivity
│   │   ├── 1:1 row → ChatActivity
│   │   └── group row → ChatActivity (group mode)
│   ├── Bottom nav: Profile → ProfileFragment
│   │   ├── Avatar badge → upload profile picture
│   │   ├── Username row → update username
│   │   └── Settings → SettingsActivity
│   │       ├── Appearance: theme mode + accent swatches
│   │       ├── Notifications: system settings, message preview, link previews
│   │       ├── Privacy + Invite: privacy, share/reset invite link
│   │       ├── Legal: privacy policy + terms
│   │       └── Account: delete account + logout → SplashActivity
│   └── Search button → SearchUserActivity → ChatActivity
│
├── [Not Logged In] → LoginPhoneNumberActivity → LoginOtpActivity
│                     → LoginUsernameActivity → MainActivity
│
└── [FCM deep link] → SplashActivity → MainActivity → ChatActivity

ChatActivity
├── Toolbar: back, name/avatar, contact info (1:1) or group info (group), search (1:1)
├── Message list: text + photo bubbles, quote cards, captions, date separators, system rows
└── Composer: attach photo, reply bar, send, status-reply prefill

ContactInfoActivity (1:1 only)
├── Avatar + username
├── Phone (when authorized) + copy action
├── Common groups
├── Message action
├── Search-in-chat action
└── Mute dialog (Off / 8h / 7d / Always)

NewGroupActivity → GroupInfoActivity (mute dialog) ↔ ChatActivity (group mode)
StatusViewerActivity ↔ ChatActivity (reply prefill)
ProfilePicViewActivity (full-screen avatar)
ImageViewerActivity (full-screen chat photo with zoom/save/share)
```

### Manifest components

| Component | Exported | Purpose |
|-----------|----------|---------|
| `SplashActivity` | `true` | Launcher and FCM deep-link entry |
| `MainActivity` | `false` | Home with bottom navigation |
| `LoginPhoneNumberActivity` | `false` | Phone input |
| `LoginOtpActivity` | `false` | OTP verification |
| `LoginUsernameActivity` | `false` | Username setup |
| `SettingsActivity` | `false` | Dedicated grouped settings screen |
| `ChatActivity` | `false` | 1:1 or group chat |
| `ContactInfoActivity` | `false` | 1:1 contact details |
| `NewGroupActivity` | `false` | Group creation |
| `GroupInfoActivity` | `false` | Group details/members |
| `SearchUserActivity` | `false` | User search |
| `SearchInChatActivity` | `false` | In-chat message search |
| `StatusViewerActivity` | `false` | Status viewer |
| `ProfilePicViewActivity` | `false` | Full-screen avatar |
| `ImageViewerActivity` | `false` | Full-screen chat photo with zoom/save/share |
| `LegalDocumentActivity` | `false` | Bundled privacy policy / terms viewer |
| `FCMNotificationService` | `false` | FCM receive/display + token refresh |

### Intent extras

| Extra | Used by | Meaning |
|-------|---------|---------|
| `EXTRA_CHATROOM_ID` | `ChatActivity`, `SearchInChatActivity`, `StatusViewerActivity` | 1:1 chatroom ID |
| `EXTRA_GROUP_ID` / `EXTRA_GROUP_NAME` | `ChatActivity` | Group conversation identity |
| `EXTRA_MESSAGE_ID` | `ChatActivity` | Search result to scroll to |
| `EXTRA_STORAGE_PATH` / `EXTRA_LOCAL_URI` | `ImageViewerActivity` | Stored chat photo path or in-flight local Uri |
| `EXTRA_STATUS_REPLY` | `ChatActivity` | Prefilled reply text from a status |
| `EXTRA_USER_ID` / `EXTRA_USERNAME` | `ContactInfoActivity`, `SearchInChatActivity` | Other participant identity |
| `EXTRA_MY_USER_ID` | `SearchInChatActivity` | Current user ID |
| `EXTRA_LEFT_GROUP` / `EXTRA_UPDATED_NAME` | `GroupInfoActivity` | Leave/rename result flags |
| `EXTRA_OWNER_ID` / `EXTRA_OWNER_NAME` / `EXTRA_OWNER_PIC` | `StatusViewerActivity` | Status owner identity |
| `EXTRA_IS_MINE` / `EXTRA_START_INDEX` | `StatusViewerActivity` | Own-status flag and start position |
| `"phone"` | Login flow | Phone number passed to OTP step |
| `"document"` | `LegalDocumentActivity` | `privacy` or `terms`; selects the bundled asset |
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
| `generateLinkPreviews` | Boolean? | Optional; missing means `true`. Sender-only fetch toggle for link preview cards |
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
| `lastMessageType` / `lastMessageDurationMs` | String? / Integer? | Voice preview metadata for the chat list |
| `otherUserNames` / `otherUserProfilePics` | Map | Per-participant cached display data |
| `otherUserName` / `otherUserProfilePic` | String? | Legacy singular fields tolerated by parser |
| `unreadCounts` | Map | `uid -> count` |
| `lastRead` | Map | `uid -> Timestamp` |
| `clearedAt` | Map | `uid -> Timestamp`; per-user clear-for-me cutoff, own key only |

Typing is stored as dynamic `typing.<uid>` data by `ChatroomRepository`; it is not an explicit Java field.

### `ChatMessageModel` — `chatrooms/{chatroomId}/chats/{messageId}`

| Field | Type | Notes |
|-------|------|-------|
| `documentId` | String | `@DocumentId` message ID |
| `type` | String? | Missing means text; `image` for photos; `voice` for audio clips; `deleted` tombstone |
| `message` | String | Text, max 5000; removed on tombstone |
| `senderId` | String | Must equal `auth.uid` on create |
| `timestamp` | Timestamp | Required |
| `editedAt` | Timestamp? | Set when sender edits |
| `storagePath` / `thumbPath` | String | Image only; `chatMedia/{chatroomId}/{messageId}.jpg` and `_thumb.jpg`; voice uses `storagePath` ending in `.m4a` |
| `width` / `height` | Integer | Image only, 1–1600 |
| `caption` | String? | Image only, max 1000 |
| `linkPreview` | Map? | Bounded `{url, title, siteName, imageUrl?}` snapshot, text sends only |
| `durationMs` | Integer? | Voice only, 1–300000 |
| `deletedBy` / `deletedAt` | String / Timestamp | Sender-only tombstone; content fields are deleted |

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
| `lastMessageType` / `lastMessageDurationMs` | String? / Integer? | Voice preview metadata for the chat list |
| `clearedAt` | Map | `uid -> Timestamp`; per-member clear-for-me cutoff, own key only |

Constants: `MIN_MEMBERS = 2`, `MAX_MEMBERS = 50`, `MAX_NAME_LENGTH = 40`, `MAX_MESSAGE_LENGTH = 5000`.

### `GroupMessageModel` — `groups/{groupId}/messages/{messageId}`

| Field | Type | Notes |
|-------|------|-------|
| `messageId` | String | `@DocumentId` |
| `senderId` / `senderName` | String | Author identity |
| `text` | String | 1–5000 after trim for text messages |
| `timestamp` | Timestamp | Required |
| `type` | String | `text`, `image`, `voice`, `system`, or `deleted` tombstone |
| `systemEvent` | String? | `created`, `added`, `removed`, `left` |
| `targetUserId` | String? | Affected user for system events |
| `storagePath` / `thumbPath` | String | Image only; `chatMedia/{groupId}/{messageId}.jpg` and `_thumb.jpg`; voice uses `storagePath` ending in `.m4a` |
| `width` / `height` | Integer | Image only, 1–1600 |
| `caption` | String? | Image only, max 1000 |
| `linkPreview` | Map? | Bounded `{url, title, siteName, imageUrl?}` snapshot, text sends only |
| `durationMs` | Integer? | Voice only, 1–300000 |
| `deletedBy` / `deletedAt` | String / Timestamp | Sender-only tombstone; content fields are deleted |

Group messages are immutable except reactions and sender tombstones in v1.

### `StatusItem` — `statuses/{ownerId}/items/{statusId}`

| Field | Type | Notes |
|-------|------|-------|
| `statusId` | String | `@DocumentId` |
| `ownerId` | String | Author UID |
| `kind` | String | `text` or `image`; missing defaults to `text` |
| `text` | String | Non-blank, max 500 (text kind only) |
| `backgroundToken` | String | `surface`, `primaryContainer`, `secondaryContainer` (text kind only) |
| `imagePath` / `thumbPath` | String | `statusMedia/{ownerId}/{statusId}.jpg` and `_thumb.jpg` (image kind only) |
| `width` / `height` | Integer | 1–1600 (image kind only) |
| `caption` | String | Optional, max 200 (image kind only) |
| `createdAt` / `expiresAt` | Timestamp | `expiresAt = createdAt + 24h` |

Views are stored at `statuses/{ownerId}/items/{statusId}/views/{viewerId}` with `viewerId` and `seenAt`.

Key whitelists are strict per kind: text allows `ownerId`, `kind`, `text`, `backgroundToken`, `createdAt`, `expiresAt`; image allows `ownerId`, `kind`, `imagePath`, `thumbPath`, `width`, `height`, `caption`, `createdAt`, `expiresAt`.

### UI-only models

| Class | Purpose |
|-------|---------|
| `ChatListEntry` | One merged Chats row; kind is `CHATROOM` or `GROUP`. |
| `DisplayMessage` | Common interface for 1:1 and group messages used by `ChatRecyclerAdapter`. |
| `ImageMessage` | Common interface for stored and in-flight photo messages. |
| `PendingImageMessage` | Local upload state shown before Firestore confirms the message. |

---

## Firebase Collections & Security

```text
Firestore
├── users/{userId}
│   ├── username, usernameLower, userId, fcmToken, notifyPreview,
│   │   profilePic, createdTimestamp, lastSeenTimestamp
│   ├── private_data/phone        # exact doc ID "phone", field "phone"
│   └── chatPrefs/{conversationId} # pin, archive, mute
│
├── chatrooms/{chatroomId}
│   ├── userIds[], lastMessage*, otherUserNames, otherUserProfilePics,
│   │   unreadCounts, lastRead, typing.<uid>
│   └── chats/{messageId}         # text/image/voice, linkPreview, senderId, timestamp
│
├── groups/{groupId}
│   ├── name, photoUrl, createdBy, createdAt, members[], admins[],
│   │   lastMessage*, lastMessageTimestamp, lastRead.<uid>
│   └── messages/{messageId}      # text/image/voice/system, linkPreview
│
└── statuses/{ownerId}
    └── items/{statusId}          # text status
        └── views/{viewerId}      # viewed marker

Firebase Storage
├── profilePics/default_profile_pic.png   # public read, no write
├── profilePics/{userId}.jpg              # authenticated read, owner write,
│                                         # < 5 MiB, contentType image/*
├── chatMedia/{conversationId}/
│   ├── {messageId}.jpg                   # participant/member read and write
│   ├── {messageId}_thumb.jpg             # senderId metadata must equal auth.uid
│   └── {messageId}.m4a                   # audio/*, < 3 MiB, senderId metadata
├── statusMedia/{ownerId}/
│   ├── {statusId}.jpg                    # owner write only, image/*, < 1 MiB
│   └── {statusId}_thumb.jpg              # owner write only, image/*, < 100 KiB,
│                                         # ownerId metadata must equal auth.uid
```

### Firestore rules summary (`app/firestore.rules`)

| Area | Guarantee |
|------|-----------|
| Users | Any authenticated user may read; only the UID owner may create/update; writes are key-whitelisted so a public `phone` field cannot be reintroduced. Optional `notifyPreview` and `generateLinkPreviews` must be booleans and are owner-only. `users/{uid}/chatPrefs/{conversationId}` is owner-only and holds pin/archive/mute flags. No user delete. |
| Private phone | Exact `get` allowed for owner or a user sharing a 1-to-1 chatroom (canonical and legacy IDs checked, membership verified). `list: if false`. Writes owner-only. Group membership does not grant access. |
| Chatrooms | Read/delete only by participants. Create requires exactly two distinct participants, caller included, and canonical sorted ID. Update cannot change `userIds` (legacy reversed IDs tolerated), and a participant may write only their own `clearedAt` key with a server timestamp. |
| 1:1 messages | Parent membership required. Create requires `senderId == auth.uid`, non-null timestamp, and a strict text (`message` ≤ 5000, optional bounded HTTPS `linkPreview`), image (paths tied to the message id, 1–1600 dimensions, caption ≤ 1000), or voice (`.m4a` path tied to the message id, `durationMs` 1–300000) shape. Only the original sender may edit text, and only `message` / `editedAt`. Either participant may hard-delete for whole-conversation cleanup. A sender may tombstone a message within two days; content fields are removed, other members are denied, and tombstones cannot receive reactions. |
| Groups | Read only for members. Create validates name 1–40, 2–50 members, creator admin/member, admins subset of members, timestamps, and last-message fields. Updates are limited to admin edit, member leave, last-message refresh, or a member writing only their own `lastRead` / `clearedAt` key with a server timestamp. Delete is false. |
| Group messages | Members only. Strict text (≤ 5000, optional bounded HTTPS `linkPreview`), image (deterministic paths, caption ≤ 1000), voice (`.m4a` path, `durationMs` 1–300000), and system shapes. No client edit or hard delete; a sender may tombstone within two days, with content stripped and a server timestamp, and tombstones cannot receive reactions. |
| Statuses | Owner or 1-to-1 chat contact may read; owner-only create/delete; strict per-kind key whitelist (text vs image), exact `expiresAt = createdAt + 24h`, image dimensions 1–1600, caption ≤ 200, imagePath/thumbPath must equal `statusMedia/{ownerId}/{statusId}.jpg` / `_thumb.jpg`. Views are viewer-only writes and readable only by owner or that viewer. |

### Storage rules summary (`app/storage.rules`)

- Default avatar is public-read and immutable.
- User avatars are authenticated-read; only the owner can write, with `< 5 MiB` and `image/*` content type.
- Chat media is readable only by 1:1 participants or group members. Photos require `image/*`, `< 5 MiB`, and message-style `.jpg`/`_thumb.jpg` names; voice clips require `audio/*`, `< 3 MiB`, and a message-style `.m4a` name. Both require `senderId == auth.uid` metadata and membership; delete is limited to the original uploader.
- Status media is readable by the owner or a 1:1 contact not blocked; owner write only. Main file `{statusId}.jpg` is `image/*` < 1 MiB, thumb `{statusId}_thumb.jpg` is `image/*` < 100 KiB, both with `ownerId == auth.uid` metadata.
- All other paths deny client reads and writes.
- Profile-picture download URLs on user documents remain tokenized and cannot be revoked by Storage rules alone; chat messages store paths and resolve URLs at display time.

### Cloud Functions (FCM sender + account deletion)

| Item | Behavior |
|------|----------|
| Triggers | `onDocumentCreated` for `chatrooms/{chatroomId}/chats/{messageId}` and `groups/{groupId}/messages/{messageId}`; system messages and messages with no sender are skipped. |
| Reads per message | One parent document (`chatroom` or `group`) plus one batched `getAll` over member `users` documents. No listeners and no message-history queries. |
| Recipients | Deduplicated members excluding the sender, system events, and users without `fcmToken`. |
| Payload | Data-only Android message with `type`, `senderId`, `senderName`, `chatroomId` or `groupId`, `groupName`, `bodyPreview` (max 100 characters), and `messageId`; `android.priority = high`. |
| Privacy | `notifyPreview === false` produces `bodyPreview = "New message"` for that recipient only; missing field defaults to `true`. |
| Sending | `sendEach` in batches of 500. Stale tokens are cleared only for `messaging/registration-token-not-registered` or `messaging/invalid-argument`, and only when the stored token still matches. |
| Account deletion | Callable `deleteAccount` requires `request.auth` and an `auth_time` within 5 minutes. Admin SDK deletes private data and anonymizes shared messages, removes the user's `statusMedia/{uid}/*` Storage files and status docs, then deletes the Auth user last. Details in [the design doc](docs/ACCOUNT_DELETION.md). |
| Status expiry cleanup | `onSchedule` every 6 hours (`0 */6 * * *` UTC). Runs `collectionGroup("items")` where `expiresAt < now`, deletes each status doc, its `views/` subcollection, and both Storage files in batches of 450. |
| Runtime | Node 20, plain JavaScript, only `firebase-admin` and `firebase-functions` runtime dependencies. Deploying requires a Blaze project; the assistant never deploys. |

---

## Repositories

| Repository | Responsibility |
|------------|----------------|
| `AuthRepository` | Current UID, login state, recent-login check, sign-out, phone auth calls. |
| `DeleteAccountRepository` | Calls the Admin SDK `deleteAccount` callable; errors are mapped by `DeleteAccountErrors`. |
| `UserRepository` | User CRUD, discoverable-only username search, last-seen formatting, FCM token updates/clear, `notifyPreview` and `generateLinkPreviews` toggles, private phone lookup. |
| `PrivacySettingsRepository` | Owner-only `users/{uid}/settings/privacy` document and derived visibility helpers. |
| `PresenceRepository` | Rules-gated last-seen, typing, read-receipt, and group-read writes. |
| `ChatPrefsRepository` | Firestore-backed pin/archive/mute state under `users/{uid}/chatPrefs`, with one-time legacy local mute migration. |
| `ChatroomRepository` | Transactional chatroom creation, canonical/legacy resolution, last-message metadata, typing, read receipts, per-user `clearedAt`, deletion in 450-write batches. |
| `ChatroomResolver` | Pure, Firebase-free choice of which 1:1 room is authoritative for opening and list merging. |
| `MessageRepository` | 1:1 message paging, live listener, bounded search, text/image/voice send with optional `linkPreview`, edit, sender tombstone, and hard delete for cleanup. |
| `GroupRepository` | Groups and group messages, membership/admin changes, add/remove/leave, text/image/voice send with optional `linkPreview`, system messages, paging, sender tombstones, and per-member `clearedAt`. |
| `StatusRepository` | Text and image statuses, contact-scoped reads, viewed markers, own deletion. |

---

## Adapters

| Adapter | Base | Data / behavior |
|---------|------|-----------------|
| `RecentChatsAdapter` | `RecyclerView.Adapter` | Effective merged Chats list; renders 1:1 and group rows, pin/mute badges, and voice mic + duration previews. |
| `RecentChatRecyclerAdapter` | `FirestoreRecyclerAdapter` | Legacy FirebaseUI chats adapter; still contains unread-badge display logic. |
| `ChatRecyclerAdapter` | `RecyclerView.Adapter` | 1:1/group messages, date headers, left/right text, photo and voice bubbles, link cards, quote cards, reaction chips, captions, upload progress/cancel/retry, sender names, system rows, edited labels, tombstones, `Seen`, and search-result position mapping. |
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
| `ChatNotificationPrefs` | In-memory cache of Firestore `chatPrefs` for pin/archive/mute, with legacy local mute migration. |
| `MuteDurations` | Mute options: Off / 8h / 7d / Always. |
| `PhoneFormatter` | Phone display formatting for contact info. |
| `PhoneNumberUtil` | E.164 normalization/validation. |
| `TimeFormatUtils` | Relative/last-seen formatting and `m:ss` / `h:mm:ss` voice duration formatting. |
| `GroupSystemMessageText` | Human-readable group event text. |
| `ImageResizeMath` | Pure decode/scale/bubble sizing math for chat photos. |
| `ImageMessageFactory` | Pure image-message maps and deterministic Storage paths. |
| `ChatImageCompressor` | EXIF-stripping JPEG downscale and thumbnail encoder. |
| `ChatImageUploader` | Paired full/thumbnail uploads with progress and cancel. |
| `ChatImageUrlResolver` | In-memory `getDownloadUrl()` cache; messages store only paths. |
| `ReplyTo` / `ReplyPreviews` | Strict bounded quote payload parser and pure text/image/voice/deleted preview helpers. |
| `Reactions` | Pure bounded uid -> emoji parser, stable summary, and one-per-user toggle. |
| `ForwardTargets` | Ordered multi-select set capped at five forward targets. |
| `MessageTombstone` | Pure two-day delete-window check and update map that strips all message content. |
| `BlockedUsers` | Pure helper that hides only blocked senders. |
| `OtpErrorMessages` | Maps phone-auth failures to localized strings; never surfaces raw SDK text. |
| `RecentLogin` | Pure recent-login window check for deletion. |
| `DeleteAccountErrors` | Maps callable error codes to localized strings. |
| `LegalDocuments` | Maps legal document ids to bundled assets and titles. |
| `LinkPreviewFetcher` | HTTPS-only, bounded sender-side URL extraction and Open Graph parsing into a rule-safe map. |
| `VoiceRecorder` | Bounded AAC/m4a `MediaRecorder` wrapper with one-second minimum and five-minute cap. |
| `VoiceUploader` | Deterministic `.m4a` upload with `audio/mp4` type and `senderId` metadata. |
| `VoicePlaybackController` | One shared `MediaPlayer` with seek, 1x/1.5x/2x speed, audio focus, and noisy-output stop. |
| `Motion` / `MotionTokens` | Animation gate (disabled when system animations are off or low-RAM) plus shared durations (120/180/250 ms) and interpolators. |

### Motion

EasyChat animates only `translation`, `scale`, `rotation`, and `alpha` via `ViewPropertyAnimator` — never layout-triggering properties inside RecyclerView items. A single `Motion.enabled(Context)` gate (returns `false` when the system animator scale is 0 or the device is low-RAM) skips all animation and applies end states instantly. Durations are centralized in `MotionTokens` (120/180/250 ms) with shared easing interpolators. Animations run only for live changes (incoming messages, reactions, swipe gestures), never for initial loads or history.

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

Current suite: **251 tests**, 0 failures (37 test classes). Coverage includes models, chatroom ID/resolution, chat list pin/archive/merging, group rules builders, phone formatting, mute durations, voice duration formatting, URL extraction and Open Graph parsing, tombstone map updates, unread counts and missing-index fallback, image resize/compression planning and message mapping, reply payload parsing/preview formatting (including deleted), reaction parsing/summary/toggling, forward-target selection and forwarded-message parsing/maps, tombstone parsing/window/update maps and per-user `clearedAt` parsing, FCM payload parsing/grouping keys, block filtering, OTP/legal/deletion error mapping, user repository validation, and view models.

### Firestore and Storage rules tests

Run from the repo root because the tests read rules files relative to the working directory. Storage rules call `firestore.get()`, so both emulators must run together:

```bash
firebase emulators:start --only "firestore,storage" --project demo-easychat
# in another terminal:
npm test
```

`npm test` covers `tests/firestore.rules.test.js`, `tests/storage.rules.test.js`, `tests/user-search.test.js`, `tests/users-read-query.test.js`, and `tests/safety-rules.test.js`: **165 tests**, 0 failures. Coverage includes users, chatrooms, text/image/voice messages, bounded HTTPS `linkPreview` shapes, 5000-char and caption limits, strict `replyTo` shape/limits for 1:1 and groups, own-key-only reactions and boolean-only `forwarded` flags in 1:1 and groups, sender-only tombstones (allowed, non-sender denied, two-day expiry, no smuggled fields) in 1:1 and groups, own-key-only `clearedAt` with server timestamps in chatrooms and groups, public-phone rejection/legacy migration, private-phone contact access, optional `notifyPreview` (valid/spoof/non-member cases), canonical/legacy room IDs, statuses/views, group/blocked-user visibility, report shape and write-only access, groups/batch atomicity, participant/member photo and `.m4a` uploads, outsider denials, wrong content type, oversize files, spoofed `senderId`, and username prefix/search queries.

### Cloud Functions unit tests

```bash
cd functions
npm test
```

Current suite: **42 tests** using Node's built-in `node:test`; no extra test dependency. Coverage includes sender/system skipping, blocked-sender suppression, 1:1 and group recipients, missing tokens, missing `notifyPreview`, 100-character truncation, `voice`/`audio` mapping to `Voice message`, preview masking, 500-message batching, stale-token error codes, deletion/auth/message-anonymization helpers (stale `clearedAt` keys and tombstones staying deleted), avatar access UID pairing, and status expiry logic (`isExpired`, `buildDeletePlan`, `chunk` batching).

`firebase.json` declares the Functions emulator on port 5001, but current tests exercise the Firestore/Storage rules emulators and pure logic only; no Auth emulator is configured.

### Instrumented test

```bash
.\gradlew.bat connectedAndroidTest
```

There is 1 instrumented smoke assertion (`ExampleInstrumentedTest`).

### Manual safety check (two phones)

1. On phone A, block B from 1:1 contact info and confirm the dialog.
2. From phone B, send a 1:1 message and a group message. B sees no error and no "blocked" label.
3. On phone A, confirm there is no new 1:1 row, no B messages in the group, and no push from B.
4. On phone B, confirm A's statuses are absent (no toast, no label) and try opening a status link.
5. On phone A, unblock B; the messages sent while blocked appear.
6. From A's report dialog, submit a report with a reason and optional note; optionally tick "include this message", then "Also block". Check that it appears in Firebase console → Firestore → `reports` (or via `scripts/list_reports.js`).

### Rule experiment: block-aware public user reads

`tests/users-read-query.test.js` seeds a user who blocked the viewer, then runs the app's prefix search, collection list, and `whereIn` queries against a block-aware `allow read` rule. With that rule all 12 search/query tests failed (`Null value error for 'list'`); after reverting to `allow read: if request.auth != null`, all 12 pass. The final rules keep public user reads unchanged and only gate statuses with `hasBlocked`.

### Not covered

- Phone-auth end-to-end flows (require a real phone number/OTP).
- Full UI flow automation.
- Live FCM delivery from deployed Cloud Functions (needs deployed functions and two phones).
- Cloud Functions emulator integration; only pure notification logic is unit-tested.
- Blocking a user does not hide their last seen / profile photo URL yet (Phase 2A).

---

## Maintenance Scripts

One-time admin utilities live in `scripts/` and default to **dry-run**. Use `--apply` only after backup and review.

| Script | Purpose | Docs |
|--------|---------|------|
| `backfill_username_lower.js` | Backfill only `users/{uid}.usernameLower` for legacy accounts via Firestore REST `updateMask`. | `scripts/README-backfill.md` |
| `merge_duplicate_chatrooms.js` | Merge duplicate 1:1 rooms by participant pair, preserving message IDs and fields, with signature verification before source deletion. | `scripts/README-duplicate-chatrooms.md` |
| `list_reports.js` | Read-only Admin SDK printout of the newest `reports/{reportId}` documents. No `--apply` flag exists because it never writes. | Section above |

The first two support `--project`, `--service-account`, `--limit`, and local emulator flags; see their READMEs before running. `list_reports.js` uses the `firebase-admin` dependency already installed under `functions/`.

---

## Design Documents

- [`docs/ACCOUNT_DELETION.md`](docs/ACCOUNT_DELETION.md) — what the `deleteAccount` callable removes, what it anonymizes, and why shared chats are preserved.
- [`docs/USER_MESSAGE_CHECKLIST.md`](docs/USER_MESSAGE_CHECKLIST.md) — every OTP, validation, and deletion failure message shown to users.
- [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) and [`TERMS_OF_SERVICE.md`](TERMS_OF_SERVICE.md) — canonical legal text; the app shows bundled copies from `app/src/main/assets/`.

---

## Known Limitations & Deferred Work

- **FCM sending is server-side only.** The app registers tokens and displays data-only notifications; pushes are sent by `functions/`. Until those functions are deployed on a Blaze project, messages do not generate pushes.
- **Mute is local-only.** It suppresses notification display on this device; it does not stop delivery or mute other devices.
- **Preview privacy affects future pushes only.** `notifyPreview = false` masks text in Cloud Function payloads; it does not edit stored messages or notifications already shown.
- **Push delivery is best-effort.** Function cold starts, FCM quotas, and device battery state can delay or drop notifications; there is no delivery receipt in v1.
- **In-chat search is bounded.** It searches only the most recent `MessageRepository.PAGE_SIZE` (50) messages and filters client-side; it is not a full-history search.
- **Phone display is intentionally narrow.** It requires an exact private document and an existing 1-to-1 chatroom; missing data shows `Not available`. Group membership does not grant phone access.
- **Chat media is JPEG photos or AAC/m4a voice clips.** Photo Picker is used instead of a new camera permission flow; video and documents are not supported. Saving/sharing photos from the viewer requires API 29+. Photo compression targets < 1 MB; voice clips are capped at five minutes and 3 MiB.
- **Group messages are immutable except reactions and sender tombstones.** No client edit or hard delete, and group deletion is disabled in v1; each member may write only their own reaction key, and only the sender may tombstone inside two days.
- **Message actions ship Reply, reactions, Forward, and delete/clear in Stage 4.** Quote taps page up to 10 older 50-message pages before showing `Original message not available`; Forward copies text or photos to up to five 1:1/group conversations and marks copies with `forwarded: true`. Delete-for-everyone leaves a two-day sender-only tombstone; clear-for-me hides messages up to now on this account only. Message info with sent/seen or group `Read by` remains deferred to Stage 5.
- **Privacy rules are deployed separately.** Stage 1 settings are enforced in Firestore/Storage rules; backfill legacy fields with `scripts/migrate_privacy.js` before tightening them. Avatar URLs are resolved in memory so Storage rules are checked, but a URL already handed to a client cannot be revoked, and `avatarAccess.allowedUids` must be kept in sync when contacts change. Blocks are enforced independently in Storage rules, so a stale allowed-UID entry cannot outlive a block.
- **Account deletion preserves shared history.** Your own messages become “Account deleted”, but already-deleted messages stay tombstones; timestamps and room membership remain so other people do not lose conversations. Your `statusMedia/{uid}/*` Storage files and `statuses/{uid}/items/*` docs are removed along with the profile photo object. The callable and `views` index must be deployed before the Settings → Account row works.
- **Legal text is bundled in the app.** Updating policy/terms requires both the root Markdown files and the matching asset files, then a new release.
- **Not implemented:** voice/video calls, wallpaper, and media galleries or document browsing. Link cards open in the browser via `ACTION_VIEW`; there is no in-app browser.
- **Chat deletion is batched client-side.** It reads message IDs and deletes in batches of up to 450 writes; very large conversations should move to a recursive Cloud Function.
- **Stale-token cleanup is conservative.** Only `registration-token-not-registered` and `invalid-argument` clear `fcmToken`, and only when the stored token still matches; other send errors are logged, not auto-fixed.
- **Notification stacking is per conversation on this device.** It groups by `chatroom:<id>` or `group:<id>`; it is not a server-managed inbox with cross-app or cross-device summary state.
- **Automated coverage is partial.** Phone OTP, live FCM delivery, and full UI journeys need manual device testing.
- **Invites are link-only.** Share the `easychat://u/<uid>/<code>` link or paste the link/code on Search User; codes are exact-get capabilities, so a reset code shows `Invite link not valid` and no invite list is queryable.

### Future work

- **Invite QR codes:** move to a verifiable `https://` App Link first, then add QR generation with ZXing core. QR scanning is not planned in this step.

### App lock

- **Device-local:** App lock is stored in `easychat_prefs`, not Firestore. It needs a PIN, pattern, password, or biometric; with no screen lock the switch stays off and Settings > Security is offered.
- **Background-only:** Off/Immediately/After 1 minute/After 5 minutes. Rotation, system dialogs, and the photo picker do not count as backgrounding; cancelling the prompt leaves a blank `Locked, tap to unlock` screen.
- **Privacy:** while locked, chat content is covered in the recent-apps card. `FLAG_SECURE` is used only when *Hide screen content* is on; otherwise an opaque blank view is used. Notification previews remain governed by `notifyPreview` and are excluded from payloads when that is off.

**Manual phone checks (required, not automated):**

1. Set lock to After 1 minute, background the app, return before and after one minute; confirm only the later return prompts.
2. Rotate the screen and open the photo picker / a system permission dialog; confirm neither prompts the lock.
3. Cancel the biometric/prompt; confirm the blank locked screen appears and a tap re-prompts, then reject until lockout shows the too-many-attempts message.
4. Tap a notification while locked; confirm the app opens to the lock screen and the target chat is reached only after unlock.
5. On a device with no screen lock, try to enable App lock; confirm it stays off and the Settings guidance appears.

---

## Release

### Version 1.4.0 (2026-12-06)

**New Features**
- Disappearing Messages (24 h / 7 d / 90 d) — room-level setting, system message on change, Cloud Function sets `expireAt`, client hides expired messages
- Starred Messages — long-press to star/unstar, dedicated Starred screen with quote-jump
- Drafts — per-conversation local persistence, 5000-char cap, 30-day expiry, shown in Chats list
- Media Gallery — Photos (3-col grid), Voice (list with duration), Links (preview cards) in Contact/Group Info
- Status Reactions — 6 emoji row in viewer, owner sees reactions in Viewers sheet
- Message Info bottom sheet — 1:1 shows Sent/Seen; groups show Read By list with timestamps
- Disappearing Messages UI — timer icon in header, banner under header showing who turned it on
- Disappearing Messages UI — timer icon in header, banner, system message on change

**Improvements**
- Status reactions (6 emoji) with viewer sheet
- Media Gallery tabs in Contact/Group Info
- Drafts auto-save with 30-day expiry
- Starred messages with quote-jump
- Disappearing messages timer icon + banner
- Message Info bottom sheet with seen/read-by

**Bug Fixes**
- Status viewer swipe-down dismiss
- Reaction chips pop animation
- Send button scale + icon cross-fade
- Reply bar + scroll-to-bottom animations
- Upload progress uses `setProgress` only

**Limitations**
- No end-to-end encryption (server processes for push, search, link previews)
- No multi-device sync for drafts/starred (local-only)
- Group delete not implemented
- No message translation
- No desktop/web client
- No video messages
- No message scheduling
- No backup/restore (except Google Drive backup for app data)

**Known Issues**
- Status viewer swipe-down may conflict with system back gesture on some devices
- Group poll votes not persisted across app restarts if app killed mid-vote
- Link preview imageUrl not always fetched (sender-side only, depends on OG tags)
- Disappearing messages expiry may lag up to 6 hours (scheduled function runs every 6h)
- Starred messages screen not paginated (loads all 30 at once)

### Test Counts
| Suite | Tests | Pass Rate |
|-------|-------|-----------|
| JVM Unit Tests | 350 | 100% |
| Firestore Rules Tests | 165 | 100% |
| Storage Rules Tests | 28 | 100% |
| Functions Tests (Node) | 43 | 100% |
| **Total** | **586** | **100%** |

### Deploy Order
```bash
# 1. Firestore rules + indexes (must be first — rules gate all other writes)
firebase deploy --only firestore:rules,firestore:indexes --project easychat-backend-6d90c

# 2. Storage rules
firebase deploy --only storage --project easychat-backend-6d90c

# 3. Cloud Functions (must be after rules — functions write to Firestore/Storage)
firebase deploy --only functions --project easychat-backend-6d90c

# 4. Build & upload AAB
./gradlew bundleRelease --offline
# Upload app/build/outputs/bundle/release/app-release.aab to Play Console

# 5. Verify
firebase functions:list --project easychat-backend-6d90c
firebase firestore:indexes --project easychat-backend-6d90c
firebase firestore:rules:get --project easychat-backend-6d90c
```

### Release Section
**v1.4.0 — 2026-12-06**

**Features**
- Disappearing Messages (24h / 7d / 90d) with timer icon, banner, system message
- Starred Messages with quote-jump
- Drafts (local, 5000 chars, 30-day expiry)
- Media Gallery (Photos/Voice/Links) in Contact/Group Info
- Status Reactions (6 emoji) + Viewers sheet
- Message Info bottom sheet (Sent/Seen, Read By)
- Disappearing Messages UI (timer icon, banner, system message)

**Bug Fixes**
- Status viewer swipe-down dismiss
- Reaction chips pop animation
- Send button scale + icon cross-fade
- Reply bar + scroll-to-bottom animations
- Upload progress uses `setProgress` only

**Test Results**
- JVM Unit Tests: 350 pass
- Firestore Rules Tests: 165 pass
- Storage Rules Tests: 28 pass
- Functions Tests: 43 pass
- **Total: 586 tests pass**

**Deploy Order**
1. `firebase deploy --only firestore:rules,firestore:indexes`
2. `firebase deploy --only storage`
3. `firebase deploy --only functions`
4. `./gradlew bundleRelease --offline` → upload AAB to Play Console

---

## Developer

Developed by Ashutosh Anand

- LinkedIn: https://www.linkedin.com/in/ashutosh-anand-1651841b6/
- GitHub: https://github.com/ashutosh2287

---

## License

MIT License.
