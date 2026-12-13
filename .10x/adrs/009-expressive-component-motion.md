# ADR-009: Material 3 Expressive springs for components; ADR-007's spring stays for screens

**Status:** Accepted
**Date:** 2026-12-13
**Feature:** bubble-v2
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
v2 should feel lively: the owner asked for M3 Expressive physics on top of every ADR-007 animation. ADR-007's critically damped spring drives screen slides, hero flights and predictive back, where the finger seeks the transition. A bouncy spring there overshoots the screen edge and runs ahead of the swipe. Material3 1.5.0 (BOM 2026.12.00, already in use) ships `MotionScheme.expressive()` as stable API.

## Decision
- `BubbleTheme` passes `MotionScheme.expressive()` to `MaterialTheme`. Component motion reads `MaterialTheme.motionScheme`: spatial specs (with bounce) for position, size and scale; effects specs (no bounce) for colour and alpha.
- Screen-level motion is unchanged: `screenMotion()` for slides, flights and `boundsTransform`, `swipeMotion()` while a back swipe seeks.
- `design/Motion.kt` gains the shared helpers (press squash, expressive item placement); screens never build their own springs.
- Android's animator duration scale is honoured: at 0, every spring ends at once.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Expressive springs for screens too | One scheme everywhere | Screens overshoot; predictive back no longer tracks the finger | Breaks ADR-007's back gesture |
| Hand-tuned bouncy springs in `Motion.kt` | No dependence on M3's scheme | Re-invents M3's tokens; drifts from Material components that already read the scheme | The scheme is stable and free |
| Keep ADR-007 only | Nothing changes | Not the lively feel the owner asked for | Owner's request |

## Consequences
### Positive
- One place sets the feel; Material components used later (switches, sheets) pick up the same physics.
- Screens and back gesture behave exactly as v1.
### Negative
- Two motion vocabularies (screen spring, component springs) that contributors must keep apart.
### Risks
- Bounce on low-end phones can look janky. Mitigation: all component springs go through `Motion.kt`, so one change tones them down.

## Dependencies
ADR-007. Material3 1.5.0 `MotionScheme`.
