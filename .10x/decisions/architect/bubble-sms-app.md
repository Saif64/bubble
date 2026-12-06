# Principal architect · bubble-sms-app

**Date:** 2026-12-06 · Full diagram and data flow: spec §8. ADRs 001–005.

## Components and boundaries
| Package | Owns | Talks to |
|---|---|---|
| `sms` | Manifest components (receivers, `HeadlessSmsSendService`, `SENDTO` activity), `SmsSender`, MMS send/download, `ProviderObserver` | Telephony provider, `SmsManager`, `notify`, `data` |
| `data` | Room `bubble.db`, DataStore, repositories (Thread, Message, Contact, Prefs) | Provider, ContactsContract, Room |
| `smart` | Pure-Kotlin classifiers and parsers (codes, money, promos, unknown, Bangla digits) | Nothing. Pure functions with no Android imports |
| `notify` | Channels, MessagingStyle, actions (copy code, reply, mark read) | `data`, `sms` |
| `design` | Tokens, `FloatingCircleButton`, `FloatingPill`, `MessageBubble`, `PinnedGrid`, sheets, `BubbleIcons` | Compose only |
| Feature packages | Screen composables plus a ViewModel each | Repositories via `AppGraph` |

## Failure modes and responses
| Failure | Response |
|---|---|
| Classifier or Room throws in the receiver | The insert has already happened. Notify as a normal message, log a count (no content). |
| Provider insert fails in the receiver | Retry once. If it still fails, post a "Message couldn't be saved" notification that shows the sender and full text, so the code can still be read. This is never silent. |
| Bubble loses the SMS role | Feature screens are gated behind a role check that shows screen 29. No writes are attempted. |
| Send fails (radio off, no service) | Row moves to failed, the bubble shows a red "!", the user retries manually. |
| Exact alarm missed (phone off) | Re-arm on boot. Overdue schedules send once and are marked "sent late". |
| Index drifts from the provider | Reconcile on start; a manual rebuild is in the Smart inbox settings log. |

## Key trade-offs
- **Consistency over speed:** we read the provider instead of a mirrored cache (ADR-002) and accept slightly slower thread lists, mitigated with paging and in-memory joins.
- **Simplicity over flexibility:** one module and manual wiring (ADR-001); split modules only on measured build-time pain.
- **Privacy over convenience:** no network (ADR-003), so updates go through Obtainium.

## Performance budgets
- Cold start to inbox drawn: under 600 ms on the owner's phone.
- SMS broadcast to notification: under 300 ms.
- Search results while typing: under 100 ms for 20k messages.
