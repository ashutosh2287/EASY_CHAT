# U0 Stage 1 — Performance Baseline Audit Report

**Date:** 2026-12-04
**Scope:** Read-only audit, no code changes
**Device target:** Realme RMX3392 Android 14 (A655YHGIGABE65XK)

---

## a) Cold Start — everything before first frame

**`EasyChatApplication.onCreate()`** (`EasyChatApplication.java:14`):
1. `FirebaseApp.initializeApp(this)` — Firebase SDK cold init
2. `AppCheckInitializer.install()` — **class does not exist** in source tree; wrapped in try/catch so it logs a warning and continues (debug provider missing; release uses Play Integrity per comment)
3. `AppLockGuard.install(this)` — registers `Application.ActivityLifecycleCallbacks`; main-thread `Handler` created; no disk/network

**`SplashActivity.onCreate()`** (`SplashActivity.java:25`):
- `AuthRepository.isLoggedIn()` → `FirebaseAuth.getCurrentUser()` — **local only, no Firestore read**
- `OnboardingPrefs.isDone()` → `SharedPreferences.getBoolean()` — **disk read on main thread** (prefs file `easychat_prefs`)
- Deep-link branches: may call `userRepository.getUserReference(userId).get()` — **1 Firestore read** on main thread path if a `userId` extra is present
- `startDefaultFlow()` → starts `LoginPhoneNumberActivity`, `OnboardingActivity`, or `MainActivity` — no reads before transition

**Deferrable:** `AppCheckInitializer` (non-fatal, already try/catch), `OnboardingPrefs.isDone()` (could move off main thread), `AppLockGuard` lifecycle registration (purely main-thread bookkeeping, negligible cost).

**No `StrictMode` configured anywhere** — disk/network violations on main thread are not detected in debug builds.

---

## b) Firestore listeners (`addSnapshotListener`)

| # | File:line | Screen | Query | Limit | Attached | Detached | Flag |
|---|-----------|--------|-------|-------|----------|----------|------|
| 1 | `ChatFragment.java:289` | Chats | `chatrooms whereArrayContains userIds orderBy lastMessageTimestamp desc` | **none** | `startChatListeners()` | `onStop()` / `onDestroyView()` | **UNBOUNDED** — reads every chatroom doc |
| 2 | `ChatFragment.java:311` | Chats | `groups whereArrayContains members` | **none** | `startChatListeners()` | `onStop()` / `onDestroyView()` | **UNBOUNDED** — reads every group doc, no orderBy |
| 3 | `ChatFragment.java:283` (via `ChatNotificationPrefs`) | Chats | `users/{uid}/chatPrefs` (collection query) | **none** | `startObserving()` | `onStop()` / `onDestroyView()` | **UNBOUNDED** — reads every chatPref doc |
| 4 | `BlockedUsersRepository.java:49` | Chats | `users/{me}/blocked` (subcollection) | **none** | `start()` | `onStop()` | Unbounded but typically tiny |
| 5 | `ChatActivity.java:981` | Chat | `chatrooms/{id}/chats orderBy timestamp desc` | **50** (`PAGE_SIZE`) | `observeMessages()` | `onStop()` | Bounded ✅ |
| 6 | `ChatActivity.java:499` | Chat | `chatrooms/{chatroomId}` (doc) | n/a | `observeGroupDetails()` | `onStop()` / `onDestroy()` | Single doc ✅ |
| 7 | `ChatActivity.java:861` | Chat | `chatrooms/{chatroomId}` (doc, typing+clearedAt) | n/a | `startTypingObserver()` | `stopTypingObserver()` | Single doc ✅ |
| 8 | `ChatActivity.java:855` | Chat | `users/{uid}/typing/{chatId}` (doc) | n/a | `observeOtherTyping()` | `stopTypingObserver()` | Single doc ✅ |
| 9 | `GroupInfoActivity.java:191` | GroupInfo | `groups/{groupId}` (doc) | n/a | `observeGroup()` | `onDestroy()` | Single doc ✅ |

**Flags:** Listeners #1–3 have **no limit** and read entire collections on every change. Listener #3 (`chatPrefs`) is a static singleton — if `observedUid` changes it stops/restarts, but `ChatFragment` calls `startObserving()` in `onViewCreated` (line 283) and again in `onResume` (line 945), which is a no-op if same UID.

---

## c) RecyclerView adapters

| Adapter | File:line | ListAdapter? | DiffUtil? | setHasStableIds? | notifyDataSetChanged? | Payloads? |
|---------|-----------|-------------|-----------|------------------|----------------------|-----------|
| `RecentChatsAdapter` | `adapter/RecentChatsAdapter.java:43` | ✅ | ✅ | ✅ (line 77) | No | No — full `submitList` |
| `StatusAdapter` | `adapter/StatusAdapter.java:26` | ✅ | ✅ | ✅ (line 79) | No | No — full `submitList` |
| `SearchUserRecyclerAdapter` | `adapter/SearchUserRecyclerAdapter.java:41` | ✅ | ✅ | ✅ (line 67) | No | No — full `submitList` |
| `ChatRecyclerAdapter` | `adapter/ChatRecyclerAdapter.java:61` | ✅ | ✅ | ✅ (line 191) | No | No — full `submitList` |
| `CommonGroupsAdapter` | `adapter/CommonGroupsAdapter.java:19` | ❌ | ❌ | Unknown | ✅ (line 37) | N/A |
| `GroupMembersAdapter` | `adapter/GroupMembersAdapter.java:25` | ❌ | ❌ | Unknown | ✅ (lines 79, 84) | N/A |
| `ChatSearchAdapter` | `adapter/ChatSearchAdapter.java:17` | ❌ | ❌ | Unknown | ✅ (line 47) | N/A |
| `OnboardingActivity.PageAdapter` | `OnboardingActivity.java:97` | ❌ | ❌ | Unknown | Not found | N/A |

**Flags:** 3 adapters (`CommonGroupsAdapter`, `GroupMembersAdapter`, `ChatSearchAdapter`) still use plain `RecyclerView.Adapter` + `notifyDataSetChanged()`, causing full-list rebinds on any change. `ChatRecyclerAdapter` does not call `setItemViewCacheSize(10)` or share a `RecycledViewPool` across bubble types.

---

## d) Glide calls

| Call site | File:line | override()? | circleCrop/crop? | placeholder? | diskCacheStrategy? | Flag |
|-----------|-----------|-------------|------------------|--------------|-------------------|------|
| Avatar chip | `AvatarView.java:157` | ✅ | ✅ | fallback drawable | Not set | OK |
| Avatar image | `AvatarView.java:216` | ✅ | ✅ | initials (memory) | Not set | OK |
| Chat image (thumb) | `ChatRecyclerAdapter.java:769` | ❌ | ❌ | `ic_image_placeholder` on error only | Not set | **No size bound on thumb load** |
| Chat image (pending) | `ChatRecyclerAdapter.java:759` | ❌ | `imageCorners` transform | None | Not set | Local URI, no override |
| Status viewer thumb | `StatusViewerActivity.java:358` | ❌ | ❌ | None | Not set | **Full-size load, no cache policy** |
| Status viewer full | `StatusViewerActivity.java:378` | ❌ | ❌ | None | Not set | **Full-size load, no `diskCacheStrategy(NONE)` for viewer** |
| Image viewer | `ImageViewerActivity.java:86` | ❌ | ❌ | `ic_image_placeholder` error | Not set | Loads full image; `prepareImage()` reads full `byte[]` into memory |
| Profile pic view | `ProfilePicViewActivity.java:43` | ❌ | ❌ | `default_profile_pic` | Not set | No override |
| AvatarResolver | `AvatarResolver.java:89` | ❌ | ❌ | placeholderRes | Not set | **No size bound on avatar load** |
| Group photo | `GroupPhotoResolver.java:64` | ❌ | ❌ | `ic_group` | Not set | No size bound |

**Flags:** Avatar resolver and group photo resolver load full-size images with no `override()` — avatars are small UI elements. Status viewer loads full image with no `diskCacheStrategy(NONE)` — pollutes memory cache with one-shot large bitmaps.

---

## e) Main-thread work

| Work | File:line | Thread | Flag |
|------|-----------|--------|------|
| Link preview fetch | `ChatActivity.java:2029` | `linkExecutor` (background) ✅ | OK — off main thread |
| Image compression (chat) | `ChatActivity.java:2612` | `imageExecutor` (background) ✅ | OK |
| Image compression (group photo) | `GroupInfoActivity.java:252` | `imageExecutor` (background) ✅ | OK |
| Image compression (new group) | `NewGroupActivity.java:352` | `imageExecutor` (background) ✅ | OK |
| Status compression | `StatusComposerActivity.java:193` | `compressor` (background) ✅ | OK |
| Chat list merge + filter | `ChatFragment.java:371` | `chatListExecutor` (background) ✅ | OK |
| SharedPreferences read (cold start) | `SplashActivity.java:118` | **Main thread** | Disk read before first frame |
| SharedPreferences read (mute check) | `ChatNotificationPrefs.java:186` | Main thread | Disk read, cached after first |
| JSON/link-preview parse | `LinkPreviewFetcher.parse()` | `linkExecutor` ✅ | OK |
| `StrictMode` | None found | N/A | **Not configured** — violations invisible in debug |

---

## f) Layouts

| Layout | File | Max depth | Nested weights? | Constraint vs Linear? | Flag |
|--------|------|-----------|-----------------|----------------------|------|
| Chat message row | `chat_message_recycler_row.xml` | ~5 | ❌ (except voice cards) | LinearLayout vertical inside horizontal | Both left+right bubbles always in hierarchy (one `gone`) — gone views skip measure, acceptable |
| Recent chat row | `recent_chat_recycler_row.xml` | 5 | ✅ `layout_weight="1"` (line 31) | LinearLayout + RelativeLayout nested | **Nested weight triggers expensive multi-pass measure** |
| Chat fragment | `fragment_chat.xml` | ~4 | ❌ | CoordinatorLayout → AppBarLayout → LinearLayout | HorizontalScrollView + ChipGroup chain |
| Status tray item | `status_tray_item.xml` | — | — | — | Uses `StatusRingView` custom View |

**Flags:** `recent_chat_recycler_row.xml` uses `layout_weight` inside a nested LinearLayout — each chat row re-measures on every bind. `chat_message_recycler_row.xml` depth is ~5 (under the 6 threshold) but has deep nesting for reply/link/voice sub-cards.

---

## g) Firestore read cost per screen open

### Open app (cold start → SplashActivity)
- **0 reads** — `FirebaseAuth.getCurrentUser()` is local, `OnboardingPrefs.isDone()` is SharedPreferences

### Open app → Chats screen (MainActivity → ChatFragment)
- `chatrooms` query: **N reads** (unbounded, one per chatroom doc)
- `groups` query: **M reads** (unbounded, one per group doc)
- `chatPrefs` query: **P reads** (unbounded, one per chatPref doc)
- `blocked` subcollection: **B reads**
- Status `chatContacts()`: **N reads** (re-queries chatrooms — redundant with listener #1)
- Status `activeStatuses` per owner: **≤10 × O reads** (O = contact owners with chatrooms)
- Status `getView` per peer: **O reads** (one per peer with an active status)
- User profile doc: **1 read**
- **Total: ~2N + M + P + B + 11O + 1 reads** (unbounded in N, M, P)

### Open chat (ChatActivity)
- `users/{uid}`: **1 read**
- Privacy settings doc: **1 read**
- `chatrooms/{id}` or group doc: **1 read**
- Messages page 1: **up to 50 reads** (`PAGE_SIZE`)
- Typing/chatroom doc listener: **1 initial read**
- Group members: **N user lookups** (in `observeGroupDetails` callback, one `users/{memberId}.get()` per member)
- **Total: ~3 + 50 + N reads** (bounded except group member lookups)

### Open status tray (already included in Chats screen above)
- Included in Chats screen cost; `loadStatuses()` adds the `activeStatuses` + `getView` reads

### Missing indexes
- `firestore.indexes.json` has composite index for chatrooms `(userIds CONTAINS, lastMessageTimestamp DESC)` ✅
- No composite index for `groups (members CONTAINS)` — query has no `orderBy` so auto-index works, but scanning all groups is the cost driver
- No index needed for `statuses/{ownerId}/items` query (`expiresAt > now` is single-field inequality — auto-indexed)

---

## Key findings summary

1. **Unbounded collection queries** (ChatFragment listeners #1–3): chatrooms, groups, chatPrefs all read without `limit()`. These are the largest read-cost drivers.
2. **3 adapters not migrated to ListAdapter**: `CommonGroupsAdapter`, `GroupMembersAdapter`, `ChatSearchAdapter` use `notifyDataSetChanged()`.
3. **No StrictMode** configured — main-thread disk/network violations undetectable in debug.
4. **Avatar/GroupPhoto Glide calls** lack `override()` — full-size bitmaps loaded into small UI elements.
5. **Status viewer** loads full image with no `diskCacheStrategy(NONE)`.
6. **SharedPreferences read** on main thread during cold start (`SplashActivity`).
7. **Link preview fetch** correctly off main thread ✅.
8. **Image compression** correctly off main thread ✅.
9. **All listeners properly detached** in `onStop`/`onDestroy` ✅.
10. **Chat list merge** correctly off main thread via `chatListExecutor` ✅.

**STOP — awaiting instructions for Stage 2 (LISTS).**
