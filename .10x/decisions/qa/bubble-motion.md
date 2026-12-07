# Motion + v1.0.1 fixes · QA

Test strategy: unit tests for new logic (`DeletionWindowTest`, `BackStackTest.previous_isWhereBackGoes`); Roborazzi goldens prove no layout change (hero modifiers are no-ops without a shared scope); behaviour checked on an API 37 emulator with 11k SMS + 11k MMS, animations slowed 10x to capture frames mid-flight. Report: `reviews/2026-12-07-qa-report.md`.
