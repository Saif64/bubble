# Bubble v2.1.1: Hide message

**Status:** scope agreed with the owner on 2026-12-15. The design is not written or approved and nothing is built. Planned for the weekend, next to `plans/2026-12-15-play-store-release.md`.

## Decided by the owner

- **What:** hide a single message (long-press menu) or a whole chat (inbox). New texts in a hidden chat stay hidden too.
- **Protection:** a Hidden place that opens with a fingerprint or the phone's PIN.
- **Storage:** hidden texts stay in Android's SMS store (ADR-002). The "locked vault" that moves them into Bubble's own encrypted storage was offered and not picked.

## Limits to tell the user in the app

- Another SMS app with permission can still show hidden texts.
- What is hidden is Bubble's own data. Uninstalling Bubble forgets it, and the texts show up again.

## What the design must handle

- **Never lose an OTP by accident.** Android gives a new text the id of a deleted newest one (see `AppGraph.onDeleted`). A "hidden" mark must go when its message is deleted, or a later text would arrive hidden.
- **One sender, several threads.** Android splits a sender by spelling and Bubble merges them (ADR-008). Hiding a chat must cover every thread of that sender, including ones created later.
- **Every place a text shows up:** inbox previews and unread counts, the unread card stack, the code ticket, the category pages and "See all", month totals, search (`message_fts`), Photos & links, pins, reminders, scheduled texts, drafts, notifications and their actions.
- **Recents:** no thumbnail while Hidden is open (`setRecentsScreenshotEnabled(false)`, as the v1 spec plans for the app lock).
- **Fingerprint:** the platform `BiometricPrompt`, no new dependency. The postponed app lock (slice 10) needs the same piece, so build it once.
- **Storage:** Bubble's database goes from version 6 to 7, with an exported schema and a migration test.

## Questions for the design

1. What does a new text in a hidden chat do: no notification, or one that says only "New message"? What about a code?
2. Where is the way into Hidden: the filter menu, Settings, or somewhere less obvious?
3. What happens on a phone with no fingerprint or PIN set?
4. Version: the owner named this 2.1.1 (`versionCode` 20101). `RELEASING.md` follows SemVer, where a new feature would be 2.2.0. Keep 2.1.1?

## bubblePhone and bubbleMail

The apps don't sync (owner, 2026-12-15; [details](2026-12-15-bubble-with-bubblephone.md)). bubblePhone reads texts itself to explain a stranger's call and can't know what is hidden here, so a hidden delivery text can still appear as a clue. Add that to the limits shown in the app.
