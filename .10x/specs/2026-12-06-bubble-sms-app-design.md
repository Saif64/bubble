# Bubble: design spec

**Date:** 2026-12-06 · **Status:** Draft for owner review · **Owner:** Saif64

Bubble is an open-source SMS app for Android. It looks like iOS Messages in dark mode, is tuned for how people in Bangladesh actually use SMS (OTPs, bKash and bank alerts, promos), and keeps every message on the phone.

The approved look is in [`design/screens.html`](../../design/screens.html) (34 screens and states). That page is the visual source of truth: the built app must match it.

---

## 1. Why

The owner wants an SMS app they like using. Google Messages' UI doesn't suit them, and Textra (their old favourite) can't be made to look the way they want. They want the iOS Messages feel (pinned contacts as big circles, bubbles with tails, floating buttons), the ability to tweak it themselves, and features that fit Bangladeshi SMS traffic, which is mostly codes and money alerts. Bubble is open source so friends can install and use it too.

## 2. Who it's for

- **The owner**, on a dual-SIM OPPO phone running ColorOS 17 (Android 17).
- **Their friends** on Android 13 or newer, mostly in Bangladesh, using GP, Robi, Banglalink or Teletalk SIMs, often dual-SIM.

## 3. Goals, non-goals, anti-goals

**Goals**
1. A complete default SMS app: receive, read, send, delete, notify, group texts and photos (MMS).
2. The approved iOS-faithful look on every screen, with Lucide icons and floating rounded buttons.
3. Smart inbox: codes, money, promos, unknown senders and spam sorted on the device.
4. Power tools: scheduled and repeating texts, fast search, number and word blocking, quick replies, encrypted backup.
5. Privacy: no internet access at all, a fingerprint lock, hidden lock-screen previews.
6. Customisation: theme, accent and bubble colours, text size, wallpaper, app icon, per-person colour and sound, swipe actions.
7. Bangla SMS works everywhere: display, part counting, search, and reading codes and amounts.

**Non-goals**
- RCS (Google Messages only; Bangladesh carriers don't offer it anyway).
- Play Store listing, ads, accounts, cloud sync, analytics, or crash reporting that phones home.
- A Bangla UI in v1. The app text is English, but all strings live in resources so Bangla can be added as a translation only.
- Tablets, foldable-specific layouts, Wear OS.
- Light theme polish beyond "works and is readable". Black is the designed theme.

**Anti-goals** (would make Bubble a failure even if everything else works)
- **A missed or late OTP.** A received SMS that isn't stored or notified, or arrives late.
- A message lost when switching between Bubble and another SMS app.
- Any byte of message data leaving the phone without the user explicitly exporting a backup.
- UI drift from the approved screens.
- Bangla text that renders broken, splits wrongly, or can't be searched.

## 4. Constraints

- **Android 13+ (minSdk 33).** Target and compile SDK: latest stable at build time, pinned in the plan.
- **Must be the default SMS app** to write to the SMS database, receive `SMS_DELIVER`, and download MMS. Until it is the default, Bubble shows only the welcome screen.
- **No `INTERNET` permission.** This rules out network libraries, remote config, online crash reporting and in-app update checks. Enforced by a CI check on the merged manifest.
- **Sideloaded.** Play policy limits on SMS permissions and exact alarms don't apply, but anything we use should also be F-Droid-friendly (no proprietary dependencies).
- **License GPL-3.0.** Every dependency must be GPL-3.0-compatible (Apache-2.0, MIT and ISC are fine).
- **Small PRs:** one vertical slice per PR, 10 files or fewer, many small commits.

## 5. Approaches considered

### Where messages live (decided: A)

| | Approach | Trade-off |
|---|---|---|
| **A** ✅ | Android's SMS/MMS database (Telephony provider) is the only store of messages. Bubble's own Room database holds only what Android can't: pins, categories, reactions, schedules, per-person settings, block rules, and the search index. | Switching to another SMS app and back loses nothing, and there's no second copy to drift. Lists read through the provider are a little slower, so we cache derived data in Room. |
| B | Copy every message into Bubble's own database and keep Android's in step (QKSMS style). | Fastest lists, but two copies can disagree, and edits made by other apps get missed. |
| C | No database of our own; query Android's store every time (Fossify style). | Simplest, but nowhere to keep pins, schedules or categories, and full-text search is slow. |

A wins because "never lose a message" outranks raw list speed, and the provider is the one place every SMS app agrees on.

### Stack (decided)

- **Kotlin + Jetpack Compose, fully native.** Flutter was rejected because all the SMS plumbing would still be Kotlin behind a bridge, and cold start is slower. Rust was rejected because Android's SMS APIs are Java/Kotlin only.
- **Material 3 for Expressive motion and shapes only.** Visible components (bubbles with tails, floating buttons, grouped lists, sheets) are Bubble's own Compose components matching `design/screens.html`, not stock M3 widgets restyled.
- **Icons: Lucide** via [compose-icons](https://github.com/composablehorizons/compose-icons) (`icons-lucide-android`, MIT; Lucide itself is ISC). The exact artifact and version are pinned in the plan.
- **One `:app` module, one package per feature** (inbox, chat, newmessage, profile, smart, search, schedule, settings, lock, backup, notify, sms, data, design). Split into modules only if build times hurt.
- **Manual dependency wiring** (a small `AppGraph` created in `Application`) instead of Hilt: fewer dependencies and a faster build at this size.

## 6. Visual spec

`design/screens.html` is authoritative for layout, spacing, colour and copy. It is built from `design/screens.src.html` with `design/build_gallery.py` (Lucide SVGs in `design/icons/lucide/`).

**Design tokens** (from the mockups)

| Token | Value |
|---|---|
| Background | `#000000` |
| Surface / floating button fill | `#1C1C1E`, 0.5dp border `#FFFFFF1A`, shadow 6dp y / 18dp blur / 75% black, inner top highlight `#FFFFFF0F` |
| Surface 2 (menus, sheets inside sheets) | `#2C2C2E` |
| Separator | `#2C2C2E`, 0.5dp |
| Text secondary / tertiary | `#8E8E93` / `#636366` |
| Accent (default) | `#30D158` |
| Outgoing bubble (default) / text | `#30D158` / white, exactly as approved. The "High-contrast bubbles" switch deepens the green until white text reaches 4.5:1 |
| Incoming bubble / text | `#262628` / white |
| Destructive | `#FF453A` |
| Radii | bubble 18dp · floating circle 38–48dp · pill = height/2 · grouped list 14dp · card 18dp · sheet top 22–24dp |
| Type | large title 30–32sp ExtraBold · row name 15sp Bold · preview 13sp · bubble 14–15sp · meta 11–12sp |
| Font | Inter (OFL), with system fallback for Bangla. The app and `design/screens.html` load the same Inter 4.1 files (400–800), so goldens and mockups match; 1 CSS px = 1dp/sp |
| Scale | Mockup px × 1.3 (iPhone sizing, 390pt), set once in `BubbleTheme`; phones narrower than 390dp use width / 300, so nothing is laid out narrower than the mockup |

**Signature components**
- `FloatingCircleButton`, `FloatingPill`: surface plus border plus shadow, used for every top-bar and bottom-bar control.
- `MessageBubble`: iOS tail on the last bubble of a sender's run, 2dp gap within a run, 8dp between runs, and a reaction badge on the top outer corner.
- `PinnedGrid`: 3 columns, 68dp circles, an unread dot top-right.
- Grouped settings list, bottom sheet with grab handle, blur-behind long-press overlay.
- Headers fade into the background while content scrolls underneath. The composer and the bottom bar float above content with a fade behind them.

## 7. Screens and behaviour

Numbers match `design/screens.html`.

**Core**
- **Inbox:** Edit pill, filter button, "Messages" large title, pinned grid, then the thread list (unread dot, 2-line preview, time). Floating search pill (with a mic button for voice input via the system speech intent) and a compose button. Swipe actions per Settings.
- **Chat:** Floating back button, avatar and name pill (opens the profile), call button (opens the dialer with `ACTION_DIAL`, so no call permission is needed). Bubbles with tails, date stamps, a "Delivered" line under the latest delivered outgoing message, reaction badges. Floating + button and text field labelled "Text Message · SMS" (or "MMS" when it will send as MMS). The field shows a part counter once a message needs more than one part.
- **New message:** Sheet with an X button. The To field turns picks into chips (several chips make a group MMS) and accepts raw numbers. Contact search matches names and numbers with the match highlighted. "From SIM n · Carrier" pill on dual-SIM phones. Long-press send to schedule. Bubble remembers the last SIM used in each thread.
- **Settings:** Grouped list: Appearance, Notifications · Swipe actions, Reactions, Send from, Delivery reports · Smart inbox, Privacy, Backup & restore.
- **Appearance:** Live preview at the top. Theme (Light/Dark/Black/Auto), accent and own-bubble colour (presets plus a colour wheel), their-bubble colour, text size, High-contrast bubbles (off by default), chat wallpaper (system photo picker, copied to app-private storage), app icon (launcher activity aliases).

**Conversation**
1. **Contact profile:** Large avatar, name, number and carrier. Call, Search in chat, Mute, Pin/Unpin. "Just for <name>" bubble colour and notification sound. Photos & links. Block and Delete conversation (deletion needs confirmation). "Edit" opens the system contact editor, so Bubble never writes contacts.
2. **Long-press a message:** Blur, lift, reaction bar (6 reactions plus more), menu: Reply, Copy, Forward, Info, Delete. Adds "Copy code" / "Copy amount" when the smart parser found one.
3. **+ sheet:** Recent photos (via the photo picker, sent as MMS), Camera, Share a contact (vCard), Quick replies, Send later.
4. **Failed / scheduled / info:** A failed message has a red "!" and "Not delivered · Tap to try again". A scheduled message is a dashed bubble with its send time and Edit. Swiping a message left reveals info: sent, delivered, SIM, SMS part count.
5. **Group chat:** Stacked avatars and a group name pill. Sender name and avatar beside each incoming run, inline images, member list button.

**Inbox states**
6. **Filter menu:** All, People, Codes, Money, Promos, Unknown senders, Spam & blocked, Scheduled, each with a count.
7. **Codes:** Cards with the code in large spaced digits, a Copy button, sender, type and time. Codes older than the deletion window fade.
8. **Money:** Month card with total in and out, then rows parsed from bKash, Nagad and bank SMS. Tap a row to open the source SMS.
9. **Select mode:** Done, "n selected" and All. Green checks. A floating action bar: Read, Pin, Mute, Delete (delete needs confirmation).
10. **Search:** The pill moves to the top. Results update live with the match highlighted, covering names, numbers and message text, including Bangla.

**Outside the app**
11. **Welcome:** Logo, three promises, "Set as default SMS app" (uses `RoleManager.createRequestRoleIntent(ROLE_SMS)`), then the contacts and notifications permission prompts.
12. **App lock:** Fingerprint via `BiometricPrompt` with the device credential as fallback. The recent-apps thumbnail is hidden while locked.
13. **Notifications:** Conversation style. A code alert has a "Copy <code>" action and Mark read. A chat alert has inline reply. A money alert shows the amount. With "Hide previews when locked", the lock screen shows only "n new messages".
14. **Scheduled list:** Cards with recipient, time (or repeat rule) and text. Tap to edit, swipe to cancel.

**Settings pages**
15. **Notifications:** Sound, vibrate, pop-up. Smart rules: copy button on codes, silent promos, silent unknown senders. Per-person sound and "always ring".
16. **Swipe actions:** Live preview row. Right: Pin, Read, Mute or Off. Left: Delete, Read, Mute or Off. Delete always confirms.
17. **Smart inbox:** Per-category on/off, the code deletion window (1 h / 24 h / 7 days / Never), "Keep promos out of the main inbox", the promo deletion window, and a "Move to People" correction.
18. **Privacy & blocking:** Fingerprint lock, lock delay, hide previews, block screenshots (`FLAG_SECURE`). Blocked numbers and words. Blocked texts are stored and filed under Spam & blocked, with no notification.
19. **Backup & restore:** Last backup card, Back up now, automatic weekly backup, save location (the system file picker), include photos, Restore from a file.

**More screens and states**
20. **Quick replies:** Add, edit, drag to reorder, swipe to delete. Shown in the + sheet and as reply chips in notifications.
21. **Photos & links:** Per-chat grid of photos (tap for a full-screen viewer) and a links list (opens the browser).
22. **Group members:** Members with carrier, a local group name (stored only on the phone), Mute. Adding someone starts a new group.
23. **Block sheet:** Number (typed or picked from contacts) or Word. Words match Bangla too.
24. **Custom colour:** Colour wheel, brightness, hex code, live bubble preview. Bubble text flips to black whenever white would be below 4.5:1 on a custom colour.
25. **Chat wallpaper:** None, four dark gradient presets, or your own photo, plus a dim slider. Global, with a per-profile override.
26. **App icon:** Six launcher icons switched through activity aliases.
27. **Delete confirmation:** One bottom action sheet used for every delete, saying what goes and that it can't be undone.
28. **Empty states:** Inbox, search, Codes and Scheduled share one centred layout.
29. **No longer default:** Shown when another app becomes the SMS app. Nothing is deleted, and one tap requests the role again.

## 8. Architecture

```
            ┌──────────── UI (Compose screens, one ViewModel each) ───────────┐
            │ inbox · chat · newmessage · profile · search · settings · lock │
            └───────────────▲───────────────────────────┬────────────────────┘
                     StateFlow                       intents
            ┌───────────────┴───────────────────────────▼────────────────────┐
            │ Repositories: ThreadRepo · MessageRepo · ContactRepo ·          │
            │ SmartRepo · ScheduleRepo · PrefsRepo (DataStore) · BackupRepo   │
            └───────▲──────────────────────▲─────────────────────▲───────────┘
   Telephony provider (truth)       Room "bubble.db" (extras)   ContactsContract (read)
            ▲                              ▲
   sms/ SmsDeliverReceiver · MmsWapPushReceiver · SentStatusReceiver ·
        HeadlessSmsSendService · SmsSender · MmsSender/Downloader ·
        ProviderObserver → Indexer · ScheduleAlarmReceiver · BootReceiver
   notify/ Notifier (channels, MessagingStyle, actions)   smart/ parsers (pure Kotlin)
```

**Receiving SMS** (the OTP-critical path)
1. `SmsDeliverReceiver` (exported, requires `android.permission.BROADCAST_SMS`) gets the PDUs with `Telephony.Sms.Intents.getMessagesFromIntent`, joins multipart messages, and calls `goAsync()`.
2. It inserts the message into `content://sms/inbox` with `sub_id`, date, `read=0`. This happens first, always, before anything else can fail.
3. It runs block rules, then the smart classifier. Both are pure functions taking under 5 ms, and any exception falls back to "People, not blocked".
4. It notifies, unless the message is blocked or the thread is muted. A classifier failure never suppresses a notification.
5. It writes the category and parsed fields to Room, after the notification.
Target: under 300 ms from broadcast to notification on the owner's phone.

**Sending SMS:** insert an outbox row, use `SmsManager` for the chosen subscription, `divideMessage`, then `sendMultipartTextMessage` with sent and delivered `PendingIntent`s. `SentStatusReceiver` moves the row to sent or failed and records delivery status. Retry re-sends the same row.

**MMS (group texts and photos):** receive with `WAP_PUSH_DELIVER` → `SmsManager.downloadMultimediaMessage` → parse the PDU → write to `content://mms`. Send with `SmsManager.sendMultimediaMessage`. Android has no public PDU parser, so the plan starts this slice with a spike that compares porting AOSP's Apache-2.0 PDU classes against an existing maintained library. That choice gets its own ADR.

**Indexing:** a `ContentObserver` on `content://mms-sms/` triggers an incremental indexer. It reads rows with `_id` greater than the last indexed id, per table, and updates Room (FTS rows and smart metadata). A full reconcile on app start removes FTS rows whose messages are gone.

**Room "bubble.db" (extras only)**
- `thread_prefs(thread_id PK, custom_name, pinned_at, muted_until, bubble_color, wallpaper, sound_uri, always_ring, last_sub_id)`
- `message_meta(kind, provider_id, PK(kind, provider_id), category, code, amount_minor, direction, counterparty, reaction)`
- `category_override(address PK, category)`
- `scheduled_message(id PK, recipients, body, sub_id, send_at, repeat, status)`
- `block_rule(id PK, type{number,word}, value)`
- `quick_reply(id PK, text, sort)`
- `message_fts(kind, provider_id, address, body)`: a plain FTS4 table that is only a search index. It can be rebuilt from the provider at any time. Tokenizer `unicode61 "remove_diacritics=0"` so Bangla vowel signs are kept.

Settings live in Preferences DataStore. Wallpaper files go in `filesDir`.

**Background work**
- Scheduled sends use an exact alarm (`USE_EXACT_ALARM`), which re-arms on `BOOT_COMPLETED` and on app update.
- Automatic weekly backups and the code/promo cleanup run as WorkManager periodic jobs.

**Notifications:** channels for Messages, Codes (high importance), Money, Promos (silent), Unknown senders, and Other (failed sends). Conversation shortcuts give per-person sounds and priority ("always ring") through Android's conversation settings. "Copy code" is a broadcast action that sets the clip with `ClipDescription.EXTRA_IS_SENSITIVE`, so Android hides it in the clipboard preview.

## 9. Bangla SMS

- **Display:** system font with the Bengali fallback font. No `maxLines` cut mid-grapheme; previews ellipsize on grapheme boundaries (Compose does this). Tests use long Bangla words and conjuncts (e.g. "ক্ষ", "জ্ঞ").
- **Part counting:** use `SmsMessage.calculateLength(text, false)`. One Bangla character switches the message to UCS-2: 70 characters for one part, 67 per part after that. The composer shows "n/70 · 2 SMS" once a message goes over one part.
- **Codes:** match both ASCII and Bangla digits (`০–৯`) next to keywords in English ("code", "OTP", "PIN", "verification") and Bangla ("কোড", "ওটিপি", "পিন"). Copy as ASCII digits, so pasting into any app works.
- **Amounts:** `Tk`, `BDT`, `৳` and Bangla digits, with comma groupings in lakh style (`1,00,000.00`) and international style. Amounts are stored as poisha (`amount_minor`), never as floating point.
- **Search:** FTS with `remove_diacritics=0`. Both the query and the index normalise Bangla digits to ASCII. Test: searching "টিকেট" finds a message containing "টিকেটের".
- **Sorting:** contact names sort with `java.text.Collator` for the device locale.

## 10. Smart inbox rules (on device, deterministic)

Order: user override, then block rules, then Codes, then Money, then Promos, then Unknown, then People.
- **Codes:** a 4–8 digit token (ASCII or Bangla) within 40 characters of a code keyword, or a known OTP sender format. The code is extracted.
- **Money:** a sender in a known list (bKash, NAGAD, Rocket, bank short codes, maintained in `smart/senders.kt` with tests) plus an amount pattern. Direction (in/out) comes from verbs such as "Cash In", "Received", "credited" vs "Payment", "Send Money", "debited". Unparseable money SMS stay in Money without an amount.
- **Promos:** an alphanumeric sender ID that isn't a known bank/MFS/OTP sender, or promo keywords plus no reply possible.
- **Unknown:** a numeric sender not in contacts with no earlier outgoing message.
Each parser ships with a corpus of anonymised real-format samples (English and Bangla) as unit tests. A wrong guess is fixed with "Move to …", which saves a `category_override`.

## 11. Security and privacy

- **Assets:** OTPs, money alerts, private chats, backup files.
- **Network:** no `INTERNET` permission, checked in CI on the merged release manifest. A dependency that adds it fails the build.
- **Exported components** are only the ones Android requires for a default SMS app, each protected by its system permission: `BROADCAST_SMS`, `BROADCAST_WAP_PUSH`, `SEND_RESPOND_VIA_MESSAGE`. Plus the launcher and `SENDTO` activities.
- **Logging:** all logging goes through one wrapper that drops everything in release builds, and it never takes message bodies, addresses or codes as arguments.
- **App lock:** `BiometricPrompt` (strong biometric or device credential). Re-locks after the chosen delay in the background. `setRecentsScreenshotEnabled(false)` while lock is on; optional `FLAG_SECURE`.
- **Lock screen:** a public notification version ("n new messages") when previews are hidden.
- **Backups:** AES-256-GCM with a key derived from the user's password via PBKDF2-HMAC-SHA256 (at least 600,000 iterations, random salt). The file is versioned. It is written only through the system file picker.
- **Clipboard:** copied codes are marked sensitive.
- **Dependencies:** kept to a minimum and listed in the README with licenses.

## 12. Reliability and error handling

- Existing messages appear immediately after setup, because they already live in Android's provider. No import step.
- The receive path writes first, and notifies even if later steps fail. A crash in parsing or Room never drops an SMS.
- Sends that fail show the red "!". There's no automatic retry loop, to avoid double-sending.
- If Bubble loses the default SMS role (the user picks another app), it shows the welcome screen with "Bubble is no longer your SMS app" and a button to restore it. Nothing is deleted.
- Exact alarms re-arm after reboot and update. Missed schedules (phone was off) send once on boot and are marked "sent late".
- Auto-deletion is on by default (codes after 24 h, promos after 30 days). It only removes messages classified into that category with no user override. Before the first cleanup of each kind, Bubble asks once with the delete-confirmation sheet (screen 27, e.g. "Delete 6 codes older than 24 h?"). Cleanups stay paused until the user says yes. Every deletion is listed in a local log in Smart inbox settings.

## 13. Testing and "don't break the UI"

- **Screenshot tests (Roborazzi on Robolectric)** for all 34 screens and states, at 360×800dp and 412×915dp, at font scale 1.0 and 1.3, plus a Bangla-content variant of the inbox, chat and notifications. The first golden images are compared side by side against `design/screens.html` and approved by the owner. After that, CI fails on any pixel change until new goldens are approved in the same PR.
- **Unit tests:** smart parsers (with the corpus), Bangla digit normalisation, part-count wrapper, schedule and repeat maths, block rules, backup encryption round trip, deletion windows.
- **Robolectric integration:** repositories against a fake Telephony provider, and the receiver's "insert before notify" order.
- **Device checks (owner's OPPO phone plus one stock-Android emulator):** become default, receive a real SMS while Bubble is killed, OTP copy from the notification, send on each SIM, multipart Bangla send, group MMS, lock, schedule across a reboot. The emulator can inject incoming SMS with `adb emu sms send`.
- **CI gates on every PR:** build, unit tests, `verifyRoborazzi`, Android lint, the no-INTERNET manifest check.

## 14. Repo, delivery and releases

- **GitHub:** `Saif64/bubble`, public, GPL-3.0. README with screenshots, an install guide for friends, and a privacy statement.
- **Application ID:** `io.github.saif64.bubble`.
- **Releases:** pushing a `v*` tag builds a signed APK in GitHub Actions (the keystore is held by the owner and stored as repo secrets) and attaches it to a GitHub Release with notes. Friends install the APK, then track updates with Obtainium. Bubble itself never checks for updates, because it has no internet.
- **Commit style:** Conventional Commits (`feat(inbox): …`), one concern per commit. The owner reviews every PR, and `main` is protected.

## 15. Build order (vertical slices, each one PR of 10 files or fewer)

0. **Skeleton:** Gradle project, design tokens, floating components, Roborazzi harness, CI with the no-INTERNET check. The app shows the welcome screen.
1. **Default SMS app plus read-only inbox:** role request, the required manifest components (stubs), and the thread list from the provider with the pinned grid.
2. **Chat read plus send SMS:** bubbles with tails, composer, dual-SIM send, sent/delivered/failed states, retry.
3. **Receive plus notifications:** the receive path from §8, notification channels, inline reply, mark read.
4. **New message sheet:** contact search, chips, raw numbers, SIM pick.
5. **Profile, pins, mute, block:** per-person colour and sound.
6. **Smart inbox:** classifier, filter menu, Codes and Money screens, copy-code everywhere.
7. **Search:** FTS index, Bangla-safe.
8. **Interactions:** long-press menu, reactions (sent as text by default), swipe actions, select mode.
9. **Scheduling:** send later, repeat, scheduled list, boot re-arm.
10. **Privacy:** app lock, hidden previews, screenshot block, blocking UI.
11. **Appearance:** theme, colours, text size, wallpaper, app icon.
12. **MMS:** spike plus ADR, then receive and send, group chat, the + sheet, photos.
13. **Backup and restore.**
14. **Release pipeline and README** (can run any time after slice 3).

Slices 0–3 make Bubble usable as a daily SMS app. Everything after builds on that.

## 16. Who decided what

**Decided by the owner:** native Kotlin + Compose · Android 13+ · English UI, with Bangla SMS fully supported · GPL-3.0 · public GitHub repo from day one · Lucide icons · iOS-faithful inbox (A) · iOS tails (A) · floating rounded buttons everywhere · all 34 screens and states and their features as shown · no RCS · sideloaded, never commercial.

**Decided by Claude (owner, please check):** Telephony provider as the only message store with Room for extras (approach A) · single module, manual DI · Roborazzi for UI locking · system font · FTS4 with `remove_diacritics=0` · codes copied as ASCII · money stored as poisha · AES-GCM with PBKDF2 backups · `USE_EXACT_ALARM` for schedules · Conventional Commits · app ID `io.github.saif64.bubble` · reactions sent as text by default using iOS wording (`Loved “…”`; Settings lets you keep them local) · call button opens the dialer rather than calling directly · contacts are never edited inside Bubble · slice order above.

**Left to the builder:** exact library versions (verified against official docs at plan time) · Compose navigation library choice · internal package and class names · animation timings within the M3 Expressive motion scheme · the MMS parser choice (after the spike).

## 17. Owner answers to open items (2026-12-06)

1. **Bubble text contrast:** keep the approved `#30D158` with white text by default, and add a "High-contrast bubbles" switch in Appearance (off by default). Custom colours still flip to black text automatically when white would be unreadable.
2. **Auto-deletion defaults:** on as mocked (codes after 24 h, promos after 30 days), with a one-time confirmation before the first cleanup of each kind and a local deletion log.
