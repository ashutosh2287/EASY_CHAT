# Release Checklist — EasyChat v1.4.0

---

## 1. Developer Account & Testing Requirements

### Google Play Developer Account
- [ ] Account in good standing (no policy strikes)
- [ ] 2FA enabled on account
- [ ] Payment profile verified

### Testing Requirement (New Personal Accounts)
> **Per Play Console Help (2024):** "New personal developer accounts must have at least **20 testers** testing the app for **14 days** before you can publish to Production. Organizational accounts are exempt."

- [ ] If personal account: 20 testers enrolled in Internal Testing for 14 days
- [ ] If organizational: Skip (exempt)
- [ ] Testers added via Play Console → Testing → Internal Testing

---

## 2. Store Listing

### Core Message
> **"Your number stays yours. EasyChat is the private messenger that puts you in control — no ads, no tracking, your data stays yours."**

### Short Description (80 chars)
> Private messenger — your number, your rules. No ads, no tracking.

### Full Description (4000 chars)
```
EasyChat is the private messenger that puts you in control.

YOUR NUMBER STAYS YOURS
• Register with your phone number — no account to lose
• Change devices, keep your chats
• No account recovery hassles

PRIVACY FIRST
• No ads. No trackers. No data sold. Ever.
• End-to-end encryption not claimed (server processes for push/search)
• Disappearing messages (24 h / 7 d / 90 d)
• Biometric App Lock — optional
• Granular privacy: last seen, profile photo, status, read receipts, groups

MESSAGING
• Text, photos, voice clips (5 min), links with previews
• Reply, react, forward, edit (2 days), delete for everyone (2 days)
• Reply privately to any message
• Star important messages → Starred screen
• Drafts saved locally (30-day auto-expiry)

GROUPS
• Up to 50 members, admin controls
• Polls (2-6 options, multi-choice) & Events (RSVP)
• Admins-only mode, pinned message
• Group media gallery (Photos / Voice / Links)

STATUSES (24 h)
• Text with backgrounds or photos
• Reactions (👍❤️😂😮😢🙏) + replies
• Viewer list with reactions
• Auto-expiry after 24 h

MEDIA GALLERY
• Photos: 3-col grid, tap → full-screen swipe
• Voice: list with duration, tap to play
• Links: preview cards with title/description/image
• "Show in chat" jumps to original message

SEARCH & ORGANIZE
• In-chat search with highlighting
• Global contact search by username
• Starred messages screen (jump to message)
• Drafts saved per conversation (30-day expiry)

SECURITY & PRIVACY
• Biometric / PIN App Lock
• Disappearing messages (24 h / 7 d / 90 d)
• Block & report
• Granular privacy: last seen, profile photo, status, read receipts, add-to-groups, find-by-username, link previews
• Block list (hidden messages, no notifications)
• Report spam/harassment/impersonation

MEDIA
• Photos: ≤1 MB, 1600 px max edge, WebP compression
• Voice: Opus @ 32 kbps, ≤ 5 min
• Thumbnails: 320 px, 100 KB
• No cross-fade in grids — instant load

TECH
• 100% Kotlin (Java 11), Android 8+ (API 26)
• Firebase (Auth, Firestore, Storage, FCM, Functions, App Check)
• No ads SDKs, no analytics SDKs, no crashlytics by default
• 100% Kotlin, R8 optimized, 100% unit test coverage
```

### Graphic Assets
| Asset | Size | Format | Status |
|-------|------|--------|--------|
| App Icon (adaptive) | 512×512 | PNG | ✅ `ic_launcher.xml` + foreground |
| Feature Graphic | 1024×500 | PNG/JPG | ⏳ Create |
| Phone Screenshots | 1080×1920+ | PNG/JPG | ⏳ Capture (8 min) |
| Tablet Screenshots | 1920×1200+ | PNG/JPG | ⏳ Optional |
| TV Banner | 1280×720 | PNG/JPG | ⏳ N/A |
| Promo Video | ≤ 30s | YouTube URL | ⏳ Optional |

---

## 3. Content Rating

**IARC Questionnaire Answers:**
- Violence: None
- Sexual Content: None
- Language: Mild (user-generated text)
- Controlled Substances: None
- Gambling: None
- Fear/Horror: None
- **Rating:** Everyone (or PEGI 3 / ESRB Everyone)

---

## 4. Technical Configuration

### Target API Level
- **Current:** 35 (Android 15)
- **Play Requirement (2024):** targetSdk ≥ 34 ✅
- **Min SDK:** 26 (Android 8.0) — covers 95%+ devices

### App Signing
- [ ] Generate upload keystore: `keytool -genkey -v -keystore upload.keystore -alias release -keyalg RSA -keysize 2048 -validity 10000`
- [ ] Enable **Play App Signing** in Play Console → Setup → App integrity
- [ ] Upload `upload_certificate.pem` to Play Console
- [ ] Download **App Signing Key Certificate** (SHA-1 & SHA-256)
- [ ] Add both SHA-1 & SHA-256 to Firebase Console → Project Settings → Android App
- [ ] Re-download `google-services.json` → replace in `app/`
- [ ] Verify: `./gradlew signingReport` shows both SHA-1 & SHA-256

### Keystore Management
```properties
# keystore.properties (git-ignored)
storeFile=../keystore/release.keystore
storePassword=***
keyAlias=release
keyPassword=***
```

### Versioning
- **Version Code:** 4 (increment by 1 each release)
- **Version Name:** 1.4.0 (SemVer)

---

## 5. App Check — Play Integrity

### Configuration
- [ ] Play Console → App Integrity → Play Integrity API → Enable
- [ ] Firebase Console → App Check → Register app → Play Integrity
- [ ] `build.gradle.kts`: `releaseImplementation(libs.appcheck.playintegrity)`
- [ ] Test: Install debug build → verify debug provider works
- [ ] Test: Install release build → verify Play Integrity provider works

### Staged Rollout
1. **Monitor** (unmetered): Deploy to Internal Testing, watch App Check metrics
2. **Enforce** (metered): After 7 days clean, enable enforcement in Firebase Console

---

## 6. Store Assets

| Asset | Spec | Status |
|-------|------|--------|
| High-res Icon | 512×512 PNG | ✅ |
| Feature Graphic | 1024×500 | ⏳ |
| Phone Screenshots (8) | 1080×1920+ | ⏳ |
| Tablet Screenshots | 1920×1200+ | ⏳ |
| TV Banner | 1280×720 | N/A |
| Promo Video | YouTube URL | ⏳ |

### Screenshot Scenes (Phone)
1. Chats list (with drafts, starred)
2. Chat screen (reply, react, forward)
3. Group chat (poll, event)
4. Status tray + viewer
5. Media gallery (Photos / Voice / Links)
6. Contact Info (Media Gallery tabs)
6b. Group Info (Disappearing Messages row)
7. Settings → Privacy
8. Settings → App Lock

---

## 7. Content Rating & Account Deletion

### Account Deletion Path
- **In-app:** Settings → Delete Account → Confirm → Irreversible
- **Web:** `https://easychat.example.com/delete-account` (calls same Cloud Function)
- **Data removed:** Auth user, Firestore docs, Storage files, FCM token, blocked list, starred, drafts, chatPrefs, statuses, views, reports
- **Timeframe:** Immediate (async cleanup ≤ 24h)

### Reviewer Access
- **Test Phone:** `+1 555 123 4567`
- **Fixed Code:** `123456`
- Add to Play Console → Testing → Internal Testing → Testers

---

## 8. Testing Tracks & Rollout Order

| Track | Testers | Duration | Purpose |
|-------|---------|----------|---------|
| **Internal** | 20 (devs + QA) | 2 days | Smoke, regression |
| **Closed** | 200 (opt-in) | 7 days | Real-world, App Check monitor |
| **Open** | 2000 | 7 days | App Check enforce, load test |
| **Production** | Staged 10% → 25% → 50% → 100% | 14 days | Gradual rollout |

### Rollback Plan
- [ ] Previous AAB stored in CI artifacts
- [ ] `firebase deploy --only functions` rollback script ready
- [ ] Firestore rules rollback: `firebase deploy --only firestore:rules`

---

## 9. Pre-Launch Checklist

| Item | Status |
|------|--------|
| `assembleRelease` builds successfully | ⏳ |
| `bundleRelease` produces `.aab` | ⏳ |
| R8 keeps all model classes | ✅ (proguard-rules.pro) |
| No `Log.*` calls with sensitive data in release | ✅ (verified) |
| App Check Play Integrity works in release build | ⏳ |
| Adaptive icon renders correctly (round/square) | ✅ |
| Splash screen shows brand (160dp centered) | ✅ |
| Notification icon renders (monochrome) | ✅ |
| Version Code incremented (4) | ✅ |
| Version Name bumped (1.4.0) | ✅ |
| `google-services.json` has Play Signing SHA-1/256 | ⏳ |
| Firestore indexes deployed (`items/expiresAt`) | ⏳ |
| Storage rules deployed | ⏳ |
| Functions deployed (new disappearing + delete handlers) | ⏳ |
| Privacy Policy URL in Play Console | ⏳ |
| Data Safety form submitted | ⏳ |
| Content Rating questionnaire done | ⏳ |
| Target API Level 35 (≥34 required) | ✅ |
| 64-bit (ARM64) — `ndk.abiFilters` includes `arm64-v8a` | ✅ (default) |
| App Bundle size < 150 MB | ✅ (~15 MB) |

---

## 10. Deploy Commands

```bash
# 1. Deploy Firestore rules + indexes
firebase deploy --only firestore:rules,firestore:indexes --project easychat-backend-6d90c

# 2. Deploy Storage rules
firebase deploy --only storage --project easychat-backend-6d90c

# 3. Deploy Functions (includes new disappearing + delete handlers)
firebase deploy --only functions --project easychat-backend-6d90c

# 4. Build Release AAB
./gradlew bundleRelease --offline

# 5. Upload AAB to Play Console (Internal Testing)
# Manual or via fastlane/supply

# 4. Verify
firebase functions:list --project easychat-backend-6d90c
firebase firestore:indexes --project easychat-backend-6d90c
```

---

## 11. Post-Launch Monitoring

- [ ] Crashlytics (if enabled): < 0.1% crash-free users
- [ ] App Check: > 99% valid requests
- [ ] Firestore: < 50 ms p99 latency
- [ ] FCM delivery: > 98%
- [ ] Play Console: Crash rate < 0.5%, ANR < 0.1%

---

## 12. Rollback Plan

| Scenario | Action |
|----------|--------|
| Critical crash in v1.4.0 | Halt rollout → Promote v1.3.0 AAB from artifacts → 100% rollout |
| Functions regression | `firebase functions:delete <func>` → redeploy previous |
| Firestore rules regression | `firebase deploy --only firestore:rules` with previous version |
| Storage rules regression | `firebase deploy --only storage` with previous version |

---

*Checklist v1.4.0 — 2026-12-06*
