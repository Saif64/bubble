# ADR-002: Android's Telephony provider is the only message store; Room holds extras

**Status:** Accepted
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
Every SMS app on a phone shares Android's Telephony provider (`content://sms`, `content://mms`, `content://mms-sms`). The default SMS app is the only one allowed to write to it. Bubble also needs data the provider can't hold: pins, categories, parsed codes and amounts, reactions, schedules, per-person settings, block rules, and a full-text index that works for Bangla. The top anti-goal is losing or missing a message (spec §3).

## Decision
- The provider is the single source of truth for every SMS and MMS. Bubble never keeps its own copy of the message list.
- The Room database `bubble.db` stores extras only, with the tables listed in spec §8. Message text appears in Room only inside `message_fts`, a disposable search index that can be rebuilt from the provider.
- A `ContentObserver` on `content://mms-sms/` drives an incremental indexer that tracks the last `_id` per table, plus a reconcile on app start for deletions.
- Settings live in Preferences DataStore.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Mirror all messages into Room (QKSMS style) | Fastest list queries, one query language | Two copies drift; edits by other apps are missed; switching apps can lose data | Violates "never lose a message" |
| Provider only, no Room (Fossify style) | Simplest | Nowhere to keep pins, schedules, categories; slow `LIKE` search with poor Bangla matching | Can't deliver the smart inbox or search |

## Consequences
### Positive
- Switching to Google Messages and back is lossless, and existing texts appear at once after setup.
- Backup and restore operate on the same store every SMS app uses.
### Negative
- Thread list queries go through `ContentResolver`, which is slower than Room. Derived data (category, last code) has to be joined in memory from Room.
- The provider's schema has OEM quirks (extra columns, ColorOS behaviour), which must be tested on the owner's phone.
### Risks
- **The index lags or drifts from the provider.** Mitigation: the index is disposable. Show provider data directly, use the index only for search and categories, and offer a rebuild.
- **OEM provider quirks.** Mitigation: device checks on the OPPO phone and a stock emulator every slice (spec §13).

## Dependencies
- Depends on: ADR-001.
- Constrains: search (FTS4 with `unicode61 remove_diacritics=0`), backup format (export from the provider), and the MMS ADR (written after the slice 12 spike), which must also write MMS into `content://mms`.
