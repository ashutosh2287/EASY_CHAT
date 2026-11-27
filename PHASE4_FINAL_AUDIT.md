> **Historical document — superseded.** Findings below refer to the earlier "Phase 4" code
> state. Current status: `COMPLETE_APP_AUDIT.md` §7 and `README.md`.

# EASYCHAT — PHASE 4 FINAL VERIFICATION AUDIT

Read-only audit of Phase 4 implementation claims. No modifications made.

---

## 1. Final Verification Summary

Phase 4 report claims were partially correct but contain significant inaccuracies regarding transaction adoption, chatroom ID consistency, and N+1 elimination. The build and tests pass, but several claims require correction.

### Critical Audit Findings

1. **Transaction adoption is INCOMPLETE** — ChatActivity still uses `SetOptions.merge()` instead of `createChatroomSafely()` transaction
2. **Chatroom ID generation is INCONSISTENT** — FirebaseUtil.getChatroomId() still uses `hashCode()` while ChatroomIdGenerator uses `compareTo()`. Active callers use FirebaseUtil (hashCode), not the canonical implementation.
3. **N+1 elimination is BROKEN** — SearchUserRecyclerAdapter now creates chatrooms via `createChatroomSafely()` which does NOT populate `otherUserName`/`otherUserProfilePic`, so RecentChatRecyclerAdapter ALWAYS falls back to the N+1 fetch path.
4. **All timestamps are client-generated** — Zero use of `FieldValue.serverTimestamp()` anywhere.
5. **quickchat_icon.png blocker is RESOLVED** — File deleted, no references, both debug and release builds pass.
6. **FCMNotificationService is FULLY IMPLEMENTED** — Not empty as previously reported.

---

## 2. Phase 4 Claims — Verified vs Incorrect

| Claim | Result | Evidence |
|-------|--------|----------|
| Transaction-based chatroom creation adopted | 🔴 **INCORRECT** | SearchUserRecyclerAdapter uses transaction, but ChatActivity (lines 93, 140) still uses `chatroomRepository.getChatroomReference(chatroomId).set(chatroomModel, SetOptions.merge())` — not a transaction |
| ChatroomIdGenerator changed from hashCode() to compareTo() | 🟢 **VERIFIED** | ChatroomIdGenerator.java line 11: `userId1.compareTo(userId2) < 0` |
| ChatroomRepository getChatroomId changed to compareTo | 🟢 **VERIFIED** | ChatroomRepository.java line 84: `userId1.compareTo(userId2) < 0` |
| FirebaseUtil.getChatroomId also changed | 🔴 **INCORRECT** | FirebaseUtil.java line 71: `userId1.hashCode() < userId2.hashCode()` — still uses hashCode |
| RecentChatRecyclerAdapter N+1 optimization implemented | 🟡 **PARTIALLY CORRECT** | Code exists (bindWithDenormalizedData / bindWithFetch), but denormalized fields are never populated by SearchUserRecyclerAdapter's new transaction path, so fallback always triggers |
| ChatFragment ViewModel observation fixed | 🟢 **VERIFIED** | `viewModel.getState().observe(getViewLifecycleOwner(), ...)` at ChatFragment.java line 50. All 4 states mapped to UI. |
| 7 new unit tests added | 🟢 **VERIFIED** | ChatroomIdGeneratorTest.java: 7 tests, all pass |
| 8/8 tests passing | 🟢 **VERIFIED** | ChatroomIdGeneratorTest (7) + ExampleUnitTest (1) = 8/8 |
| Lint passing | 🟢 **VERIFIED** | `./gradlew lint` BUILD SUCCESSFUL |
| Release build passing | 🟢 **VERIFIED** | `./gradlew assembleRelease` BUILD SUCCESSFUL |
| quickchat_icon.png release build risk | 🟢 **RESOLVED** | File deleted, no references in codebase, release build passes |
| FCMNotificationService empty | 🔴 **INCORRECT** | FCMNotificationService.java is 126 lines, fully implemented with onMessageReceived, onNewToken, notification channel, deep linking |
| LoginOtpActivity still uses setActivity(this) | 🟢 **VERIFIED** | LoginOtpActivity.java line 90: `.setActivity(this)` still present |
| LoginUsernameActivity error handling added | 🟢 **VERIFIED** | Line 78-79: `AndroidUtil.showToast(LoginUsernameActivity.this, "Failed to set username")` on failure |
| ProfileFragment error handling added | 🟢 **VERIFIED** | Line 161-163: `AndroidUtil.showToast(getContext(), "Failed to load user data")` on failure |
| ChatroomIdGeneratorTest test names | 🟢 **VERIFIED** | All 7 test names match report |

---

## 3. Chatroom Transaction Verification

| Caller | Method | Transaction? | Merge? | Active? |
|--------|--------|-------------|--------|---------|
| SearchUserRecyclerAdapter | `ChatroomRepository.createChatroomSafely()` | YES (runTransaction) | N/A | YES |
| ChatActivity | `chatroomRepository.getChatroomReference(chatroomId).set(chatroomModel, SetOptions.merge())` line 93 | NO | YES (SetOptions.merge) | YES |
| ChatActivity | `chatroomRepository.getChatroomReference(chatroomId).set(chatroomModel, SetOptions.merge())` line 140 | NO | YES (SetOptions.merge) | YES |
| ChatroomRepository | `createOrUpdateChatroom()` — `set(model, SetOptions.merge())` line 71 | NO | YES (SetOptions.merge) | NO callers found (dead code) |

**Verdict: Transaction adoption is PARTIAL, not complete.**

ChatActivity is the primary chatroom creation path for the messaging flow. It still uses non-transactional `set()` with `SetOptions.merge()` at TWO locations (initChatroomModel line 93 and sendMessageToUser line 140). These are the critical paths where race conditions could occur under concurrent message sending.

`SearchUserRecyclerAdapter` correctly uses the transaction method, but `ChatActivity` does not.

**Recommendation**: ChatActivity's `initChatroomModel()` and `sendMessageToUser()` should use `createChatroomSafely()` or equivalent transaction-based method.

---

## 4. Chatroom ID Verification

### Implementation Inventory

| Implementation | Location | Comparison Method | Collision Risk |
|---------------|----------|------------------|---------------|
| ChatroomIdGenerator.getChatroomId() | ChatroomIdGenerator.java:11 | `compareTo()` | None (deterministic lexicographic) |
| ChatroomRepository.getChatroomId() | ChatroomRepository.java:84 | `compareTo()` | None (deterministic lexicographic) |
| FirebaseUtil.getChatroomId() | FirebaseUtil.java:71 | `hashCode()` | Yes (hash collisions possible) |

### Active Callers

| Caller | Which Method | ID Logic |
|--------|-------------|----------|
| ChatActivity.java:57 | `FirebaseUtil.getChatroomId()` | hashCode (risky) |
| SearchUserRecyclerAdapter.java:63 | `FirebaseUtil.getChatroomId()` | hashCode (risky) |
| ChatroomIdGeneratorTest.java | `ChatroomIdGenerator.getChatroomId()` | compareTo (safe, test only) |

**Verdict: INCONSISTENT.**

Three different implementations exist. The two canonical ones (ChatroomIdGenerator, ChatroomRepository.getChatroomId) were fixed to use `compareTo()`, but FirebaseUtil.getChatroomId() still uses `hashCode()`. Since ChatActivity and SearchUserRecyclerAdapter (the actual production callers) use `FirebaseUtil.getChatroomId()`, they still produce IDs via hashCode comparison, which has collision risk.

### hashCode() Remaining Usages

- `FirebaseUtil.java:71` — `userId1.hashCode() < userId2.hashCode()` — active, used by production code

### A+B == B+A Verification

For the `compareTo()` implementations: `A.compareTo(B) < 0` iff `B.compareTo(A) > 0`, so A+B == B+A for any non-null strings. ✓
For the `hashCode()` implementation: `A.hashCode() < B.hashCode()` may not equal `B.hashCode() < A.hashCode()` in edge cases (identical hashcodes for different strings). ✗

---

## 5. Timestamp Verification

| Location | Method | Client/Server | Purpose |
|----------|--------|--------------|---------|
| ChatActivity.java:91 | `Timestamp.now()` | CLIENT | Chatroom init (lastMessageTimestamp) |
| ChatActivity.java:137 | `Timestamp.now()` | CLIENT | Chatroom update on send (lastMessageTimestamp) |
| ChatActivity.java:142 | `Timestamp.now()` | CLIENT | Message creation (timestamp) |
| LoginUsernameActivity.java:67 | `Timestamp.now()` | CLIENT | User document creation (createdAt) |
| ChatroomRepository.java:55 | `Timestamp.now()` | CLIENT | Chatroom creation in transaction (lastMessageTimestamp) |

**All 5 active locations use `Timestamp.now()` — CLIENT-generated timestamps.**

Zero occurrences of `FieldValue.serverTimestamp()` in the entire codebase.

### Implications

- Message ordering relies on client device clock accuracy
- If client clock is skewed, message ordering in chatrooms may be incorrect
- Firestore server timestamps would provide authoritative ordering
- This was NOT changed during Phase 4 and remains as technical debt

---

## 6. N+1 Verification

### RecentChatRecyclerAdapter Analysis

| Path | Reads | Condition |
|------|-------|-----------|
| `bindWithDenormalizedData()` | 0 extra reads | When `otherUserName != null && otherUserProfilePic != null` |
| `bindWithFetch()` | 1 per row | When denormalized fields are null (fallback) |

### Critical Issue: Denormalized Fields Are Never Populated

`SearchUserRecyclerAdapter` was the only caller that previously set `chatroomModel.setOtherUserName()` and `chatroomModel.setOtherUserProfilePic()` (lines 75-76 in pre-Phase 4 code). **These calls were removed** when the adapter was migrated to `ChatroomRepository.createChatroomSafely()`.

The new transaction path in `createChatroomSafely()` creates a minimal ChatroomModel:
```java
model.setChatroomId(chatroomId);
model.setUserIds(userIds);
model.setLastMessage("");
model.setLastMessageSenderId("");
model.setLastMessageTimestamp(Timestamp.now());
```
**Notice: `otherUserName` and `otherUserProfilePic` are NOT set.**

### After Math

- **New chatrooms** → 0 reads saved? NO — denormalized fields are null, fallback triggers → N extra reads per refresh (same as before)
- **Legacy chatrooms** → N extra reads (fallback)
- **Expected**: new chatrooms → 0 extra reads. **Actual**: new chatrooms → N extra reads (fallback always triggers)

### Other Hidden N+1 Reads

`ProfileFragment.loadOtherUserProfile()` at line 196 performs a per-call user fetch. This is not RecyclerView-bound so not N+1, but is a per-interaction fetch.

**Verdict: N+1 optimization is NON-FUNCTIONAL.** The code structure exists but the data that enables it is never written. The transaction migration in SearchUserRecyclerAdapter removed the denormalization logic.

---

## 7. ChatViewModel Verification

| Check | Status | Evidence |
|-------|--------|----------|
| Observer registered | YES | ChatFragment.java:50 `viewModel.getState().observe(getViewLifecycleOwner(), ...)` |
| Correct lifecycle owner | YES | `getViewLifecycleOwner()` — Fragment's own lifecycle |
| LOADING → UI | YES | `showLoading()` — ProgressBar visible, RecyclerView hidden |
| SUCCESS → UI | YES | `hideLoading()` + `hideEmptyState()` — RecyclerView visible |
| EMPTY → UI | YES | `hideLoading()` + `showEmptyState()` — empty text visible |
| ERROR → UI | YES | `hideLoading()` + Toast "Failed to load chats" |
| No Activity in ViewModel | YES | ChatViewModel extends ViewModel, no references |
| No Fragment in ViewModel | YES | ChatViewModel has no Fragment references |
| Lifecycle safe | YES | Observer tied to getViewLifecycleOwner(), auto-unsubscribe |

**Verdict: VERIFIED COMPLETE.** The Phase 4 claim for ChatFragment ViewModel observation is correct. State transitions properly drive UI updates.

---

## 8. Pagination Verification

### MessageRepository Methods

| Method | Query Type | Used? |
|--------|-----------|-------|
| `getMessagesOrderedByTimestamp(chatroomId)` | `orderBy.timestamp.desc.limit(50)` | YES (ChatActivity line 98) |
| `getMessagesBefore(chatroomId, timestamp)` | `orderBy.timestamp.desc.whereLessThan.timestamp.limit(50)` | NO callers found |
| `getMessagesAfter(chatroomId, timestamp)` | `orderBy.timestamp.desc.whereGreaterThan.timestamp.limit(50)` | NO callers found |

### ChatActivity Pagination

ChatActivity uses `getMessagesOrderedByTimestamp(chatroomId)` — a bounded query with `limit(50)`. No scroll listener, no load-more logic, no cursor-based pagination.

**Verdict: Bounded initial query, not pagination.**

The `getMessagesBefore()` and `getMessagesAfter()` methods exist in MessageRepository but are dead code — no callers invoke them. True cursor-based pagination has not been implemented in the UI layer.

---

## 9. FirebaseUtil Status

| Method | Caller(s) | Firebase-specific? | Should remain? | Status |
|--------|-----------|-------------------|----------------|--------|
| `currentUserId()` | ChatActivity, ChatFragment, SplashActivity, LoginOtpActivity, LoginUsernameActivity, RecentChatRecyclerAdapter, SearchUserRecyclerAdapter, FCMNotificationService | YES | YES | Active |
| `currentUserDetails()` | LoginUsernameActivity, ProfileFragment, FCMNotificationService | YES | YES | Active |
| `getChatroomReference()` | ChatroomRepository (internal) | YES | As utility | Active |
| `getChatroomMessageReference()` | None directly | YES | YES | Active (used via ChatroomRepository) |
| `getChatroomId()` | ChatActivity, SearchUserRecyclerAdapter | YES | YES (but hashCode issue) | Active, risky |
| `allChatroomCollectionReference()` | None | YES | Maybe | Dead in callers |
| `getOtherUserFromChatroom()` | RecentChatRecyclerAdapter (fallback) | YES | YES | Active (fallback only) |
| `timestampToString()` | RecentChatRecyclerAdapter | YES | YES | Active |
| `logout()` | ProfileFragment | YES | YES | Active |
| `allUserCollectionReference()` | ProfileFragment, RecentChatRecyclerAdapter (fallback) | YES | YES | Active |
| `getCurrentUserProfilePicRef()` | None | YES | Maybe | Dead code in FirebaseUtil |
| `getOtherUserProfilePicRef()` | None | YES | Maybe | Dead code in FirebaseUtil |
| `uploadProfilePicture()` | None | YES | Maybe | Dead code in FirebaseUtil |
| `updateProfilePictureInFirestore()` | None | YES | Maybe | Dead code in FirebaseUtil |
| `sendNotification()` | None | YES | NO | Not present (was empty in Phase 1) |

**Assessment**: FirebaseUtil remains a God class (14+ methods). 4 methods are dead code within FirebaseUtil (no callers). 6 methods are still Firebase-specific and legitimately belong here. The class has not been split.

---

## 10. FCMNotificationService Verification

| Check | Result | Evidence |
|-------|--------|----------|
| Is class empty? | NO | 126 lines of implementation |
| Extends FirebaseMessagingService? | YES | Line 18 |
| Declared in manifest? | YES | AndroidManifest.xml lines 56-62 |
| Requires foreground service declaration? | NO | FCM messaging service is a normal service, not foreground service |
| Creates/displays notifications? | YES | `sendNotification()` lines 81-116 |
| Updates FCM token? | YES | `updateTokenInFirestore()` lines 118-125 |
| Handles notification payloads? | YES | `onMessageReceived()` lines 31-58 |
| Handles data payloads? | YES | `onMessageReceived()` lines 43-51 (extracts from data bundle) |
| Deep linking? | YES | Intent with userId extra to SplashActivity (line 90-93) |
| Notification channel? | YES | `createNotificationChannel()` lines 66-79 |
| Uses quickchat_icon? | NO | Uses `android.R.drawable.ic_dialog_info` (line 104) |
| Manifest notification icon metadata | `@drawable/notification_icon` | AndroidManifest.xml line 22 |

**Verdict: FULLY IMPLEMENTED.** The Phase 4 report's claim that FCMNotificationService is empty is incorrect. It was implemented (likely during Phase 1 or later). The service is properly declared, has all required callbacks, creates notification channel, displays notifications, updates tokens, and handles deep linking. No foreground service declaration needed.

**Regression check vs Phase 1**: Phase 1 report noted FCMNotificationService was empty with `onMessageReceived()` stub. Current state has full implementation. This is an IMPROVEMENT, not a regression.

---

## 11. quickchat_icon.png / Release Build Verification

### File Status

| Check | Result |
|-------|--------|
| `quickchat_icon.png` exists? | **DELETED** (verified: `test -f` returns DELETED) |
| Valid? | N/A — file does not exist |
| Referenced anywhere? | NO (grep found zero references in entire project) |
| Manifest references? | NO — manifest uses `@mipmap/ic_launcher` and `@drawable/notification_icon` |
| Was it deleted previously? | YES — Phase 1 report documented deletion (Phase 1 FID-12) |

### Build Results

| Build | Result | Time |
|-------|--------|------|
| `./gradlew clean assembleDebug` | **BUILD SUCCESSFUL** | 11s |
| `./gradlew clean assembleRelease` | **BUILD SUCCESSFUL** | 1m 1s |
| `./gradlew lint` | **BUILD SUCCESSFUL** | (from earlier run) |

**Verdict: The previously reported `quickchat_icon.png` AAPT2 blocker is RESOLVED.** The file was deleted during Phase 1, no code references it, and both debug and release builds pass cleanly.

---

## 12. Test Verification

### Test Results

```
BUILD SUCCESSFUL in 24s
45 actionable tasks: 45 executed
```

| Test Class | Tests | Pass | Fail | Errors | Coverage |
|-----------|-------|------|------|--------|----------|
| ChatroomIdGeneratorTest | 7 | 7 | 0 | 0 | ChatroomIdGenerator: 100% |
| ExampleUnitTest | 1 | 1 | 0 | 0 | Baseline |
| **Total** | **8** | **8** | **0** | **0** | **100% for tested code** |

### What Is Tested

- Chatroom ID generation: consistency, format, null safety, determinism, collision edge case
- Basic arithmetic (ExampleUnitTest — boilerplate)

### What Is NOT Tested

| Area | Tests |
|------|-------|
| ChatViewModel | 0 |
| ChatroomRepository | 0 |
| MessageRepository | 0 |
| AuthRepository | 0 |
| LoginOtpViewModel | 0 |
| RecentChatRecyclerAdapter | 0 |
| SearchUserRecyclerAdapter | 0 |
| ChatActivity | 0 |
| LoginUsernameActivity | 0 |
| ProfileFragment | 0 |
| FCMNotificationService | 0 |
| LoginOtpActivity | 0 |
| Firestore rules | 0 |

**Verdict: 8 tests total. Coverage is extremely narrow — only ChatroomIdGenerator is tested.** No ViewModel, repository, or adapter tests exist. No emulator or instrumentation tests were run (no connected device).

---

## 13. Firestore Rules Verification

### File: `app/firestore.rules`

Status: **EXISTS** — static review only.

### Emulator Test Configuration

| Check | Result |
|-------|--------|
| `firebase.json` exists | NO |
| Firestore emulator config | NO |
| Rules test setup | NO |
| Integration test configuration | NO |
| Emulator test commands in docs | NO |

### Rules Review (Static)

```
/users/{userId}: read/write with auth + self-match ✓
/chatrooms/{chatroomId}: read with auth + member match ✓
/chatrooms/{chatroomId}/write: auth + 2 users + all present ✓
/chats/{messageId}: read with auth + member match ✓
/chats/{messageId}/create: auth + senderId match + timestamp not null ✓
/chats/{messageId}: update/delete: denied (false) ✓
```

**Verdict: Static review only. Emulator tests not configured.**

---

## 14. Regression Verification

### Authentication

| Feature | Status | Evidence |
|---------|--------|----------|
| Phone OTP | ✅ | LoginOtpActivity.sendOtp() with PhoneAuthOptions |
| OTP resend | ✅ | resendOtpTextView click handler (line 75) |
| SMS auto-verification | ✅ | `.setActivity(this)` (line 90) triggers auto-verification |
| Rotation handling | ✅ | ViewModel survives rotation; verification code preserved |
| Username registration | ✅ | LoginUsernameActivity.setUsername() |
| Logout | ✅ | ProfileFragment logoutBtn click handler (line 62) |

### Users

| Feature | Status | Evidence |
|---------|--------|----------|
| Search | ✅ | SearchUserActivity + SearchUserRecyclerAdapter |
| Profile | ✅ | ProfileFragment with getUserData() |
| Profile picture | ✅ | ProfileFragment uploadProfilePicToFirebase() |

### Messaging

| Feature | Status | Evidence | Caveat |
|---------|--------|----------|--------|
| Chatroom creation | ✅/⚠️ | SearchUserRecyclerAdapter uses transaction, ChatActivity uses merge | ChatActivity not transactional |
| Recent chats | ✅ | ChatFragment + RecentChatRecyclerAdapter | N+1 fallback always triggers |
| Send message | ✅ | ChatActivity.sendMessageToUser() | Client timestamp |
| Receive message | ✅ | FirestoreRecyclerAdapter in ChatRecyclerAdapter | — |
| Message validation | ✅ | Empty check, length check (10000), null checks | — |
| Chatroom transaction | ✅/⚠️ | Used in SearchUserRecyclerAdapter | Not in ChatActivity |

### Notifications

| Feature | Status | Evidence |
|---------|--------|----------|
| FCM token registration | ✅ | FCMNotificationService.onNewToken() updates Firestore |
| Notification receiving | ✅ | FCMNotificationService.onMessageReceived() |
| Notification deep linking | ✅ | Intent with userId to SplashActivity |

### Security

| Feature | Status | Evidence |
|---------|--------|----------|
| Firestore rules | ✅ | app/firestore.rules exists |
| Phone privacy fix | ✅ | Number stored in username field initially (LoginUsernameActivity) |
| ProGuard/R8 | ✅ | app/proguard-rules.pro exists and was modified in Phase 2 |

---

## 15. Build Verification

| Check | Result | Notes |
| ----- | ------ | ----- |
| Clean Debug | PASS | `./gradlew clean assembleDebug` — BUILD SUCCESSFUL in 11s |
| Clean Release | PASS | `./gradlew clean assembleRelease` — BUILD SUCCESSFUL in 1m 1s |
| Unit Tests | PASS | 8/8 (7 ChatroomIdGenerator + 1 ExampleUnitTest) |
| Lint | PASS | `./gradlew lint` — BUILD SUCCESSFUL, 0 errors |
| Emulator Tests | N/A | No device/emulator available |
| Device Tests | N/A | No physical device connected |

---

## 16. Remaining Issues

### 🔴 Critical

1. **ChatActivity chatroom creation not transactional** — Lines 93 and 140 use `SetOptions.merge()` instead of `createChatroomSafely()`. Race condition risk under concurrent message sending.

2. **FirebaseUtil.getChatroomId() still uses hashCode()** — Line 71 of FirebaseUtil.java. Active callers (ChatActivity, SearchUserRecyclerAdapter) use this method, producing potentially colliding chatroom IDs.

3. **N+1 elimination is non-functional** — SearchUserRecyclerAdapter's migration to `createChatroomSafely()` removed the code that populated `otherUserName`/`otherUserProfilePic`. RecentChatRecyclerAdapter's denormalization path (bindWithDenormalizedData) is dead code — always falls back to bindWithFetch (N+1).

### 🟠 High

4. **All timestamps are client-generated** — 5 locations use `Timestamp.now()` (client clock). Zero use of `FieldValue.serverTimestamp()`. Message ordering depends on device clock accuracy.

5. **FirebaseUtil is a God class** — 14+ methods, 4 dead code methods (getCurrentUserProfilePicRef, getOtherUserProfilePicRef, uploadProfilePicture, updateProfilePictureInFirestore with no callers), no split planned.

### 🟡 Medium

6. **Pagination is incomplete** — MessageRepository has `getMessagesBefore()`/`getMessagesAfter()` (dead code), but ChatActivity uses only `limit(50)` with no load-more mechanism.

7. **Firestore rules not emulator-tested** — No firebase.json, no emulator configuration, no integration test setup.

8. **Test coverage is 8 tests** — Only ChatroomIdGenerator tested. No ViewModel, repository, activity, or adapter tests.

9. **LoginOtpActivity.sendOtp() still uses `PhoneAuthOptions.setActivity(this)`** — Phase 4 report noted this as deferred. Works but ViewModel migration incomplete for OTP sending.

### 🔵 Low

10. **ChatroomRepository.createOrUpdateChatroom() uses SetOptions.merge()** — Not a transaction (line 71), but no callers found. Dead code that could be transaction-based.

11. **No coverage for rotation+network loss scenarios** — No tests for edge cases like orientation change during OTP verification or message sending.

---

## 17. Corrected Historical Score

Using previously established arithmetic (out of 20 per phase):

| Phase | Score | Rating |
|-------|-------|--------|
| Initial audit | 63 / 20 = 3.15/10 | — |
| Phase 1 | 82 / 20 = 4.10/10 | — |
| Phase 2 | 95 / 20 = 4.75/10 | — |
| Phase 3 | 108 / 20 = 5.40/10 | — |
| Phase 4 | **Phase 4 score not recalculated during this verification.** | — |

The Phase 4 report claimed a scorecard of 108/20 (5.40/10) based on 18 categories including transaction adoption, ViewModel observation, N+1 elimination, error handling, and tests. However, this audit found that 3 of those claimed improvements are incorrect or non-functional (transaction completeness, N+1 functionality, FirebaseUtil consistency). An honest recalculation is not possible without a pre-defined category weighting system.

---

## 18. Phase 5 Starting Point

Listed in priority order. Do NOT auto-implement.

### 🔴 Critical (Must Address)

1. **Migrate ChatActivity chatroom creation to transactions** — Replace `SetOptions.merge()` in `initChatroomModel()` and `sendMessageToUser()` with `ChatroomRepository.createChatroomSafely()` or equivalent transactional method
2. **Unify chatroom ID generation** — Either migrate FirebaseUtil.getChatroomId() to use `compareTo()` or migrate all callers to ChatroomIdGenerator/ChatroomRepository.getChatroomId()
3. **Fix N+1 by populating denormalized fields** — Either restore `otherUserName`/`otherUserProfilePic` population in chatroom creation, or add a post-creation update step to backfill these fields

### 🟠 High

4. **Evaluate server timestamps** — Migrate message and chatroom timestamps to `FieldValue.serverTimestamp()` for authoritative ordering; handle client-side null/pending timestamp display
5. **Begin FirebaseUtil decomposition** — Identify which methods belong in ChatroomRepository, UserRepository, and NotificationHelper; migrate callers

### 🟡 Medium

6. **Implement cursor-based pagination in ChatActivity** — Wire `getMessagesBefore()`/`getMessagesAfter()` to scroll listener with load-more trigger
7. **Configure Firestore emulator testing** — Add firebase.json, emulator config, and integration test suite
8. **Expand test coverage** — Add ViewModel tests, repository tests, and adapter tests beyond ChatroomIdGenerator

### 🔵 Low

9. **Complete LoginOtpActivity ViewModel migration** — Move `PhoneAuthOptions` construction into ViewModel (deferred in Phase 4)
10. **Clean up FirebaseUtil dead code** — Remove or relocate 4 methods with no callers (getCurrentUserProfilePicRef, getOtherUserProfilePicRef, uploadProfilePicture, updateProfilePictureInFirestore)
