# Handoff

**Play Store (2026-12-15) · From:** DevOps · **To:** owner + next session, at home on the weekend. Start with `plans/2026-12-15-play-store-release.md`: ask its three owner questions, write ADR-012, then do the fixes in order. Nothing is built yet.

**v2.1.1, Hide message (2026-12-15) · From:** PM · **To:** owner + next session, same weekend. Scope and pitfalls: `specs/2026-12-15-bubble-v211-hide-message.md`. Ask its four questions, then write the design and get it approved before any code.

**Next to bubblePhone (2026-12-15) · From:** PM · **To:** next session. Two small, separate PRs: `specs/2026-12-15-bubble-with-bubblephone.md`. Opening the existing chat can start at once. Blocking through Android's list needs ADR-013 and a redrawn block sheet first, because Android deletes a blocked number's texts.

**v2.1 (2026-12-15) · From:** DevOps · **To:** owner. `v2.1.0` is released from the `v2.1` branch; `v2` and `main` are untouched. Next: check smoothness, reminders and "Not sent" on the phone, then profile the per-text cost.

**v2 (2026-12-13) · From:** SDE + QA · **To:** owner. All seven slices are on `origin/v2`; `main` is untouched. Next: device QA on the owner's phone, ktlint 1.8.0, then decide on merging to `main`. Records: `decisions/{sde,qa,security,dba}/bubble-v2.md`.

**v1.0.1 (2026-12-07):** shipped (motion slice + inbox fixes). v1.0.2: sender merge (ADR-008), pinned chats out of the list, glimpse. Next: device QA of v1.0.2 on the owner's phone (install from the GitHub Release). Sideloaded installs hit Android's restricted settings: App info → ⋮ → Allow restricted settings, then Set as default.

**From:** CTO (v1 delivery decision, 2026-12-06) · **To:** three parallel build tracks (UI, Logic, Release), each a fresh Sonnet session in its own git worktree.

Decision record: `.10x/decisions/cto/bubble-sms-app.md` § "v1 delivery".

## Rules for every track (owner's, non-negotiable)

**Read first:**
- `.10x/specs/2026-12-06-bubble-sms-app-design.md` (§6 tokens, §7 screens, §8 architecture, §9 Bangla, §10 smart rules, §11 security, §15 slices)
- `.10x/adrs/001`–`005`
- `.10x/decisions/{architect,staff-engineer,senior-engineer,sde}/bubble-sms-app.md`
- `.10x/status.md`
- `design/screens.html` (the approved UI)

**Workflow and commits:**
- No PRs for v1. Land on `main` like this: `git fetch origin && git rebase origin/main`, run the full CI command (`.github/workflows/ci.yml`) and ktlint 1.8.0, then `git push origin HEAD:main`. If the push is rejected, fetch, rebase and re-run. Never force-push `main`; never push tags.
- Small logical commits. Each one compiles. Conventional Commit subject only, e.g. `feat(chat): …`. **No `Co-Authored-By` or any attribution line.**
- No `@Suppress`, no lint baseline, no new compiler warnings, no skipped or deleted tests. Verify every library version against its official release page before adding it.
- `design/` is read-only.

**UI fidelity:** every screen must match its mockup in `design/screens.html`:
- Layout, spacing, sizes, colours, fonts and copy, using the tokens in `rust/src/app/look.rs` (spec §6).
- For each screen, render the mockup phone (copy the isolate trick in `design/capture_screenshots.py`, select by `<h3>` title, write to your scratchpad).
- Record Roborazzi goldens with `testing/Stage.kt` (`PHONE` / `PHONE_SMALL`, font 1.3, Bangla variants where text is shown), compare side by side, and fix until they match.

**Toolchain facts:**
- compileSdk 37; tests render on Robolectric SDK 35 (`app/src/test/resources/robolectric.properties`); JDK 17. Rust (ADR-017): `rustup` from rustup.rs, then `rustup toolchain install` in `rust/`; the NDK version is in `app/build.gradle.kts`.
- Screens are in Rust (ADR-018): `rust/src/ui/` is the toolkit, `rust/src/app/` the screens, `screen/` the Android side. What a page sends is packed by `record(…)` next to its state, and read in the same order by its `read` in Rust. `cargo test` opens every one of them without Android.
- Icons only through `rust/src/ui/icons.rs` (Lucide, all mapped).
- Built-in Kotlin (AGP 9): no `kotlin-android` plugin, no kapt. KSP for Room.

**Wrap-up of every slice:**
- Update the slice row in `.10x/status.md` and append to `.10x/decisions/sde/bubble-sms-app.md` (what was built, deviations), in a `docs(10x): …` commit.
- Report Verified (commands and results) / Not verified.
- No phone is connected; device QA happens after v1.

**Context:** when your context nears ~150K tokens, stop at a clean pushed commit, update your track's section below with exactly what's left, and say so in your report. The coordinator starts a fresh session.

## Track UI · owns every screen and the shared files
Owns: `MainActivity.kt` (navigation), `BubbleApp.kt` (`AppGraph`), `AndroidManifest.xml`, `res/values/strings.xml`, `design/*`, all screen packages. Builds in spec §15 order. Each slice includes its mockup screens, its goldens, and its settings page:

**Progress (2026-12-06):** slices 2, 3, 4, 5, 8, 7 and 6b (with Move to People) are on `main`, plus the owner's Inter font switch (app and mockups) and a fidelity pass on every earlier screen. Settings opens by long-pressing the inbox title (owner's choice). Details: `decisions/sde/bubble-sms-app.md`. Tools for comparing with the mockups: render a phone with the isolate trick at 300×640 and 3x, and a temporary Robolectric test at `w300dp-h640dp-night-xxhdpi` with a 27.73dp top spacer (the mockup's status bar).

**Owner feedback (2026-12-07), read this first:** "the UI still doesn't look exactly like the mockup. The spacing, font size, scaling make it look like Android, not iOS." The fidelity work so far matched the mockup's CSS 1px = 1dp, checked at 300×640. But the mockup phone is 300px wide, while real phones are 360–412dp, so on the owner's phone everything is proportionally smaller and sparser than in the mockup. Likely fix to propose: scale the design by screen width (e.g. width / 300, or to iPhone's 390pt), not 1:1. **Ask the owner before changing it**, then re-check every screen on the device, not only in goldens.

**Owner decision (2026-12-07): iPhone sizing.** Every size is mockup px × **1.3**, as if every phone were a 390pt iPhone (title 32→~42, row names 15→~20, 38dp buttons → ~49dp). Implement it once, in `BubbleTheme`: provide `LocalDensity` as `Density(density = system.density * 1.3f, fontScale = system.fontScale)` so the user's text-size setting still applies, instead of editing screens. Then:
- Check that window insets, touch targets and sheets still behave.
- Re-record every golden and compare with the mockup rendered at CSS `zoom: 1.3` (a 390px-wide phone) on a `w390dp-h844dp` Robolectric config.
- Update spec §6 with a "Scale: mockup px × 1.3" row.

Device checks happen in final QA; no phone is connected now.

**Owner decision (2026-12-07): privacy (slice 10: app lock, Privacy & blocking page) and backup UI (13b) are v1.1, not v1.0.**

**Owner decision (2026-12-07): group chats are v1.1.**

**All v1.0 slices are on `main` (2026-12-07). Next: device QA, then the version bump and tag.**

**Unfinished (done 2026-12-07):** slice 9 scheduling is on the local branch `wip/slice-9-scheduling` in this worktree (commit `e3eff2d`, not pushed, doesn't compile). It has `scheduled_message` (`bubble.db` v5), `Scheduler` (exact alarms, boot re-arm, repeat maths with tests), `ScheduleReceiver`, manifest permissions, labels with tests, the Send later sheet, long-press send in the composer and scheduled bubbles in `ChatViewModel`. Still missing: `ChatRoute` (the sheet overlay, date/time pickers, new `ChatViewModel` parameters), the Scheduled list (screen 14) and its filter-menu entry, scheduling from New message.

**Left, in order:**
1. The scaling feedback above.
2. Finish slice 9 from the WIP branch.
3. **Slices 10, 11:** privacy (12, 18 + the Privacy entry for the block sheet), appearance (Appearance, 24 custom colour wired to the profile's Bubble colour row, 25, 26, high-contrast switch).
4. **Slices 12b, 13b:** MMS receive and send (group sends are blocked in New message until then), group chat (5), + sheet (3), photos and links (21, and the profile row's count), members (22), backup UI (19).
5. **Remaining:** Notification settings (15), Quick replies (20), Send from page, Appearance row value, empty states (28) for Codes and Scheduled.

**Original order:**
1. **Finish slice 2:**
   - `MessageBubble` with iOS tails on the last bubble of a run, 2dp within a run and 8dp between runs, reaction badge with room above.
   - `ChatScreen` ("Chat" mockup plus screen 4 states).
   - `ChatViewModel`: runs, `chatStamp`, Delivered and "Not delivered · Tap to try again" meta, part counter via `SmsMessage.calculateLength` once there's more than one part, SIM pill on dual SIM with the last SIM remembered per thread.
   - Inbox → chat navigation (a saveable back stack, no new dependency), mark read on open, call through `ACTION_DIAL`.
2. **Slice 3:** notification channels (spec §8), MessagingStyle, inline reply, mark read, public version when previews are hidden. Wire `AppGraph.onSmsReceived`. Notify even when saving failed (architect failure-mode table).
3. **Slice 4:** new-message sheet, plus `SENDTO` / `SEND` intents opening it prefilled.
4. **Slice 5:** profile (screen 1), Room via KSP (`thread_prefs`, `block_rule`; export schemas), pins in the inbox grid, mute, block sheet (screen 23), per-person colour and sound.
5. **Slice 8:** long-press (screen 2) with reactions sent as iOS text (`Loved "…"`), swipe actions (screen 16), select mode (screen 9), delete sheet (screen 27).
6. **Slice 7:** search (screen 10). FTS4 `unicode61 "remove_diacritics=0"`, Bangla digits normalised.
7. **Slice 6b:** filter menu (screen 6), Codes (7), Money (8), smart-inbox settings (17), copy-code everywhere. Uses Logic track's `smart` package; if it isn't on `main` yet, do slice 9 first.
8. **Slices 9, 10, 11:** scheduling (screen 14 and long-press send, exact alarms, boot re-arm), privacy (screens 12 and 18), appearance (Appearance plus screens 24, 25, 26, high-contrast switch).
9. **Slices 12b, 13b:** MMS receive and send, group chat (screen 5), + sheet (screen 3), photos and links (21), members (22); backup UI (screen 19). Both use Logic track's code.
10. **Remaining:** settings screens 15 and 20, and empty states (28), wherever not yet done.

## Track Logic · pure Kotlin, no shared files
Owns only `app/src/main/kotlin/io/github/saif64/bubble/{smart,backup}/`, `.../sms/mms/` and their tests. **Must not edit** `MainActivity`, `AppGraph`, the manifest, `strings.xml` or any screen; Track UI wires your code in.
1. **Slice 6a, `smart/`:** spec §9 and §10. Bangla digit normalisation, code extraction (copy as ASCII), money parsing (Tk / BDT / ৳, lakh and international commas, poisha as `Long`, in/out direction), promo and unknown rules, precedence order. API: `SmartClassifier.classify(sender: String, body: String, isKnownContact: Boolean, hasOutgoing: Boolean): SmartResult` (category, `code`, `amountMinor`, direction). Test it against an anonymised corpus of realistic English and Bangla bKash, Nagad, Rocket, bank, OTP and promo SMS.
2. **Slice 12a, `sms/mms/`:**
   - Spike: compare porting the minimal AOSP `com.google.android.mms.pdu` classes (Apache-2.0) against any maintained library. Record the choice in `.10x/adrs/006-mms-pdu.md`.
   - Implement parsing of `m-notification-ind` and `m-retrieve-conf`, and composing `m-send-req` (text plus image parts, group recipients), with unit tests on hand-built PDUs.
3. **Slice 13a, `backup/`:** versioned zip of JSONL; AES-256-GCM with a key from PBKDF2-HMAC-SHA256 (≥600,000 iterations, random salt and nonce); dedupe key (address, date, body). Round-trip and wrong-password tests.

## Track Release · CI and delivery only
Owns `.github/`, the signing block in `app/build.gradle.kts`, `README.md` (Install section) and a new `RELEASING.md`.
1. **`release.yml` on tags `v*`:** build a signed release APK from secrets `BUBBLE_KEYSTORE_BASE64`, `BUBBLE_KEYSTORE_PASSWORD`, `BUBBLE_KEY_ALIAS` and `BUBBLE_KEY_PASSWORD`, run the no-INTERNET gate on it, attach it to a GitHub Release with notes.
2. **Signing config:** read from environment or `keystore.properties` (gitignored); unsigned when absent, so debug builds and CI stay unaffected.
3. **Pin every Action** in `ci.yml` and `release.yml` to a full commit SHA, with the version in a comment (security watch item).
4. **`RELEASING.md`:** version scheme (`versionName` 1.0.0 / `versionCode`); the keystore steps the owner runs themselves (`keytool …`, base64, adding secrets); never commit keys.
5. **README:** "Install" section for friends (APK from Releases, Obtainium for updates).
6. Must not create keystores, secrets, tags or releases.

## After all tracks
Device QA on the owner's phone (they'll connect it). Then the owner adds the signing secrets, a `v1.0.0` tag triggers the release, and the GitHub Release is checked.
