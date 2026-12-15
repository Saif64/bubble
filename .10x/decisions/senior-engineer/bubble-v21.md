# Bubble v2.1 · Approach (2026-12-15)
Spec: `specs/2026-12-15-bubble-v21-design.md`.
- `MAX(date)` with bare columns and `GROUP BY thread_id` is SQLite's documented way to get the newest row per group.
- Refiling must keep reactions stored in the same `message_meta` row.
- No `LIMIT` in a provider sort order (Android may refuse it): read the sorted cursor and stop.
- Sheets and the ticket move in the draw phase only.
