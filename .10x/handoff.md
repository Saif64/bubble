# Handoff

**From:** SDE + QA + Security (slice 0 built and verified) · **To:** SDE + Senior Engineer (slice 1)

Slice 0 is in review: PR #1 (`feat/slice-0a-gradle-skeleton`) and PR #2 (`feat/slice-0b-welcome`, stacked). What was built and how it deviated from the plan: `decisions/sde/bubble-sms-app.md`. Reviews: `reviews/2026-12-06-qa-report.md`, `reviews/2026-12-06-security-review.md`.

**Next:** once #1 and #2 are merged, write `.10x/plans/<date>-slice-1-default-sms-inbox.md` (role request, manifest components with permission guards, screen 29, thread list from the provider, pinned grid, and the floating components moved from slice 0). Then build it as PRs 1a and 1b.

**Toolchain facts learned in slice 0:** compileSdk 37.1 (`release(37) { minorApiLevel = 1 }`) for Compose 1.13; Robolectric renders on SDK 35 (it needs Java 21 for 36+); `androidx.compose.ui.test.junit4.v2.createComposeRule`; Lucide drawables are `com.composables.icons.lucide.R.drawable.lucide_ic_<name>`; CI command in `.github/workflows/ci.yml`.

**Read first**
- `.10x/specs/2026-12-06-bubble-sms-app-design.md`: the approved design. §15 is the slice order; §16 is who decided what; §17 has the owner's answers (contrast switch; auto-delete on with first-run confirmation).
- `.10x/adrs/001`–`005`: native single module · provider as message store · no internet + GitHub Releases · Roborazzi UI lock · Lucide via compose-icons.
- `.10x/decisions/architect/bubble-sms-app.md`: components, failure modes, performance budgets.
- `.10x/decisions/staff-engineer/bubble-sms-app.md`: patterns every slice follows.
- `design/screens.html`: the approved UI. Edit `design/screens.src.html`, then run `python3 design/build_gallery.py`.

**Settled (do not reopen):** native Kotlin + Compose; Android 13+; English UI with full Bangla SMS support; GPL-3.0; public repo `Saif64/bubble`; Lucide; the iOS-faithful look with floating buttons; all 34 screens and states; no RCS; sideloaded and never commercial; docs straight to `main`, code through PRs; no attribution lines in commits or PRs.


**Owner's working rules:** PRs of 10 or fewer source files, one vertical slice each, many small logical commits; the owner merges. Ask instead of guessing. No claims without fresh evidence: end each task with Verified / Not verified.
