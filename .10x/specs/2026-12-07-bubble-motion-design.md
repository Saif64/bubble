# v1.1 motion: design

Approved by the owner on 2026-12-07. Goal: a tapped item flies to its new place, as Flutter's `Hero` does, and motion feels smooth app-wide.

## Why v1.0.0 felt rough
1. The screen slid on a 380 ms tween while the avatar flew on its own spring.
2. Chat opened with an empty title, so the avatar landed as a grey `#` and then changed.
3. Contact photos were decoded again on every screen and popped in late.
4. The avatar's initial didn't scale with its circle.

## Scope
1. One no-bounce spring for screen slides, flights, and the search and compose morphs.
2. Chat and Profile have the name and photo on their first frame; decoded photos are cached.
3. The name flies with the avatar: inbox (row or pinned) → chat → profile, and back.
4. Predictive back: the swipe drives the screen transition; release finishes or cancels.
5. New bubbles rise from behind the composer. Opening a chat never animates.

Out of scope: sheets, menus and list reordering (unchanged), flights from Search, Codes and Money rows, new dependencies.

## Acceptance
- Screenshot goldens are unchanged (hero modifiers do nothing without a shared scope).
- On the owner's phone: no grey flash on opening a chat, a half-swipe back can be cancelled, and a sent text rises into place.
