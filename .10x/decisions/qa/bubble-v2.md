# Bubble v2 · QA (2026-12-13)

**Run on JDK 17, from scratch (`--rerun-tasks`):** `assembleDebug`, `testDebugUnitTest` (317 tests, 0 failures), `verifyRoborazziDebug` (75 goldens), `lintDebug`, `checkDebugNoInternet`, `checkReleaseNoInternet`: all pass. The two compiler warnings (`AttachOverlay.kt`, `MessageRepository.kt`) predate v2.

**Not run**
- ktlint 1.8.0: not on the machine and the owner declined the download. Changed files were hand-checked for line length (140) and unused imports only. CI runs it on a PR to `main`.
- Device QA: springs and press squash, shadows, label folding, predictive back from a chat, clipboard, the 5-minute ticket and delete with a real SMS, receipts with real bKash, Nagad and bank texts.

**Covered by tests:** the 5-minute rule, undo window, home sorting and digest, receipt fields (English and Bangla), amount highlight, receipts tabs and Copy TrxID by tap.
**Not covered:** `InboxViewModel` and `ChatViewModel` wiring (unread counts, money-sender detection), which have no tests in this repo yet.

**Local build trap:** an untracked `gradle/gradle-daemon-jvm.properties` forces JDK 25, whose narrow space before AM/PM fails 7 date tests.
