# ADR-017: The text reading and the MMS codec are in Rust

**Status:** Accepted; "The UI stays in Compose" superseded by ADR-018
**Date:** 2026-12-30
**Feature:** v3
**Supersedes:** "no Rust/JNI" in ADR-001, and the language of ADR-006

## Context
The owner asked for Bubble in Rust, and for the UI too if that makes it faster. Android's SMS role, receivers, Telephony
provider, notifications and widgets have no Rust API, so a Kotlin app remains whatever the core is written in.

## Decision
- **In Rust (`rust/`):** everything that reads a text (codes, money, receipts, balances, fees, bills, parcels, links,
  questions, categories, Banglish search) and the MMS codec. The files in `smart/`, `search/Sounds.kt` and `sms/mms/` keep
  their Kotlin names and types and only ask.
- **Still Kotlin:** screens, receivers, storage, notifications, schedules. Backup encryption stays on Android's own crypto.
- **One JNI function,** `RustLibrary.call(call, bytes)`, with one small binary format (`Rust.kt`, `wire.rs`). Text goes in
  as UTF-16 and comes back as UTF-8; places in a text are counted in UTF-16, as Kotlin counts them.
- **It never takes the app down.** Every length is checked. A malformed call or a panic answers null, which the callers
  already treat as "nothing found". Nothing is logged, since the input is somebody's messages.
- **Two crates:** `fancy-regex` (the patterns use look-around, which `regex` lacks) and `jni-sys` (the JNI types). Exact
  versions, a committed lock file, `--locked` builds. OSV lists no known vulnerability in any of the 13 crates in the lock file.
- **No text holds it up.** Anyone can send 39,000 characters, and an MMS more. Readings stop at the longest SMS, and a
  pattern begins with something a text can't be full of by accident: one that began with `\s+` took 4.4 s for blank lines.
- **`fancy-regex` without `std`.** With it, each pattern keeps up to nine sets of working memory, chosen by thread; without
  it, as many as threads that read at once.
- **The build:** Gradle runs `cargo` for arm64, armv7 and x86_64, and for this computer so the JVM tests run the real code.
  Rust, its targets and the NDK are pinned. Libraries are laid out for 16 KB pages and hold no path of the build computer.
- **`fancy-regex`'s `seek` is on.** Without it Rust was about twice as slow as Android's own regex. The crate calls it
  experimental, so `the_fast_scan_misses_nothing` runs every pattern with and without it over the texts in our tests.

## Is it faster?
On an Android 17 emulator (arm64), microseconds per text:

| | Kotlin | Rust | | Kotlin | Rust |
|---|---|---|---|---|---|
| Money | 15.7 | 1.9 | Question | 18 | 1.5 |
| Category | 21.4 | 2.3 | Bill | 26.7 | 3.1 |
| Receipt | 22 | 2.9 | Fees | 37 | 5.1 |
| Money with a person | 79 | 12.4 | Bangla by sound | 16 | 2.8 |

Native memory on an Android 16 emulator with 22,000 texts, one fresh install of each: at most 84 MB while the texts are
filed for the first time with the Kotlin readers, 35 MB with Rust, 25 MB without `std`. Opening after that: about 30, 18
and 18 MB.

Calls that did almost nothing now pay for the trip: digits 0.07 → 0.61, a sender 0.9 → 6.7 for nine questions. Cold start
and scrolling did not change: 138 ms and 135 ms, and about 2 ms of UI thread per frame (p99) in both.

## The UI stays in Compose
A frame has 16.7 ms and Compose uses about 2 (p99) scrolling 45 chats, so a Rust UI could not scroll visibly better. A
Rust window that draws one colour and nothing else opens in 66 ms against Bubble's 135, which is the most there is to win
before it loads a font. The price would be TalkBack, the keyboard, Bangla text shaping, the widgets and 34 screens.

## Alternatives Considered
| Alternative | Why Not |
|---|---|
| Rust UI (Slint, egui, own drawing) | Above |
| UniFFI or the `jni` crate | Generated Kotlin and JNA, or more crates, for one function |
| Smaller code (`opt-level` "s" or "z") | 0.3 MB less on arm64, for the part that is meant to be fast. Since ADR-018 Bubble's own code is built so, the text search isn't |
| Leaving x86_64 out | Chromebooks and emulators need it |

## Consequences
- Positive: reading a text is 3 to 12 times faster, and an MMS part with both a name and a file name no longer makes the
  whole message unreadable, a bug the port found.
- Negative: the APK grows from 5.1 MB to 11.1 MB, since it holds a library for each of three processors. Building needs
  Rust and the NDK. A contributor works in two languages.
- Different on purpose: half an emoji (a broken text) shows as �, and an emoji counts as one character where names are
  shortened. The two versions were compared on about 63,000 texts and MMS bodies, realistic and hostile.
