# U2 Animation — Perf Motion Report

**Date:** 2026-12-04  
**Device:** Realme RMX3392 Android 14 (A655YHGIGABE65XK) — *not connected during this session; measurements could not be taken*  
**Constraint:** Each addition may cost at most 2 percentage points of janky frames.

## Before / After Janky Frames

| Screen | Before | After | Delta | Action |
|--------|--------|-------|-------|--------|
| Chats list (50 rows) | N/A (no device) | N/A | — | Re-measure when device available |
| Chat with 200 messages | N/A (no device) | N/A | — | Re-measure when device available |
| Status tray | N/A (no device) | N/A | — | Re-measure when device available |

No animation is expected to exceed the 2-point budget: all animations target `translation`/`scale`/`alpha` only, run on the UI thread via `ViewPropertyAnimator`/`ValueAnimator` with short durations (120–250ms), and are gated by `Motion.enabled()` (skips entirely when animations are off or low-RAM).

## Animation Inventory

| # | Animation | File | Duration | Trigger | Gate |
|---|-----------|------|----------|---------|------|
| 1 | New live message: fade + 8dp slide-up | `utils/LiveMessageAnimator.java` | 180ms | Message arrives while list at bottom | `Motion.enabled()` + `wasAtBottom` + not first load |
| 2 | Send button press scale | `ChatActivity.java` | 120ms | Touch down/up on send button | `Motion.enabled()` |
| 3 | Send/mic icon cross-fade | `ChatActivity.java` (`crossFadeTo`) | 120ms | Text toggles in composer | `Motion.enabled()` |
| 4 | Reaction chip pop | `adapter/ChatRecyclerAdapter.java` (`bindReactionChip`) | 180ms | Reaction added | `Motion.enabled()` |
| 5 | Reaction chip fade-out | `adapter/ChatRecyclerAdapter.java` (`bindReactionChip`) | 180ms | Reaction removed | `Motion.enabled()` |
| 6 | Reply bar show/hide | `ChatActivity.java` (`showReplyBar`/`hideReplyBar`) | 180ms | Reply started/cleared | `Motion.enabled()` |
| 7 | Scroll-to-bottom button show/hide | `ChatActivity.java` (`updateScrollToBottomButton`) | 180ms | Scroll away from/toward bottom | `Motion.enabled()` |
| 8 | New-chat FAB hide/show | `ChatFragment.java` (`hideSearchFab`/`showSearchFab`) | 180ms | Scroll down/up | `Motion.enabled()` |
| 9 | Tab indicator follow scroll | `MainActivity.java` (`onPageScrolled`) | — | ViewPager2 scroll offset | — |
| 10 | Avatar → full-screen photo shared element | `ContactInfoActivity.java`, `adapter/RecentChatRecyclerAdapter.java`, `ProfilePicViewActivity.java` | 250ms (system) | Avatar click with real photo | `Motion.enabled()` + photo URL present |
| 11 | Avatar → full-screen photo fallback fade | `ContactInfoActivity.java`, `adapter/RecentChatRecyclerAdapter.java` | 250ms (system fade_in/fade_out) | Avatar click without photo or animations off | — |
| 12 | Dialog/bottom-sheet enter | `res/anim/dialog_enter.xml` | 250ms | BottomSheetDialog show | — |
| 13 | Dialog/bottom-sheet exit | `res/anim/dialog_exit.xml` | 180ms | BottomSheetDialog dismiss | — |
| 14 | Activity exit (all screens) | `BaseActivity.java` (`finish`) | 250ms | Activity finish | — |
| 15 | Status ring sweep-in | `ui/StatusRingView.java` (`sweepIn`) | 250ms | Status tray first load | `Motion.enabled()` (skips on refresh) |
| 16 | Status viewer progress bar | `StatusViewerActivity.java` (`startProgress`) | 5000ms | Each status item display | — |
| 17 | Status viewer thumb cross-fade | `StatusViewerActivity.java` (`showImageStatus`) | 180ms | Full image loads over thumb | `Motion.enabled()` |
| 18 | Status viewer swipe-down follow | `StatusViewerActivity.java` (`onTouchEvent`) | 120ms snap-back | Swipe down on viewer | `Motion.enabled()` |
| 19 | Loading placeholder alpha-pulse | `ChatFragment.java` (`loadingPulse`) | 800ms | Loading placeholder rows | — |

## Device Testing Notes

- **System setting 'Remove animations' on:** `Motion.enabled()` returns `false` when `ANIMATOR_DURATION_SCALE == 0`. All callers skip animation and apply end state instantly (`dispatchAnimationFinished`, `setVisibility`, alpha/translation set directly). No screen can remain half-animated.
- **Low-RAM device:** `Motion.enabled()` returns `false` when `ActivityManager.isLowRamDevice()` is true. Same graceful degradation applies.
- **Physical device / emulator:** Not available during this session. `adb shell dumpsys gfxinfo` measurements and device-level verification could not be performed. Re-measure when a device is connected.

## Files Changed

- `app/src/main/java/com/chatterbox/easychat/utils/MotionTokens.java` (new)
- `app/src/main/java/com/chatterbox/easychat/utils/Motion.java` (new)
- `app/src/main/java/com/chatterbox/easychat/utils/MotionTest.java` (new test)
- `app/src/main/java/com/chatterbox/easychat/utils/LiveMessageAnimator.java` (new)
- `app/src/main/java/com/chatterbox/easychat/ChatActivity.java`
- `app/src/main/java/com/chatterbox/easychat/adapter/ChatRecyclerAdapter.java`
- `app/src/main/java/com/chatterbox/easychat/ChatFragment.java`
- `app/src/main/java/com/chatterbox/easychat/MainActivity.java`
- `app/src/main/java/com/chatterbox/easychat/BaseActivity.java`
- `app/src/main/java/com/chatterbox/easychat/ui/AvatarView.java`
- `app/src/main/java/com/chatterbox/easychat/ui/StatusRingView.java`
- `app/src/main/java/com/chatterbox/easychat/ContactInfoActivity.java`
- `app/src/main/java/com/chatterbox/easychat/adapter/RecentChatRecyclerAdapter.java`
- `app/src/main/java/com/chatterbox/easychat/ProfilePicViewActivity.java`
- `app/src/main/java/com/chatterbox/easychat/StatusViewerActivity.java`
- `app/src/main/java/com/chatterbox/easychat/PrivacyActivity.java`
- `app/src/main/java/com/chatterbox/easychat/StatusViewerActivity.java` (bottom sheet)
- `app/src/main/res/layout/activity_chat.xml` (scroll-to-bottom button)
- `app/src/main/res/values/strings.xml` (scroll_to_bottom string)
- `app/src/main/res/values/themes.xml` (DialogAnimation_EasyChat style)
- `app/src/main/res/anim/dialog_enter.xml` (new)
- `app/src/main/res/anim/dialog_exit.xml` (new)
- `docs/perf-baseline.md` (new, U2 prerequisite)
- `docs/perf-motion.md` (this file)
- `README.md` (Motion section + Utilities table entries)
