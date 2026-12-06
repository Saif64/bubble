# Senior engineer · bubble-sms-app

**Date:** 2026-12-06

## Slice 0 approach
See `.10x/plans/2026-12-06-slice-0-skeleton.md`. The tricky parts:
- **AGP 9 built-in Kotlin:** don't apply `org.jetbrains.kotlin.android`. Declaring `org.jetbrains.kotlin.plugin.compose` 2.5.0 in the root `plugins {}` aligns the Kotlin Gradle plugin to 2.5.0 (per Android's "Migrate to built-in Kotlin" guide). No kapt, ever; KSP for Room in slice 5.
- **No-INTERNET gate:** read the merged manifest through the Variant API (`SingleArtifact.MERGED_MANIFEST`), not an `intermediates/` path, so AGP updates don't break it.
- **Roborazzi on Robolectric:** use native graphics mode. If Robolectric 4.18.1 can't run API 37, pin tests to `@Config(sdk = [36])` and note it in the plan.
- **Edge-to-edge:** `enableEdgeToEdge()` in the activity plus `safeDrawingPadding()` on screen roots, so floating bars clear the system bars.

## Gotchas for later slices
- **Provider writes** (slices 1–3) only work while Bubble holds the SMS role. Repository code must handle a lost role (screen 29) without throwing.
- **`SMS_DELIVER` work** (slice 3) must finish inside `goAsync()`'s time budget. Do the insert synchronously first, then notify. Never start a coroutine scope the receiver doesn't own.
- **Bangla** (slices 2, 6, 7): use `SmsMessage.calculateLength` for part counts; FTS4 with `unicode61 "remove_diacritics=0"`; normalise digits `০–৯` in both index and query.
- **Exact alarms** (slice 9): `USE_EXACT_ALARM` is auto-granted on API 33+, but ColorOS battery optimisation can still delay alarms. The plan for slice 9 must include a device test across a reboot.
