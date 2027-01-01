# ADR-005: Lucide icons via compose-icons' Android vector drawables

**Status:** Accepted; the icons are unchanged, but since ADR-018 their outlines are in `rust/src/ui/icons.rs` and compose-icons is gone
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
The owner asked for modern icons and pointed to [compose-icons](https://github.com/composablehorizons/compose-icons) (MIT, v2.2.1, 2025-12-18). They chose Lucide after comparing it live with Material Symbols Rounded and Tabler across all screens. The approved mockups use 47 Lucide icons (`design/icons/lucide.svg`).

## Decision
- Depend on `com.composables:icons-lucide-android` (version pinned in the plan; 2.2.1 at the time of writing). It ships Lucide as Android vector drawables (`R.drawable.*`), drawn in Compose with `painterResource`.
- Release builds enable resource shrinking, so only the icons Bubble uses end up in the APK.
- Icons are tinted with theme colours, never hard-coded colours, so per-person accents work.
- Where compose-icons' Lucide version names an icon differently from `design/icons/lucide.svg` (Lucide renamed some icons, e.g. `trash-2` to `trash`), the plan maps names once in a single `BubbleIcons` object.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Copy the 47 SVGs into `res/drawable` by hand | No dependency, exact match to the mockups | Manual conversion and updates; drifts from upstream | The owner asked for compose-icons; shrinking removes the size cost |
| compose-icons CMP variant (ImageVector code) | Type-safe `Lucide.Search` | Thousands of Kotlin files in the build | Android drawables are lighter for an Android-only app |
| Material Symbols Rounded | Native Android look, filled variants | Less iOS-like; the owner picked Lucide | Owner decision |

## Consequences
### Positive
- Consistent, modern line icons that match the approved mockups and are easy to update.
- Licenses are compatible with GPL-3.0 (Lucide ISC, compose-icons MIT). Both are credited in the README.
### Negative
- One extra dependency. Its Lucide snapshot may lag upstream Lucide.
### Risks
- **compose-icons stops being maintained.** Mitigation: vendoring the 47 drawables is a one-PR fallback, since the icon set is small and fixed.

## Dependencies
- Constrains: the `design` package (the `BubbleIcons` mapping), and the screenshot goldens in ADR-004.
