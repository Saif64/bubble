# ADR-003: No INTERNET permission; distribute signed APKs through GitHub Releases

**Status:** Accepted
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (Architect + Staff Engineer)

## Context
Bubble holds OTPs and money alerts. The owner wants messages never to leave the phone, and friends should be able to install Bubble without the Play Store. The project is GPL-3.0 and public.

## Decision
- The app manifest never declares `android.permission.INTERNET`. A CI check fails any build whose merged release manifest contains it, which also catches dependencies that sneak it in.
- No analytics, remote crash reporting, remote config or in-app update checks.
- Releases: a `v*` tag triggers GitHub Actions to build a release APK signed with the owner's keystore (stored as repo secrets, never committed) and attach it to a GitHub Release. Friends install the APK and can track updates with Obtainium.
- Dependencies must be GPL-3.0-compatible and free of proprietary SDKs, to stay F-Droid-friendly.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Play Store | Auto-updates, wide reach | SMS permission policy review; Play is a proprietary dependency; not wanted by the owner | Owner chose sideloading |
| Allow INTERNET for in-app updates | One-tap updates | Breaks the "never online" promise; a network stack on a phone full of OTPs | Obtainium covers updates from outside the app |
| F-Droid now | Trusted FOSS store with auto-updates | Reproducible-build setup and review time | Possible later; nothing here blocks it |

## Consequences
### Positive
- A strong, checkable privacy claim: no network at all.
- Release flow is fully owned by the owner and transparent in the public repo.
### Negative
- Users update manually or through Obtainium.
- No crash reports. Bugs are found through the owner's use and friends' GitHub issues.
### Risks
- **Keystore loss means friends can't update in place.** Mitigation: the owner keeps an offline backup of the keystore; documented in the release slice.

## Dependencies
- Constrains: every dependency choice (manifest merge), backup (file-based only), link handling (open in the user's browser).
