# Handoff

**From:** Engineering Manager + Senior Engineer (Phase 3, complete) · **To:** SDE + Senior Engineer + DBA (Phase 4)

Execute `.10x/plans/2026-12-06-slice-0-skeleton.md` task by task. Slice table: `decisions/engineering-manager/bubble-sms-app.md`. Gotchas: `decisions/senior-engineer/bubble-sms-app.md`.

**Read first**
- `.10x/specs/2026-12-06-bubble-sms-app-design.md`: the approved design. §15 is the slice order; §16 is who decided what; §17 has the owner's answers (contrast switch; auto-delete on with first-run confirmation).
- `.10x/adrs/001`–`005`: native single module · provider as message store · no internet + GitHub Releases · Roborazzi UI lock · Lucide via compose-icons.
- `.10x/decisions/architect/bubble-sms-app.md`: components, failure modes, performance budgets.
- `.10x/decisions/staff-engineer/bubble-sms-app.md`: patterns every slice follows.
- `design/screens.html`: the approved UI. Edit `design/screens.src.html`, then run `python3 design/build_gallery.py`.

**Settled (do not reopen):** native Kotlin + Compose; Android 13+; English UI with full Bangla SMS support; GPL-3.0; public repo `Saif64/bubble`; Lucide; the iOS-faithful look with floating buttons; all 34 screens and states; no RCS; sideloaded and never commercial; docs straight to `main`, code through PRs; no attribution lines in commits or PRs.

**After slice 0:** write the detailed plan for slice 1 (default SMS + read-only inbox) in `.10x/plans/`, then implement it the same way.

**Owner's working rules:** PRs of 10 or fewer source files, one vertical slice each, many small logical commits; the owner merges. Ask instead of guessing. No claims without fresh evidence: end each task with Verified / Not verified.
