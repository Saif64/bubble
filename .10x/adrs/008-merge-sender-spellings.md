# ADR-008: One chat per sender, whatever spelling Android stored

**Status:** Accepted (owner, 2026-12-07)
**Date:** 2026-12-07
**Feature:** sender-merge
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
Android keeps one thread per exact sender string. Banks and shops send under several spellings: on the owner's phone City AMEX arrives as `CITY_AMEX`, `CITYAMEX`, `CITYAMEX.`, `CITY AMEX.` and `CITY AMEX` (5 threads, 275 texts; the newest holds 2). 20 senders split into 47 threads. Bubble showed each thread as its own chat, so a chat looked nearly empty. Phone numbers never split (Android matches them loosely).

## Decision
`mergeSenderSpellings()` joins 1:1 threads whose sender has letters and whose names are equal after upper-casing and dropping everything but letters and digits. The merged `Conversation` keeps the newest thread's name, text and date, the **oldest** thread id as `threadId` (stable, so pins, colours and hero keys don't move when a new spelling arrives), every id in `threadIds` (newest first) and the other spellings in `aliases`. The chat loads and marks read all of them; read, pin, mute, delete and block act on all of them. Opening a chat by any of its thread ids (notification, search, Codes, Money) lands on the merged chat.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Show Android's threads as they are | No code | The owner's bug | Rejected |
| Rewrite the provider (move messages into one thread) | Every app agrees | Writes to the user's message store, irreversible, ColorOS may resplit | Too risky for a display problem |
| Merge numbers too | — | Android already matches numbers | No need |

## Consequences
- Positive: no data is changed; un-merging is a code revert.
- Negative: two notifications can show for one merged sender (one per Android thread). A pin or colour set on a newer spelling in v1.0.1 shows only after re-pinning.
- Risk: two different senders with names equal after dropping punctuation would merge (e.g. `ABC-1` and `ABC1`). Accepted: same brand in practice.
