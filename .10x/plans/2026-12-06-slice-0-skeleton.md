# Slice 0 (skeleton) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A buildable Bubble app that launches into the approved welcome screen (screen 11), with design tokens, floating components, Lucide icons, screenshot tests, a no-INTERNET gate, and CI.

**Architecture:** One `:app` module (ADR-001) using AGP 9 built-in Kotlin with the Compose compiler plugin. Screens are stateless composables tested with Roborazzi on Robolectric (ADR-004). A Gradle task fails any variant whose merged manifest requests INTERNET (ADR-003).

**Tech Stack (verified 2026-12-06 against services.gradle.org, Google Maven, Maven Central):** Gradle 9.9.3 · AGP 9.5.3 (needs Gradle ≥ 9.6.0, JDK 17, supports API 37) · Kotlin 2.5.0 via `org.jetbrains.kotlin.plugin.compose` (aligns built-in Kotlin's KGP) · Compose BOM 2026.12.00 · activity-compose 1.13.0 · core-ktx 1.19.1 · Roborazzi 1.81.0 · Robolectric 4.18.1 · JUnit 4.13.2 · `com.composables:icons-lucide-android` 2.2.1.

**Spec:** `.10x/specs/2026-12-06-bubble-sms-app-design.md` (§6 tokens, §7 screen 11, §13 tests, §15 slice 0) · ADR-001, 003, 004, 005 · UI reference `design/screens.html` ("11 · Welcome & default SMS").

## Global Constraints
- Package and application ID `io.github.saif64.bubble`; minSdk 33; compileSdk and targetSdk 37.
- Never apply `org.jetbrains.kotlin.android` or kapt (AGP 9 built-in Kotlin).
- No `android.permission.INTERNET` in any merged manifest.
- Colours only from tokens: background `#000000`, surface `#1C1C1E`, border `#FFFFFF1A`, accent `#30D158`, text secondary `#8E8E93`, on-accent text `#00210C`.
- Every user-facing string in `res/values/strings.xml`.
- Icon-only buttons have content descriptions; touch targets ≥ 48dp.
- Conventional Commit subjects, no attribution. Code lands via PRs: 0a (build + CI) into `main`, 0b (UI) stacked on 0a. Source files ≤ 10 per PR; generated files (Gradle wrapper, golden PNGs) are listed separately in the PR body.
- Each commit compiles on its own.

## Review Focus
1. **Large font (1.3×) on a 360dp-wide phone:** the welcome copy must wrap, never clip, and the button must stay visible. Pinned by `welcome_360x800_font130` in Task 9.
2. **Light system theme:** Bubble must stay black (the designed theme) even when the phone is in light mode. Pinned by `welcome_412x915_lightSystem` in Task 9, whose image must equal the dark-mode image.
3. **A dependency silently adding INTERNET:** the gate must fail. Pinned by the negative check in Task 3.
4. **Gesture-nav and status-bar insets (edge-to-edge):** the button must not sit under the navigation bar. Pinned by `Modifier.safeDrawingPadding()` on the screen root in Task 9 and checked on device in Task 10.
5. **Icon resource names differ from the mockup's Lucide names** (Lucide renamed icons): pinned by `BubbleIcons` compiling against real `R.drawable` names in Task 8.

---

## PR 0a · `feat/slice-0a-gradle-skeleton` → `main`

### Task 1: Gradle wrapper, version catalog, root build
**Files:** Create `gradle/wrapper/*`, `gradlew`, `gradlew.bat` (generated with Gradle 9.9.3), `gradle.properties`, `gradle/libs.versions.toml`, `build.gradle.kts`.
**Produces:** catalog aliases `android-application`, `kotlin-compose`, `roborazzi` (plugins); `androidx-core-ktx`, `androidx-activity-compose`, `compose-bom`, `compose-ui`, `compose-foundation`, `compose-material3`, `compose-ui-tooling-preview`, `compose-ui-test-junit4`, `junit`, `robolectric`, `roborazzi`, `roborazzi-compose`, `roborazzi-junit-rule`, `icons-lucide` (libraries).
- [ ] **Step 1:** Generate the wrapper with a temporary Gradle 9.9.3 distribution: `gradle wrapper --gradle-version 9.9.3 --distribution-type bin`.
- [ ] **Step 2:** In `gradle.properties`, set `org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8`, `android.useAndroidX=true`, `org.gradle.configuration-cache=true`, `kotlin.code.style=official`.
- [ ] **Step 3:** Root `build.gradle.kts` declares `android-application`, `kotlin-compose` and `roborazzi` with `apply false`.
- [ ] **Step 4:** Verify with `./gradlew --version`. Expected: `Gradle 9.9.3`.
- [ ] **Step 5:** Commit `build: add Gradle 9.9.3 wrapper and version catalog`.

### Task 2: App module with an empty Compose activity
**Files:** Create `settings.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/io/github/saif64/bubble/MainActivity.kt`, `app/src/main/res/values/strings.xml`.
**Produces:** `class MainActivity : ComponentActivity()` calling `enableEdgeToEdge()` then `setContent { }`; string `app_name` = `Bubble`.
- [ ] **Step 1:** `settings.gradle.kts`: `rootProject.name = "bubble"`, repositories `google()` and `mavenCentral()` (the only two), `include(":app")`.
- [ ] **Step 2:** `app/build.gradle.kts`: plugins `android-application` and `kotlin-compose`; `namespace` and `applicationId` `io.github.saif64.bubble`; SDK values from Global Constraints; `versionCode = 1`, `versionName = "0.1.0"`; `buildFeatures.compose = true`; Java 17; release `isMinifyEnabled = true`, `isShrinkResources = true`.
- [ ] **Step 3:** Manifest: one exported launcher activity `.MainActivity`, `android:theme="@android:style/Theme.Material.NoActionBar"`, `android:label="@string/app_name"`, no permissions.
- [ ] **Step 4:** Verify with `./gradlew :app:assembleDebug`. Expected: `BUILD SUCCESSFUL`, and `app/build/outputs/apk/debug/app-debug.apk` exists.
- [ ] **Step 5:** Commit `feat(app): add app module with an empty Compose activity`.

### Task 3: No-INTERNET gate
**Files:** Modify `app/build.gradle.kts`.
**Produces:** a task `check<Variant>NoInternet` for every variant, wired into `check`.
- [ ] **Step 1:** Add an abstract task class `CheckNoInternetPermission` with `@get:InputFile mergedManifest: RegularFileProperty` that throws `GradleException("<variant> manifest requests android.permission.INTERNET; Bubble must never go online (ADR-003)")` when the file contains `android.permission.INTERNET`. Register it per variant in `androidComponents.onVariants`, reading `variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)`.
- [ ] **Step 2 (negative check, not committed):** Temporarily add `<uses-permission android:name="android.permission.INTERNET"/>` to the manifest, then run `./gradlew :app:checkReleaseNoInternet`. Expected: FAIL with the message above. Revert.
- [ ] **Step 3:** Run `./gradlew :app:checkDebugNoInternet :app:checkReleaseNoInternet`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 4:** Commit `build: fail any variant whose manifest asks for INTERNET`.

### Task 4: Screenshot-test harness
**Files:** Modify `app/build.gradle.kts`.
- [ ] **Step 1:** Apply the `roborazzi` plugin; set `roborazzi { outputDir.set(file("src/test/screenshots")) }`; `testOptions.unitTests.isIncludeAndroidResources = true`; test dependencies `junit`, `robolectric`, `roborazzi`, `roborazzi-compose`, `roborazzi-junit-rule`, `compose-ui-test-junit4`; `debugImplementation` the Compose `ui-test-manifest`.
- [ ] **Step 2:** Verify with `./gradlew :app:verifyRoborazziDebug`. Expected: `BUILD SUCCESSFUL` (no tests yet).
- [ ] **Step 3:** Commit `test: add Roborazzi and Robolectric screenshot harness`.

### Task 5: CI
**Files:** Create `.github/workflows/ci.yml`.
- [ ] **Step 1:** Trigger on `pull_request` and pushes to `main`. One job on `ubuntu-latest`: checkout, `actions/setup-java` (Temurin 17), `gradle/actions/setup-gradle`, then `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:checkDebugNoInternet :app:checkReleaseNoInternet`, then ktlint (pinned release jar) over `app/src/**/*.kt`. On failure, upload `app/build/outputs/roborazzi` as an artifact so diffs can be inspected.
- [ ] **Step 2:** Run the same Gradle command locally. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 3:** Commit `ci: build, test, lint and guard the manifest on every PR`.
- [ ] **Step 4:** Push the branch and open PR 0a. CI must pass.

## PR 0b · `feat/slice-0b-welcome` → `feat/slice-0a-gradle-skeleton`

### Task 6: Design tokens
**Files:** Create `app/src/main/kotlin/io/github/saif64/bubble/design/BubbleTheme.kt`.
**Produces:** `object BubbleColors` (`Background`, `Surface`, `Surface2`, `Border`, `Separator`, `TextSecondary`, `TextTertiary`, `Accent`, `OnAccent`, `IncomingBubble`, `Destructive`), `object BubbleShapes` (`Bubble = 18.dp`, `Group = 14.dp`, `Card = 18.dp`, `Sheet = 24.dp`), `object BubbleType` (`LargeTitle` 32sp ExtraBold, `RowName` 15sp Bold, `Body` 14sp, `Preview` 13sp, `Meta` 12sp), and `@Composable fun BubbleTheme(content: @Composable () -> Unit)` providing a dark `MaterialTheme` colour scheme from the tokens, so system widgets match.
- [ ] **Step 1:** Implement with the spec §6 values. Text uses the system font family (`FontFamily.Default`).
- [ ] **Step 2:** Verify with `./gradlew :app:compileDebugKotlin`. Expected: success.
- [ ] **Step 3:** Commit `feat(design): add Bubble colour, shape and type tokens`.

### Task 7: Floating components
**Files:** Create `app/src/main/kotlin/io/github/saif64/bubble/design/Floating.kt`.
**Produces:** `@Composable fun FloatingCircleButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier, size: Dp = 38.dp, content: @Composable () -> Unit)` and `@Composable fun FloatingPill(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit)`. Both use the surface fill, a 0.5dp `Border` stroke and a shadow (elevation 6dp, `spotColor` black at 75%), with a minimum 48dp touch target.
- [ ] **Step 1:** Implement. Use `Modifier.minimumInteractiveComponentSize()` for touch size and `semantics { role = Role.Button }`.
- [ ] **Step 2:** Verify with `./gradlew :app:compileDebugKotlin`. Expected: success.
- [ ] **Step 3:** Commit `feat(design): add floating circle button and pill`.

### Task 8: Lucide icon mapping
**Files:** Modify `gradle/libs.versions.toml`, `app/build.gradle.kts` (add `icons-lucide` as `implementation`); create `app/src/main/kotlin/io/github/saif64/bubble/design/BubbleIcons.kt`.
**Produces:** `object BubbleIcons` with `@DrawableRes` vals `Chat`, `Lock`, `Key`, `Palette`, mapped to the compose-icons Lucide drawables for `message-circle`, `lock`, `key-round`, `palette`. Later slices add the rest.
- [ ] **Step 1:** Find the real drawable names in the resolved AAR: `./gradlew :app:dependencies --configuration debugRuntimeClasspath | grep lucide`, then list `res/drawable` names in the cached AAR.
- [ ] **Step 2:** Implement the mapping. Verify with `./gradlew :app:compileDebugKotlin`. Expected: success.
- [ ] **Step 3:** Commit `feat(design): add Lucide icons via compose-icons`.

### Task 9: Welcome screen with screenshot tests
**Files:** Create `app/src/main/kotlin/io/github/saif64/bubble/welcome/WelcomeScreen.kt` and `app/src/test/kotlin/io/github/saif64/bubble/welcome/WelcomeScreenScreenshotTest.kt`; modify `app/src/main/res/values/strings.xml`.
**Interfaces:** Consumes `BubbleTheme`, `BubbleColors`, `BubbleIcons`. Produces `@Composable fun WelcomeScreen(onSetDefault: () -> Unit, modifier: Modifier = Modifier)`.
**Copy (exact, from screen 11):** title `Bubble`; tagline `Your texts, your way.`; promises `No internet access. Messages never leave this phone.` / `Codes and bKash alerts sorted for you.` / `Make every colour and sound your own.`; button `Set as default SMS app`; footnote `Next: contacts and notifications. Change it back anytime in Settings.`
**Layout (from the mockup):** black background; a 96dp accent rounded square (radius 30dp) holding a 48dp white chat icon, 70dp below the status bar; title 32sp ExtraBold 18dp below; tagline in secondary colour; three promise rows (20dp accent icon, 12dp gap, 14sp text) 34dp below, 16dp apart; at the bottom a 52dp full-width accent pill (`OnAccent` text, ExtraBold 15sp) with 20dp side margins and the 12sp footnote 10dp below it, 40dp above the bottom inset. Root uses `safeDrawingPadding()`.
- [ ] **Step 1:** Write the screenshot tests: `welcome_360x800`, `welcome_360x800_font130`, `welcome_412x915`, `welcome_412x915_font130`, `welcome_412x915_lightSystem`. Each sets qualifiers (`w360dp-h800dp-xxhdpi` / `w412dp-h915dp-xxhdpi`, plus `notnight` for the light case) and font scale through `RuntimeEnvironment`, renders `BubbleTheme { WelcomeScreen(onSetDefault = {}) }`, and captures with `captureRoboImage()`. Annotate with `@RunWith(RobolectricTestRunner::class)`, `@GraphicsMode(GraphicsMode.Mode.NATIVE)`, `@Config(sdk = [36])` if 37 isn't supported.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*WelcomeScreenScreenshotTest*'`. Expected: FAIL to compile (no `WelcomeScreen`).
- [ ] **Step 3:** Implement `WelcomeScreen` with the copy and layout above.
- [ ] **Step 4:** Run `./gradlew :app:recordRoborazziDebug`, then compare `src/test/screenshots/welcome_412x915.png` side by side with the mockup render of screen 11. Fix the layout until they match. Confirm `welcome_412x915_lightSystem.png` is identical to `welcome_412x915.png`, and the 1.3× renders show no clipping.
- [ ] **Step 5:** Run `./gradlew :app:verifyRoborazziDebug`. Expected: PASS.
- [ ] **Step 6:** Commit `feat(welcome): add welcome screen` (screen and strings), then `test(welcome): lock welcome screen with screenshot tests` (test and goldens).

### Task 10: Launch into the welcome screen
**Files:** Modify `MainActivity.kt`.
- [ ] **Step 1:** `setContent { BubbleTheme { WelcomeScreen(onSetDefault = {}) } }`, with the comment `// shortcut: button does nothing until slice 1 adds the SMS role request`.
- [ ] **Step 2:** Run the full CI command from Task 5. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 3:** Device check: `./gradlew :app:installDebug`, launch it on the owner's phone, and screenshot with `adb exec-out screencap -p`. Expected: matches the golden; nothing hidden under the status or navigation bars.
- [ ] **Step 4:** Commit `feat(app): open on the welcome screen`. Push and open PR 0b against the 0a branch.
