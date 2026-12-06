# QA · bubble-sms-app

**Quality gates (every PR, enforced in CI):** build · unit tests · `verifyRoborazziDebug` · lint · no-INTERNET gate on debug and release · ktlint.

**Owner-side gates:** approve new or changed goldens against the mockup in the PR; device check for anything touching SMS, notifications or insets.

**Slice 0:** all automated gates pass; see `.10x/reviews/2026-12-06-qa-report.md`. Open item: device check of edge-to-edge insets.

**Test rendering level:** Robolectric renders on SDK 35 until the build moves to Java 21 (then SDK 37).
