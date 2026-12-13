# Bubble v2
- Screens stay stateless composables over one ViewModel `StateFlow`; new logic that can be pure (fresh code, digest, receipts, month totals) lives in pure functions with unit tests.
- Colours only through `BubbleColors` / `LocalPalette`; icons only through `design/BubbleIcons.kt` (Lucide); copy in `strings.xml` (plurals for counts); sizes in mockup px with `BubbleTheme`'s × 1.3.
- Springs only through `design/Motion.kt` or `MaterialTheme.motionScheme` (ADR-009); no ad-hoc `spring()` in screens.
- Floating controls draw their shadow outside their bounds (`dropShadow` before `clip`); no parent may clip them.
- Deleting an SMS only through `SmartRepository.delete` / `MessageRepository.delete`.
- Repo rules hold: no `@Suppress`, no lint baseline, no new warnings, ktlint 1.8.0, Conventional Commit subjects without attribution, goldens via `testing/Snap.kt`.
