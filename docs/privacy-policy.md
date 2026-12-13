# Privacy Policy — EasyChat

**Effective Date:** 2026-12-06
**App Version:** 1.4.0
**Contact:** privacy@easychat.example.com

---

## 1. Data We Collect

### Account & Profile
- **Phone number** — used as your unique identifier; stored in Firebase Auth.
- **Username** — public handle you choose; visible to contacts who search for you.
- **Profile photo** — optional; stored in Firebase Storage (5 MB max).
- **FCM token** — for push notifications; rotated on each app install.

### Conversations
- **Messages** — text (≤5 KB), images (≤1 MB + 100 KB thumb), voice clips (≤3 MB, ≤5 min). Stored in Cloud Firestore (metadata) and Cloud Storage (media).
- **Reactions** — single emoji per message per user.
- **Replies** — bounded quote (messageId, senderId, senderName, preview ≤100 chars, type).
- **Forwarded flag** — boolean, no nested forwards.
- **Edit history** — single `editedAt` timestamp.
- **Deletion** — tombstone replaces content; retained for 2 days for "delete for everyone".

### Groups
- **Name, photo, description** — admin-editable.
- **Members & admins** — UID lists.
- **Polls/Events** — question, options (≤6), votes/RSVPs per member.

### Statuses (24 h)
- Text (≤500 chars) or image (≤1 MB + 100 KB thumb).
- `expiresAt = createdAt + 24 h`.
- Views stored per viewer with optional reaction (👍❤️😂😮😢🙏).

### Device & Network
- **IP address** — transient, for abuse prevention (FCM, Storage signed URLs).
- **App version, OS version, device model** — for crash analytics (Firebase Crashlytics if enabled).

---

## 2. How We Use Your Data

| Purpose | Legal Basis | Retention |
|---------|-------------|-----------|
| Deliver messages, sync across devices | Contract (ToS) | Until you delete |
| Push notifications (FCM) | Legitimate interest | Token rotated on re-install |
| Spam/abuse prevention (blocks, reports) | Legitimate interest | 90 days after action |
| App improvements (Crashlytics) | Legitimate interest | 90 days |
| Legal compliance | Legal obligation | As required |

---

## 3. Data Sharing

| Recipient | Purpose | Data Shared |
|-----------|---------|-------------|
| **Firebase (Google)** | Auth, Firestore, Storage, FCM, Functions | All above |
| **Recipients you message** | Message delivery | Your UID, username, profile photo, message content |
| **Group admins** | Group management | Your UID, username, profile photo |
| **Law enforcement** | Valid legal request | Minimal necessary |

**We do not sell your data.** No third-party analytics, ads, or trackers.

---

## 4. Your Rights

- **Access/Export** — Settings → Export my data (JSON).
- **Delete Account** — Settings → Delete Account (irreversible; wipes Firestore, Storage, Auth).
- **Block/Report** — Long-press any message or profile.
- **Privacy Controls** — Settings → Privacy (last seen, profile photo, status, read receipts, groups, link previews).

---

## 5. Security

- **Transport** — TLS 1.2+ everywhere.
- **Storage** — Firestore + Cloud Storage (Google-managed encryption at rest).
- **App Lock** — Optional biometric/PIN; keys in Android Keystore.
- **Disappearing Messages** — Server-enforced `expireAt`; auto-delete via Cloud Function.

---

## 6. Children

EasyChat is **not directed to children under 16**. We do not knowingly collect data from children. If you believe a child has provided data, contact us for deletion.

---

## 7. International Transfers

Firebase data centers: `us-central1` (US). By using EasyChat, you consent to this transfer.

---

## 8. Changes

Material changes notified in-app and via email (if provided). Continued use = acceptance.

---

*This policy is a living document. Last updated 2026-12-06.*
