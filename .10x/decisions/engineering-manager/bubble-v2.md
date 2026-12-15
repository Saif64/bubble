# Bubble v2
One PR per slice, each from its own branch off the previous slice and targeting `v2`, ≤10 source files (goldens listed separately). Each commit compiles; several small commits per PR, one concern each. Plan a slice in detail only when it is next. Gate per slice: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:checkDebugNoInternet :app:checkReleaseNoInternet` and ktlint 1.8.0. Nothing pushed until the owner says.

| # | Slice | Branch | Main files | Depends on |
|---|---|---|---|---|
| 0 | Spec, ADRs, decisions | `v2` | `.10x/` | — |
| 1 | Foundation: palette (3 themes), Bricolage font + licence, display type, expressive motion scheme, `pressSquash` | `v2-01-foundation` | `Palette.kt`, `BubbleTheme.kt`, `Motion.kt`, `res/font/*`, `assets/licenses/*`; all 64 goldens re-recorded | 0 |
| 2 | Floating bar: search pill + ink New button, label folds on scroll, press squash | `v2-02-floating-bar` | `InboxScreen.kt`, `Floating.kt`, `strings.xml` | 1 |
| 3 | Code ticket: fresh-code pick, ticker, Copy → Delete → Undo | `v2-03-code-ticket` | `FreshCode.kt`, `CodeTicket.kt`, `UndoBar.kt`, `InboxViewModel.kt`, `InboxScreen.kt`, tests | 2 |
| 4 | Heading, People, Services, month footer | `v2-04-sections` | `Digest.kt`, `InboxSections.kt`, `InboxViewModel.kt`, `InboxScreen.kt`, `SmartFormat.kt`, `SmartListsViewModel.kt`, tests | 3 |
| 5 | Chat: one-row header, bubble colours, amount highlight + copy chip, composer pill + quick replies | `v2-05-chat` | `ChatScreen.kt`, `MessageBubble.kt`, `Composer.kt`, `MoneyParser.kt`, `ChatViewModel.kt`, tests | 1 |
| 6 | `ReceiptParser` with English and Bangla corpus | `v2-06-receipt-parser` | `smart/ReceiptParser.kt`, test | 0 |
| 7 | Receipts view for Money threads | `v2-07-receipts` | `chat/Receipts.kt`, `ChatViewModel.kt`, `ChatRoute.kt`, `strings.xml`, tests | 5, 6 |

Known unknowns: the font's exact files and sizes (slice 1); whether `SmartRepository` needs a per-thread category read for slice 7; motion feel and shadows need the owner's phone.
