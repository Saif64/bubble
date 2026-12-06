# ADR-004: Lock the UI to the approved mockups with Roborazzi screenshot tests

**Status:** Accepted
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
The owner approved 34 screens and states (`design/screens.html`) and asked that the UI never break. Code review alone misses visual drift. Bubble's screens need to be tested without a device, on every PR, in CI.

## Decision
- Use Roborazzi (Apache-2.0, maintained; 1.81.0 released 2026-12-02) on Robolectric to render every screen and state as JVM screenshot tests, at 360×800dp and 412×915dp, font scales 1.0 and 1.3, plus Bangla-content variants of the inbox, chat and notification screens.
- Screens are tested through stateless composables fed with fixed fake data, so no provider or clock is involved.
- Golden images live in the repo. The first golden for each screen is reviewed by the owner side by side with the matching mockup, and only then committed.
- CI runs the verify task on every PR, and any pixel difference fails it. Changing a golden requires recording it in the same PR, where the owner sees the before and after.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Paparazzi (layoutlib) | Fast, no Robolectric | Separate rendering engine; mixing it with Robolectric tests is awkward | Robolectric is needed anyway for receiver and provider tests |
| Compose Preview Screenshot Testing (AGP) | Official, uses `@Preview` | Still evolving; less control over devices and font scales | Roborazzi is more flexible today; revisit later |
| On-device screenshot tests | Real rendering | Needs devices or emulators in CI; slow and flaky | Too heavy for every PR |
| Manual review only | No tooling | Misses drift | Fails the owner's "don't break the UI" requirement |

## Consequences
### Positive
- Visual regressions are caught on every PR, before merge.
- The golden images document the UI for contributors.
### Negative
- Golden PNGs make PRs heavier, and font or rendering updates force bulk re-records.
- Robolectric rendering is close to, but not exactly, a real device (fonts, shadows).
### Risks
- **Bangla rendering differs between Robolectric and the device.** Mitigation: device checks for Bangla screens each slice. Robolectric goldens guard against regressions, not absolute fidelity.
- **A golden PR counts as more than 10 files.** Mitigation: screenshot PNGs are generated artifacts. A PR lists its source files against the 10-file limit and its goldens separately, and states this in the PR description.

## Dependencies
- Depends on: ADR-001 (single app module, stateless screens).
- Constrains: every UI slice must ship its screenshot tests and approved goldens in the same PR.
