> **Historical audit findings.** Sections 1–6 describe the pre-fix code state and are kept
> for context. The current implementation status is in §7; user-facing setup/features are
> in `README.md`.

# EasyChat — Complete App Audit

Audit of `com.chatterbox.easychat` (EasyChat — real-time 1-on-1 messaging, Java + Firebase).
Audited against current code in `app/src/main/java`, `app/src/main/res/layout`, `app/firestore.rules`.

---

## 1. UI / UX Audit (per screen)

### 1.1 SplashActivity (`activity_splash.xml`, `SplashActivity.java`)
- Animated logo (0.5→1.0 scale, 500–600 ms), app name, indeterminate progress bar, "Developed by Ashutosh Anand" footer.
- Deep-link support: reads `userId` intent extra; if logged in, fetches `users/{userId}` and opens MainActivity + ChatActivity with the user. If the user doc is missing/failed → falls back to default flow.
- UX issues:
  - `new Handler().postDelayed(...)` (deprecated; should be `Handler(Looper.getMainLooper())`).
  - If intent extras are `null` the guard at line 50 checks `getIntent().getExtras() != null` — OK, but note `getIntent()` itself is assumed non-null.

### 1.2 LoginPhoneNumberActivity (`activity_login_phone_number.xml`, `LoginPhoneNumberActivity.java`)
- CountryCodePicker (CCP) with `ccp_showFlag=false`, `ccp_showNameCode=false` — user picks a country, enters a number.
- On "Send OTP": `countryCodePicker.isValidFullNumber()` validation → error text on TextInputLayout if invalid.
- Minor UX: progress bar hides the button during navigation; onResume resets it.

### 1.3 LoginOtpActivity (`activity_login_otp.xml`, `LoginOtpActivity.java`, `LoginOtpViewModel.java`)
- Step indicators (1→2→3), icon, "Enter OTP sent to your phone number", OTP input (`maxLength=6`, numeric).
- Auto-advance: `onTextChanged` triggers `signIn(credential)` when 6 digits are typed (also works on paste).
- "Verify OTP" button + countdown resend link ("Resend OTP in N seconds").
- Bugs found:
  1. `getIntent().getExtras().getString("phone")` — NPE if launched without extras (line 86).
  2. Logs phone number and the verificationId (first 20 chars) to logcat:
     - line 89: `Log.d(TAG, "Received phone: " + phoneNumber, ...)`
     - line 196: `Log.d(TAG, "onCodeSent: verificationId=" + s.substring(0, Math.min(20, s.length())) + "...")`
     (minor info disclosure — device-local, but still logs tokens)
  3. `getVerificationErrorMessage` uses reflection field `zzb` (line 223) — fragile, relies on Firebase internals; should use `e.getErrorCode()` instead.
  4. Duplicate import of `ViewModelProvider` (lines 18–19).

### 1.4 LoginUsernameActivity (`activity_login_username.xml`, `LoginUsernameActivity.java`)
- Step indicators 1,2,3(active). Username input + "Let Me In" button. Min-length 3 validation with error text.
- Bug: `getIntent().getExtras().getString("phone")` (line 71) NPEs if extras are missing.
- `getUsername()`: if user doc exists, prefills the username; progress bar while saving.

### 1.5 MainActivity (`activity_main.xml`, `MainActivity.java`)
- Toolbar (title "EasyChat", search action item `action_search`), BottomNav (Chat / Profile).
- FCM token fetch (`getFCMToken`) + writes it to Firestore on login/new token.
- Requests POST_NOTIFICATIONS on Android 13+ (first time, via system settings if disabled).
- `userRepository.backfillUsernameLowerIfNeeded(currentUserId)` — one-time migration.

### 1.6 ChatFragment (`fragment_chat.xml`, `ChatFragment.java`)
- Recent chats RecyclerView + empty state + loading progress.
- Query: `chatrooms.whereArrayContains("userIds", currentUserId).orderBy("lastMessageTimestamp", DESC)`.
- States: LOADING / SUCCESS / EMPTY / ERROR (Toast on error).

### 1.7 ChatActivity (`activity_chat.xml`, `ChatActivity.java`, `ChatRecyclerAdapter.java`)
- Toolbar: back button, other user's name, profile pic.
- Real-time message list via Firestore snapshot listener (`MessageRepository.observeMessages`, PAGE_SIZE=50, reverse layout, "load older" on scroll near top).
- Send button: validates empty / >10,000 chars; `isSendingMessage` guard.
- Chatroom auto-creation:
  - `ChatroomIdGenerator.getChatroomId(a, b)` — sorted (compareTo) `a_b`.
  - `ChatroomRepository.createChatroomSafely` — runs a transaction (`db.runTransaction`) that only sets the doc if it doesn't exist, with `FieldValue.serverTimestamp()` for lastMessageTimestamp.
  - `updateChatroomAfterMessage` — transaction updating lastMessage/lastMessageSenderId/lastMessageTimestamp.
- Display: sender → right bubble, receiver → left bubble.

### 1.8 SearchUserActivity (`activity_search_user.xml`, `SearchUserActivity.java`)
- Toolbar + search card + result list (empty-state layout exists).
- BUG (verified): `onCreate` NPE —
  - `backButton = findViewById(R.id.back_btn)` (line 37) — `R.id.back_btn` does not exist in `activity_search_user.xml` → backButton is null → `backButton.setOnClickListener(...)` (line 44) NPEs.
  - `searchButton` (line 24) is used at line 48 but never assigned → NPE.
  - The activity crashes on open when the user taps the search icon (from MainActivity's toolbar).

### 1.9 ProfileFragment (`fragment_profile.xml`, `ProfileFragment.java`)
- Card-based profile: username, phone, theme toggle row, "Update Profile" row, logout.
- Bug (verified): `profilePic` ImageView is used but never `findViewById`-assigned in the fragment; layout defines `@+id/profile_image_view` (fragment_profile.xml:35). `profilePic.setOnClickListener(...)` (ProfileFragment.java:90) NPEs; `Glide.with(...).into(profilePic)` (lines 196, 200, 231) also NPEs.
- `usernameInputEdit` / `phoneInputEdit` are null — `updateBtnClick()` falls back to `usernameDisplay` text; username is not editable (dead fields).
- `phoneInputEdit` disabled code path never triggers.
- Storage: `ProfileFragment.uploadProfilePicToFirebase` uploads to `profilePics/{userId}.jpg`; `UserRepository.createUser` sets default `profilePics/default_profile_pic.png` — path inconsistency (documented in README known limitations).

### 1.10 ProfilePicViewActivity (`activity_profile_pic_view.xml`, `ProfilePicViewActivity.java`)
- Full-screen image viewer via Glide; URL from intent extra "imgUrl". Only reachable from RecentChatRecyclerAdapter.

### 1.11 FCMNotificationService (`FCMNotificationService.java`)
- Notification channel (IMPORTANCE_HIGH, "Chat Messages").
- `onMessageReceived` handles data-only + notification messages; shows notification with title/body; deep-links to SplashActivity with `userId` extra.
- `onNewToken` → `UserRepository.updateFcmToken`.
- GAP (verified): There is NO `FirebaseMessaging.send`/`Messaging.getInstance().send` call anywhere in the app — messages are written to Firestore only. The README claims notifications are "prepared" on send; no such code exists. So offline push is effectively not implemented (users see messages only when the app is open).

---

## 2. Features Audit (inventory vs code)

| Feature | Status | Notes |
|---|---|---|
| Phone OTP Auth | ✅ | Firebase PhoneAuth; auto-retrieve, resend token |
| Username registration | ✅ | ≥3 chars, stored in Firestore `users/{uid}.username` |
| Case-insensitive user search | ✅ | `usernameLower` field + range query in `UserRepository.searchUsers` |
| Real-time 1-on-1 chat | ✅ | Firestore snapshot listeners; `FieldValue.serverTimestamp()` used for messages |
| Auto chatroom creation | ✅ | Deterministic sorted-ID chatroom + transaction |
| Recent chats list | ✅ | `whereArrayContains(userIds).orderBy(lastMessageTimestamp, desc)` |
| User search screen | ❌ | Crashes on open (NPE) — see 1.8 |
| Profile update | ✅ (partial) | Username update works; display phone is read-only by design |
| Profile picture upload | ✅ (but broken display) | `putFile` → download URL → Firestore (ProfileFragment bug) |
| Profile picture preview | ⚠️ | Works via ChatActivity pic click; ProfileFragment preview broken |
| FCM token registration | ✅ | MainActivity.getFCMToken + onNewToken |
| Notifications on message send | ❌ | No send path (verified: no `Messaging.send` in code) |
| Logout | ✅ | ProfileFragment → AuthRepository.logout() → back to Splash |

---

## 3. Security Audit

### 3.1 Firestore Rules (`app/firestore.rules`) — full review

```
match /users/{userId} {
  allow read: if request.auth != null;                       // any authenticated user
  allow write: if request.auth != null && userId == request.auth.uid;
}
match /chatrooms/{chatroomId} {
  allow read: if request.auth != null && resource.data.userIds.hasAny([request.auth.uid]);
  allow create: if request.auth != null && request.resource.data.userIds.hasAll([request.auth.uid])
                && request.resource.data.userIds.size() == 2;
  allow update: if request.auth != null && resource.data.userIds.hasAny([request.auth.uid])
                && request.resource.data.userIds.hasAll([request.auth.uid])
                && request.resource.data.userIds.size() == 2;
  match /chats/{messageId} {
    allow read: if request.auth != null && get(/databases/$(database)/documents/chatrooms/$(chatroomId)).data.userIds.hasAny([request.auth.uid]);
    allow create: if request.auth != null && request.resource.data.senderId == request.auth.uid
                  && request.resource.data.timestamp != null
                  && get(.../chatrooms/$(chatroomId)).data.userIds.hasAny([request.auth.uid]);
    allow update, delete: if false;
  }
}
```

Findings:
1. **users read is open to ALL authenticated users — phone exposure.** `users` docs store `phone`; any signed-in user can read any user's phone. (AUDIT.md also flags this as Confirmed/3/10.)
2. **Chatroom ID is client-computed** (`ChatroomIdGenerator.getChatroomId(a,b)` sorted compareTo). A user can create a chatroom doc by listing two userIds where the caller is one of them — but nothing prevents the other ID from being anyone, allowing limited "guessing" of chatrooms; mitigated by the fact that 1-on-1 chats are only created between chatters. Server does NOT validate that `chatroomId == getChatroomId(userIds)` (client does via `ChatroomRepository.validateChatroomModel`).
3. **`allow update` on chatrooms** permits members to update while remaining members — fine. `userIds.size() == 2` + distinct IDs enforced client-side; server-side `hasAll` requires caller in array.
4. **`chats` create requires `senderId == request.auth.uid`** — good; prevents impersonation.
5. **No rules on Firebase Storage** — no `storage.rules` file exists; `firebase.json` has no storage section. Storage objects (`profilePics/*`) default to whatever Firebase init/default rules are — should be tightened.
6. **No server-side input limits**: no message-length limit at the DB layer, no rate limiting, no spam protection. (Client limits message to 10,000 chars — only client-side.)
7. **No usage of App Check in code** — `app/build.gradle.kts` declares `firebase-appcheck-debug` / `playintegrity` deps, but there are ZERO AppCheck calls in `app/src/main/java` (verified by grep). App Check is declared but not wired up.
8. **`MainActivity.getFCMToken`**: `userRepository.getCurrentUserDetails()` may be null (guarded with Log warning) — OK.

### 3.2 App-level security observations

- **No authentication caching in security sense**: login is phone-only (no MFA, no email fallback).
- **Firebase config present**: `app/google-services.json` exists ✓.
- **Secrets handling**: FCM token stored in Firestore (acceptable, same-device data).
- **Intent extras** (`AndroidUtil.passUserModelAsIntent`) put username/userId into public intents — low risk since splash is exported but the intents are same-package.
- **`LoginOtpActivity` verificationId in logcat** — minor.
- **NPE risks** (bug list in §1) — DoS-ish in the sense that screens crash, not a security boundary issue.

### 3.3 Network/Data

- All data via Firestore (chatrooms, chats, users) + Firebase Storage (profile pics).
- No analytics/Crashlytics configured in the app.

---

## 4. Robustness / Correctness Issues (summary)

### Bugs (crash/NNPE — verified)
1. `SearchUserActivity` — NPE in `onCreate` (missing `R.id.back_btn` view, unassigned `searchButton`).
2. `ProfileFragment` — NPE (`profilePic` never assigned; layout uses `profile_image_view`).
3. `LoginOtpActivity` — NPE if launched without `phone` extra.
4. `LoginUsernameActivity` — NPE if launched without `phone` extra.

### Minor
5. LoginOtpActivity logs verificationId (first 20 chars) + phone number to logcat.
6. Duplicate `ViewModelProvider` import in LoginOtpActivity.
7. `FirebaseUtil` is legacy (only `getOtherUserFromChatroom`, `timestampToString` used); `getOtherUserFromChatroom` returns null when not signed in and callers don't null-check (RecentChatRecyclerAdapter.bindWithFetch → NPE risk).
8. `ChatroomIdGenerator` and any other ID logic — currently single implementation is fine; note `FirebaseUtil` has no `getChatroomId` anymore (Ph4 doc is stale on this).

---

## 5. Recommendations (priority order)

1. **Fix crashes first**: assign the views in SearchUserActivity (add `searchButton = findViewById(...)` — need an ImageButton in the layout, or remove the listener) and `profilePic = findViewById(R.id.profile_image_view)` in ProfileFragment.
2. **Tighten Firestore rules**: restrict `users` read (e.g., own doc + documented public fields, or drop `phone` from public read), require server validation of chatroomId, add storage rules file for `profilePics/*`.
3. **Implement push notifications**: `Messaging.getInstance().send()` in ChatActivity on send; include recipient FCM token (users doc is readable to each participant now).
4. **Replace logcat token logging** in LoginOtpActivity; use `e.getErrorCode()` instead of reflection.
5. **Add null-checks** for `getIntent().getExtras()` in LoginOtpActivity/LoginUsernameActivity.
6. **Server-side validation**: add `displayName`/`phone` uniqueness rules, message size/rate limits if going public.
7. **Fix minor**: remove dead fields (`usernameInputEdit`, `phoneInputEdit`), remove unused `getUsersByUsernames`, `createOrUpdateChatroom` dead code in ChatroomRepository, update stale docs (AUDIT.md, Ph4 doc) or delete them.
8. **Unit tests**: existing `app/src/test` covers ChatroomIdGenerator/ChatViewModel basics — add tests for ChatroomRepository.validateChatroomModel, PhoneNumberUtil, UserRepository.normalizeUsername.

---

## 6. Audit Artifacts

- `app/firestore.rules` — reviewed above.
- Historical docs (pre-existing, may be stale): `AUDIT.md`, `PHASE1–4_*.md`.

*Audited on: 2026-11-24 against `app/src/main/java` + `app/firestore.rules`.*

---

## 7. Implementation Status (post-audit, 2026-11-26)

The findings above were addressed in four phases; all changes are in the working tree.

### Phase 1 — crash / data-safety fixes
- `SearchUserActivity`: removed the dead `backButton` / `searchButton` lookups that caused
  the startup NPE; search is now driven by the toolbar, the end icon, and the IME action.
- `ProfileFragment`: `profilePic` is bound to `R.id.profile_image_view`; profile/phone
  loading is null-safe.
- `LoginOtpActivity` / `LoginUsernameActivity`: `getStringExtra` instead of `getExtras()`;
  removed phone/verificationId logging and the `zzb` reflection hack.
- `RecentChatRecyclerAdapter`: null-safe other-user reference.
- Fixed a latent `ClassCastException` in `LoginUsernameActivity` (plain `Button` /
  `ProgressBar` were being cast to Material widgets).
- Removed unused `getUsersByUsernames` and `getCountryCodeFromE164`.

### Phase 2 — security hardening
- Firestore rules rewritten: owner-only user writes, phone moved to owner-only
  `users/{userId}/private_data/phone`, participant checks for chatrooms/messages,
  `senderId == auth.uid`, timestamp and 5000-character message validation.
- New `app/storage.rules`: owner-only writes to `profilePics/{userId}.jpg`, authenticated reads.
- App Check initialized in `EasyChatApplication` (debug provider in debug builds,
  Play Integrity in release builds).
- 36 Firestore rules tests pass against the emulator.

### Phase 3 — feature upgrades
- Typing indicators with atomic per-user fields and a 5-second expiry.
- Read receipts ("Seen" on the newest message) and per-user unread badges.
- Online / last-seen status (`lastSeenTimestamp`, "Online" within 5 minutes).
- Message copy/edit/delete with an "edited" label; rules allow sender-only,
  text-only edits, while either participant may delete messages (needed to delete a
  whole conversation).
- Chatroom deletion from the recent-chats list (message history removed in 450-write
  batches before the chatroom, to respect Firestore limits).
- `MainActivity` last-seen update moved after repository initialization (avoids NPE).
- Theme toggle (system → light → dark), persisted and applied before splash draw.

### Phase 4 - polish / verification
- 81 JVM unit tests (PhoneNumberUtil, repositories, models, view model, timestamps).
- README and this audit updated to match the current implementation.
- Lint errors fixed (wrong view casts, duplicate theme item, `android:tint` → `app:tint`).
- Final verification (2026-11-26): `:app:assembleDebug` **PASS**,
  `:app:assembleRelease` **PASS**, `:app:lintDebug` **PASS**,
  `:app:testDebugUnitTest` **PASS (81 tests)**, `npm test` **PASS (36 tests)**.
- Installed on emulator `emulator-5554`; app launches to the login screen without crashing.

### Remaining (not implemented)
- Push notification **sending** requires Cloud Functions / Admin SDK; the client has no
  API to send to another device. Receiving is implemented.
- Media messages, group chats, message search, and user blocking/reporting.
- Move unread counters and chatroom deletion to server-side code for strict tamper resistance.
