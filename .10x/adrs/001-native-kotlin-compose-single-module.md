# ADR-001: Native Kotlin + Jetpack Compose, one module, manual wiring

**Status:** Accepted; "no Rust/JNI" superseded by ADR-017, Jetpack Compose by ADR-018
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
Bubble is a default SMS app. Its hard parts are Android-only: the SMS role, `SMS_DELIVER` and `WAP_PUSH_DELIVER` receivers, the Telephony provider, `SmsManager` per subscription, conversation notifications with inline reply, and exact alarms. The UI must match 34 approved mockups. The owner asked for the best performance and chose native (spec §5).

## Decision
- Kotlin and Jetpack Compose only: no cross-platform layer, no Rust/JNI.
- One `:app` Gradle module with one package per feature: `inbox`, `chat`, `newmessage`, `profile`, `smart`, `search`, `schedule`, `settings`, `lock`, `backup`, `notify`, `sms`, `data`, `design`.
- Dependencies are wired by hand in an `AppGraph` created in `Application.onCreate`. ViewModels get it through a `ViewModelProvider.Factory`, and receivers and workers read it from the `Application`.
- minSdk 33. Target and compile SDK are the latest stable at plan time.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Flutter UI + Kotlin plumbing | Owner knows Flutter; Cupertino widgets | Two languages, a platform channel for every SMS call, slower cold start | All the hard parts would still be Kotlin |
| Kotlin + Rust core (JNI) | Fast native code for a search index | Extra toolchain and a bridge; SMS APIs are Java-only | No measurable gain today |
| Multi-module (feature modules) | Faster incremental builds at scale | More Gradle boilerplate, slows the first slices | YAGNI at this size; split later if builds slow |
| Hilt for DI | Standard, less hand wiring | Annotation processing (kapt/ksp) slows builds; more magic for contributors | About 15 objects to wire; a plain graph is clearer |

## Consequences
### Positive
- Direct platform API access, the fastest startup, one language for contributors.
- The package-per-feature layout maps 1:1 to the slices in spec §15.
### Negative
- Hand-written wiring grows with features and has to stay tidy.
- One module means all code recompiles together.
### Risks
- **Builds slow down as features land.** Mitigation: split `smart/` (pure Kotlin) into a JVM module first if clean builds exceed about 2 minutes.

## Dependencies
- Constrains: ADR-002 (where the data lives), ADR-004 (JVM screenshot tests rely on a Robolectric-friendly single app module).
