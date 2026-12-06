# Bubble

An open-source SMS app for Android that looks like iOS Messages in dark mode, is tuned for SMS in Bangladesh, and never sends your messages anywhere.

> **Status:** design approved, app code not started. The app is built in small vertical slices; see the [build order](.10x/specs/2026-12-06-bubble-sms-app-design.md#15-build-order-vertical-slices-each-one-pr-of-10-files-or-fewer).

## What it will do

- **Looks like iOS Messages:** pinned contacts as big circles, bubbles with tails, floating rounded buttons, black theme with green bubbles.
- **Smart inbox:** codes (OTPs) with one-tap copy, bKash, Nagad and bank alerts as a money list, promos kept out of the way.
- **Power tools:** scheduled and repeating texts, fast search (Bangla too), number and word blocking, quick replies, dual-SIM sending.
- **Privacy:** no internet permission at all, fingerprint lock, hidden lock-screen previews, encrypted backups to a file you control.
- **Yours to tweak:** theme, bubble colours, text size, wallpaper, app icon, per-person colour and sound, swipe actions.
- **Bangla SMS done right:** shows, counts, searches and reads codes and amounts correctly.

Requires Android 13 or newer. No RCS (only Google Messages can use it).

## Design

- [Design spec](.10x/specs/2026-12-06-bubble-sms-app-design.md): what Bubble does and how it's built.
- [`design/screens.html`](design/screens.html): all 34 approved screens. Download it and open it in a browser. The app must match it, and screenshot tests will enforce that.

To change a mockup, edit `design/screens.src.html` and run `python3 design/build_gallery.py`.

## Install

Not yet. Once the first slices land, signed APKs will be attached to [GitHub Releases](https://github.com/Saif64/bubble/releases). [Obtainium](https://github.com/ImranR98/Obtainium) can keep Bubble updated; Bubble itself never goes online.

## License

[GPL-3.0](LICENSE). Icons: [Lucide](https://lucide.dev) ([ISC](design/icons/LICENSE-lucide)).
