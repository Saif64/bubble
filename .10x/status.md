# Bubble · status

**Phase:** v1 build in progress in three parallel tracks (UI, Logic, Release; see `handoff.md`), straight to `main`. Device QA when the whole app is done, then release v1.0.0.
**Updated:** 2027-01-01

**Play Store (2026-12-15):** planned, not started; the owner does it on the weekend. Four repo fixes, then Play Console: `plans/2026-12-15-play-store-release.md`.

**Next to bubblePhone (2026-12-15):** the apps won't sync. Two small changes agreed, nothing built: open the existing chat when another app asks to text someone, and block numbers through Android's list. `specs/2026-12-15-bubble-with-bubblephone.md`.

**v3 (2027-01-01):** the text reading and the MMS codec are in Rust (ADR-017), and so are all the screens, in the same look (ADR-018 has the measurements). Left: the owner's phone, and an MMS from a real carrier.

**v2.8 (2026-12-22):** eight of nine features read from the texts on the phone (paid services, money with a person, what a code is for, needs a reply, Banglish search, clean up, bank fees, money file), one PR each: `specs/2026-12-22-bubble-v26-nine-features.md`, `decisions/sde/bubble-v28.md`. Left: the owner's phone and real texts; the wording rules come from typical texts only.

**v2.2 (2026-12-15, branch `v2.2`):** notifications in Bubble's look and Hide message, built and released as `v2.2.0`: `specs/2026-12-15-bubble-v22-design.md`, ADR-014, ADR-015. Left: an independent code review (started, stopped to release sooner) and the owner's phone.

**v2.1 (2026-12-15, branch `v2.1`):** spec `specs/2026-12-15-bubble-v21-design.md`, ADR-011. Built and released as `v2.1.0`: 63 ms of CPU per text against 97 (v1.0.2) and 145 (v2.0.0). QA: `decisions/qa/bubble-v21.md`. Left: the owner's phone.

**v2 (2026-12-13, branch `v2`, not `main`):** spec `specs/2026-12-13-bubble-v2-design.md` approved. Built: slices 1–7 on `v2` (`decisions/sde/bubble-v2.md`). CI command green on JDK 17. Since: pinned card grid for any chat, People as a list with See all, long-press menu, Mark read, mute icons, restricted-settings guide on welcome. Left: ktlint 1.8.0, device QA.

**v1.0.1 (2026-12-07):** inbox speed (contact cache, taps no longer wait for reloads), a smart-inbox read crash, no automatic deletion without a chosen window, and the motion slice (spec `specs/2026-12-07-bubble-motion-design.md`, ADR-007: one spring, header on frame one, name flight, predictive back, rising texts). QA: `reviews/2026-12-07-qa-report.md`.
**Diagnosed (2026-12-07, phone):** chats looked short because Android splits one sender into a thread per spelling (City AMEX: 5 threads). Fixed by ADR-008 sender merge in v1.0.2, with pinned chats out of the list and the glimpse above unread pinned chats (owner). Device QA of v1.0.1 on the phone.

| Phase | State |
|---|---|
| 0 Brainstorming | ✅ Spec approved: `.10x/specs/2026-12-06-bubble-sms-app-design.md`; visual spec `design/screens.html` (34 screens) |
| 1 Strategy | ✅ Build, not buy; v1 = slices 0–14; success = 2 weeks of daily use with zero missed OTPs |
| 2 Design | ✅ ADR-001 to ADR-005 |
| 3 Planning | ✅ Slice table in `decisions/engineering-manager/`; slice 0 plan in `plans/` |
| 4 Implementation | Slice 0 done: [PR #1](https://github.com/Saif64/bubble/pull/1) (Gradle + CI + gate), [PR #2](https://github.com/Saif64/bubble/pull/2) (tokens + icons + welcome, stacked on #1). Slices 1–14 not started. |
| 5 Verification | Slice 0: QA and security reviewed (`reviews/2026-12-06-*`). One medium finding fixed. Open: device check of insets. |
| 6 Delivery | Not started. Release pipeline is slice 14, after the daily-driver milestone (slices 0–3). |

| Slice | State |
|---|---|
| 0 Skeleton | ✅ On main (PRs #1, #2 closed after landing) |
| 1 Default SMS + inbox | ✅ On main: role request, required components, write-first receiver, live inbox, screen 29, launcher icon |
| 2 Chat + send | ✅ On main: `MessageBubble` (iOS tails as a real path, reaction badge), `ChatScreen` (Chat mockup + screen 4 failed/scheduled/info) with 5 goldens, `ChatViewModel` (runs, stamps, Delivered/failed lines, part counter, SIM pill remembered from the thread), saveable back stack inbox → chat, mark read, call via `ACTION_DIAL`. Compared with the mockup at 300×640: positions within 0.6dp; deviations in `decisions/sde/` |
| 3 Receive + notifications | ✅ On main: six channels (Messages, Codes high, Money, Promos silent, Unknown, Other), conversation notifications (MessagingStyle + long-lived shortcuts for per-person settings), Copy code (sensitive clip), inline Reply on the thread's SIM, Mark read, public "n new messages" version, unsaved-SMS and failed-send alerts, notification → chat. Smart classifier wired into the receive path |
| 4 New message | ✅ On main: sheet (mockup within ~1dp), To field with chips, live contact search (names and numbers, match highlighted, "Mobile · GP"), typed numbers, system contact picker, SIM pill, shared composer; sending opens the new chat. `SENDTO`/`SEND`/`VIEW` (sms:, smsto:, text share) open it prefilled. Group sends wait for 12b |
| 5 Profile, pins, mute, block | ✅ On main: Room 2.8.5 via KSP 2.3.15 (`bubble.db` v1, schema exported: `thread_prefs`, `block_rule`), contact profile (screen 1, within 1dp), pins in the inbox grid, mute, block sheet (screen 23) with Bangla word rules, blocked and muted texts stay quiet, delete confirmation (screen 27), per-person bubble colour in chats (text flips for contrast), per-person sound via Android's conversation settings. Colour picker waits for screen 24 (slice 11) |
| 8 Interactions | ✅ On main: long-press menu (screen 2: blur, lifted bubble, six tapbacks + more, Reply / Copy / Copy code / Copy amount / Forward / Info / Delete), reactions sent as iOS text and shown as badges both ways (or kept on the phone), message delete with screen 27, inbox select mode (screen 9) with Read / Pin / Mute / Delete, swipe actions (screen 16) per Settings, Settings main list (opened by long-pressing the inbox title, owner's choice), Reactions page, Delivery reports switch. DataStore 1.3.0 for settings; `bubble.db` v2 adds `message_meta` |
| 7 Search | ✅ On main: FTS4 `message_fts` (`unicode61 "remove_diacritics=0"`, Bangla digits stored as ASCII; `bubble.db` v3), kept in step by a provider observer (new ids added, removed ones dropped); search screen (screen 10, within 1.3dp) with Chats and Messages sections, prefix matching ("টিকেট" finds "টিকেটের"), match in bold white, empty state; from the inbox pill or a profile (one chat) |
| 6b Smart inbox UI | ✅ On main: every received SMS filed in `message_meta` by the indexer (classifier from the Logic track; blocked senders and words under Spam & blocked); filter menu (screen 6) with counts filters the inbox; Codes (7) and Money (8, this month in/out); Smart inbox settings (17: categories, deletion windows, promos out of the inbox, deletion log); auto-deletion asks once per kind with screen 27. "Move to People" in select mode while filtered (`category_override`, `bubble.db` v4) |
| 9 Scheduling | ✅ On main: exact alarms with boot re-arm, Send later sheet (long-press send, chats and New message), dashed bubbles, Scheduled list (screen 14, swipe to cancel) under the filter menu; a text that can't be stored stays as "Not sent" |
| 10 Privacy, 13b Backup UI | Moved to v1.1 (owner, 2026-12-07). Their Settings rows and word blocking are hidden; the backup format (13a) stays in the code |
| 11 Appearance | ✅ On main: Light/Dark/Black/Auto themes, accent and bubble colours with a colour wheel (also per person from a profile), text size, High-contrast bubbles, chat wallpaper (4 gradients or a photo, dim), six app icons. Wallpaper is global only (the profile mockup has no override row) |
| 12b MMS | ✅ On main: receive, store, show and send photos and contact cards (1:1), tap-to-download when a download fails, + sheet, Photos & links, quick replies page, Notifications and Send from pages. Not verified on a device |
| Group chats (screens 5, 22) | Moved to v1.1 (owner, 2026-12-07). A received group MMS lands in its sender's chat; group threads made elsewhere are read-only |
| 6a Smart classifier (Logic) | ✅ On main: `smart/` with `SmartClassifier.classify(sender, body, isKnownContact, hasOutgoing)`, Bangla digit normalisation, code extraction, money in poisha with direction, sender lists, 51 unit tests incl. a 46-SMS English/Bangla corpus. UI wiring is slice 6b |
| 12a MMS PDU codec (Logic) | ✅ On main: ADR-006 (own minimal Kotlin codec; AOSP as reference; Fossify `mmslib` and klinker rejected). `MmsPduParser.parse(bytes)` → `NotificationInd` / `RetrieveConf` / `null`; `SendReqComposer.compose(transactionId, to, parts, subject)` with generated SMIL. 24 tests on hand-built PDUs. Wiring is slice 12b |
| 13a Backup format (Logic) | ✅ On main: `Backup.write(out, password, createdAt, sms, mms)` / `Backup.read(input, password, onSms, onMms)`: zip of `manifest.json` + `sms.jsonl` + `mms.jsonl` inside a streamed AES-256-GCM container (PBKDF2-HMAC-SHA256, 600,000 iterations, random salt and nonce prefix, 64 KiB segments). `dedupeKey` / `mmsDedupeKey` for restore. 29 tests incl. wrong password, tampering, truncation, reordering. UI is slice 13b |
| 14 Release pipeline | ✅ Built, on `main`: `release.yml` (tag `v*` → signed APK → GitHub Release), optional signing block, all Actions pinned to commit SHAs, `RELEASING.md`, README Install. Not run live: waits on the owner (create keystore, add 4 secrets, bump version, tag `v1.0.0`; see `RELEASING.md`). Details: `decisions/devops/bubble-sms-app.md` |

**Blockers:** the owner says the UI still looks like Android, not iOS: spacing, font size and scaling (2026-12-07). Next step: agree a scaling approach with the owner (see `handoff.md`).

**Version control:** public repo `Saif64/bubble`, GPL-3.0. For v1 everything lands straight on `main` (owner decision): rebase onto `origin/main`, full CI command green, fast-forward push. Conventional Commit subjects, no attribution.

## v1.1 backlog (owner)

- Group chats (screens 5, 22), group MMS.
- App lock, Privacy & blocking page, word blocking.
- Backup & restore screen (the format is already built).
- Smoother Hero animation: the tapped item should fly to its new place, as Flutter's `Hero` does. v1.0.0's shared-avatar transition isn't smooth enough (owner, 2026-12-07).
