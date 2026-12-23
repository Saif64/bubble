# ADR-016: Living cards: chats go back to Android's conversation style

**Status:** Proposed (branch `feat/living-cards`)
**Date:** 2026-12-22
**Feature:** notifications, direction C of the notification board
**Supersedes:** the chat part of ADR-015

## Context
ADR-015 drew every text's content, which meant chats used `DecoratedCustomViewStyle`. That left them out of Android's
Conversations section, out of per-chat bubbles, and out of Do Not Disturb exceptions unless the owner made them a
priority. The owner picked "Living cards": notifications that change while they wait and clean up after themselves,
instead of a new skin. Android still draws the shade, the header and the buttons; only the middle is the app's.

## Decision
- **Chats** (People, Unknown, Deliveries, Bills, Updates, Promos) post plain `MessagingStyle` with their conversation
  shortcut. No custom content, so every button stays, inline reply included.
- **Codes** keep the ticket. The header counts down to the end of the code's life and Android removes the card then
  (`setTimeoutAfter`). The life is what the text states ("valid for 5 minutes", "মেয়াদ ২ মিনিট"), else 10 minutes,
  at most 60. Copying the code marks it read, which removes it sooner.
- **Bank texts** with an amount and a direction fold into one **Money today** card (tag `money_today`): the day's in and
  out, the newest text under them. It alerts on the day's first text and on a low balance, then updates quietly, leaves
  at midnight, and opens the Money tab. The day's totals are read from the index up to the newest text, which is added
  by hand, so a text the index hasn't filed yet still counts once.
- **A parcel on its way** becomes a Live Update on Android 16 (`ProgressStyle`, `setRequestPromotedOngoing`, tag
  `live`): a status bar chip with the rider's code, Copy and Call. The courier's "delivered" text takes it away, and
  Android does after three hours. Live Updates must use Android's own look, so it has no custom content. Before
  Android 16, and for any text that doesn't state the parcel is on its way, the usual notification goes out.

## Amendment (2026-12-23, after 2.8.0 on the owner's phone)
The owner found 2.8.0 still showed bubble-like cards and lost Mark read, and it didn't look like the board. Causes in
2.8.0: Money today had no buttons at all; codes and receipts were still drawn inside their own lime ticket or white
card, which sits inside Android's own card and reads as a chat bubble; a reminder was still drawn as chat bubbles.
- Bubble's drawn part now sits straight on the shade, with no card, ticket or bubble of its own, as on the board. A
  code shows its sender, the digits and a ring that counts down (a `Chronometer`); the header shows the usual time.
- Money today has Mark read, which marks every chat with a bank text today read and takes the card away.
- A reminder is Android's plain layout. The chat-bubble layouts are gone.
- No notification sets bubble metadata; tests check that, and that every text has Mark read and chats have Reply.

## Alternatives Considered
| Alternative | Why Not |
|---|---|
| Floating bubbles (direction A) | Owner picked C |
| Overlay pop-up and edge light (direction B) | Owner picked C; needs Display over other apps |
| Full-screen portrait on the lock screen (direction D) | Owner picked C; needs full-screen access |
| A 10 PM money summary | Needs a scheduled alarm; left for later |

## Consequences
- Positive: chats are conversations again; codes and money no longer pile up; deliveries get a live chip.
- Negative: chats lose Bubble's drawn bubbles in the shade. Money texts no longer each get their own notification.
- Risk: stage words are English and a few Bangla forms; an unknown wording just gets the usual notification.
