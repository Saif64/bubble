# Bubble v2 · built (2026-12-13, branch `v2`)

All seven slices of the plan, pushed straight to `v2` in small commits (owner: "directly push into v2 and do all at once"), so no per-slice PRs.

## Built
- Foundation: v2 colours for Light, Dark, Black; Bricolage Grotesque (static 600/700/800 from `ateliertriay/bricolage@84745e5`, OFL); `MotionScheme.expressive()` and `squashClickable`; `.pt` / `.ptSp` for sizes drawn on the 390 pt canvas.
- Inbox: floating search pill and ink New button (label folds on scroll down); code ticket (under 5 min, Copy → Delete → 5 s Undo); heading sentence, People cards, Services card, folded promos and unknowns, month footer.
- Chat: one-row header, v2 bubbles, amount highlight with Copy chip, one composer pill with quick replies.
- Receipts for money senders, with `ReceiptParser`.

## Deviations from the spec
- Sizes in the spec are canvas px at 390 pt, not mockup px: the code writes them with `.pt`, which undoes the × 1.3 scale.
- Top bar keeps Edit and Filter beside the new Settings button, so select mode and every filter stay reachable.
- Back on a filtered inbox returns to the sorted home (the "All n" link needed a way back).
- The part counter sits under the text inside the composer pill; quick replies show only while the field is empty.
- Service rows use the round avatar, not a square tile, so the avatar flight to the chat still works.
- The accent swatches are now Default (the theme's own), Green, Purple, Orange, Pink, Teal, Custom; a saved Blue shows as Custom.

## Tech debt
- The glimpse bubble above an unread pinned chat is gone; the big card on top shows the newest unread person instead.
- Screens beyond Inbox, Chat and Receipts have v2 colours only.
- Heading and month line are computed when the inbox data changes, not at midnight.

## Pins, sections, restricted settings (2026-12-13)
- `homeOf`: pinned chats of any kind (not blocked) in pin order, minus the featured person; People = the 5 newest unpinned; promos and unknowns count only unpinned chats; per-section unread ids for Mark read (the featured person counts as People unless pinned).
- Home long-press opens `ChatMenu` (bottom sheet over `GroupRow`s); actions reuse the swipe actions (`InboxEvent.Act`). Filtered lists keep long-press → select mode; Select is also in the menu.
- `ConversationItem.muted` when every thread behind the chat is muted.
- Welcome: after the role request returns without the role, a card explains restricted settings and opens App info; the page scrolls to it.
