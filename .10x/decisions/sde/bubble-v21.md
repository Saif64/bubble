# Bubble v2.1 · built (2026-12-15)
All of the spec, on branch `v2.1`. The owner asked for speed over test-first work midway, so later parts got a few tests afterwards.
- `SearchIndex` reads only new messages (ADR-011) and runs only on screen; the receiver files the one text it announces.
- `MessageRepository` and `ConversationRepository` report reads and deletes, which clears notifications and, for deletes, updates the index before Android reuses the id.
- `UnreadStack` is driven by one number read only while placing cards. `tappableLinks` replaces Compose link annotations, which swallow a long press.

## Tech debt
- Goldens don't cover the Move to, Remind me and Select text sheets.
- `InboxViewModel` and `ChatViewModel` wiring still has no tests.
- Per-text CPU was 35 ms before the stack and sections, 63 ms after: worth a profile (the emulator needs `simpleperf -e cpu-clock` and a profileable build).
