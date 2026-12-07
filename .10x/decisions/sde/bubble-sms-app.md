# SDE · bubble-sms-app

## Slice 0 (2026-12-06): PR #1 (0a) and PR #2 (0b, stacked)

**Built**
- Gradle 9.9.3 wrapper (checksum pinned); AGP 9.5.3 with built-in Kotlin, aligned to 2.5.0 by the Compose compiler plugin; version catalog.
- `:app` (`io.github.saif64.bubble`, minSdk 33, compileSdk 37.1, targetSdk 37), edge-to-edge activity.
- `check<Variant>NoInternet` gate via `SingleArtifact.MERGED_MANIFEST`, proven by a negative check.
- Roborazzi harness with goldens in `app/src/test/screenshots`; CI with build, tests, screenshots, lint, gates, and ktlint 1.8.0 (checksum-verified).
- `BubbleColors`, `BubbleShapes`, `BubbleType`, `BubbleTheme` (always black); `BubbleIcons` (Lucide `lucide_ic_*` drawables).
- `WelcomeScreen` (screen 11) with 5 goldens; `MainActivity` shows it.

**Deviations from the plan**
- `compileSdk` is **37.1** (`release(37) { minorApiLevel = 1 }`): Compose BOM 2026.12.00 (Compose 1.13.1) requires it. Gradle installed SDK Platform 37.1 under the already-accepted SDK license.
- **Robolectric tests render on SDK 35** (`app/src/test/resources/robolectric.properties`): Robolectric 4.18.1 needs Java 21 for SDK 36 and 37, and the toolchain is Java 17. Moving to Java 21 later lets tests move to 37.
- `createComposeRule` comes from `androidx.compose.ui.test.junit4.v2` (the v1 one is deprecated).
- `settings.gradle.kts` landed in Task 1 (the plugin repositories were needed to resolve the root plugins), and `include(":app")` in Task 2.
- **Floating components** (`FloatingCircleButton`, `FloatingPill`) moved to slice 1, where the inbox first uses them, so no unused code ships.
- Added `.editorconfig` (ktlint official style plus a `@Composable` naming exemption) and a ktlint checksum pin (security review finding).

**Tech debt**
- `WelcomeScreen(onSetDefault = {})` is a no-op until slice 1 (marked `shortcut:` in `MainActivity`).
- GitHub Actions are pinned by major tag, not commit SHA (low risk; see the security review).

## Slice 6a (2026-12-06, Logic track): smart classifier, on `main`

**Built** (`app/src/main/kotlin/io/github/saif64/bubble/smart/`, pure Kotlin, no Android imports, no logging)
- `SmartClassifier.classify(sender, body, isKnownContact, hasOutgoing): SmartResult(category, code, amountMinor, direction)`. Order Codes → Money → Promos → Unknown → People; overrides and block rules stay with the caller.
- `normalizeDigits(text)`: public, Bangla `০–৯` → ASCII, same length, so slice 7 search can use it on index and query.
- `CodeExtractor`: 4–8 digits or `123 456` / `123-456` within 40 chars of `code/OTP/PIN/verification/one-time/কোড/ওটিপি/পিন/ভেরিফিকেশন`. Rejects amounts, times, dates, decimals, masked accounts, hotlines (`call 16247`), TrxIDs, USSD and "promo/voucher/zip code".
- `MoneyParser`: `Tk`/`Tk.`/`BDT`/`Taka`/`৳` before or `টাকা`/`Tk`/`/-` after; lakh and international commas; exact poisha (`12.345` → no amount rather than a guess); skips fee/charge/VAT/balance amounts; direction from the first in/out verb (English and Bangla).
- `Senders`: MFS, bank and OTP-service IDs compared as lowercase letters and digits; any ID containing "bank" counts as a bank.

**Decisions within the spec**
- "Known OTP sender format" = a known bank, MFS or OTP service may have the code further than 40 chars from the keyword, or use wording such as "valid for 3 minutes" instead. This keeps bank OTPs that quote an amount out of Money.
- A money sender's SMS with offer wording and no transaction marker (TrxID, balance, "successful", সফল) is a Promo, so bKash/Nagad offers don't add to Money totals.
- "No reply possible" = alphanumeric sender or a numeric short code of up to 6 digits.
- Regexes avoid repeated groups: Java's engine recursed per repetition and threw `StackOverflowError` on a 60k-char body (caught by a test).

**For the UI track (6b)**
- Spec order puts Codes before People, so a saved contact texting "Gate code 4821" is a Code and would be auto-deleted after 24 h. Consider skipping auto-delete for known contacts.
- Catch any `Throwable` from `classify` in the receiver and fall back to People (spec §8 step 3); none is expected.

## Slice 12a (2026-12-06, Logic track): MMS PDU codec, on `main`

**Built** (`app/src/main/kotlin/io/github/saif64/bubble/sms/mms/`, pure Kotlin, no logging). Choice and spike evidence: ADR-006.
- `MmsPduParser.parse(pdu: ByteArray): MmsPdu?` returns `NotificationInd(transactionId, contentLocation, from, subject, messageSize)` or `RetrieveConf(transactionId, messageId, from, to, cc, subject, date, contentType, parts)`. Malformed input or other message types give `null`; it never throws. Addresses lose their `/TYPE=PLMN` suffix.
- `SendReqComposer.compose(transactionId, to, parts, subject = null): ByteArray` writes an MMS 1.2 `m-send-req`: insert-address From, one To per recipient (numbers become `+digits/TYPE=PLMN`, e-mail kept), Message-Class Personal, `multipart.related` with a generated SMIL first part (`start=<smil>`). Parts get a default name (`text_N.txt` / `part_N`) and Content-ID when none is given. It throws `IllegalArgumentException` for no recipients, no parts, or an address with no digits and no `@`.
- `MmsPart(contentType, data, charset, name, contentId, contentLocation)`, `MmsPart.text(String)` for UTF-8 text, and `part.text()` to decode.

**Decisions**
- Encoded strings with a charset are bounded by their length rather than a NUL, so UCS-2/UTF-16 subjects survive.
- No Date, Delivery-Report or Read-Report headers in `m-send-req` (all optional; the MMSC stamps the date). Add Delivery-Report when the "Delivery reports" setting is wired.
- The part-count check (`count <= remaining / 3`) stops a hostile PDU from allocating a huge list.

**Not handled (see ADR-006):** Content-Transfer-Encoding parts, nested multiparts (one opaque part), charsets other than UTF-8, US-ASCII, ISO-8859-1 and UTF-16. Not tested against real carrier PDUs: no phone connected.

**For the UI track (12b):** pass `transactionId` from an injected random source ("T" plus hex). Use `RetrieveConf.from + to + cc` minus the phone's own number for group membership. Write `contentType` to `ct_t` and each part to `content://mms/part`.

## Slice 13a (2026-12-06, Logic track): backup format, on `main`

**Built** (`app/src/main/kotlin/io/github/saif64/bubble/backup/`, never logs content)
- `Backup.write(out, password, createdAt, sms: Sequence<BackupSms>, mms: Sequence<BackupMms>): BackupInfo` and `Backup.read(input, password, onSms, onMms): BackupInfo`. Both stream, and both close the stream they're given. Records mirror the provider: `BackupSms(address, body, date ms, dateSent, type, read, subId)`, `BackupMms(from, to, subject, date s, box, read, subId, parts)`, `BackupPart(contentType, name, charset, data)`.
- Plaintext is a zip: `manifest.json` (`format`, `version` 1, `createdAt`), `sms.jsonl`, `mms.jsonl` (part bytes base64). Unknown entries are skipped, so later versions can add `extras.jsonl` (pins, schedules, block rules) without breaking v1 readers.
- Container: `BUBBLEBK`, version, iterations, 16-byte salt, 7-byte nonce prefix, then 64 KiB segments sealed with AES-256-GCM under nonce = prefix ‖ index ‖ last flag, with the header as AAD (the STREAM construction, as in Tink's streaming AEAD). The key is PBKDF2-HMAC-SHA256 at 600,000 iterations. The reader rejects iteration counts outside 600,000–10,000,000 before deriving a key.
- Errors: `BackupPasswordException` (wrong password or changed file; GCM can't tell them apart), `BackupFormatException` (not a backup, newer version, cut short, damaged JSON).
- `dedupeKey(address, date, body)` and `mmsDedupeKey(addresses, date, text)`: 128-bit SHA-256 hex. `+8801…` and `01…` match; sender IDs ignore case.

**Decisions**
- **Segmented GCM instead of one GCM pass:** Android's GCM buffers the whole message until the tag, so a backup with photos would need hundreds of MB of heap. Segments keep memory at 64 KiB and still catch reordered, dropped or cut-off data (tests cover each).
- **A failed write is never sealed:** `EncryptingOutputStream.abort()` skips the final segment, so a half-written file can't restore as if it were complete.
- **`org.json` (platform) for JSONL:** no new dependency. `BackupTest` runs on Robolectric for it; the crypto and dedupe tests are plain JVM.

**For the UI track (13b)**
- Write through the system file picker's `OutputStream`. On any exception, delete the file. Clear the password `CharArray` afterwards.
- `read` can hand over records before it finds damage later in the file. Insert only records whose dedupe key isn't already in the provider, so a retry is safe.
- Filter out photo parts before calling `write` when "Include photos" is off.
- Not verified: PBKDF2 time on the owner's phone (about 0.5 s per derive on this Mac's JVM). Run it off the main thread.

## Slice 2 (2026-12-06, UI track): chat, on `main`

**Built**
- `design/MessageBubble.kt`: 18dp bubble sized like CSS fit-content (up to 76% of the thread plus padding). The tail is the mockup's CSS as a path (bubble + 20×18 nub − 26×20 cut), so it stays transparent over wallpapers. Reaction badge (32dp incl. 2dp ring) hangs 16dp out and 14dp up and adds 14dp of room above. Looks: normal, dimmed (failed or pending, 0.75 like CSS opacity), scheduled (1.5dp dashed).
- `chat/ChatRows.kt`: `chatRows()` turns a thread into stamps, bubbles, Delivered/failed lines and the info card; `simFor()` picks the SIM. 11 unit tests, including one that rebuilds the Chat mockup's rows.
- `chat/ChatScreen.kt` + 5 goldens (412×915, 360×800 at 1.3, Bangla, screen 4 states, composing with SIM pill and counter). `chat/ChatViewModel.kt`, `chat/ChatRoute.kt`. `Navigation.kt`: `BackStack` saved as route keys plus a `SaveableStateHolder` (no navigation library).
- `SmsParts` (`SmsMessage.calculateLength`), `Sim.slot`, `Message.dateSent`. `SentStatusReceiver` writes `date_sent` when delivery is confirmed (QKSMS does the same), which is what the info card's Delivered time reads.
- Tokens `Surface3`, `TextBright`, `TextSoft`, `IconSoft`.

**Checked against the mockup** (rendered at 300×640, 3x, same as a `w300dp-h640dp` Robolectric render): every element's top and bottom edge within 0.6dp; wrapped bubbles exact (12.0–245.3dp); tails, badge and dashed border match when zoomed. The remaining width differences come from the font (SF in the mockup, Roboto in the app), which the Inter switch addresses next.

**Decisions where the mockup is silent or quirky** (owner: say if any should change)
- "Not delivered · Tap to try again" and "Sends … · Edit" are **grey**, because the approved render shows them grey (`.meta` comes after `.red`/`.grn` in the CSS, so it wins). The class names suggest red and green were intended; flipping is a one-line change.
- In the mockup, the failed bubble wraps "now" onto a second line and its "!" has a dark band. Both are CSS artefacts (a percentage max-width inside a shrink-wrapped row, and the tail's black cover box). The app keeps the 76% rule and draws no band.
- Run spacing as rendered: 2dp within a run, 8dp + 2dp between runs, 10dp before a failed message. A new date stamp after more than an hour. Only the first stamp says "SMS · ".
- Runs also end where a status line or the info card sits under a message, and a failed message is a run of its own (as in screen 4).
- Received messages put the reaction badge top-right (a mirror of the mockup's sent case).
- Pending (outbox) messages are dimmed like failed ones, with no label.
- The part counter ("96/134 · 2 SMS") is a pill above the field on the right, opposite the SIM pill. No mockup shows it.
- SIM pill: the last SIM is read from the thread's newest outgoing message, so `thread_prefs.last_sub_id` isn't needed. A tap switches to the next SIM rather than opening a menu.
- Swiping a message left by 48dp toggles its info card. Screen readers get it as a custom action. For received messages the card shows Received, To (SIM) and Parts.
- The field's mic launches the system speech recogniser. Profile (slice 5) and + (slice 12b) taps do nothing yet (`shortcut:`).

**Tech debt**
- Chat ViewModels live in the activity's store, keyed by thread, until the activity finishes (`shortcut:` in `ChatRoute`).

**Not verified (no device):** keyboard insets and keeping the newest message in view, the swipe gesture, dialer and speech intents, real send/delivery on both SIMs, and Bangla shaping on the phone.

## Inter font (2026-12-06, UI track): owner request, on `main`

**Why:** the mockups rendered in SF Pro (`-apple-system` on the owner's Mac) and the app in Roboto, so they could never match. SF Pro can't ship in an Android app, so both now use Inter (OFL-1.1), the closest open match.

**Built**
- Inter 4.1 static TTFs (400, 500, 600, 700, 800) in `app/src/main/res/font/` and, under their original names, in `design/fonts/`. The OFL text is in `design/fonts/LICENSE-inter` and, because `res/font` accepts only font and XML files, in `app/src/main/assets/licenses/LICENSE-inter.txt`, so it ships in the APK.
- **Checksum:** GitHub publishes no digest for `Inter-4.1.zip` (`digest: null`; the asset predates GitHub's asset digests). The zip was verified against Homebrew's `font-inter` cask SHA-256 for the same URL (`9883fdd4a49d4fb66bd8177ba6625ef9a64aa45899767dde3d36aa425756b11e`), which the coordinator accepted.
- `Inter` font family; `BubbleType.Default` (Inter 14, CSS "normal" line height) provided as `LocalTextStyle`; Material's typography in Inter. Bangla falls back to the system font (Bangla goldens checked).
- Mockups: `@font-face` for the same files, `font-family: Inter` on the phone frame. `capture_screenshots.py` injects `<base href>` so `fonts/` resolves from its temp copy (captures checked: bubble widths match the Inter render, not SF).

**Fidelity pass on every screen built so far** (each compared at 300×640 with the re-rendered mockup; edges now within 0.7dp)
- Metrics from the font file: line height "normal" = 1.2100 em (hhea = typo = win, so Chrome and Android agree), x-height 0.5459 em.
- Type tokens follow the CSS: large title 30sp/800/−0.5, preview 13sp at 1.3, others at "normal" line height. Welcome title 32sp/800 without letter spacing; No-longer-default body at 1.4.
- Floating surfaces: CSS shadow (`dropShadow` 18dp blur, 6dp down, 75% black), the inner top highlight (`innerShadow`, 6% white), and a one-pixel edge (CSS 0.5px snaps to one device pixel). Separators are hairlines for the same reason.
- Inbox: top bar and title positions, 8dp row bottom padding with the avatar centred, 17dp unread dot (13dp + 2dp ring), dot on the name's x-height middle, 11sp pinned names, bottom bar 14dp from the edges, 10dp gap and 18dp from the bottom.
- Welcome: logo glow as the CSS `0 12px 40px` shadow. No longer default: 120dp top spacing.

**Decision for the owner:** inbox previews are now **one line**, as the approved mockup renders them (`white-space: nowrap`). Spec §7 says "2-line preview"; flipping back is `maxLines = 2`.

**Known differences:** emoji (Apple in the mockup, Noto in the app); CSS sizes floating controls 1px larger than declared (content-box border); avatar colours and initials depend on the contact, not on the mockup's sample photos.

## Slice 3 (2026-12-06, UI track): receive + notifications, on `main`

**Built**
- `AppGraph.onSmsReceived`: thread id, then `SmartClassifier` (any throwable files the SMS under People), then `Notifier`. Runs after the write-first insert, as before.
- `notify/Notifier`: channels `messages` (high), `codes` (high), `money`, `promos` (low, silent), `unknown`, `other`. One `MessagingStyle` notification per thread with its unread texts (up to 8), a long-lived conversation shortcut (`thread/<id>`, so Android's conversation settings give per-person sound and priority), and the contact photo or a coloured initial as the person icon. Visibility private with a public version "n new messages".
- Actions as in screen 13: Codes → "Copy 482913" + Mark read; People and Unknown → inline Reply ("Reply to Rafi…") + Mark read; others → Mark read. The code is bold; a money alert starts with "Received ৳2,500 · " (`taka()`, lakh grouping).
- `NotificationActionReceiver` (not exported): copy marks the clip `EXTRA_IS_SENSITIVE`; reply sends on the thread's remembered SIM; every action marks the thread read and clears it. Work runs on `AppGraph.scope` under `goAsync()`.
- A failed insert posts "Message couldn't be saved" with the sender and full text (and Copy for codes). A failed send posts on Other; tapping opens the chat.
- Tapping a notification or shortcut opens the chat (`MainActivity.openThread`). The open chat's texts aren't announced, and opening a chat clears its notification.
- 8 Robolectric tests (`NotifierTest`), taka formatting tests.

**Decisions**
- Classification is wired here rather than in 6b, since the channel depends on it. The receiver still runs on the main thread (provider calls take milliseconds); only the action receiver uses `goAsync()`.
- Copy also marks the thread read and clears the notification (the code has been used).
- Screen 13's money line "Received ৳2,500 · Balance ৳8,140" is approximated as the amount followed by the SMS itself: the parser doesn't extract balances.
- No golden: notifications are drawn by the system.

**Not verified (no device):** heads-up, lock-screen public version, conversation section and shortcut, inline reply sending, clipboard hiding the code, timing from broadcast to notification (budget 300 ms).

## Slice 4 (2026-12-06, UI track): New message, on `main`

**Built**
- `newmessage/`: `NewMessageScreen` (the "New message" mockup: sheet 24dp under the status bar, grab handle, close button, To field with chips and +, CONTACTS list, composer), `NewMessageViewModel`, `NewMessageRoute`. 3 goldens; compared at 300×640 (every edge within 1.3dp).
- `ContactLookup.search()` (`Phone.CONTENT_FILTER_URI`, so names and numbers match; sorted with `Collator`) and `picked()` for the system picker. `carrierOf()` labels Bangladeshi numbers by prefix (GP, Robi, Airtel, Banglalink, Teletalk).
- `chat/Composer.kt`: the composer, SIM pill, part counter and `rememberVoiceInput()` now serve both a chat and this sheet.
- `Route.NewMessage(to, body)`, `BackStack.replaceTop()` (sending swaps the sheet for the new chat), `MainActivity.routeOf()`: `SENDTO`/`VIEW` with `sms:`/`smsto:` (recipients, `?body=`, `sms_body`) and a `text/plain` `SEND` share target.

**Decisions**
- Tapping a chip removes it. Done on the keyboard turns a typed number into a chip. The + opens Android's contact picker, which grants access to the one number chosen.
- Two or more recipients can be chosen, but sending waits for group MMS (slice 12b; `shortcut:` in the ViewModel).
- A new message starts on the default SMS SIM; the pill switches it. Looking up an existing thread's last SIM would create an empty thread in the provider just by asking.
- The sheet's 52/44 heights follow CSS content-box sizing (min-height excludes padding).

**Not verified (no device):** keyboard behaviour in the To field, the contact picker, sharing text from another app, `smsto:` links from a browser.

## Slice 5 (2026-12-06, UI track): profile, pins, mute, block, on `main`

**Built**
- Room 2.8.5 with KSP 2.3.15 and the Room Gradle plugin (versions checked on Google Maven and Maven Central the same day). `bubble.db` version 1 holds `thread_prefs` (every column from spec §8, so later slices don't need a migration for it) and `block_rule`; the schema is exported to `app/schemas/`. KSP 2.3.15 works with AGP 9's built-in Kotlin.
- `ThreadPrefsRepository` (pin order, mute, bubble colour) and `BlockRepository` with `isBlocked()`: numbers match on their last ten digits (01…, 8801…, +880 1…), sender IDs ignoring case, words anywhere in the text ignoring case (Bangla included).
- Receive path: the receiver saves first, then hands over with `goAsync()` to `AppGraph.scope`, because block rules and mute read Room. Blocked texts and muted threads aren't announced; a failing check errs towards notifying.
- `profile/` (screen 1): header with "Mobile · GP · +880 1••• ••• 456" (`maskedNumber`), Call / Search / Mute / Pin, "Just for …" (bubble colour, notification sound), Photos & links, Block or Unblock, Delete conversation. Edit opens Android's contact editor (or a new contact with the number). The sound row opens Android's settings for this conversation, which also hold "always ring"; the row shows the chosen sound.
- `design/Sheets.kt` (bottom sheet, screen 27's confirm sheet), `design/Grouped.kt` (section header, group, row, row icon, segmented control), `privacy/BlockSheet` (screen 23).
- Chats draw your bubbles in the person's colour through `LocalOwnBubble`; text stays white on the approved green and otherwise flips to black below 4.5:1.
- Pinned threads fill the inbox grid in the order they were pinned (they stay in the list too, as in the mockup).
- Compared at 300×640: profile, block sheet and delete sheet within 1dp.

**Decisions**
- A bar that holds 48dp touch targets is pinned to the CSS height (39dp: a 38dp button plus its border); the targets overflow it, so the visible layout matches the mockup.
- CSS collapses adjacent vertical margins; spacing was taken from the rendered result, not by adding margins.
- Mute is a toggle (muted until unmuted). Deleting a conversation goes back to the inbox.
- Not wired yet (`shortcut:` in `ProfileRoute`): Search in chat (slice 7), the bubble colour picker (screen 24, slice 11), Photos & links and its count (screen 21, slice 12b).

**Not verified (no device):** Android's conversation settings page and sound title, the contact editor round trip, deleting a thread in the real provider, blocking on a real incoming SMS.

## Slice 8 (2026-12-06, UI track): interactions, on `main`

**Built**
- `chat/MessageMenu.kt` (screen 2): the chat blurs (3dp) under a 60% shade; the pressed bubble is lifted 1.04× in place with the reaction bar 4dp above and the menu 12dp below; the group shifts only as far as needed to stay on screen. Menu: Reply (focuses the composer), Copy, Copy code / Copy amount when `SmartClassifier` finds one (code copied as a sensitive clip, amount as plain digits), Forward (New message prefilled), Info (the info card), Delete (screen 27, then removed from the provider).
- Reactions (`chat/Reactions.kt`): the six tapbacks plus six more. By default they're sent as iOS text (`Loved “…”`, `Reacted 🔥 to “…”`), which iPhones show as tapbacks. `chatRows` turns those texts, sent or received, into a badge on the quoted message (iOS's "…" shortening matches) and hides the text itself. With Settings → Reactions → Keep on this phone, they're stored in `message_meta.reaction` instead.
- `bubble.db` v2: `message_meta` (all spec §8 columns) via `AutoMigration(1, 2)`; schema `2.json` exported.
- Settings in Preferences DataStore 1.3.0 (`SettingsRepository`): swipe actions, reactions as text, delivery reports (wired into sending).
- Inbox: select mode (screen 9: Done / "n selected" / All, 24dp title, green checks, floating Read / Pin / Mute / Delete bar; Pin and Mute toggle when everything chosen already is); long-pressing a chat starts it. `SwipeRow`: right and left actions from settings run past 64dp and spring back; Delete asks first; screen readers get both as custom actions.
- Settings (`settings/`): the main list (approved "Settings" screen), Swipe actions (screen 16) and Reactions pages; `Toggle` (`.tg`), `SettingsPage`, `Note`.

**Decisions**
- **Settings opens by long-pressing the inbox's "Messages" title** (owner's choice, 2026-12-06): the mockups have no Settings button. Screen readers get it as a custom action on the title.
- Rows of Settings pages that later slices build (Appearance, Notifications, Send from, Smart inbox, Privacy, Backup) don't open yet (`shortcut:` in `SettingsRoute`).
- Swipe-preview blocks keep their declared 64dp; the mockup renders them about 55dp because CSS flex shrinks them.
- Received reactions to a message older than the loaded thread stay as plain text.

**Not verified (no device):** the long-press gesture and haptics, swiping inside the scrolling list, focus and keyboard after Reply, iPhones showing Bubble's reaction texts as tapbacks.

## Slice 7 (2026-12-06, UI track): search, on `main`

**Built**
- `message_fts` (Room `@Fts4`, `unicode61` with `remove_diacritics=0`, `kind`/`provider_id` not indexed) in `bubble.db` v3 (`AutoMigration(2, 3)`, schema `3.json`). Text is stored with Bangla digits made ASCII (`normalizeDigits` from the Logic track); queries are normalised the same way.
- `SearchIndex.sync()`: adds SMS with an id above the highest indexed one and drops rows whose messages are gone. `AppGraph.keepSearchIndexed()` runs it at start and 500 ms after each change under `content://mms-sms/`.
- `matchOf()`: every word quoted and matched as a prefix, FTS syntax stripped. Tests on Robolectric's SQLite: "টিকেট" finds "টিকেটের", "জ্ঞান" finds "জ্ঞানের" (conjuncts and vowel signs stay inside the word), "৪৮২৯১৩" and "482913" find each other.
- `search/` (screen 10): field and Cancel at the top (keyboard opens with it), "CHATS · n" (name or number matches) and "MESSAGES · n" sections, newest first, the matching word bold white with the text before it shortened so it stays visible, and screen 28's layout for no results. Opened from the inbox's search pill, or from a profile's Search for that chat only.

**Not verified (no device):** indexing speed on a large real store (the first sync reads every SMS once), Android's own SQLite tokenising Bangla the same way as Robolectric's.

## Slice 6b (2026-12-06, UI track): smart inbox screens, on `main`

**Built**
- The indexer (`SearchIndex.sync`) also files every new received SMS in `message_meta` (category, code, amount in poisha, direction, sender): blocked number or word → `Blocked`, otherwise `SmartClassifier.classify` with "known contact" from contacts and "has outgoing" from one provider query per batch; any classifier failure files it under People. Texts from before Bubble get filed the same way on the first sync.
- `SmartRepository`: a chat's category is its newest received text's (switched-off categories count as People); codes and money lists; texts past their deletion window.
- Inbox filter menu (screen 6): All messages, People, Codes, Money, Promos, Unknown senders, Spam & blocked with counts. "All" leaves out Spam & blocked, and Promos while "Keep out of main inbox" is on; other filters retitle the inbox. Codes and Money open their screens; their filter button returns to the inbox with the menu open.
- Codes (screen 7): "482 913"-style digits, Copy (sensitive clip), "16216 · Login code · 8:30 AM" (`codeKind`), faded past the window. Money (screen 8): this calendar month's in/out with the in-share bar, rows "Cash In +৳2,500 · bKash · Today 9:12" (`moneyKind`).
- Smart inbox settings (screen 17), backed by new DataStore fields; `SettingsRepository.update()` changes several at once.
- Auto-deletion (spec §12): on opening the inbox, expired codes/promos are deleted, except the first time per kind, which asks with screen 27 ("Delete 6 codes older than 24 h?") and stays paused until yes. Each deletion is logged in Smart inbox settings.

**Decisions and gaps**
- The Scheduled filter line waits for slice 9.
- Auto-deletion runs when the inbox opens, not in a WorkManager job; a phone that never opens Bubble keeps old codes until it does.
- **Not built yet: "Move to People"** (the `category_override` from spec §8/§10). Screen 17's note mentions it; it's first on the remaining list.
- Money's month card is about 2.5dp shorter than the mockup: the ৳ sign comes from a fallback font whose line metrics differ between macOS and Android.

**Not verified (no device):** first-sync time with thousands of texts, classification quality on the owner's real SMS.

**Move to People (2026-12-06, follow-up):** `category_override(address, category)` in `bubble.db` v4 (`AutoMigration(3, 4)`). The owner chose the select-mode bar: while the inbox is filtered to a smart category, select mode's floating bar adds "People". It saves the override for each chosen chat's senders and refiles their past texts at once; the indexer applies overrides before block rules and the classifier (spec §10 order).


## Inbox slowness fix (2026-12-07)
Measured on an API 37 emulator with 11k SMS + 11k MMS in 460 chats and 300 contacts (the owner's phone wasn't connected):
- **Root cause 1:** `MainActivity` and `ProfileViewModel` cleared the whole contact cache on every resume, so the next inbox load ran one `PhoneLookup` per chat: 824 ms of an 880 ms load (warm cache: 0–3 ms). Now `ContactLookup` watches the contacts provider and drops the cache only when contacts change; `version` makes the inbox reload then. The profile forgets just its own number.
- **Root cause 2:** after the inbox was off screen for >5 s, its state restarted and every tap (filter menu, selection) waited behind the full reload: filter menu 0.8–1.2 s. The conversation list and categories now keep their last value across restarts (`keepLast`), so the filter opens in ~50 ms and the reload runs behind it.
- Not changed: every provider write still reloads the inbox (conflated, ~30–70 ms warm on the emulator). Re-measure on the phone before touching it.
- **Root cause 3 (crash):** `MessageMetaDao.classified()` crashed with "Couldn't read row 4519 … from CursorWindow" on the emulator (17,475 classified rows, more than one 2 MB cursor window, read while the indexer writes). `@Transaction` on the large reads (`classified`, `inCategory`, `MessageFtsDao.ids`), as Room documents for this case. Couldn't reproduce on demand under a stress of 36 incoming texts, before or after; no crash in 9 launches after.
- **Cleanup prompt removed (owner):** nothing is deleted automatically unless a window is chosen in Smart inbox settings. Windows default to Never; `deletionWindow()` carries over a v1.0.0 window only if the user had agreed to it (new keys `code_window_hours`, `promo_window_days`).
