# Bubble v2
ADR-009 (expressive component motion), ADR-010 (restyle in place on `v2`). Spec: `specs/2026-12-13-bubble-v2-design.md`.

**Components**
- `design/Palette.kt`: v2 values for Light, Dark, Black; new `highlight`, `onHighlight`, `moneyIn`, `ink`, `onInk`. `paletteOf` keeps accent and their-bubble overrides.
- `design/BubbleTheme.kt`: `Display` font family (Bricolage) and display styles in `BubbleType`; `MaterialTheme(motionScheme = MotionScheme.expressive())`.
- `design/Motion.kt`: `pressSquash()` and expressive item placement, beside the unchanged `screenMotion()` / `swipeMotion()`.
- `design/UndoBar.kt`: a floating "… · Undo" bar with a timeout callback (the app has no snackbar).
- `inbox/`: `FreshCode.kt` (pure: newest Codes SMS under 5 min), `Digest.kt` (pure: heading parts from counts), `CodeTicket.kt`, `InboxSections.kt` (People, Services), the floating bar in `InboxScreen.kt`. `InboxViewModel` adds ticket, digest, people, services and month state, and Copy / Delete / Undo events; a 1 s ticker runs only while a fresh code exists.
- `smartinbox/SmartFormat.kt`: month totals move here from `SmartListsViewModel`, shared with the inbox footer.
- `smart/ReceiptParser.kt` (pure): fee, balance after, TrxID, counterparty; amount and direction reuse `MoneyParser`. `MoneyParser` exposes the main amount's text range for the chat highlight.
- `chat/`: header row in `ChatScreen.kt`; bubble colours in `design/MessageBubble.kt`; `Receipts.kt` for Money threads; `ChatViewModel` exposes the thread's category and parsed receipts.

**Data flow:** unchanged sources (`ConversationRepository`, `SmartRepository`, `MessageRepository`, settings). No schema change; `bubble.db` stays v5.

**Failure modes**
| Failure | Behaviour |
|---|---|
| Process dies during the Undo window | Nothing is deleted (the delete runs only when the bar times out) |
| Delete fails (not default SMS app) | Ticket comes back; same handling as today's deletes |
| Clock changes while a ticket shows | Age is recomputed each tick; a negative age counts as fresh until 5 min pass |
| Receipt field not found | Field left out; no amount → original SMS shown |
| Codes category switched off | No ticket, no Codes rows in Services |
