# DevOps · bubble-sms-app

## Slice 14: release pipeline (2026-12-06)

**Starting point:** CI (`ci.yml`) built, tested, linted and gated PRs and `main`. Actions were pinned by major tag, a Low finding in `reviews/2026-12-06-security-review.md` ("revisit before signing secrets enter CI"). No release path existed.

**Decisions**
- **Two jobs, split by privilege.** `build` has `contents: read` and the four signing secrets; `publish` has `contents: write` and no secrets. Top-level `permissions: {}`. No step can both read the keystore and write to the repo.
- **Hermetic build.** `gradle/actions/setup-gradle` with `cache-disabled: true` and `persist-credentials: false` on checkout, so a release never reuses cached outputs.
- **Tag drives the version.** Tags are strictly `vMAJOR.MINOR.PATCH` (MINOR, PATCH ≤ 99). `versionName` must equal the tag and `versionCode` must equal `MAJOR*10000 + MINOR*100 + PATCH`. A forgotten `versionCode` bump would otherwise ship an APK Android refuses to install over the previous one, which breaks Obtainium updates. `versionName` and `versionCode` stay `0.1.0` / `1` on `main` until the owner's `chore(release): 1.0.0` commit.
- **Checks on the shipped APK**, not only the merged manifest: `:app:checkReleaseNoInternet` in Gradle, then `aapt2 dump permissions` (no INTERNET), `aapt2 dump badging` (version matches the tag), `apksigner verify` (valid signature, certificate read for the notes). A missing `app-release.apk` means the build was unsigned, and the job fails.
- **Artifacts and notes.** `bubble-vX.Y.Z.apk` plus a `.sha256` file; notes carry the APK SHA-256 and the signing certificate SHA-256, then GitHub's generated change list.
- **Signing config** (`app/build.gradle.kts`): `BUBBLE_KEYSTORE_FILE`, `BUBBLE_KEYSTORE_PASSWORD`, `BUBBLE_KEY_ALIAS`, `BUBBLE_KEY_PASSWORD` from the environment, else `storeFile`, `storePassword`, `keyAlias`, `keyPassword` from a gitignored `keystore.properties`. Read through Gradle providers (configuration-cache safe). Unless all four exist there is no signing config and `assembleRelease` yields `app-release-unsigned.apk`.
- **No third-party release action.** The preinstalled `gh` CLI creates the Release (`--verify-tag`, `--generate-notes`), so the supply chain stays at five first-party Actions.

**Pinned Actions** (each SHA checked with `gh api repos/<repo>/commits/<sha>` and against its version tag)

| Action | Version | Commit |
|---|---|---|
| `actions/checkout` | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| `actions/setup-java` | v6.3.0 | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` |
| `gradle/actions/setup-gradle` | v6.4.1 | `8da46b539cd8fe6ab27ca75128919a18d757604c` |
| `actions/upload-artifact` | v7.0.2 | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` |
| `actions/download-artifact` | v8.0.2 | `9000827ccba6bdab643e8b6fd33ac0654aef8333` |

Each SHA equals the current major tag, so `ci.yml` behaves as before. Resolves the security watch item and the SDE tech-debt line "Actions pinned by major tag". To bump one: look up the new tag's commit with `gh api`, change SHA and comment together.

**Validation:** both workflows pass `actionlint` 1.7.12 with `shellcheck` 0.12.0 (SHA-256 of each download checked against GitHub's published digest). That run caught a real bug: `aapt2 … | grep -q` under `pipefail` can fail by SIGPIPE, which would have hidden an INTERNET permission. The output is now captured first and searched with `<<<`.

**Alternatives rejected:** one job holding both keystore and write token (larger blast radius); `softprops/action-gh-release` (extra dependency for one `gh` call); `versionCode` as a plain counter (no automatic check against the tag); running tests again in the release job (the tagged commit is already green on `main`; RELEASING.md says to check before tagging).

**Risks and rollback**
- Keystore loss means no in-place updates for friends (ADR-003). RELEASING.md requires two offline backups right after creation.
- A failed run before the Release exists: delete and re-push the tag. A bad published Release: ship the next patch, never move a tag.
- Anyone with write access can read repo secrets from a workflow on any branch. Fine for a single-owner repo; move to a GitHub Environment limited to `v*` tags if that changes.

**Not verified (needs the owner's secrets and a tag, which this track must not create):** a live run of `release.yml` on GitHub; `gh release create` with `--notes-file` and `--generate-notes` together; the `ANDROID_HOME/build-tools` lookup on an `ubuntu-latest` runner. The script bodies were rehearsed locally against an APK signed with the machine's existing Android debug key.

**Follow-ups (not done):** an `actionlint` step in `ci.yml` so the release workflow, which only runs on a tag, is linted on every push; Dependabot for `github-actions` to refresh SHA pins; adding the signing-certificate SHA-256 to the README after the first release.

**Owner steps for v1.0.0:** see `RELEASING.md` (create keystore, back it up, four `gh secret set` calls, bump version, tag, check the Release).
