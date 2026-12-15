# ADR-011: The smart index answers the home screen, and only new messages are read

**Status:** Accepted · **Date:** 2026-12-15 · **Feature:** bubble-v21 · **Author:** 10x-Team (Architect + Staff Engineer)

## Context
v2's home loaded every filed text (three times), every code and payment with its body, and the ids of every SMS and MMS after each change to the message store: about 22,000 rows on the owner's phone. The indexer compared all ids after each change, also in the background.

## Decision
- `message_meta` gets `thread_id` and `date` with indices, and the home's questions become SQL over it (newest category and payment per thread, month totals, newest codes).
- One row in `index_state` holds the last indexed SMS and MMS id, the message count and the sorting rules' version. A sync reads messages past those ids; ids are compared in full only if the count doesn't add up. A new rules version refiles everything once.
- The index runs only while the app is on screen. The receiver files the one text it just announced.

## Alternatives considered
| Alternative | Pros | Cons | Why not |
|---|---|---|---|
| Keep v2's flows, add debouncing | Small change | Still reads everything per change | Doesn't reach v1's cost |
| Copy all messages into Room | Fast lists | A second copy that drifts | Breaks ADR-002 |
| WorkManager job for indexing | Batches work | New dependency, wakes the phone | Nothing needs the index while the app is closed |

## Consequences
- Positive: cost per text no longer grows with the size of the store; close to nothing runs in the background.
- Negative: `message_meta` repeats the thread id and time of each received text (not its body).
- Risk: if a message is deleted and another takes its id inside one sync, the new one is missed. The full comparison on the next deletion repairs it.

## Dependencies
ADR-002 (provider is the store), ADR-008 (merged senders: a chat asks for all its threads). `bubble.db` version 6.
