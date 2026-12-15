# Bubble v2.2: design

Owner, 2026-12-15: "the notification design is very bad, bubble inspired notification should be there, implement it, release 2.2 and push", then "add the hide message as well in 2.2". The choices below marked **owner** were picked from drawn options the same day; **(my call)** marks the rest. Branch `v2.2` from `v2.1`, released as `v2.2.0`. Replaces `2026-12-15-bubble-v211-hide-message.md`.

## 1. Notifications (ADR-015)

Each notification looks like its text does inside the app (**owner**).

| Text | Collapsed and pop-up | Opened |
|---|---|---|
| People and everything not listed below | Photo or initial, then one chat bubble with the name and the text | The last three unread texts as bubbles |
| A code | The lime ticket: sender and the code in large digits | The same, with the text under it: what a code is for matters |
| A bank text whose amount could be read | The receipt card: kind, sender and the signed amount | The same, with who it went to, the balance and the text |

- Android draws its own header and buttons around every notification; Bubble can't change those. Copy, Reply, Call and Mark read stay as they were.
- Colours follow the phone's light or dark mode, and the header uses the app's accent instead of the old green.
- Channels, sounds, per-person settings, quick replies and the locked-phone version ("2 new messages") don't change.
- If drawing fails for any reason, the plain notification goes out. A text is never lost to its design.
- Reminders use the bubble too. "Not delivered" and "couldn't be saved" keep Android's plain layout, in full. **(my call)**

## 2. Hide message (ADR-014)

- **What (owner):** one message, from its long-press menu; or a whole chat, from its long-press menu on the home screen and from its profile. New texts in a hidden chat stay hidden.
- **Where (owner):** a "Hidden" line with a lock in the filter menu, only while something is hidden. It lists hidden chats and hidden messages, each with an Unhide button.
- **Lock (owner):** fingerprint or the phone's PIN, through Android's own prompt. Locked again when Bubble leaves the screen. **(my call)**
- **No screen lock on the phone (owner):** Hide asks to set one first and opens Android's page for it. Nothing is hidden until then.
- **A new text in a hidden chat (owner):** a notification saying "New message", with no name, no text and no buttons, for codes too. A tap asks for the fingerprint, then opens the chat. A muted chat stays silent.
- **Every way to a hidden chat asks for the fingerprint:** notification, New message to that person, Profile, Photos & links, search inside the chat.
- **Hidden things are left out of:** the inbox with its previews, counts, cards, ticket and month totals; the category pages; search; Photos & links; the Scheduled list and its count; Android's share and launcher shortcuts; the recent-apps picture.
- Hidden codes and promos are never deleted automatically.
- **Exception:** a text Android couldn't store still shows in full in its notification, even from a hidden chat: it exists nowhere else.

**Limits, shown on the Hidden screen:** other apps that can read SMS, bubblePhone included, can still show these texts, and uninstalling Bubble brings them back.

## Not in v2.2
A vault that takes texts out of Android's store, an app-wide lock, hiding from select mode, the Play Store fixes (`plans/2026-12-15-play-store-release.md`), and the two changes in `2026-12-15-bubble-with-bubblephone.md`.

## Testing
Tests for what hides and what comes back, a reused message id, the database step from version 6, and each notification's content. Goldens for the new screens. Both features on an Android 17 emulator, light and dark.
