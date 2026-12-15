# Bubble

An open-source SMS app for Android that can't go online. It sorts codes, bank texts, parcels and people on your phone, and is tuned for SMS in Bangladesh.

> **Status:** v2.2.0 is out. Group chats, an app lock and backup aren't there yet.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/home.png" width="400" alt="The inbox: a fresh code ready to copy above a stack of unread chats"></td>
    <td><img src="docs/screenshots/banking.png" width="400" alt="A bank's conversation as receipts, with amount, fee, balance and TrxID"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/codes.png" width="400" alt="The Codes page, each code with a Copy button"></td>
    <td><img src="docs/screenshots/sections.png" width="400" alt="The inbox in the light theme, with Banking, Courier and Updates sections"></td>
  </tr>
</table>

The names, banks and amounts are made up.

## What it does

- **Sorted inbox:** people, banking, courier, updates, promos and spam each get a section. A sender in the wrong place moves with "Move to…".
- **Unread first:** unread chats are a stack of cards you swipe through, and a fresh code (OTP) sits on top, ready to copy.
- **Readable bank texts:** bKash, Nagad and bank conversations open as receipts, with the original SMS one tap away.
- **Power tools:** scheduled and repeating texts, reminders on a message, saved drafts, fast search (Bangla too), number blocking, quick replies, photos by MMS, dual-SIM sending.
- **Notifications that look like the app:** chat bubbles for people, a ticket for codes, a receipt for bank texts.
- **Private:** no internet permission at all, hidden previews on the lock screen, and messages or whole chats you can hide behind your fingerprint.
- **Yours to tweak:** light, dark or black theme, bubble colours, text size, wallpaper, app icon, per-person colour and sound, swipe actions.
- **Bangla SMS done right:** shows, counts, searches and reads codes and amounts correctly.

**Not there yet:** group chats, fingerprint lock and a privacy page, word blocking, encrypted backup and restore.

Requires Android 13 or newer. No RCS (only Google Messages can use it).

## Design

- [Design spec](.10x/specs/2026-12-06-bubble-sms-app-design.md): what Bubble does and how it's built.
- [`design/screens.html`](design/screens.html): the 34 screens of the original v1 design. Download it and open it in a browser. Screenshot tests hold the app to the look it has now.

To change a mockup, edit `design/screens.src.html` and run `python3 design/build_gallery.py`, then `python3 design/capture_screenshots.py` to refresh its screenshots (needs Google Chrome).

## Install

Needs Android 13 or newer.

1. On your phone, open the [latest release](https://github.com/Saif64/bubble/releases/latest) and download `bubble-vX.Y.Z.apk`.
2. Open the file. Android asks you to allow installs from your browser or Files app: allow it, then install.
3. Open Bubble and set it as your default SMS app.
4. If Android says the setting is restricted: open App info for Bubble, tap ⋮ at the top right, then **Allow restricted settings**, and set it as default again. Android asks this once for apps installed from a file; Bubble's welcome screen walks you through it.

Each release's notes list the APK's SHA-256 and the signing certificate's SHA-256, so you can check what you downloaded.

**Updates:** add `https://github.com/Saif64/bubble` in [Obtainium](https://github.com/ImranR98/Obtainium) and it installs each new release for you. Updates install over the old version and keep your data. Bubble itself never goes online, so it never checks for updates on its own.

## License

[GPL-3.0](LICENSE). Icons: [Lucide](https://lucide.dev) ([ISC](design/icons/LICENSE-lucide)). Fonts: [Inter](https://rsms.me/inter/) ([OFL-1.1](design/fonts/LICENSE-inter)) and [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) ([OFL-1.1](app/src/main/assets/licenses/LICENSE-bricolage.txt)).
