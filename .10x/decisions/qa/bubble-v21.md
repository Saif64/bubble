# Bubble v2.1 · QA (2026-12-15)
**Run on JDK 17:** `assembleDebug`, `testDebugUnitTest` (353 tests, 0 failures), `verifyRoborazziDebug`, `lintDebug`, `checkDebugNoInternet`, `checkReleaseNoInternet`, `assembleRelease`: all pass.

**Seeded emulator (10.6k SMS, 11.5k MMS, 619 chats), app CPU per incoming text with the inbox open:** v1.0.2 97 ms, v2.0.0 145 ms, v2.1.0 63 ms. Memory 47, 59 and 46 MB on a fresh start. Upgrade from v2.0.0: no crash, about 4 s of CPU once.
**Checked by hand there:** stack swipes, the page scrolling at the stack's end, links, long press on a link, Select text, dragging a sheet away, drafts, the courier card.

**Missed target:** janky frames (4% or less). The emulator swings from 12% to 33% for the same build, so smoothness can't be judged on it.
**Not run:** ktlint (not on this machine; lines, imports and order checked by script), the owner's phone, a reminder firing for real, "Not sent" after a real failed send, TalkBack.
