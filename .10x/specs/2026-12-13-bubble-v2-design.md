# Bubble v2: design

Approved by the owner on 2026-12-13. Visual reference: the owner's design canvas "Bubble redesign" (Inbox, Chat, bKash thread), with the changes below. Built on the long-lived `v2` branch; `main` stays v1.

## Goal

A sorted inbox that leads with what an SMS inbox in Bangladesh actually holds (codes, payments, a few people), a lighter look, and motion that feels alive: Material 3 Expressive springs on everything you touch.

## Owner decisions (2026-12-13)

| Question | Decision |
|---|---|
| Delete on a copied code | Deletes the SMS from the phone after a 5 s Undo snackbar |
| Themes | v2 look in every theme: Light is the mockup; Dark and Black get dark versions of the same tokens; Auto, accent and bubble colours keep working |
| First delivery | Inbox, Chat, money-sender Receipts, expressive motion app-wide. Other screens keep their v1 layout with v2 colours, restyled in later slices |
| Font | Bundle Bricolage Grotesque (OFL) for headings; Inter stays for text |
| Code ticket | Only codes that arrived in the last 5 minutes |
| Bottom bar | Search pill floating beside the New button; floating, shadows not clipped; no liquid glass, no gradient wash |
| Chat header | Fix the alignment flagged on the canvas: one aligned row |
| Motion | Keep every ADR-007 animation; add M3 Expressive physics |

## Scope

In: tokens and type (all themes), motion scheme, Inbox, Chat, Receipts thread, `ReceiptParser`.
Out: restyling the other ~30 screens' layouts (they get v2 colours only), new dependencies besides the bundled font, group chats, any change to the SMS, MMS or notification paths.

## 1. Foundation

### Colours

| Token | Light | Dark | Black |
|---|---|---|---|
| background | `#F3F3EE` | `#121214` | `#000000` |
| surface (cards, rows, bar) | `#FFFFFF` | `#1C1C1F` | `#161618` |
| border / separator | `#E3E3DC` | `#2C2C30` | `#26262A` |
| text primary | `#111113` | `#F3F3EE` | `#F3F3EE` |
| text secondary | `#55555C` | `#A6A6AD` | `#A6A6AD` |
| text tertiary | `#6A6A71` | `#8E8E95` | `#8E8E95` |
| accent / on accent | `#2D4BFF` / white | `#8FA3FF` / `#111113` | `#8FA3FF` / `#111113` |
| highlight / on highlight (new) | `#D4F54A` / `#111113` | same | same |
| money in (new, text) | `#0F7A3A` | `#4BE07A` | `#4BE07A` |
| their bubble | white with 1 dp border | `#26262A` | `#1F1F22` |
| ink button (New, ticket button) | `#111113` / white | `#F3F3EE` / `#111113` | `#F3F3EE` / `#111113` |

Every text pair above is at least 4.5:1. The user's accent and their-bubble choices still override the theme's, with on-accent picked by luminance as today.

### Type

Bricolage Grotesque 600/700/800 in `res/font` with its OFL licence under `assets/licenses/`, used for display text only (inbox heading, code, chat and receipts titles, big amounts). Inter stays for everything else. Sizes in this spec are mockup px; `BubbleTheme`'s × 1.3 iPhone scale still applies.

### Motion (ADR-009)

- `BubbleTheme` gives `MaterialTheme` `MotionScheme.expressive()` (stable in Material3 1.5.0).
- **Screens keep ADR-007:** slides, hero flights and predictive back stay on the critically damped `screenMotion()`; seeking still uses `swipeMotion()`.
- **Components use the expressive scheme:** press squash on buttons, cards and rows (fast spatial); ticket enter and exit (default spatial); Copy → Delete morph; New button label folding on scroll; list placement (`animateItem`); segmented toggle indicator; glimpse and bubble rise. Colour and alpha changes use the effects specs, which never bounce.
- Respects Android's "Remove animations": with the animator scale at 0, springs finish at once.

## 2. Inbox

Top to bottom, in one scrolling list:

1. **Search bar row is gone from the top.** The settings button (sliders icon) sits top right; long-pressing the heading still opens Settings.
2. **Heading** (Bricolage 32/800): a sentence from unread counts, up to three parts in this order: fresh codes, unread money texts, unread people texts. One person → their name ("2 texts from Rafi"); several → "texts from 3 people". Nothing unread → "You're all caught up." The date line above it ("Sunday 13 December") in text secondary.
3. **Code ticket** (lime card, notches, dashed divider):
   - Shows the newest Codes SMS (provider id > 0, smart Codes switched on, not blocked) whose received time is under **5 minutes** ago. Older or none: no ticket.
   - "Code from {sender}", the code in Bricolage 44 with a space in the middle when it has 6 digits, a bar draining over the 5 minutes, and "{n} min left" (under a minute: "Less than a minute").
   - Copy: the existing sensitive clipboard copy (`notify/Clipboard.kt`), then the button morphs to **Delete**. The copied state lives in memory until the app process ends.
   - Delete: the ticket leaves, a snackbar "Code deleted · Undo" shows for 5 s; when it goes, the SMS is deleted through `SmartRepository.delete`. Undo brings the ticket back. If the process dies first, nothing is deleted.
   - At 5 minutes the ticket leaves on its own.
   - Only the newest fresh code is shown.
4. **People**: the newest unread person chat as the large accent card (name, time, "{n} new", its newest text up to 3 lines). Then up to 4 small cards in a 2-column grid: pinned chats first (pin order), then the most recent people chats; never the featured one twice. "All {n}" opens the existing inbox list filtered to People. The glimpse above an unread pinned chat is replaced by the featured card.
5. **Services**: one row per chat (sender spellings already merged, ADR-008) whose category is Codes or Money, newest first: sender tile, name (bold when unread), newest text on one line, time, and for Money the signed amount (money-in colour for In). Two folded rows follow, each hidden when 0: "{n} promos tucked away" opens the Promos filter, "{n} unknown senders" (numbers not in contacts, spec §10) opens the Unknown filter. A footer "{Month} so far  +৳in · ৳out" opens the existing Money list. People are the People category as the classifier and "Move to People" leave it.
6. **Floating bar**: a solid search pill (surface, border, shadow, search and mic icons) beside an ink "New" button with a pencil. Both float 18 dp above the navigation bar; shadows draw outside their bounds and nothing clips them. The list scrolls under them; its bottom padding lets the last row clear the bar. Scrolling down folds "New" to a round button; scrolling up unfolds it. Keeps the existing `heroContainer("search")` / `heroContainer("compose")` flights.

Select mode, swipe actions, filter menu, delete sheet and empty state keep working (empty state restyled with the tokens only).

## 3. Chat

- **Header, one row** (fixes the canvas note): back (44 circle), avatar 40 + name (17/700) over "SMS · SIM {n}" (13, secondary), then the call button. Left edges align with the bubbles' 14 dp margin. Tapping the avatar or name opens the profile, as today. Avatar and name keep their hero keys.
- **Bubbles**: theirs on surface with a 1 dp border (light) or their-bubble colour (dark/black); mine in accent with on-accent text; 22 dp corners, 6 dp on the tail corner of a run's last bubble. Runs, stamps, Delivered and failed lines, reactions and dashed scheduled bubbles keep their v1 behaviour.
- **Amount highlight**: in a received text, the main amount `MoneyParser` reads gets the highlight colour, and a "Copy ৳{amount}" chip shows under the bubble (Copy, then "Copied").
- **Composer**: the quick-reply chips row above one pill (+, field, part counter, send). SIM pill, attachments, send later and the part counter keep working.

## 4. Receipts thread

- A chat whose category is Money opens on a toggle **Receipts | Original SMS** (Receipts first). People and other chats open as today.
- **Receipts**: newest first. The newest one is a full receipt (type icon, type, time, Bricolage amount, perforation, a 2-column grid of the fields found, Copy TrxID, See the SMS). Older ones are compact rows (type, counterparty and date, signed amount, balance after).
- **`ReceiptParser`** (pure Kotlin in `smart/`, digit-normalised input): type label (from the existing money kinds), amount and direction (from `MoneyParser`), fee, balance after, TrxID, the other party's number as written (masked to first 3 and last 3 digits for display). A field it can't find is left out. A message with no amount shows as its original SMS inside Receipts, so nothing is hidden.
- **Original SMS**: today's chat list for the thread.

## Testing

- Unit: fresh-code pick (just under, at and over 5 minutes; Codes off; MMS ignored), Copy → Delete → Undo and the delete after 5 s, the heading sentence (each combination, one vs several people), `ReceiptParser` on an English and Bangla corpus (bKash, Nagad, Rocket, bank; fee, balance, TrxID present and missing).
- Roborazzi goldens re-recorded for every screen (colours change everywhere) at 412×915 and 360×800 with font 1.3; Light and Black for Inbox, Chat and Receipts.
- Device checks (motion feel, shadows, clipboard) wait for the owner's phone.
