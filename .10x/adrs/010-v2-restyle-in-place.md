# ADR-010: v2 restyles in place on a long-lived `v2` branch

**Status:** Accepted
**Date:** 2026-12-13
**Feature:** bubble-v2
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
v2 changes the look of every screen (new tokens in all themes) and the layout of Inbox and Chat, and adds a Receipts view. v1 must stay releasable from `main` meanwhile. The data, SMS, MMS and notification layers do not change.

## Decision
- Restyle in place: v2 replaces `Palette` values, `BubbleType` and the Inbox and Chat composables. ViewModels gain the state v2 needs; repositories gain only small read helpers.
- All work goes to the long-lived `v2` branch (no upstream, so it can never push to `main`), one small PR per slice into `v2`. `main` keeps v1 and its fixes; `v2` merges `main` in when v1 changes.
- Screens other than Inbox, Chat and Receipts take the new tokens without layout changes, so they stay usable and consistent while they wait for their own slices.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| A v1/v2 switch inside the app | Compare on one install | Two UIs to keep working; doubles goldens | The branch already separates them |
| Separate `ui-v2` module | Clean boundary | Breaks ADR-001's single module; heavy for a restyle | Too much structure |
| Straight to `main` | No branch upkeep | v1 releases would ship half a redesign | Owner wants `v2` apart |

## Consequences
### Positive
- No duplicated screens; every screen stays consistent in colour.
### Negative
- Every golden changes in the foundation slice; that PR lists them separately.
- `main` fixes must be merged into `v2` regularly.
### Risks
- Merge conflicts in `InboxScreen` and `ChatScreen` if v1 keeps changing them. Mitigation: merge `main` into `v2` before each slice.

## Dependencies
ADR-001, ADR-004 (goldens), ADR-007, ADR-009.
