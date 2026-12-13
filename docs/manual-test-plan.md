# Manual Test Plan — EasyChat

Two phones: **A** (primary) and **B** (secondary). Both on same Wi-Fi or mobile data.

| # | Step | Expected | Pass/Fail |
|---|------|----------|-----------|
| 1 | **OTP — real number (A)** | A enters valid phone, receives SMS, enters code, lands on Chats screen | |
| 2 | **OTP — Firebase test number (B)** | B uses test number `+1 555 123 4567`, code `123456`, lands on Chats | |
| 3 | **Username** | A sets unique username, B searches and finds A | |
| 3b | **Username duplicate** | A tries taken username → error toast | |
| 4 | **Search** | A searches for B by username, taps result → opens chat | |
| 5 | **Invite link** | A generates invite, shares via system share sheet, B opens → lands on chat | |
| 5b | **Invite code** | A shares 22-char code, B pastes in Invite screen → opens chat | |
| 6 | **1-to-1 text** | A sends "hello", B receives push + in-app, replies | |
| 6b | **Reply** | A long-presses B's msg → Reply → sends → B sees quoted reply | |
| 6c | **React** | A long-presses B's msg → 👍 → B sees reaction badge | |
| 6d | **Forward** | A long-presses B's msg → Forward → selects B → B receives forwarded msg | |
| 6e | **Edit** | A edits own msg within 2 days → B sees "Edited" badge | |
| 6f | **Delete for everyone** | A deletes own msg within 2 days → both see "This message was deleted" | |
| 6g | **Delete for me** | A deletes for me only → disappears on A, stays on B | |
| 6h | **Clear chat** | A clears chat → A's list empty, B's unaffected | |
| 7 | **Photo** | A sends photo from gallery → B sees full image, taps → ImageViewerActivity opens | |
| 7b | **Voice** | A records 10s voice → B sees waveform, plays → duration shown | |
| 7c | **Link preview** | A sends `https://example.com` → B sees title/description/image card | |
| 8 | **Group create** | A creates "TestGroup", adds B → both in group | |
| 8b | **Group add** | A adds C via invite link → C joins | |
| 8c | **Group remove** | A removes B → B leaves group, sees "You were removed" | |
| 8d | **Group leave** | B leaves group → A sees "B left" system message | |
| 8e | **Group photo** | A sets group photo → all members see new photo | |
| 8f | **Group admins only** | A enables admins-only → B cannot send, only admins can | |
| 8f | **Group polls** | A creates poll with 3 options → B votes → results update live | |
| 8g | **Group events** | A creates event → B RSVPs → list shows Going/Maybe/No | |
| 9 | **Status — text** | A posts "Hello world" → B sees in tray, taps → viewer opens | |
| 9b | **Status — photo** | A posts photo with caption → B sees image + caption | |
| 9c | **Status viewer** | B views A's status → swipe left/right works, progress bar animates | |
| 9d | **Status reply** | B replies to A's status → A sees reply in chat | |
| 9e | **Status reaction** | B reacts 👍 → A sees 👍 next to viewer name in viewers sheet | |
| 9f | **Status expiry** | A posts status, wait 24h → status disappears from tray | |
| 9g | **Blocked viewer** | A blocks B → B cannot see A's status, statuses tray empty | |
| 10 | **Block user** | A blocks B → B's messages hidden, no push, B sees "You blocked this user" | |
| 10b | **Unblock** | A unblocks B → B's messages reappear, chat works | |
| 11 | **Report** | A reports B for spam → report sent, no crash | |
| 12 | **Privacy — Last Seen** | A sets to "Nobody" → B sees "Last seen a long time ago" | |
| 12b | **Privacy — Profile Photo** | A sets to "Contacts" → stranger sees default avatar | |
| 12c | **Privacy — Read Receipts** | A disables → B never sees blue double-check | |
| 12c | **Privacy — Add to Groups** | A sets to "Contacts" → stranger cannot add A to group | |
| 12d | **Privacy — Link Previews** | A disables → sent links show plain URL only | |
| 13 | **App Lock** | A enables biometric → app locks on background, requires auth to reopen | |
| 14 | **Notifications — background** | App closed, B sends msg → A receives push with preview | |
| 14b | **Notifications — killed** | A swipes app away, B sends msg → A receives push | |
| 14c | **Notifications — muted 1:1** | A mutes B for 8h → no push for B's msgs, badge still shows | |
| 14d | **Notifications — group muted** | A mutes group → no push for group msgs | |
| 14e | **Notifications — chat open** | A in chat with B, B sends msg → no push, in-app update only | |
| 15 | **Disappearing messages — 1:1** | A enables 24h → new msgs disappear after 24h, timer icon in header | |
| 15b | **Disappearing messages — group** | Admin enables 7d → banner shows "Disappearing messages on — 7 days" | |
| 15c | **Disappearing off** | A turns off → new msgs persist, banner disappears | |
| 15e | **Expired msg hide** | Expired msg hidden in list, preview shows "This message has expired" | |
| 16 | **Starred messages** | A long-presses msg → Star → Starred screen shows it, tap jumps to msg | |
| 16b | **Unstar** | A long-presses starred msg → Unstar → disappears from Starred screen | |
| 17 | **Drafts** | A types "hello", backs out, reopens chat → "Draft: hello" shown in row | |
| 17b | **Draft cleared** | A sends draft → draft row disappears | |
| 18 | **Media Gallery — Photos** | A opens Contact Info → Media tab → Photos grid 3-col, tap opens ImageViewer | |
| 18b | **Media Gallery — Voice** | Voice tab lists sender/duration, tap plays | |
| 18c | **Media Gallery — Links** | Links tab shows cards with title/description/image | |
| 18d | **Show in chat** | In ImageViewer, tap "Show in chat" → jumps to message in chat | |
| 19 | **Message Info** | A long-presses own msg → Info → 1:1 shows Sent/Seen, group shows Read By list | |
| 20 | **Logout + login on 2nd device** | A logs out, logs in on Phone C → all chats, drafts, starred sync | |
| 21 | **Delete account** | A uses throwaway account → Delete Account → data wiped, cannot log in | |
| 22 | **Upgrade path** | Install v1.3 (old), send msgs, upgrade to v1.4 → all data loads | |
| 23 | **Airplane mode** | A enables airplane → sends msg → "Sending…" spinner, sends when online | |
| 24 | **Rotation** | Rotate device in chat, ImageViewer, Media Gallery → no crash, layout adapts | |
| 25 | **Dark/Light theme** | Toggle system theme → app respects, colors correct | |
| 26 | **Accents** | A sets accent Red, B sets Blue → UI respects both | |
| 27 | **Font scale 1.3x** | System font 1.3x → text wraps, no truncation, UI usable | |
| 28 | **Low-RAM phone** | Run on 2GB RAM device → no OOM, animations smooth | |
| 29 | **Gesture navigation** | Swipe back works in all screens | |
| 30 | **3-button navigation** | Back button works in all screens | |
