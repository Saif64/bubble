# ADR-007: One motion spec, and a seekable screen transition for predictive back

**Status:** Accepted
**Date:** 2026-12-07
**Feature:** bubble-motion
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
Screens and shared elements animated on different clocks, and back was a plain `BackHandler`: nothing moved until the swipe ended. Bubble has its own back stack and no navigation library (ADR-001).

## Decision
- `design/Motion.kt` holds the one screen motion spec: a critically damped spring. Slides, fades and every `boundsTransform` use it.
- The screen `AnimatedContent` runs on a `SeekableTransitionState`. `PredictiveBackHandler` seeks it, following Navigation Compose's `NavHost`.
- While a finger drives it, the same specs become linear tweens, so the screen stays under the finger (a spring's curve would race ahead of the swipe).

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Add Navigation Compose / Navigation 3 | Predictive back built in | New dependency; rewrites the back stack | Too much for one gesture |
| Keep `BackHandler`, only retime | Tiny | Back never follows the finger | The owner asked for it |
| Spring while seeking | One spec everywhere | The screen moves ~60% at a 30% swipe | Doesn't feel driven |

## Consequences
### Positive
- No new dependency; one place to tune motion.
### Negative
- The previous screen is composed during the swipe, so its effects run early (a previewed chat marks itself read; it was already read).
### Risks
- ColorOS may report back progress differently. Mitigation: the gesture is its own commit and can be reverted alone.

## Dependencies
Activity 1.13 `PredictiveBackHandler`, Compose 1.13 `SeekableTransitionState`.
