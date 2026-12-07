# Motion (v1.1, shipped in v1.0.1)

Built 2026-12-07 per `specs/2026-12-07-bubble-motion-design.md` and ADR-007, one commit each:
1. `screenMotion()` in `design/Motion.kt`: a no-bounce spring (stiffness 300, ~400 ms) for slides, fades and every shared-bounds flight.
2. First frame: `ConversationRepository.known(threadId)` (the last loaded list) seeds the chat and profile header; `Avatar` keeps decoded photos in an 8 MB `LruCache`.
3. `Modifier.heroText(nameHeroKey(id))`: the name flies with the picture, inbox row or pinned label → chat name chip → profile name. The row name sits in a `Box(weight, alignByBaseline)` so its bounds hug the glyphs; goldens unchanged.
4. Predictive back: `SeekableTransitionState` + `rememberTransition` + `PredictiveBackHandler`, after Navigation Compose's `NavHost`. While a swipe drives it, slides, fades and flights use `swipeMotion()` (linear 400 ms) so they stay under the finger. A cancelled swipe seeks back to 0 and snaps. `BackStack.previous` added.
5. New texts in an open chat: the list rises by exactly the new row's height (`animateScrollBy` with `screenMotion`) after it is laid out behind the composer. `animateScrollToItem(…, Int.MAX_VALUE / 2)` jumped in one frame, so it isn't used. Opening a chat still jumps straight to the newest text.

**Deviations:** none from the spec. **Debt:** `SWIPE_MS` is public but only used in `Motion.kt`.
