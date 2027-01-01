# Bubble

An open-source SMS app for Android that can't go online. It sorts codes, bank texts, parcels and people on your phone, and is tuned for SMS in Bangladesh.

> **Status:** v3.0.0 is Rust from a text's words to the screen: the same look, drawn by Android's own renderer, with less memory and less work for the phone while you scroll, type and search. It also opens faster: names come from one look at your contacts, the page is there before its cards, and a chat starts at its newest message. v2.9 shows every bank text of the day on Money today and keeps People for the contacts you saved, with every other number in a tab of its own, Unknown. It also answers everyday questions from the texts you already have: which services your operator charges for and how to stop them, what went between you and a person this year, what a code is for, who still waits for a reply, and what the bank took in fees. Search finds Bangla words typed in English letters. Group chats, an app lock and backup aren't there yet.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/home.png" width="400" alt="For you: pinned chats, a fresh code and the unread chats as a stack of cards, in the dark theme"></td>
    <td><img src="docs/screenshots/tabs.png" width="400" alt="The People tab in the light theme: unread chats and earlier chats, saved contacts only"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/money.png" width="400" alt="The Money tab: a fresh code, this month's money in and out, and banks and wallets"></td>
    <td><img src="docs/screenshots/deliveries.png" width="400" alt="The Deliveries tab: a parcel's latest texts with the rider's code ready to copy"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/move.png" width="400" alt="Moving a sender to another tab"></td>
    <td></td>
  </tr>
</table>

The names, banks and amounts are made up.

## The six tabs

Swipe sideways between them, or tap a name. Bubble sorts each sender into a tab on the phone as its texts arrive. Light and dark follow the phone.

| | Light | Dark |
|---|---|---|
| **For you:** pinned chats, the fresh code, everything unread, and widgets for money, parcels, scheduled texts and bills | <img src="docs/mockups/tab-foryou-light.png" width="260" alt="For you, light"> | <img src="docs/mockups/tab-foryou-dark.png" width="260" alt="For you, dark"> |
| **People:** the contacts you saved, unread chats first | <img src="docs/mockups/tab-people-light.png" width="260" alt="People, light"> | <img src="docs/mockups/tab-people-dark.png" width="260" alt="People, dark"> |
| **Money:** banks, bKash, Nagad and codes, with this month's in and out | <img src="docs/mockups/tab-money-light.png" width="260" alt="Money, light"> | <img src="docs/mockups/tab-money-dark.png" width="260" alt="Money, dark"> |
| **Deliveries:** each parcel's latest texts and the rider's code | <img src="docs/mockups/tab-deliveries-light.png" width="260" alt="Deliveries, light"> | <img src="docs/mockups/tab-deliveries-dark.png" width="260" alt="Deliveries, dark"> |
| **Unknown:** every number that isn't in your contacts, each with Save | <img src="docs/mockups/tab-unknown-light.png" width="260" alt="Unknown, light"> | <img src="docs/mockups/tab-unknown-dark.png" width="260" alt="Unknown, dark"> |
| **Other:** bills and updates, offers and spam | <img src="docs/mockups/tab-other-light.png" width="260" alt="Other, light"> | <img src="docs/mockups/tab-other-dark.png" width="260" alt="Other, dark"> |
| **Move a sender:** hold a chat and pick a tab | <img src="docs/mockups/move-sender-light.png" width="260" alt="Moving a sender, light"> | <img src="docs/mockups/move-sender-dark.png" width="260" alt="Moving a sender, dark"> |

These are the approved design mockups, drawn with made-up people. To change one, edit its file in `design/readme/mockups/` and run `python3 design/readme/render.py` (needs Google Chrome), or push a commit whose message says `[render readme]`.

## What it does

- **Six tabs:** For you, People, Money, Deliveries, Unknown and Other, sorted on the phone. People is only the contacts you saved; saving a number moves its chat there. A sender in the wrong tab moves with "Move to…", once.
- **For you first:** pinned chats, a fresh code (OTP) ready to copy, unread chats as a stack of cards you swipe through, widgets for this month's money, the newest parcel, scheduled texts and a bill that's due, and Coming up: bills to pay, packs that end and journeys in the next 60 days, each with a reminder bell.
- **Balances at a glance:** each bank account's and wallet's last balance, read from its newest text, at the top of For you and Money and in a home-screen widget that follows light and dark. Only an account's last four digits show, and hidden chats stay out.
- **Parcels and bills read for you:** a parcel shows its courier's latest texts and the rider's code; a bill shows its amount and last day to pay when the text gives them. A prepaid meter's whole token copies in one tap.
- **Readable bank texts:** bKash, Nagad, bank, card and bill conversations open as receipts, balance first, with the original SMS one tap away. A card payment whose text doesn't say which way the money went is read from the balance before it. Shop names are tidied, and the receipts group by day.
- **Balance trail and where it went:** each sender's balance over 7, 30 or 90 days, with a flag when a jump has no text behind it and a heads-up in the notification when a balance runs low; this month's spending by shop, against last month. A receipt shares as a picture, with the balance hidden unless you show it.
- **Money, answered:** the paid services your operator charges for, with a stop message ready for you to send; this year's bank fees; your money texts of any dates as a spreadsheet file; and, in a person's profile, what went between you and what they asked for.
- **Careful with codes:** the ticket says what a code is for ("৳25,000 to Daraz"), and Bubble asks before you send a code that has just come.
- **Needs a reply:** questions from people you read and didn't answer, in For you until you answer or tick them off.
- **Clean up:** old offers and used-up codes go in one tap, with an Undo.
- **Power tools:** scheduled and repeating texts, reminders on a message, saved drafts, fast search (Bangla too, `taka` finds `টাকা`, and `1,500` finds `1500`), number blocking, quick replies, photos by MMS, dual-SIM sending.
- **Notifications that live:** chats are Android conversations, a code counts down in a ring and leaves by itself, the day's bank texts fold into one Money today card you can mark read, all drawn straight on the shade with no bubble or ticket, and a parcel on its way is a Live Update on Android 16.
- **Private:** no internet permission at all, hidden previews on the lock screen, and messages or whole chats you can hide behind your fingerprint.
- **Yours to tweak:** light, dark or black theme (Auto follows the phone), bubble colours, text size, wallpaper, app icon, per-person colour and sound, swipe actions.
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
