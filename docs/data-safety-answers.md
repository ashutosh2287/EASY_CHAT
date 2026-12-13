# Data Safety Answers — EasyChat (Play Console)

**App Version:** 1.4.0
**Package:** `com.chatterbox.easychat`
**Last Updated:** 2026-12-06

---

## Data Collection Summary

| Data Type | Collected? | Purpose | Shared? | Optional? | Encrypted in Transit? | Encrypted at Rest? | User Can Delete? |
|-----------|------------|---------|---------|-----------|----------------------|-------------------|-----------------|
| **Personal Info** | | | | | | | |
| Name (username) | Yes | Account identity, search | Yes (to contacts) | No | Yes (TLS 1.2+) | Yes (Firestore) | Yes (delete account) |
| Phone number | Yes | Auth, contact matching | No (only hashed for matching) | No | Yes | Yes | Yes (delete account) |
| Profile photo | Yes | Profile display | Yes (to contacts) | Yes | Yes | Yes | Yes (delete photo) |
| **Messages** | | | | | | | |
| Text messages | Yes | Delivery | Yes (to recipients) | No | Yes | Yes | Yes (delete for everyone) |
| Photos | Yes | Sharing | Yes (to recipients) | Yes | Yes | Yes | Yes |
| Voice recordings | Yes | Sharing | Yes (to recipients) | Yes | Yes | Yes | Yes |
| Reactions | Yes | UX | Yes (to participants) | Yes | Yes | Yes | Yes (remove reaction) |
| Replies/Forwards | Yes | UX | Yes (to recipients) | Yes | Yes | Yes | Yes |
| **Contacts** | | | | | | | |
| Phone contacts | Yes (read-only) | Invite flow | No | Yes | N/A | N/A | N/A (local only) |
| Block list | Yes | Safety | No | Yes | Yes | Yes | Yes (unblock) |
| **App Activity** | | | | | | | |
| Search queries | No | N/A | No | N/A | N/A | N/A | N/A |
| In-app search | Yes (local) | Search | No | Yes | N/A | N/A | Yes (clear chat) |
| **Device Info** | | | | | | | |
| Device ID | Yes (FCM token) | Push notifications | Yes (Google/FCM) | No | Yes | Yes | Yes (reinstall) |
| IP address | Transient | Abuse prevention | No (Google only) | No | Yes | No (transient) | N/A |
| **Location** | | | | | | | |
| Precise location | **No** | — | — | — | — | — | — |
| Approximate location | **No** | — | — | — | — | — | — |
| **Audio** | | | | | | | |
| Voice clips | Yes (user-initiated) | Messaging | Yes (to recipients) | Yes | Yes | Yes | Yes |
| Microphone access | Runtime only | Voice recording | No | Yes | N/A | N/A | Revocable in OS settings |
| **Photos/Videos** | | | | | | | |
| Camera roll access | Runtime only | Send photos | No | Yes | N/A | N/A | Revocable in OS settings |
| Camera access | Runtime only | Capture photos | No | Yes | N/A | N/A | Revocable in OS settings |

---

## Data Safety Section Answers

### 1. Does your app collect or share any of the required user data types?
**Yes.** See table above.

### 2. Is all user data encrypted in transit?
**Yes.** TLS 1.2+ for all network calls (Firestore, Storage, FCM, Functions).

### 3. Do you provide a way for users to request deletion of their data?
**Yes.** Settings → Delete Account (irreversible). Also supports GDPR/CCPA requests via privacy@easychat.example.com.

### 4. Do you comply with the Families Policy?
**Yes.** App is not directed to children under 16. No age gate needed (not child-directed).

### 5. Do you use a third-party SDK that collects data?
**Firebase SDKs only** (Auth, Firestore, Messaging, Storage, Functions, App Check, Crashlytics optional). All covered by Google's Data Processing Amendment.

### 6. Do you display ads?
**No.** No ads, no ad SDKs, no ad personalization.

### 7. Do you share data with third parties?
**Only Google (Firebase)** for backend services. No data sold or shared with advertisers, data brokers, or analytics firms.

### 7a. If shared, is it for approved purposes?
N/A — only Google for service provision.

### 8. Is data encrypted at rest?
**Yes.** Firestore and Cloud Storage use Google-managed encryption at rest (AES-256).

### 9. Do you allow users to control data collection?
**Yes.** Privacy Settings screen: last seen, profile photo, status, read receipts, groups, link previews. Biometric App Lock optional.

### 10. Data retention
| Data | Retention | User Control |
|------|-----------|--------------|
| Messages | Until deleted | Delete for everyone / for me |
| Statuses | 24 h auto-expiry | Manual delete anytime |
| Starred messages | Until unstarred | Unstar anytime |
| Drafts | 30 days auto-expiry | Cleared on send |
| Block list | Until unblocked | Unblock anytime |
| FCM token | Until re-install | Auto-rotated |
| Crashlytics | 90 days | Opt-out in settings (if enabled) |

---

## Data Safety Form — Play Console Mapping

| Section | Answer |
|---------|--------|
| **Personal Info** | Name, Phone, Photo — Collected, Shared with contacts, Encrypted, Deletable |
| **Messages** | Text, Photos, Voice, Reactions — Collected, Shared with recipients, Encrypted, Deletable |
| **App Activity** | In-app search (local only) — Not collected |
| **Device/Other IDs** | FCM token — Collected, Shared with Google/FCM, Encrypted, Deletable on reinstall |
| **App Info & Performance** | Crashlytics (optional) — Collected, Shared with Google, Encrypted, 90-day retention |
| **Device/Other IDs** | No advertising ID, no analytics ID |

---

## Hosting the Policy Page

Host at **GitHub Pages** from `/docs`:

```bash
# In repo root
git subtree push --prefix docs origin gh-pages
# Or enable Pages in repo settings: Source = Deploy from branch `gh-pages` / `docs`
```

URL: `https://<your-username>.github.io/EasyChat/` (or custom domain).

Update Play Console → **App content** → **Privacy policy URL** → `https://<your-username>.github.io/EasyChat/privacy-policy.html`

---

## Data Safety Form — Play Console Checklist

- [x] All data types declared
- [x] Encryption in transit declared (TLS 1.2+)
- [x] Encryption at rest declared (Google-managed)
- [x] User deletion path documented (Settings → Delete Account)
- [x] No children under 13
- [x] No ads
- [x] Third-party SDKs listed (Firebase only)
- [x] No data sold
- [x] Retention periods documented
- [x] User controls documented
- [x] Policy URL entered in Play Console
