# Play Store release plan

**Status:** planned, nothing started. The owner does this at home on the weekend after 2026-12-15.
**Goal:** Bubble on Google Play, next to the GitHub Releases it has today.
**Checked:** 2026-12-15, commit `a7ae95f` (v2.1.0), against Google's live policy pages. Policies change, so re-read the linked page before each step.

## Verdict

Not ready. Four fixes in the repo, then the Play Console setup. Bubble passes the hardest rule, SMS access: it asks for the default SMS role first (`MainActivity.kt`, `BubbleRoot`) and only then for other permissions.

## Part 1: fix in the repo

One concern per commit, 10 files or fewer per PR. The 10x gate applies: ADR first.

- [ ] **1. ADR-012, distribute on Play as well as GitHub.** It supersedes the "no Play Store" part of ADR-003. The no-`INTERNET` rule stays. Play SDKs stay out, so F-Droid stays possible.
- [ ] **2. Replace `USE_EXACT_ALARM`.** [Google's policy](https://support.google.com/googleplay/android-developer/answer/16558241) allows it only when precise timing is the core function, such as alarm, timer and calendar apps, and blocks the rest from publishing.
  - Recommended: declare `SCHEDULE_EXACT_ALARM` instead, and when someone schedules a text or a reminder without it, offer the system page that grants it.
  - `Scheduler.kt` and `Reminders.kt` (`arm` in both) already check `canScheduleExactAlarms()` and fall back to an inexact alarm. Until the user grants access, texts and reminders can run late.
  - Check in the Android docs what happens to set alarms when access is granted or revoked. `ScheduleReceiver` re-arms only on boot and app update today, so it probably needs to re-arm then too.
  - Correct the comments that say SMS apps are granted exact alarms (`AndroidManifest.xml`, `Scheduler.kt`). Spec §8 says the same; ADR-012 should record the change.
- [ ] **3. Add a privacy policy.** [Required](https://support.google.com/googleplay/android-developer/answer/10144311) as a public web page (not a PDF) and as a link or text inside the app, even for apps that collect nothing. Neither exists.
  - It must be titled "Privacy policy", name Bubble, and cover SMS/MMS, contacts and phone state: used on the phone only, never sent to the developer, no internet permission.
  - Recommended: a page in this repo served by GitHub Pages, and a "Privacy policy" row in Settings that opens it in the browser.
- [ ] **4. Reword the welcome help.** After a declined role request the app says "Bubble isn't from the Play Store" (`strings.xml`, `welcome_blocked_body`), which is false in a Play build.
  - Recommended: wording that is true for both, such as "If you installed Bubble from a file, Android keeps SMS locked until you allow it once." No separate build needed. Re-record the golden in `WelcomeScreenScreenshotTest`.
- [ ] **5. Build an app bundle.** Play takes an AAB for new apps and `release.yml` builds only an APK. Add `:app:bundleRelease` and keep the AAB as a workflow artifact. Update `RELEASING.md`.
- [ ] **6. Release** a new version the usual way (`RELEASING.md`), then test the signed release build on a phone.

Lower risk, the owner's call: contacts, notifications and phone state are requested together right after the role. Google asks for permissions in context.

## Part 2: Play Console

- [ ] **App signing:** give Play the existing key (`~/bubble-keys/bubble-release.jks`) at setup instead of letting Google create one. With a different key, people who installed from GitHub can't update to the Play version without reinstalling. Settle this before the first upload.
- [ ] **SMS declaration:** [default SMS handler](https://support.google.com/googleplay/android-developer/answer/10208820). The store description must lead with Bubble being an SMS app.
- [ ] **Contacts declaration:** [required from 2027-01-27](https://support.google.com/googleplay/android-developer/answer/16909972) for apps targeting API 37 that read contacts. Reason to give: Bubble shows a name for every sender, and the Contact Picker only returns people the user picks.
- [ ] **Data safety form:** [required even when nothing is collected](https://support.google.com/googleplay/android-developer/answer/10787469). It must match the privacy policy.
- [ ] **Listing:** description, content rating, store icon, feature graphic, phone screenshots. The repo has no store icon or feature graphic. `docs/screenshots/*.png` (1080×1350, made-up data) may do for screenshots; check the size rules in the Console.
- [ ] **Closed test:** a personal account created after 2023-11-13 needs [12 testers opted in for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465) before production. If that applies, the weekend can only start the test.

### Who does what

The owner will allow computer use for this. Computer use can only look at browsers, so drive Play Console with Claude in Chrome, in the owner's signed-in Chrome.

- **Owner only:** signing in, any registration fee, identity checks, passwords and keystore passwords.
- **Claude, after a clear yes each time:** accepting terms, submitting a form or declaration, uploading a build, inviting testers, sending anything for review.
- **Claude:** drafting the listing, the form answers and the policy, and filling in fields for the owner to check.

### Have ready at home

- Chrome with the Claude extension connected.
- The keystore and its password (they are not in the repo).
- An Android 13+ phone with a SIM.
- The names of 12 testers, if the closed test applies.

## Questions for the owner

1. Is there a Play Console account? Personal or organisation, and created when?
2. Exact alarms: ask the user for access (recommended), or drop exact timing?
3. Privacy policy on GitHub Pages (recommended), or somewhere else?

## What was checked on 2026-12-15

| Check | Result |
|---|---|
| Target API | 37; Google requires [36](https://support.google.com/googleplay/android-developer/answer/11926878) |
| `./gradlew :app:bundleRelease` | Builds, 6.2 MB, unsigned (no local `keystore.properties`) |
| Native libraries | 64-bit ones aligned for 16 KB pages |
| Merged release manifest | No `INTERNET` |
| `./gradlew :app:lintRelease` | 0 errors, 11 warnings, 1 hint |
| Unit tests, JDK 17, clean copy of `a7ae95f` | 353 of 353 pass |

Not checked: a signed bundle, the release build on a phone, the Play Console account.

**Local trap:** an untracked `gradle/gradle-daemon-jvm.properties` on the work Mac runs Gradle on Java 25, and 7 time-format tests then fail (narrow space before AM/PM). Delete it or set `toolchainVersion=17`. Don't commit it as it is.
