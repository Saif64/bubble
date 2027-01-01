# ADR-018: The screens are in Rust, drawn by Android's own renderer

**Status:** Accepted
**Date:** 2027-01-01
**Feature:** v3
**Supersedes:** "The UI stays in Compose" in ADR-017, the Compose part of ADR-001, and the drawables of ADR-005

## Context
ADR-017 moved the text reading to Rust and kept the screens in Compose, because a Rust UI had little speed to win and could
lose TalkBack, keyboards and Bangla. The owner decided to have the screens in Rust as well, in today's look.

## Decision
- **Our own small toolkit (`rust/src/ui/`), no UI crate.** It lays out, moves, listens to touches and decides what to draw.
  It brings no font, no text shaper and no GPU code.
- **Android does what only Android does well.** Kotlin's host (`screen/`, one `View`) records what Rust asks for into
  `RenderNode`s, so the phone's hardware renderer draws it. Android's text layout shapes every word, so Bangla and emoji look as
  they do elsewhere. A text field is a real `EditText`, so any keyboard, the selection handles and paste work. TalkBack gets
  a virtual view for everything that can be read or pressed.
- **The screens (`rust/src/app/`) are made from state.** The view models stay in Kotlin and say what there is; Rust makes the
  screen from it and answers with a number for what was pressed. Scroll places, open receipts and filters live in Rust and
  come back after Android has cleared the app.
- **Only what changed is drawn.** Each part that moves or changes by itself is a layer. A scroll or a fade moves layers and
  records nothing. Nothing runs while nothing moves.
- **Bubble's own code is built for size (`opt-level = "s"`), the crates that search texts for speed.** With everything built
  for speed the APK was 11.4 MB. Reading a text takes 7 percent longer this way, about 0.3 µs.
- **The words stay in `strings.xml`.** `build.rs` turns them into Rust functions, so a missing word doesn't compile.
- **Still Kotlin:** receivers, the message store, notifications, schedules, the home screen widget, pickers and the back
  gesture's window part. Android offers them to Kotlin and Java only.

## Is it better?
Both versions as release builds on one Android 16 emulator, over the same 22,000 made-up texts in 619 chats; medians. The
emulator has no graphics chip, so its whole-app times are far above a phone's; only the comparison counts. Nothing was timed on
a phone.

| | Compose | Rust |
|---|---|---|
| Change a tab, the screen's thread (the whole app) | 103 ms (800) | 12 ms (532) |
| Scroll a tab | 56 ms (448) | 7 ms (269) |
| Open a chat of 2,500 texts and go back | 306 ms (1,677) | 45 ms (1,024) |
| Scroll up that chat | 24 ms (230) | 6 ms (165) |
| Type a letter | 7.6 ms (67) | 2.8 ms (38) |
| Search a word of 8 letters | 163 ms (816) | 55 ms (464) |
| A text arrives | 29 ms (357) | 6 ms (265) |
| Nothing happens for 20 s | 0 | 0 |
| The first 6 s of an opening from nothing | 291 ms (2,493) | 95 ms (1,868) |
| Opening from nothing: first frame, chats there, both as Android reports them | 1.55 s, 1.58 s | 1.55 s, 1.61 s |
| The same, seen in films of 18 openings each, from the opening screen: tabs, chats | 2.02 s, 3.30 s | 2.02 s, 2.76 s |
| Memory after opening a chat (PSS) | 54 MB | 37 MB |
| APK | 10.9 MB | 10.5 MB |

Frames over 16 ms on the screen's thread went from 20 to 2 in ten tab changes, from 24 to 3 in four openings of the long chat, and
stayed at 7 while typing 40 letters as fast as the emulator takes them. Android calls the chats there as soon as the app has made
their frame; the films show when that frame is on the screen, which the emulator takes long for (ADR-017).

## Alternatives Considered
| Alternative | Why Not |
|---|---|
| Slint | No TalkBack on Android |
| egui | No Android keyboard, so no Bangla typing |
| Own GPU drawing (wgpu, Skia) | Several MB more, its own shader warm-up at every opening, and our own Bangla shaping |
| Staying with Compose | The owner's decision |

## Consequences
- Positive: one language from a text's words to the screen, less memory and less CPU, and an APK a little smaller than with
  Compose, though still twice the 5.1 MB of 2.9.1 (ADR-017). The screens run
  in `cargo test` in a few seconds, without Android.
- Negative: the toolkit is ours to keep. A new Android control (a date picker, a new kind of field) has to be connected by hand,
  and Android Studio has no preview for these screens.
- The screen tests kept their names and pictures. They run the real Rust screens under Robolectric, and press and read them
  as TalkBack would.
