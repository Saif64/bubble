# Bubble v2.1 · Architecture (2026-12-15)
Spec: `specs/2026-12-15-bubble-v21-design.md`. ADR-011.
- `SearchIndex` owns filing: `sync()` (new messages), `refile(threads)` (after a move, block, unblock or first reply). `AppGraph.classify` is the one place a category is decided, for the index and the notification alike.
- `SmartRepository` exposes SQL-backed flows. The inbox never loads message bodies.
- `MessageRepository` and `ConversationRepository` tell the notifier when threads are read or deleted, so every path clears the notification.
- Failure modes: a classifier error files under People and still notifies; an interrupted refile starts again, because its version is saved last.
