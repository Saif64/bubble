# Releasing Bubble

A `vMAJOR.MINOR.PATCH` tag builds a signed APK in GitHub Actions ([`release.yml`](.github/workflows/release.yml)) and publishes it as a GitHub Release. Friends install it from there and update with Obtainium ([ADR-003](.10x/adrs/003-no-internet-github-releases.md)). Only the owner holds the signing key, and it never goes in the repo.

## Version scheme

| Where | Value for v1 | Rule |
|---|---|---|
| Git tag | `v1.0.0` | `v` + `versionName`. Plain `MAJOR.MINOR.PATCH`, no suffixes. |
| `versionName` | `1.0.0` | [SemVer](https://semver.org). |
| `versionCode` | `10000` | `MAJOR*10000 + MINOR*100 + PATCH` (so `MINOR` and `PATCH` stay at most 99). Android only installs a higher code over a lower one. |

The workflow fails if the tag, `versionName` and `versionCode` disagree, so a forgotten bump can't ship.

## One-time setup (owner only)

Run these yourself, outside the repo. Nothing below is automated and no one else needs to see the key or the passwords.

1. **Create the keystore.** Pick a strong password. A PKCS12 keystore uses the same password for the key, so use one for both.

   ```bash
   mkdir -p ~/bubble-keys && keytool -genkeypair -v -keystore ~/bubble-keys/bubble-release.jks -storetype PKCS12 -alias bubble -keyalg RSA -keysize 4096 -validity 10000
   ```

2. **Back it up now.** Copy `bubble-release.jks` and its password to two offline places, such as a password manager and a USB stick. **If the key is lost, nobody can update Bubble in place**: friends must uninstall (losing app data) and install a build signed with a new key.

3. **Add the four repository secrets.** `gh secret set` reads the value from the prompt or stdin, so nothing lands in your shell history.

   ```bash
   base64 -i ~/bubble-keys/bubble-release.jks | gh secret set BUBBLE_KEYSTORE_BASE64 --repo Saif64/bubble
   ```

   ```bash
   gh secret set BUBBLE_KEYSTORE_PASSWORD --repo Saif64/bubble
   ```

   ```bash
   gh secret set BUBBLE_KEY_ALIAS --repo Saif64/bubble --body bubble
   ```

   ```bash
   gh secret set BUBBLE_KEY_PASSWORD --repo Saif64/bubble
   ```

   Paste the same password at both prompts. Check with `gh secret list --repo Saif64/bubble` (it shows names only).

4. **Optional, to test a signed build locally** (needs [Rust](https://rustup.rs) and the NDK version named in `app/build.gradle.kts`): create `keystore.properties` in the repo root (gitignored) and run `./gradlew :app:assembleRelease`. Without it, or without the secrets, the release build is unsigned (`app-release-unsigned.apk`) and debug builds are unaffected.

   ```properties
   storeFile=/Users/you/bubble-keys/bubble-release.jks
   storePassword=your-password
   keyAlias=bubble
   keyPassword=your-password
   ```

Never commit `*.jks`, `*.keystore` or `keystore.properties` (all gitignored). If collaborators ever get write access, move the secrets into a GitHub Environment limited to `v*` tags.

## Releasing a version

1. **Check `main`.** CI is green on the commit you want to ship and device QA passed.
2. **Bump the version** in `app/build.gradle.kts` (`versionName = "1.0.0"`, `versionCode = 10000` for v1), commit it as `chore(release): 1.0.0` and push to `main`. For v1.0.0 also delete the "not out yet" line from the README Install section in that commit. Wait for CI to go green.
3. **Tag that commit and push the tag.**

   ```bash
   git tag v1.0.0 && git push origin v1.0.0
   ```

4. **Watch the run** in the Actions tab, or with `gh run watch --repo Saif64/bubble`. It builds with the signing secrets, runs `:app:checkReleaseNoInternet`, checks the APK (version matches the tag, no `INTERNET` permission, valid signature), then publishes the Release. A job that holds no secrets does the publishing.
5. **Check the Release.** It must have `bubble-v1.0.0.apk` and `bubble-v1.0.0.apk.sha256`, and notes that list the APK SHA-256 and the signing certificate SHA-256. Compare the certificate with your keystore: `keytool -list -v -keystore ~/bubble-keys/bubble-release.jks -alias bubble | grep SHA256`. Then download the APK, run `shasum -a 256 -c bubble-v1.0.0.apk.sha256`, and install it on a phone.

A release build and a debug build are signed with different keys, so Android refuses to install one over the other. Uninstall the debug build first (Bubble's own settings go with it; the SMS themselves stay in the system store).

## When something fails

- **Run failed before the Release was created** (secrets missing, version mismatch, build error): fix it, then delete the tag and tag again: `git push origin :refs/tags/v1.0.0 && git tag -d v1.0.0`, then step 3.
- **A bad Release already went out:** friends may have installed it. Don't move the tag. Publish the fix as the next patch version (`v1.0.1`), and delete the bad Release with `gh release delete v1.0.0 --repo Saif64/bubble --cleanup-tag` only if you are sure nobody installed it.
