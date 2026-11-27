# EasyChat

A real-time 1-on-1 messaging Android application built with Java, Firebase Authentication, Cloud Firestore, and Firebase Cloud Messaging.

---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [App Architecture](#app-architecture)
- [Project Structure](#project-structure)
- [Authentication Flow](#authentication-flow)
- [Data Models](#data-models)
- [Firebase Collections](#firebase-collections)
- [Screens & Navigation](#screens--navigation)
- [Key Utilities](#key-utilities)
- [Adapters](#adapters)
- [Build Configuration](#build-configuration)
- [Setup Instructions](#setup-instructions)

---

## Overview

EasyChat is a mobile chat application that enables users to authenticate via phone number (OTP), set a username, search for other users, and exchange real-time messages. It uses Firebase as its backend for authentication, database storage, file storage, and push notifications.

- **Package:** `com.chatterbox.easychat`
- **Application ID:** `com.chatterbox.easychat`
- **Min SDK:** 26
- **Target SDK:** 35
- **Compile SDK:** 35
- **Language:** Java
- **Version:** 1.0

---

## Features

### Core Features

| Feature | Description |
|---------|-------------|
| **Phone OTP Authentication** | Users log in with their phone number using Firebase Phone Authentication. OTP is sent via SMS with a 60-second resend timer. |
| **Username Registration** | After OTP verification, users set a username (min 3 characters) stored in Firestore. |
| **1-on-1 Real-time Chat** | Users can send and receive messages in real-time via Cloud Firestore. Messages are sorted by timestamp and paginated (50 per page, older messages load on scroll). |
| **Automatic Chatroom Creation** | Chatrooms are auto-created on first message using a deterministic ID (`userId1_userId2`, lexicographically sorted). |
| **Recent Chats List** | Displays all chatrooms the user participates in, sorted by last message timestamp (descending), with unread badges and online/last-seen status. |
| **User Search** | Case-insensitive prefix search by username using a normalized `usernameLower` field (`whereGreaterThanOrEqualTo` / `whereLessThan` with `\uf8ff`). |
| **Profile Management** | Users can update their username and upload a profile picture stored in Firebase Storage. Phone numbers are private (owner-only subcollection). |
| **Profile Picture Preview** | Full-screen profile picture viewer accessible from chat and search screens. |
| **Typing Indicators** | Shows "X is typing…" while the other participant is composing; entries expire after 5 seconds. |
| **Read Receipts & Unread Badges** | "Seen" appears on your newest message once the other user reads it; the recent-chats list shows unread counts. |
| **Online / Last Seen** | `lastSeenTimestamp` is refreshed while the app is active and displayed as "Online" (within 5 minutes) or a clock time. |
| **Message Actions** | Long-press a message to copy it; your own messages can be edited or deleted. Edited messages show an "edited" label. |
| **Chat Deletion** | Long-press a conversation in the recent-chats list to delete it (and its message history) for both participants. |
| **Theme & Accents** | Profile tab selects system/light/dark and one of six accents (Indigo, Violet, Azure, Teal, Rose, Forest); choices persist and are applied before the splash screen draws. |
| **24-hour Text Statuses** | Compact status tray with chat-contacts-only visibility, text-only posts (≤500 chars), 24-hour expiry, full-screen viewer, viewed markers, own-status deletion, and reply-in-chat prefill. |
| **Firebase App Check** | Debug provider in debug builds, Play Integrity in release builds (initialized in `EasyChatApplication`). |
| **Security Rules** | `app/firestore.rules` and `app/storage.rules` enforce ownership, participant checks, message validation, and sender-only edits/deletes. |
| **FCM Token Registration** | Firebase Cloud Messaging token is saved to the user's Firestore document on login. Incoming messages are displayed by `FCMNotificationService`; sending pushes requires a server component (see Known Limitations). |
| **Logout** | Signs out from Firebase Auth and navigates back to the splash screen. |

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| **Language** | Java 11 |
| **UI Framework** | Android Views (Activities, Fragments, RecyclerView) |
| **Design System** | Material Design 3 (Theme.Material3.DayNight.NoActionBar) |
| **Authentication** | Firebase Authentication (Phone Number OTP) |
| **Database** | Cloud Firestore |
| **File Storage** | Firebase Storage |
| **Push Notifications** | Firebase Cloud Messaging (receiving only; sending requires a backend) |
| **Image Loading** | Glide 4.16.0 |
| **UI Binding** | FirebaseUI-Firestore (recent chats + search), plain RecyclerView for paginated messages |
| **Country Picker** | CountryCodePicker 2.7.3 |
| **App Integrity** | Firebase App Check (debug provider / Play Integrity) |

### Dependencies (from `app/build.gradle.kts`)

```kotlin
// Firebase (BOM 34.19.0)
firebase-firestore (26.6.0)
firebase-messaging
firebase-ui-firestore (9.1.1)
firebase-auth (24.2.0)
firebase-storage (22.0.2)
firebase-appcheck + appcheck-debug / appcheck-playintegrity

// AndroidX / Material
appcompat, material, activity, constraintlayout

// Other
ccp (CountryCodePicker), glide + annotation processor
```

---

## App Architecture

### Architecture Pattern: Layered MVC/MVVM Hybrid

EasyChat follows a layered architecture with clear separation of concerns:

```
┌─────────────────────────────────────────────────────┐
│                    UI Layer                          │
│  (Activities, Fragments, Layouts, XML)              │
├─────────────────────────────────────────────────────┤
│                   Adapter Layer                      │
│  (FirestoreUI + paginated RecyclerView adapters)     │
├─────────────────────────────────────────────────────┤
│                 Repository Layer                     │
│  (Auth, User, Chatroom, Message repositories)        │
├─────────────────────────────────────────────────────┤
│                    Model Layer                       │
│  (POJOs: UserModel, ChatroomModel, ChatMessageModel)│
├─────────────────────────────────────────────────────┤
│                   Utility Layer                      │
│  (FirebaseUtil, AndroidUtil, PhoneNumberUtil)        │
├─────────────────────────────────────────────────────┤
│                   Firebase Backend                   │
│  (Auth, Firestore, Storage, FCM, App Check)          │
└─────────────────────────────────────────────────────┘
```

### Layer Descriptions

#### 1. UI Layer (Activities & Fragments)
Each screen is an Activity or Fragment that handles user interaction, view binding, and navigation:

| Component | Type | Responsibility |
|-----------|------|----------------|
| `SplashActivity` | Activity | Entry point; checks auth state and routes to login or main screen |
| `LoginPhoneNumberActivity` | Activity | Phone number input with country code picker |
| `LoginOtpActivity` | Activity | OTP entry, verification, resend timer |
| `LoginUsernameActivity` | Activity | Username creation/edit |
| `MainActivity` | Activity | Host with BottomNavigationView (Chat + Profile tabs) |
| `ChatFragment` | Fragment | Displays recent chats RecyclerView |
| `ProfileFragment` | Fragment | Profile details, edit, image upload, logout |
| `ChatActivity` | Activity | 1-on-1 messaging screen |
| `SearchUserActivity` | Activity | User search with RecyclerView |
| `ProfilePicViewActivity` | Activity | Full-screen profile image viewer |

#### 2. Adapter Layer
Firestore-powered RecyclerView adapters for real-time UI updates:

| Adapter | Extends | Binds |
|---------|---------|-------|
| `RecentChatRecyclerAdapter` | `FirestoreRecyclerAdapter<ChatroomModel, ...>` | Chatroom list with other user's info loaded on-the-fly |
| `ChatRecyclerAdapter` | `FirestoreRecyclerAdapter<ChatMessageModel, ...>` | Individual messages with sender/receiver layout toggle |
| `SearchUserRecyclerAdapter` | `FirestoreRecyclerAdapter<UserModel, ...>` | Search results with click-to-chat behavior |

#### 3. Repository Layer
All Firestore/Auth access is wrapped in repositories so UI code stays thin:

| Repository | Responsibility |
|------------|----------------|
| `AuthRepository` | Current user ID, sign-out |
| `UserRepository` | User CRUD, prefix search, `usernameLower` backfill, last-seen, owner-only phone |
| `ChatroomRepository` | Chatroom creation/validation, last-message metadata, typing, read receipts, unread counts, deletion |
| `MessageRepository` | Paginated message queries, send, edit, delete |

#### 4. Model Layer (POJOs)
Plain Java objects mapped to Firestore documents:

- `UserModel` — maps to `users/{userId}` document
- `ChatroomModel` — maps to `chatrooms/{chatroomId}` document
- `ChatMessageModel` — maps to `chatrooms/{chatroomId}/chats/{messageId}` subcollection

#### 5. Utility Layer (Static Helpers)
Centralized access to Android/Firebase helpers:

- `FirebaseUtil` — timestamp formatting, profile-picture storage refs, chatroom participant lookup
- `AndroidUtil` — context helpers (toast, intent serialization/deserialization of UserModel)
- `PhoneNumberUtil` — E.164 normalization/validation

---

## Project Structure

```
EasyChat/
├── build.gradle.kts                    # Root build config (plugin management)
├── settings.gradle.kts                 # Project settings (repos, modules)
├── gradle/libs.versions.toml           # Version catalog
├── firebase.json                       # Emulator + rules deployment config
├── tests/                              # Node rules-unit tests (Firestore emulator)
├── app/
│   ├── build.gradle.kts                # App-level build config & dependencies
│   ├── firestore.rules                 # Firestore security rules
│   ├── storage.rules                   # Storage security rules
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/chatterbox/easychat/
│       │   │   ├── EasyChatApplication.java   # App Check initialization
│       │   │   ├── SplashActivity.java
│       │   │   ├── LoginPhoneNumberActivity.java
│       │   │   ├── LoginOtpActivity.java
│       │   │   ├── LoginUsernameActivity.java
│       │   │   ├── MainActivity.java
│       │   │   ├── ChatActivity.java
│       │   │   ├── ChatFragment.java
│       │   │   ├── ProfileFragment.java
│       │   │   ├── SearchUserActivity.java
│       │   │   ├── ProfilePicViewActivity.java
│       │   │   ├── FCMNotificationService.java
│       │   │   ├── model/                # UserModel, ChatroomModel, ChatMessageModel
│       │   │   ├── adapter/              # RecentChat, Chat, SearchUser adapters
│       │   │   ├── repository/           # Auth, User, Chatroom, Message repositories
│       │   │   └── utils/                # FirebaseUtil, AndroidUtil, PhoneNumberUtil
│       │   └── res/                      # layouts, themes, drawables, menus
│       └── test/                         # JVM unit tests (81 tests)
└── .gitignore, .idea/ etc.
```

---

## Authentication Flow

```
┌──────────────┐     ┌──────────────────┐     ┌─────────────────┐
│ SplashActivity│────>│  is logged in?    │────>│  MainActivity   │
│  (entry)     │     │  YES → main      │     │  (Chat/Profile) │
└──────────────┘     │  NO → login      │     └─────────────────┘
                     └──────┬───────────┘
                            │ NO
                            ▼
                  ┌──────────────────────┐
                  │ LoginPhoneNumberActivity│
                  │  Enter phone number    │
                  └──────────┬───────────┘
                             │
                             ▼
                  ┌──────────────────────┐
                  │ LoginOtpActivity     │
                  │  Enter OTP (60s      │
                  │  resend timer)       │
                  └──────────┬───────────┘
                             │ Success
                             ▼
                  ┌──────────────────────┐
                  │ LoginUsernameActivity│
                  │  Set username (min 3)│
                  └──────────┬───────────┘
                             │ Saved
                             ▼
                     ┌──────────────┐
                     │ MainActivity │
                     └──────────────┘
```

### Deep Link from Notification
If the app is opened via a notification (intent extra `userId` present):
```
SplashActivity → fetch UserModel → MainActivity → ChatActivity (direct to that user)
```

---

## Data Models

### `UserModel` (`users/{userId}`)

| Field | Type | Description |
|-------|------|-------------|
| `username` | String | Display name (min 3 chars) |
| `usernameLower` | String | Lowercased username used for case-insensitive prefix search |
| `createdTimestamp` | Timestamp | Account creation time |
| `lastSeenTimestamp` | Timestamp | Last activity time (online/last-seen status) |
| `userId` | String | Firebase Auth UID |
| `fcmToken` | String | FCM device token (nullable) |
| `profilePic` | String | Firebase Storage URL (nullable) |

Phone number is **not** stored on the public user document. It lives at
`users/{userId}/private_data/phone`, readable only by its owner.

### `ChatroomModel` (`chatrooms/{chatroomId}`)

| Field | Type | Description |
|-------|------|-------------|
| `chatroomId` | String | Deterministic ID: `userId1_userId2` |
| `userIds` | List\<String\> | Array of two participant IDs |
| `lastMessage` | String | Last sent message text |
| `lastMessageSenderId` | String | ID of the user who sent the last message |
| `lastMessageTimestamp` | Timestamp | Timestamp of last message |
| `otherUserNames` | Map | Per-participant cached display names (`uid -> name`) |
| `otherUserProfilePics` | Map | Per-participant cached profile pic URLs |
| `unreadCounts` | Map | Per-participant unread counter (`uid -> count`) |
| `lastRead` | Map | Per-participant read receipt timestamp (`uid -> Timestamp`) |
| `typing` | Map | Per-participant typing timestamp (`uid -> Timestamp`) |

### `ChatMessageModel` (`chatrooms/{chatroomId}/chats/{messageId}`)

| Field | Type | Description |
|-------|------|-------------|
| `message` | String | Message text (max 5000 chars server-side) |
| `senderId` | String | ID of the sender |
| `timestamp` | Timestamp | Message send time |
| `editedAt` | Timestamp | Set when the sender edits the message (nullable) |

---

## Firebase Collections

```
Firestore Root
│
├── users/                          ← Collection
│   └── {userId}                    ← Document
│       ├── username, usernameLower, createdTimestamp, lastSeenTimestamp,
│       │   userId, fcmToken, profilePic
│       └── private_data/phone      ← Owner-only subcollection (phone number)
│
├── chatrooms/                      ← Collection
│   └── {chatroomId}                ← Document (userIds[], lastMessage*,
│       │                             otherUserNames, unreadCounts, lastRead, typing)
│       └── chats/                  ← Subcollection
│           └── {messageId}         ← Document (message, senderId, timestamp, editedAt)
```

**Firebase Storage:**
```
profilePics/{userId}.jpg   ← Profile picture uploads (owner-write, authenticated read)
```

Security rules live in `app/firestore.rules` and `app/storage.rules` (referenced by
`firebase.json`). Key guarantees:

- Users are readable by any authenticated user (needed for search/chat), but only the
  owner can write their document; phone data is owner-only.
- Chatrooms can only be read/written/deleted by their two participants, and membership
  cannot change after creation.
- Messages require `senderId == auth.uid`, a timestamp, and ≤5000 characters; only the
  original sender may edit (text only). Either participant may delete messages, which
  supports deleting a whole conversation.

---

## Screens & Navigation

### Navigation Map

```
SplashActivity (LAUNCHER)
├── [Logged In] → MainActivity
│   ├── Bottom Nav: Chat Tab → ChatFragment
│   │   └── Click chatroom → ChatActivity
│   ├── Bottom Nav: Profile Tab → ProfileFragment
│   │   ├── Update username
│   │   ├── Upload profile picture
│   │   └── Logout → SplashActivity
│   └── Search Button → SearchUserActivity
│       └── Click user → ChatActivity (chatroom auto-created)
│
├── [Not Logged In] → LoginPhoneNumberActivity
│   └── Submit phone → LoginOtpActivity
│       └── Verify OTP → LoginUsernameActivity
│           └── Set username → MainActivity
│
└── [Notification Deep Link] → SplashActivity → MainActivity → ChatActivity

ChatActivity
├── Toolbar: back button, other user's name & profile pic
├── RecyclerView: message list (sender right, receiver left)
└── Bottom: message input + send button

ProfilePicViewActivity
└── Full-screen image viewer (Glide load)
```

### Activity Declaration Summary (AndroidManifest.xml)

| Activity | Exported | Purpose |
|----------|----------|---------|
| `SplashActivity` | `true` | Launcher entry point |
| `MainActivity` | `false` | Home screen with bottom nav |
| `LoginPhoneNumberActivity` | `false` | Phone number input |
| `LoginOtpActivity` | `false` | OTP verification |
| `LoginUsernameActivity` | `false` | Username setup |
| `ChatActivity` | `false` | Chat screen |
| `SearchUserActivity` | `false` | User search |
| `ProfilePicViewActivity` | `false` | Profile image full view |

| Service | Exported | Purpose |
|---------|----------|---------|
| `FCMNotificationService` | `false` | Receives FCM messages and posts notifications (sending requires a backend) |

---

## Key Utilities

### `FirebaseUtil.java`

A small collection of pure helpers that don't belong in a repository:

| Method | Returns | Description |
|--------|---------|-------------|
| `getOtherUserFromChatroom(userIds)` | DocumentReference | Gets the other participant's document from a two-user list |
| `timestampToString(timestamp)` | String | Formats a Firestore `Timestamp` as `HH:mm` |

Auth/user/chatroom operations live in `AuthRepository`, `UserRepository`,
`ChatroomRepository`, and `MessageRepository`. Chatroom IDs come from
`ChatroomIdGenerator.getChatroomId(id1, id2)` (lexicographically sorted).

### `AndroidUtil.java`

Android-specific helper methods:

| Method | Description |
|--------|-------------|
| `showToast(context, message)` | Displays a long-duration Toast |
| `passUserModelAsIntent(intent, model)` | Serializes UserModel fields into an Intent extras |
| `getUserModelFromIntent(intent)` | Deserializes UserModel from Intent extras |

---

## Adapters

### `RecentChatRecyclerAdapter`
- **ViewType:** `ChatroomModel`
- **Data Source:** Firestore query: `chatrooms` where `userIds` array contains current user, ordered by `lastMessageTimestamp` descending
- **Behavior:** Binds cached `otherUserNames`/`otherUserProfilePics` when present, otherwise fetches the other user's document. Shows the last message with a "You :" prefix, an unread-count badge, and online/last-seen status. Click opens `ChatActivity`; long-press offers conversation deletion.

### `ChatRecyclerAdapter`
- **ViewType:** `ChatMessageModel`
- **Data Source:** Plain `RecyclerView.Adapter` fed by `MessageRepository` (50-message pages, newest first, reversed layout)
- **Behavior:** Toggles left/right bubbles by sender, shows an "edited" label, and shows "Seen" on your newest message once the other participant's read receipt passes it. Long-press opens copy/edit/delete actions.

### `SearchUserRecyclerAdapter`
- **ViewType:** `UserModel`
- **Data Source:** Firestore query on `usernameLower` between `[searchTerm, searchTerm+\uf8ff]` (case-insensitive prefix search)
- **Behavior:** Displays the user with a "(Me)" suffix for self. Click opens a chat with that user.

---

## Build Configuration

### Root `build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.google.gms.google.services) apply false
}
```

### App `build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google-services)
}

android {
    namespace = "com.chatterbox.easychat"
    compileSdk = 35
    minSdk = 26
    targetSdk = 35
    // Java 11 source/target compatibility
}
```

---

## Setup Instructions

### Prerequisites
- Android Studio (Hedgehog or later)
- JDK 17 (Gradle runtime; app source/target compatibility is Java 11)
- Node.js 18+ (for the Firestore rules tests)
- A Firebase project with:
  - **Firebase Authentication** → Phone authentication enabled
  - **Cloud Firestore** database created
  - **Firebase Storage** bucket created
  - **Cloud Messaging** (default in Firebase project)
  - **App Check** (register the app; debug builds use the debug provider)

### Firebase Configuration Steps
1. Create a Firebase project at [Firebase Console](https://console.firebase.google.com/)
2. Register the Android app with package name `com.chatterbox.easychat`
3. Download `google-services.json` and place it in the `app/` directory
4. Enable **Phone Authentication** in Firebase Console → Authentication → Sign-in method
5. Create a Cloud Firestore database and deploy the rules:
   ```bash
   firebase deploy --only firestore:rules,storage
   ```
6. For App Check debug builds, add the debug token printed in logcat to
   Firebase Console → App Check → Apps → Manage debug tokens.

### Local Build
```bash
# Clone and open in Android Studio, or:
cd EasyChat
./gradlew assembleDebug
```

### Tests
```bash
# JVM unit tests (no Firebase needed)
./gradlew testDebugUnitTest

# Firestore security-rules tests (needs the emulator)
firebase emulators:start --only firestore
npm test
```

### Security Rules
`app/firestore.rules` and `app/storage.rules` are the deployed rules (`firebase.json`
references them). They enforce:

- owner-only writes for user documents; phone data in an owner-only subcollection
- participant-only access to chatrooms and messages
- `senderId == auth.uid`, non-null timestamps, and ≤5000-character messages
- sender-only edits (text only); participants may delete messages when deleting a chat

---

## Known Limitations

- **Push delivery requires a backend.** The app registers FCM tokens and
  `FCMNotificationService` displays notifications it receives, but Firebase
  Messaging has no client-side API to send a message to another device. Sending
  requires a Cloud Function (or Admin SDK) that watches new `chats` documents and
  calls `admin.messaging().send(...)`.
- **No media sharing.** Messages are text-only (images/videos/voice notes are not
  supported yet).
- **No group chats.** Chatrooms are strictly 1-on-1 (`userIds.size() == 2`).
- **Unread counters are client-maintained.** They are incremented by the sender and
  reset by the recipient, so a malicious client could desync its own badge. This is
  acceptable for a consumer chat app but should move to a Cloud Function for strict
  guarantees.
- **Chat deletion reads all message IDs first** and removes them in 450-write batches
  before deleting the chatroom. Very large conversations should use a recursive Cloud
  Function instead.
- **End-to-end testing requires a real phone number** (Firebase Phone Auth OTP).
  Automated coverage is provided by 98 JVM unit tests and 60 Firestore rules tests.

---

## Developer

Developed by Ashutosh Anand

- LinkedIn: https://www.linkedin.com/in/ashutosh-anand-1651841b6/
- GitHub: https://github.com/ashutosh2287

## License

MIT License.
