# Engineering manager · bubble-sms-app

**Date:** 2026-12-06 · Order from spec §15. Each slice gets a detailed plan in `.10x/plans/` just before it starts. Slice 0 is planned in full: `.10x/plans/2026-12-06-slice-0-skeleton.md`.

| Slice | PRs (≤10 source files each) | Size | Depends on | Riskiest part |
|---|---|---|---|---|
| 0 Skeleton | 0a Gradle + CI · 0b tokens, floating components, welcome screen, goldens | S | none | AGP 9 built-in Kotlin with Roborazzi/Robolectric |
| 1 Default SMS + inbox (read) | 1a manifest components + role request + screen 29 · 1b thread list from the provider + pinned grid | M | 0 | ColorOS provider quirks |
| 2 Chat + send | 2a chat read (bubbles with tails) · 2b composer + dual-SIM send + statuses + retry | L | 1 | Multipart Bangla sends, delivery reports per SIM |
| 3 Receive + notifications | 3a write-first receiver + tests · 3b channels, inline reply, mark read | M | 2 | **The OTP path**: speed and never dropping a message |
| 4 New message sheet | one PR | M | 2 | Contact search speed, raw-number input |
| 5 Profile, pins, mute, block | 5a profile + Room `thread_prefs` · 5b block rules + sheet | M | 1, 3 | First Room/KSP setup under built-in Kotlin |
| 6 Smart inbox | 6a parsers + corpus (pure Kotlin) · 6b filter menu + Codes + Money screens | L | 3, 5 | Parser accuracy on real Bangla and English SMS |
| 7 Search | one PR | M | 6 | FTS4 tokenizer keeping Bangla vowel signs |
| 8 Interactions | 8a long-press + reactions · 8b swipe + select + delete sheet | M | 2 | Blur and lift animation fidelity |
| 9 Scheduling | one or two PRs | M | 2 | Exact alarms across reboot and ColorOS battery limits |
| 10 Privacy | one PR | S | 1 | Biometric and recents behaviour on ColorOS |
| 11 Appearance | 11a theme + colours + text size · 11b wallpaper + app icon | M | 0 | Live recolouring without jank |
| 12 MMS | spike + ADR · 12a receive · 12b send + group + + sheet | L | 3 | PDU parsing; the highest risk in the project |
| 13 Backup | one or two PRs | M | 1 | Crypto format, restore deduplication |
| 14 Release | one PR | S | 3 | Signing secrets (owner action) |

**Sequencing rules**
- Slices 0–3 first, in order. That's the daily-driver milestone (PM success criterion: 2 weeks, zero missed OTPs).
- After slice 3, slices 4, 9, 10, 11 and 14 can be done in any order. Slice 6 needs 5, slice 7 needs 6, and slice 12 is last before 13.
- PRs stack only within one slice (e.g. 0b on 0a). Across slices, wait for the owner's merge so nothing is built on unreviewed code.

**Known unknowns (spike or verify before planning that slice):** MMS PDU parser (slice 12) · KSP version for Room under Kotlin 2.5 (slice 5) · ColorOS exact-alarm and background limits (slice 9) · Robolectric support for API 37 (slice 0, falls back to `sdk = [36]`).
