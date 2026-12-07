# Sender merge + pinned chats (v1.0.2)

- `data/SenderMerge.kt`: `mergeSenderSpellings()` and `senderKey()` (ADR-008), tested in `SenderMergeTest`. `Conversation` gained `threadIds` (newest first) and `aliases`; `ConversationRepository.known/conversation/primary` look up by any thread id.
- Chat loads `MessageRepository.messages(threadIds)` (`thread_id IN (…)`), marks all read, and `Notifier.visibleThreads` silences all of them while open.
- Inbox read/pin/mute/delete/Move to People, profile mute/pin/delete/block and Media act on every thread or spelling. A merged chat takes the category of its newest classified thread.
- Search, Codes, Money and notification taps open the merged chat (`primary`).
- Pinned chats leave the list outside select mode (owner, like iOS). An unread pinned chat shows its newest text in a bubble above its picture (`Glimpse` in `InboxScreen`), animated with `screenMotion`; goldens re-recorded for that.
- Verified on the emulator with `CITYAMEX`, `CITY_AMEX`, `CITY AMEX.`: one chat with all 61 texts by date; pin by swipe leaves the list; a new text shows the glimpse; reading removes it.
- Debt: two notifications can still show for one merged sender (one per Android thread).
