# Security review · slice 0 (PR #1, PR #2) · 2026-12-06

**Scope:** manifest, Gradle build, dependencies, CI workflow.

| Area | Finding | Severity | Status |
|---|---|---|---|
| Network | No permissions at all; the merged manifest gate blocks `INTERNET` from any dependency (proven by a negative check) | — | ✅ |
| Exported components | Only the launcher activity (`exported=true` is required for `MAIN/LAUNCHER`) | — | ✅ |
| Backups | `android:allowBackup="false"`, so future SMS-derived data can't leave through adb or cloud backup | — | ✅ |
| Dependencies | AndroidX core/activity, Compose BOM, compose-icons Lucide (resources only; its AAR manifest declares no permissions). All Apache-2.0, MIT or ISC, compatible with GPL-3.0. | — | ✅ |
| Gradle wrapper | `distributionSha256Sum` pinned; `gradle/actions/setup-gradle` validates the wrapper jar | — | ✅ |
| CI supply chain | ktlint was downloaded with `curl` and run unverified | Medium | ✅ Fixed in PR #1: pinned to GitHub's published SHA-256 and checked with `sha256sum --check --strict` (the wrong-hash case was tested) |
| CI permissions | `permissions: contents: read`; no untrusted event fields used in `run:` | — | ✅ |
| CI action pinning | Actions pinned by major tag (`@v7`), not commit SHA | Low | Accepted for now. Revisit before the release pipeline (slice 14) handles signing secrets. |
| Release build | `isMinifyEnabled` + `isShrinkResources` on | — | ✅ |

**Threat-model items deferred to their slices:** receiver permission guards (`BROADCAST_SMS`, `BROADCAST_WAP_PUSH`; slices 1 and 3), app lock (slice 10), backup crypto (slice 13), signing secrets (slice 14).
