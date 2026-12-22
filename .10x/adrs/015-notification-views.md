# ADR-015: Notifications draw their own content inside the conversation style

**Status:** Accepted; the chat part is superseded by ADR-016
**Date:** 2026-12-15
**Feature:** bubble-v22
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
The owner wants notifications that look like Bubble. Android 12+ always draws the header and the buttons; an app can only supply the middle, as `RemoteViews`, which the system's own process inflates. That process can't load Bubble's fonts, and a layout it can't inflate loses the notification.

Custom content on a `MessagingStyle` notification loses its buttons: `StandardTemplateParams.decorationType` hides them on every version from 12 to 17, seen on the emulator too. `DecoratedCustomViewStyle` keeps them, inline reply included.

## Decision
- Chat notifications use `DecoratedCustomViewStyle` with custom collapsed, pop-up and opened content, and keep their conversation shortcut. Android picks the channel by that shortcut whatever the style is, so per-person sounds still work.
- A person the user made a **priority conversation** keeps `MessagingStyle`, since only a conversation rings through Do Not Disturb. Bubble draws their collapsed line only.
- Every chat is its own notification group. Up to Android 15 that stops the system from folding four chats into a plain list; from 16 on it may still do so, and opening the list shows Bubble's content.
- Only plain layouts and the oldest `RemoteViews` calls (text, bitmap, visibility, add view), so every supported version and maker's skin can inflate them. Colours are resources with a night variant.
- Codes and amounts are drawn to a bitmap in Bricolage, tinted by the layout, with a content description.
- Building the views is guarded: on any error the plain conversation notification is posted.

## Alternatives Considered
| Alternative | Why Not |
|---|---|
| Custom content on `MessagingStyle` for everyone | No Reply, Copy or Mark read buttons. Own buttons can't offer inline reply: attaching a `RemoteInput` to a custom view is a hidden API |
| Only colours and icons on Android's own layout | Can't show a ticket, a receipt or bubbles |
| The whole content as one picture | No text for screen readers, no wrapping, wrong with large fonts |

## Consequences
- Positive: one look in the app and in the shade, and no feature lost.
- Negative: chats leave Android's "Conversations" section unless made a priority. Eight small layouts to check on new Android versions, and makers' skins can crop them.
- Risk: the content height is limited and differs by version, so the important line always comes first.
