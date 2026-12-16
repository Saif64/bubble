# Bubble v2.3: design

Owner, 2026-12-16: "apply the new design polishes and new approved design features in the app and release the next bump version", then "the notification and island should be exactly like the design. everything should match exactly". The boards are the approved 16 Dec 2026 mockups: Inbox, Chat, TextIsland and Fallbacks (390pt wide, so a board px is `N.pt`). Branch `feat/redesign-2.3` from `fix/inbox-read-card-on-return`, released as `v2.3.0`. **(my call)** marks choices the boards don't settle.

## 1. Look
- **Light is the default theme** (the boards are light). Black, Dark and Auto stay in Appearance. **(my call)**
- **Palette:** page #F6F3EE, cards white with #E3DDD3 outlines, ink #16141A, accent #4338CA, money in #0B7A5C. Your own bubbles are ink on the light theme unless you pick an accent.
- **People colours:** each person gets one of six pastels (avatar, featured card, chat header) with a deep partner (their avatar on their own pastel) and a soft ink for small text on it. Avatars are speech-shaped: round but for one tight bottom corner.

## 2. Inbox
"Messages" in 40pt Display, Filter (outlined) and New message (ink). "WAITING ON YOU · N", then the unread stack: the newest card in the person's pastel with Reply and Mark read, the next two peeking 11pt lower and 12pt narrower a side. The lime code tile with Copy beside the newest payment with its balance. "Everyone" with Mark all read, then plain rows (46pt avatar, accent dot). An ink search pill floats at the bottom.
- Edit (select) and Settings moved into the filter menu; a long press on the title still opens Settings. **(my call)**

## 3. Chat
The person's pastel band with rounded bottom corners: back, their deep avatar, name in 24pt Display, "SMS · <SIM>" (tap to switch SIM), and an ink call button. Their bubbles take their tint; yours are ink. 22pt bubbles with a 6pt tail, 16pt text; a received amount sits on a white bold chip; a reaction hangs off the bottom corner in a ringed white circle. A date pill, quick replies with one tight corner, an outlined +, the field in its own pill, and the ink mic/send.

## 4. Text island (ADR-016)
Opt-in in Notifications › At the camera: a new text wraps the camera as an ink island that opens into the text, with Reply and Copy. It needs "Display over other apps"; without it the fallbacks on the Fallbacks board apply: the tinted bubble notification (A) and a chat bubble (C). No INTERNET, no CALL_PHONE (ADR-003).

## Not in v2.3
The other bubblePhone boards (bubblePhone ships them itself), a dark version of the pastel look, and the heads-up notification covering the island for its first seconds (Android draws it).

## Testing
Pure-JVM tests for the island's state, notifier tests for the tints, and re-recorded Roborazzi goldens for every screen.
