# Handoff

**From:** CTO + Product Manager (Phase 1, complete) · **To:** Principal Architect + Staff Engineer (Phase 2)

Phase 1 outcome: build (Textra and forks rejected, see `decisions/cto/bubble-sms-app.md`). v1 scope, 14 user stories and measurable success criteria are in `decisions/product-manager/bubble-sms-app.md`.

**Read first**
- `.10x/specs/2026-12-06-bubble-sms-app-design.md`: the whole design. §16 lists who decided what; §17 has the two open owner questions.
- `design/screens.html`: the approved UI, the source of truth for layout and colour. Edit `design/screens.src.html`, then rebuild with `python3 design/build_gallery.py`.

**Settled by the owner (do not reopen):** native Kotlin + Compose; Android 13+; English UI with full Bangla SMS support; GPL-3.0; public repo `Saif64/bubble`; Lucide icons; the iOS-faithful look with floating buttons; all 34 screens and states; no RCS; sideloaded and never commercial.

**Next for Phase 1:** record the build-vs-buy verdict (build; Textra was tried and rejected), success criteria (slices 0–3 used daily on the owner's phone with zero missed OTPs), and v1 scope = slices 0–14 in spec §15.

**Next for Phase 2:** ADRs for the message store (approach A), native stack, no-INTERNET plus GitHub Releases distribution, Roborazzi UI lock, and Lucide via compose-icons. The MMS parser ADR comes after the slice 12 spike.

**Owner's working rules that apply here:** small PRs (10 files or fewer, one vertical slice each, many small commits); commit or push only when the owner asks; ask instead of guessing; verify library APIs against official docs, not memory.
