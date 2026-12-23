# Bubble v2.5: five tabs in bubblePhone's glass look

Released as 2.5.0: the tag v2.4.0 was already taken. Code comments still say v2.4.

**Approved:** 2026-12-19 by the owner, from the board "bubble redesign, in bubblePhone's glass style" (row three).
**Replaces:** the v2 sorted home as the inbox's first screen. Filtered lists, select mode and every other screen stay.

## Tabs

Swiped sideways or picked by name; the current name is big and the others sit small beside it (Windows Phone).

| Tab | What's in it |
|---|---|
| For you | Pinned chats as faces, the fresh code, the unread stack, then widgets: this month's money, the newest parcel, scheduled texts, an unread bill. A widget with no data doesn't show. |
| People | Unread chats, new numbers (Unknown), then the rest. |
| Money | The fresh code, this month's in and out, banks and wallets, then codes from anyone else. |
| Deliveries | The newest parcel as a big card (its courier's last three texts, the rider's code), then unread and earlier courier chats. |
| Other | Updates and bills, offers, spam. |

`tabOf`: blocked → Other; people and unknown → People; a courier sender → Deliveries; a bank or wallet sender, money and codes → Money; deliveries → Deliveries; the rest → Other. A sender the user moved goes by its new category. Each group lists 30 rows, then "See all" opens the filtered list. Rows don't swipe in tabs, so a sideways swipe always changes tab; the long-press menu keeps the actions. "Move to…" offers the four sender tabs (Other files as Updates).

## Reading texts (`smart/Notices.kt`)

- **Parcel:** the courier's newest three incoming texts, first sentence each (90 characters at most), newest first; the newest code `CodeExtractor` finds in its texts from the last three days.
- **Bill:** the amount (`MoneyParser`) and the first date after a due word (due, last date, pay by, before, within, deadline, শেষ তারিখ, পরিশোধের তারিখ): 22/12/2026, 22-12-26, 22 Dec 2026, Dec 22. A date without a year that is over a month past is next year's.

Covered by `NoticesTest`: Steadfast, RedX (Bangla digits), Pathao, DESCO, Dhaka WASA, Titas, a Bangla electricity bill. Not covered: due dates written only in Bangla month names, relative dates ("in 3 days"), parcel status as a step count.

## Look and cost

Light `#EEF1F5` with white tiles, dark navy `#060912` with `#141826` tiles, accent `#1D3CFF` / `#7F9CFF`. Tiles in the tabs are see-through tints over two soft lights (radial gradients) drawn once into their own layer: no live blur, nothing redrawn while scrolling or paging. Theme Auto (the new default) follows the phone with the navy dark theme; Black stays a choice. No pink: the avatar palette's magenta is now teal.

## Motion

The first time the inbox opens in a process, the tab names and the first page fly in from the right, one after another, on the slow spatial spring; read in the draw phase only. Chats keep the picture-and-name flight into the chat.

## v2.5.1: smoother swipes

- The tab names are one size. Their slide and dimming, and the page dots, are read from the pager while drawing, so a swipe recomposes and measures nothing in the header.
- The pages either side are composed ahead (`beyondViewportPageCount = 1`). Each page gets only the state it draws.
- Only the settled page flies pictures into a chat, so a chat that shows on two tabs never flies from the hidden one.
- Back on any tab but For you goes to For you first. It doesn't apply while a chat is opening over the inbox.
- New numbers in People (since v2.9, the Unknown tab) have Save, which opens Android's contact editor with the number filled in. Bubble never writes contacts.
- Contact photos are decoded near their drawn size. A baseline profile ships with profileinstaller.
- Balances: each bank account's and wallet's last balance, from the newest received text that states one (`Balances`, tests in `BalancesTest`). Only the last four digits of an account are kept; a text with no balance is skipped; hidden chats are left out. Shown at the top of For you (three, then "See all in Money") and of Money (all).
- The home-screen balances widget (`BalanceWidget`, RemoteViews, no extra library): fake glass, light and dark from the phone. No polling: drawn when placed or resized, and again when a balance text arrives, a text is deleted or a chat is hidden or shown. A tap opens Money.

## v2.9: a tab for unknown numbers

Asked for by the owner on 2026-12-23: "people is full of unknown numbers. keep unknown number tabs separate."

- **Unknown** is a sixth tab, between Deliveries and Other. It replaces the New numbers group in People and lists unread chats, then the rest, 30 rows each before "See all". Save stays on its rows.
- People holds saved contacts and groups. `listedUnder` decides from the contacts as they are now, so any number that isn't saved is in Unknown, answered or not, and saving a number or deleting its contact moves the chat at once. The filter menu and "See all" count the same way.
- Unchanged: a number whose newest text is a delivery or a code stays in Deliveries or Money, a sender moved with "Move to…" stays where it was put, and with Unknown senders switched off in Smart inbox numbers go back to People.
- The index still files an answered number under People (spec §10). Needs a reply and the notification channels go by that, so a number the user talks to keeps both.
- A new text from an unknown number still shows in For you's stack and still notifies.
- "ʼUNKNOWN_SENDER!ʼ", which older SMS apps store for a picture message without a sender, is in Unknown too.
- A scrolled tab fades out under the tab names instead of ending in a hard line. Rows with Save are as tall as the others.
