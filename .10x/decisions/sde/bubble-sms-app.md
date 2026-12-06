# SDE · bubble-sms-app

## Slice 0 (2026-12-06): PR #1 (0a) and PR #2 (0b, stacked)

**Built**
- Gradle 9.9.3 wrapper (checksum pinned); AGP 9.5.3 with built-in Kotlin, aligned to 2.5.0 by the Compose compiler plugin; version catalog.
- `:app` (`io.github.saif64.bubble`, minSdk 33, compileSdk 37.1, targetSdk 37), edge-to-edge activity.
- `check<Variant>NoInternet` gate via `SingleArtifact.MERGED_MANIFEST`, proven by a negative check.
- Roborazzi harness with goldens in `app/src/test/screenshots`; CI with build, tests, screenshots, lint, gates, and ktlint 1.8.0 (checksum-verified).
- `BubbleColors`, `BubbleShapes`, `BubbleType`, `BubbleTheme` (always black); `BubbleIcons` (Lucide `lucide_ic_*` drawables).
- `WelcomeScreen` (screen 11) with 5 goldens; `MainActivity` shows it.

**Deviations from the plan**
- `compileSdk` is **37.1** (`release(37) { minorApiLevel = 1 }`): Compose BOM 2026.12.00 (Compose 1.13.1) requires it. Gradle installed SDK Platform 37.1 under the already-accepted SDK license.
- **Robolectric tests render on SDK 35** (`app/src/test/resources/robolectric.properties`): Robolectric 4.18.1 needs Java 21 for SDK 36 and 37, and the toolchain is Java 17. Moving to Java 21 later lets tests move to 37.
- `createComposeRule` comes from `androidx.compose.ui.test.junit4.v2` (the v1 one is deprecated).
- `settings.gradle.kts` landed in Task 1 (the plugin repositories were needed to resolve the root plugins), and `include(":app")` in Task 2.
- **Floating components** (`FloatingCircleButton`, `FloatingPill`) moved to slice 1, where the inbox first uses them, so no unused code ships.
- Added `.editorconfig` (ktlint official style plus a `@Composable` naming exemption) and a ktlint checksum pin (security review finding).

**Tech debt**
- `WelcomeScreen(onSetDefault = {})` is a no-op until slice 1 (marked `shortcut:` in `MainActivity`).
- GitHub Actions are pinned by major tag, not commit SHA (low risk; see the security review).
