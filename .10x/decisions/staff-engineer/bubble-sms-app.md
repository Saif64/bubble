# Staff engineer · bubble-sms-app

**Date:** 2026-12-06

## Patterns every slice follows
- **Screen = stateless composable + ViewModel:** `XxxScreen(state: XxxUiState, onEvent: (XxxEvent) -> Unit)` plus `XxxViewModel` exposing `StateFlow<XxxUiState>`. Screenshot tests call `XxxScreen` with fake state (ADR-004).
- **Repositories** expose `Flow`s and suspend functions, and take a `CoroutineDispatcher` in the constructor so tests can swap it.
- **Provider access** goes only through `data` repositories. No `contentResolver.query` in UI or `sms` code except the receiver's write-first insert, which lives in one function, `SmsInbox.insertIncoming`, used by both the receiver and its tests.
- **Time** comes from an injected `Clock`; **IDs and randomness** from injected sources, so tests are deterministic.
- **Errors:** UI shows the states from the mockups (failed bubble, empty states, screen 29). No toasts for errors that have a designed state.

## Cross-cutting concerns
- **Bangla:** any function that reads message text gets Bangla cases in its tests (digits `০–৯`, conjuncts, mixed English and Bangla).
- **Accessibility:** every icon-only button has a content description. Touch targets are at least 48dp even when the visible circle is 38dp. Text scales with the system font size (tested at 1.3).
- **Theming:** colours come from `BubbleTheme` tokens (spec §6) only. Per-person colours override through a `CompositionLocal` inside the chat.
- **Permissions:** checked at the point of use with designed fallbacks (contacts denied means numbers instead of names; notifications denied means a banner in Settings).

## Reuse
- Platform helpers only: `SmsMessage.calculateLength`, `Telephony.Sms.Intents.getMessagesFromIntent`, `RoleManager`, `BiometricPrompt`, `NotificationCompat.MessagingStyle`. No wrappers beyond what testing needs.
- Ideas (not code) from QUIK SMS and Fossify Messages for provider edge cases, credited in comments where an approach is borrowed.
