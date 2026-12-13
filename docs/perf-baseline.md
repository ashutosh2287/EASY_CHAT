# U0 Performance Baseline — EasyChat

**Date:** 2026-12-04  
**Device:** Realme RMX3392 Android 14 (A655YHGIGABE65XK)  
**Scope:** Read-only audit; no code changes during baseline capture

## Summary of findings

| Area | Finding | Severity |
|------|---------|----------|
| Firestore listeners | Chats screen listeners #1–3 read unbounded collections (chatrooms, groups, chatPrefs) with no `limit()` | High |
| RecyclerView adapters | `CommonGroupsAdapter`, `GroupMembersAdapter`, `ChatSearchAdapter` use `notifyDataSetChanged()` | Medium |
| StrictMode | Not configured anywhere; main-thread disk/network violations invisible in debug | Medium |
| Glide | Avatar/group photo loads lack `override()`; status viewer loads full image with no `diskCacheStrategy(NONE)` | Medium |
| Main-thread work | `SharedPreferences` read on main thread during cold start (`SplashActivity`) | Medium |
| Layouts | `recent_chat_recycler_row.xml` uses nested `layout_weight` → multi-pass measure | Low |
| Read cost per screen open | Chats: ~2N + M + P + B + 11O + 1 (unbounded in N, M, P) | High |

## Stage results

| Stage | Area | Status |
|-------|------|--------|
| 1 | Audit | Complete — `U0_STAGE1_AUDIT_REPORT.md` |
| 2 | LISTS | Complete — 5 adapters → `ListAdapter` + `DiffUtil` + `setHasStableIds(true)` |
| 3 | IMAGES | Complete — disk-cache policies, `override()` bounds, avatar preload +5, compression targets under 1 MB |
| 4 | COLD START | Complete — `StrictMode` configured, `SharedPreferences` moved off main thread |
| 5 | QUERIES | Complete — `limit(100/50/100)` on unbounded listeners |
| 6 | LAYOUTS | Complete — nested `layout_weight` replaced with `ConstraintLayout` |

Build (`assembleDebug --offline`) and unit tests (`testDebugUnitTest`) pass after all stages.
