# ADR-014: Hidden messages are marks in Bubble's own database

**Status:** Accepted
**Date:** 2026-12-15
**Feature:** bubble-v22
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
The owner wants to hide single messages and whole chats behind a fingerprint. Android's message store is Bubble's only store of messages (ADR-002), any app with `READ_SMS` can read it, and it gives a deleted newest message's id to the next one that arrives. One sender can span several threads (ADR-008).

## Decision
- Two tables in `bubble.db` version 7: `hidden_sender` (the sender's key: last ten digits of a number, letters and digits of a name, or the thread for a group) and `hidden_message` (id, thread and **date**). The messages stay in Android's store.
- A message counts as hidden only if its id **and** date match, so a new text that inherits an id is never hidden by accident.
- The index files hidden texts under the category `Hidden`, as blocked ones go under `Blocked`. The category pages, ticket, payments and month totals then leave them out without knowing about hiding.
- `Conversation.hidden` marks a hidden chat. Screens that show such a chat sit behind one gate, `HiddenGate`, which asks Android's `BiometricPrompt` for a strong biometric or the phone's PIN. The unlock lives in memory and ends when the app leaves the screen.

## Alternatives Considered
| Alternative | Why Not |
|---|---|
| A vault: move texts to Bubble's own encrypted storage | Hides them from other apps too, but an uninstall loses them for good and there is no backup screen yet. Offered; the owner didn't pick it |
| Marks by thread id | A new spelling of the sender starts a new thread, which would show |
| A flag column on `message_meta` | Sent messages have no row there, and filing a text rewrites its row |

## Consequences
- Positive: nothing is moved or copied, so hiding can't lose a message. Unhiding is deleting a mark.
- Negative: other SMS apps still show the texts, and an uninstall forgets the marks. The Hidden screen says so.
- Risk: a new screen that reads messages can forget to leave hidden ones out. `HiddenItems.hides` is the one check to use.
