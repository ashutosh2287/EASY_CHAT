# EasyChat UI/UX Modernization Plan

Goal: complete UI/UX modernization + additive chat features. The existing chat functionality is the **protected baseline** — new features must be additive and must not rewrite the existing architecture. Java 11, View system (no Compose), Material3 DayNight, minSdk 26, target 35. **No new dependencies. No commit/push. No Firebase Auth config changes. No automatic Firestore rules deploy.**

## Non-negotiable constraints (from approval)

1. `ChatroomRepository.updateChatroomAfterMessage` and the message-send transaction stay **completely untouched** — no modifications for typing, read receipts, presence, reactions, unread, or UI.
2. Typing and read-receipt writes are **field-path updates only** (`update("typing.<userId>", …)`), never a full chatroom document replace.
3. Typing is **debounced** and write-minimal: one write when typing starts, one delete when the debounce elapses (e.g. 1500–2000 ms stop-trigger). No per-keystroke writes.
4. Presence is **lifecycle-only**: `online=true` on foreground, `online=false`+`lastSeen` on background. **No continuous heartbeat.** Client treats `lastSeen` older than a conservative threshold (e.g. 5 min) as offline.
5. Unread counts are the **riskiest** feature: never touch the lastMessage/send transaction. If implemented, use `FieldValue.increment` field-path updates and test concurrent-message scenarios. Implement last, behind everything else; defer if concurrency tests fail.
6. **Soft-delete only**: `message.deleted = true` → UI renders "This message was deleted". Hard delete is deferred (keep `allow delete: if false`).
7. Reaction writes update **only** the `reactions` field; all other message fields and security restrictions preserved.
8. Reply metadata is additive (`replyToMessageId`, `replyPreview`); messages without them render exactly as today.
9. Image messages reuse the **existing** Firebase Storage + Glide infrastructure. No other image library.
10. Before each phase: inspect existing implementation → smallest safe change → build → tests → verify existing chat behavior.
11. After Phase 0, explicitly report: `forceRecaptchaFlowForTesting` search result, `setAppVerificationDisabledForTesting` search result, manifest `exported` values, build result, test result.
12. Firestore **emulator** security tests must pass **before** the rules changes are considered complete.
13. Do **not** deploy Firestore rules automatically — the user deploys manually via Firebase Console after review.
14. Do **not** commit or push.
15. Do **not** change Firebase Auth configuration as part of this work.

## Verified context

- **Protected:** Firestore message flow, `ChatroomIdGenerator`, chatroom creation, send/receive, pagination (`MessageRepository` PAGE_SIZE=50, DESC + `startAfter` cursor), timestamp handling, duplicate-send guard (`isSendingMessage`), `usernameLower` search, auth, navigation, repositories/models.
- **Pending hazard (OTP debug session):** `LoginOtpActivity.java:171` has temporary `forceRecaptchaFlowForTesting(true)`; `AndroidManifest.xml` has temporary `exported="true"` on `LoginOtpActivity` and `LoginPhoneNumberActivity`. Revert in Phase 0.
- **Reusable infra:** Glide 4.16.0 (all image loading), Storage upload pattern (`ProfileFragment.uploadProfilePicToFirebase`), picker pattern (`ACTION_PICK` + `ActivityResultLauncher`), full-screen viewer pattern (`ProfilePicViewActivity`), `FirebaseUtil.timestampToString`, `AndroidUtil`.
- **Firestore rules (`app/firestore.rules`):** users — read=authed, write=owner; chatrooms — read/update=participant with userIds integrity checks; `chats/{messageId}` — create checks senderId+timestamp only (additive fields pass), **`allow update, delete: if false` (line 30)**. No `storage.rules` (default auth-required Storage rules suffice).
- **Tests:** 9 unit-test files exist (`app/src/test/java/...`); no security-rule tests exist yet.

## Phase 0 — Cleanup (blocking prerequisite)

1. Remove `mAuth.getFirebaseAuthSettings().forceRecaptchaFlowForTesting(true);` from `LoginOtpActivity.sendOtp()`.
2. Revert `LoginOtpActivity` and `LoginPhoneNumberActivity` to `exported="false"` in `AndroidManifest.xml`.
3. Grep-verify: no `forceRecaptchaFlowForTesting`, no `setAppVerificationDisabledForTesting` anywhere.
4. `./gradlew assembleDebug` + `./gradlew testDebugUnitTest` — existing 9 test files must pass.
5. **Report explicitly** (constraint 11): both grep results, manifest `exported` values, build result, test result.

## Phase 1 — Design system (UI-only, no behavior change)

- `colors.xml`: full M3 tonal palette (primary/secondary/surface/background/error) + `values-night` dark variants; keep brand olive `#998E55` as seed.
- `themes.xml`: add `colorSurface`, `colorBackground`, `colorError`, shape and `textAppearance` tokens; keep `Theme.Material3.DayNight.NoActionBar` parent.
- New `dimens.xml` spacing scale; bubble drawables (sender/receiver, day/night aware); ripple selectors.
- `AndroidManifest.xml`: add `android:windowSoftInputMode="adjustResize"` to `ChatActivity`.
- Build + unit tests + manual chat smoke.

## Phase 2 — Screen modernization (UI-only)

- Splash: fade/scale logo reveal.
- Login screens (phone/OTP/username/profilePic): `TextInputLayout`/`TextInputEditText`, M3 cards, window transitions.
- `MainActivity`: `MaterialToolbar`, polished bottom nav, animated search icon.
- `ChatFragment`: skeleton loading (alpha animation, no new dep), styled empty state.
- `SearchUserActivity`: animated enter transition, rounded search bar, empty/error states.
- `ProfileFragment`: M3 cards + **theme toggle** (light/dark/system via `AppCompatDelegate.setDefaultNightMode` + SharedPreferences).
- `recent_chat_recycler_row.xml`: avatar with online dot, unread badge, formatted timestamp, "You:" prefix, `maxLines`/ellipsize.
- Build + unit tests + manual smoke.

## Phase 3 — Chat screen modernization (UI + additive adapter changes)

- Modern bubble layouts, per-message timestamp, date separators (additive in `ChatRecyclerAdapter`; old messages render normally).
- Message appear animation (`ItemAnimator`/`LayoutAnimation`), send-button press feedback, scroll-to-latest FAB.
- Long-press action mode: **Copy** (ClipboardManager, no backend), **Reply**, **React**, **Delete** (soft).
- Keep `applyInitialMessages` list-rebuild behavior; use `notifyItemRangeInserted` for additions, avoid `notifyDataSetChanged` on hot paths.
- Build + unit tests + manual smoke.

## Phase 4 — Additive chat features (all writes are field-path `update()` calls on distinct fields; send transaction untouched)

- **Typing indicator** — `chatroom.typing: {userId: serverTimestamp}`. Write once on typing-start (after first keystroke following idle), `FieldValue.delete()` after debounce elapses. Debounced per constraint 3. *No rule change.*
- **Read receipts** — `chatroom.readTimestamps: {userId: Timestamp}` field-path update on chat open and when new messages arrive while viewing; bubble shows sent/delivered/read computed client-side from the other user's timestamp. Messages stay immutable. *No rule change.*
- **Reactions** — `message.reactions: Map<userId, emoji>`; long-press → emoji bottom sheet → field-restricted update. **RULE EDIT 1** (see Phase 6).
- **Soft-delete** — `message.deleted: true` tombstone → "This message was deleted"; hard delete **deferred**. **RULE EDIT 2** (see Phase 6).
- **Reply** — `replyToMessageId` + `replyPreview` set at message create (existing create rule only checks senderId+timestamp, so additive fields pass); quote block renders above bubble; messages without reply fields render as today.
- **Image messages** — `message.type: "image"`, `message.mediaUrl`; picker → Storage upload to `messageImages/{chatroomId}/{messageId}` (reuse `ProfileFragment` pattern) → send with progress UI; full-screen viewer (reuse `ProfilePicViewActivity` + Glide); placeholder/error/retry states.
- **Unread counts (optional, last, riskiest)** — only if Phases 1–4 are green: `chatroom.unreadCounts: {userId: int}` via `FieldValue.increment` field-path update by the **receiver** client when a new inbound message arrives while not viewing that chat; cleared on chat open. Test concurrent-message and multi-device scenarios; **defer if any concurrency failure**.

## Phase 5 — Presence (lifecycle-only, additive)

- `UserModel.online: Boolean` + `lastSeen: Timestamp`; owner-writable under existing users rule.
- Set in `onStart`/`onStop` (or `onResume`/`onPause`) — no heartbeat. Client-side staleness threshold (~5 min) marks stale sessions offline.
- Online dot in chat list + chat toolbar; "last seen …" text.

## Phase 6 — Rules + emulator security tests (constraint 12, 13)

- Edit `app/firestore.rules` locally — replace `allow update, delete: if false` on `chats/{messageId}` with:
  - `allow update`: participant (existing userIds integrity checks preserved) **and** `request.resource.data.diff(resource.data).affectedKeys().hasOnly(['reactions'])`, **or** sender-only **and** `affectedKeys().hasOnly(['deleted'])`.
  - `allow delete` remains `if false` (hard delete deferred).
  - Do **not** weaken any existing participant/authentication restriction; do not touch unrelated rules.
- Firestore **emulator** security tests (Firebase Test Kit / emulator) — all must pass before rules are "complete":
  1. Participant updates `reactions` only → allow
  2. Participant updates message text or any other field → deny
  3. Non-participant any write → deny
  4. Sender sets `deleted=true` → allow
  5. Non-sender sets `deleted` → deny
  6. Hard delete → deny
  7. Participant field-path updates `typing.<userId>` / `readTimestamps.<userId>` on chatroom → allow
  8. Existing `updateChatroomAfterMessage` transaction by participant → still allow (regression)
- Rules are **not** deployed automatically — user reviews and deploys via Firebase Console manually.
- Re-run all existing unit tests — must pass unchanged.

## Validation (after every phase — constraint 10)

- Inspect → smallest safe change → `./gradlew assembleDebug` → `./gradlew testDebugUnitTest` → manual smoke: auth flow → chat list → open chat → send/receive → pagination → search → profile update → theme toggle.
- Final report: files changed, features added, animations, build/test results, new Firebase requirements, limitations, deferred items.

## Out of scope (explicit)

- **Voice messages** — deferred (recorder/playback lifecycle, permissions, media session = high risk; spec allowed only if clean).
- **Hard message delete** — deferred (constraint 6); soft-delete covers the feature.
- Groups, calls, E2EE, Compose migration, Cloud Functions, new dependencies, Storage rules changes, Firebase Auth config changes.

## Risks

- `chatroom.typing` writes could collide with `lastMessage` transactions → field-path `update()` on the typing field only; loss is cosmetic (ephemeral data).
- Field-restricted rule edits are the only security-surface change; emulator tests gate completion.
- Unread counts via client-side increment can double-count across devices/offline replays → implemented last, behind concurrency tests, deferred on failure.
- Presence without `onDisconnect` can show stale-online → lifecycle writes + staleness threshold only.
