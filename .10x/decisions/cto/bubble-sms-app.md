# CTO · bubble-sms-app

**Date:** 2026-12-06 · **Spec:** `.10x/specs/2026-12-06-bubble-sms-app-design.md`

## Build or buy: build
- **Tried:** Textra 4.89, installed on the owner's phone 2026-12-06. It can't match the approved look (pinned avatar grid, iOS tapbacks, floating buttons) and has no Bangladesh-aware smart inbox. Rejected by the owner.
- **Considered:** Google Messages (UI disliked), QUIK SMS and Fossify Messages (open source, but forking means taking on their architecture and look), Pulse (sync-focused). None gives the approved design plus OTP/money sorting without a rewrite of the UI layer, which is most of the work anyway.
- **Verdict:** build a new app, reusing ideas (not code) from QUIK and Fossify where they solve the same platform problems.

## Strategic direction
- **Stack:** Kotlin + Jetpack Compose, fully native (owner's choice; Flutter and Rust rejected). See ADR-001.
- **Distribution:** GitHub Releases plus Obtainium, signed APKs. No Play Store, so Play's SMS-permission policy doesn't constrain us, but stay F-Droid-friendly.
- **Openness:** public repo from day one, GPL-3.0, so forks stay open.
- **Platform floor:** Android 13 (API 33). That makes RoleManager, sensitive clipboard, `USE_EXACT_ALARM` and `setRecentsScreenshotEnabled` all available without compatibility branches.

## Opportunity cost and risk
- **Biggest platform risk:** MMS, because there's no public PDU parser. It's de-risked by a spike at slice 12, and v1 is useful before MMS lands (slices 0–3).
- **Biggest product risk:** a missed OTP. The receive path is designed write-first (spec §8, §12) and gets device tests.
- This is a personal project, so the budget is the owner's time. Vertical slices keep every merge usable.

## v1 delivery (2026-12-06)
- **Decision:** finish v1 with three parallel Sonnet sessions, each in its own git worktree, split by file ownership. **UI** (every screen plus the shared files, in spec §15 order), **Logic** (pure `smart`, `sms/mms`, `backup` packages), **Release** (signed-APK workflow, Action pinning, install docs). Briefs are in `.10x/handoff.md`.
- **Why:** about 2× faster than one session, without many writers fighting over `MainActivity`, `AppGraph`, the manifest, strings and the theme.
- **Alternatives:** A, one session at a time (slowest, lowest cost); C, one session per slice (fastest on paper, but constant conflicts and design drift, highest cost).
- **Trade-offs accepted:** about 3 × 90K tokens of session start-up; logic pieces wait for UI integration; worktrees for Bubble (the owner's no-worktree rule is for the bKash repo).
- **Guards:** goldens compared side by side with `design/screens.html`; full CI command and ktlint before every push; rebase onto `origin/main`, fast-forward push, never force.
- **Owner-only steps:** create the release keystore and add the four signing secrets; tag `v1.0.0` after device QA.
- **Review point:** when the UI track finishes slice 3 (the daily-driver milestone). Check merge health there and re-plan if conflicts are frequent.
