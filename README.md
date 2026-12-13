# Bubble

An open-source SMS app for Android that looks like iOS Messages in dark mode, is tuned for SMS in Bangladesh, and never sends your messages anywhere.

> **Status:** v1.0.2 is out. Group chats, privacy lock and backup are planned for v1.1.

## Screenshots

These are the approved designs the app is built to match.

<table>
  <tr>
    <td align="center"><img src="design/screenshots/inbox.png" width="200" alt="Inbox with pinned contacts and a floating search bar"><br><sub>Inbox</sub></td>
    <td align="center"><img src="design/screenshots/chat.png" width="200" alt="Chat with green iOS-style bubbles"><br><sub>Chat</sub></td>
    <td align="center"><img src="design/screenshots/long-press.png" width="200" alt="Long-press menu with reactions"><br><sub>Reactions &amp; actions</sub></td>
    <td align="center"><img src="design/screenshots/codes.png" width="200" alt="Codes screen with one-tap copy"><br><sub>Codes</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="design/screenshots/money.png" width="200" alt="Money screen with bKash, Nagad and bank alerts"><br><sub>Money</sub></td>
    <td align="center"><img src="design/screenshots/notifications.png" width="200" alt="Notifications with copy-code and inline reply"><br><sub>Notifications</sub></td>
    <td align="center"><img src="design/screenshots/settings.png" width="200" alt="Settings"><br><sub>Settings</sub></td>
    <td align="center"><img src="design/screenshots/appearance.png" width="200" alt="Appearance settings with live preview"><br><sub>Appearance</sub></td>
  </tr>
</table>

All 34 screens and states are in [`design/screens.html`](design/screens.html).

## What it does

- **Looks like iOS Messages:** pinned contacts as big circles, bubbles with tails, floating rounded buttons, black theme with green bubbles.
- **Smart inbox:** codes (OTPs) with one-tap copy, bKash, Nagad and bank alerts as a money list, promos kept out of the way.
- **Power tools:** scheduled and repeating texts, fast search (Bangla too), number blocking, quick replies, photos by MMS, dual-SIM sending.
- **Private:** no internet permission at all, and hidden previews on the lock screen.
- **Yours to tweak:** light, dark or black theme, bubble colours, text size, wallpaper, app icon, per-person colour and sound, swipe actions.
- **Bangla SMS done right:** shows, counts, searches and reads codes and amounts correctly.

**Planned for v1.1:** group chats, fingerprint lock and a privacy page, word blocking, encrypted backup and restore.

Requires Android 13 or newer. No RCS (only Google Messages can use it).

## Design

- [Design spec](.10x/specs/2026-12-06-bubble-sms-app-design.md): what Bubble does and how it's built.
- [`design/screens.html`](design/screens.html): all 34 approved screens. Download it and open it in a browser. The app must match it, and screenshot tests will enforce that.

To change a mockup, edit `design/screens.src.html` and run `python3 design/build_gallery.py`, then `python3 design/capture_screenshots.py` to refresh the README images (needs Google Chrome).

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
