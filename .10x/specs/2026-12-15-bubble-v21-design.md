# Bubble v2.1: design

Approved by the owner on 2026-12-15 ("go ahead implement"; "cpu usage and battery usage stays efficient, that's the main goal"; "commit push and release 2.1 also"). Branch `v2.1` from `v2`, released as `v2.1.0`.

## Goal
Fix what v2 got wrong, make it cheaper to run than v1.0.2, and sort the texts a Bangladeshi inbox really gets.

## Evidence (2026-12-15)
Seeded emulator: 10.6k SMS, 11.5k MMS, 619 chats, like the owner's phone.

| Same steps | v1.0.2 | v2.0.0 | v2.1 target |
|---|---|---|---|
| App CPU per incoming text, inbox open | 97 ms | 145 ms | under 97 ms |
| Provider CPU per text | 117 ms | 148 ms | under 117 ms |
| Memory (PSS) | 47 MB | 59 MB | 47 MB or less |
| Janky frames scrolling the home | 4% | 5–11% | 4% or less |

Owner's phone: 8 of 9 texts since v2 came from business names, so the big card never showed; 88% of the app's small CPU energy (1 mAh) was spent in the background.

## 1. Efficiency (ADR-011)
- The smart index keeps each text's chat and time, so the home asks SQLite for "newest category per chat", "last payment per chat", "this month in and out" and "newest codes" instead of loading every filed text and its body.
- The index reads only new messages. It compares ids in full only when the message count says something was deleted.
- In the background a received text costs one notification and one insert. The index runs only while Bubble is on screen.
- Bursts of store changes become one reload. Unread counts are read only when a chat is unread.
- The home shows the 5 newest services with "See all". A chat loads its newest 200 messages and more as you scroll up.
- The code ticket redraws every 5 seconds, not every frame.

## 2. Fixes
1. The headline counts every unread text except promos; "You're all caught up" only when that is zero.
2. Unknown business names are Updates, not Promos. Promos need offer wording.
3. Replying to a number, or saving it, takes it out of Unknown senders.
4. Reading or deleting in the app removes the notification.
5. A money text whose direction can't be read shows its amount without a sign.
6. A notification reply Android can't store comes back as a notification with the typed text. It uses the chosen SIM.
7. A multipart text with a failed part stays "Not delivered".
8. Blocking and unblocking refile the chat at once.
9. "Delivery reports: off" applies to every send.
10. A sender's "Move to" choice also decides its notification channel.

## 3. Categories
People · Codes · **Finance** (was Money) · **Deliveries** · **Bills & recharge** · **Updates** · Promos · Unknown · Spam & blocked.
- Order: the user's "Move to", block rules, Codes, Finance, Deliveries, Bills, Promos, Updates, Unknown, People. Moving a sender anywhere but People keeps its codes as Codes.
- A parcel text from an unsaved number is a Delivery.
- Existing texts are sorted again once, on the first open. Auto-deletion waits for that.
- Deliveries and Updates get their own notification channels and are not silent.
- "Move to…" (home long-press menu and select mode) offers People, Finance, Deliveries, Bills, Updates and Promos.
- **Big card:** the newest unread chat of any category except Promos and blocked, with its category's name. A code whose ticket is showing is not repeated.
- The Services card mixes Codes, Finance, Deliveries, Bills and Updates.

## 4. Sheets and profile
- Every bottom sheet follows the finger down and closes past a quarter of its height or on a flick; otherwise it springs back.
- The profile has a Number row: masked, and a tap copies the full number. Business names have no such row.

## 5. Everyday features
- Web links, email addresses and phone numbers in a bubble are tappable (browser, mail app, dialer). USSD strings never are.
- A chat's draft is saved when you leave it, and the inbox shows "Draft: …".
- The filter menu has Unread.
- **Remind me** on any message: tonight, tomorrow or a picked time; a notification brings it back. Long-press again to cancel.
- **Call** on a delivery's big card and notification when the text has a mobile number.
- **Select text** in the message menu, to copy a part.
- Chats whose newest text failed show "Not sent" in the inbox.

## Changed while building (owner, 2026-12-15)
- **Swipeable stack:** up to 8 unread chats are a stack of big cards. Swipe up for the next, down for the last one; past either end the page scrolls. Nothing animates at rest.
- **Sections instead of Services:** People, Banking, Courier, Updates (codes, bills, every other business), Promos, Spam, 7 rows each with "See all". A bank stays in Banking whatever its newest text is, unless moved. Labels: Finance became Banking, Deliveries became Courier.
- Block rules come before "Move to", so a block always wins; moving a blocked chat unblocks it.
- The profile's Number copies as sensitive, so Android's clipboard preview stays masked.

## Not in v2.1
Backup and restore (owner), fake money alert warning (offered, not picked), starred messages, undo send, search filters, drafts for a new message without a chat, on/off switches for the new categories.

## Testing
Unit tests for every fix and every query; goldens re-recorded for changed screens; the emulator comparison above repeated before the release.
