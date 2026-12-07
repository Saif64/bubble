# Principal architect · index

**Principles**
- Android's Telephony provider is the truth for messages; everything Bubble adds is derived and disposable (ADR-002).
- The OTP receive path is write first, notify second, enrich last. Nothing after the write may block or cancel the notification.
- UI screens are stateless composables driven by one ViewModel `StateFlow` each, which is what makes ADR-004's screenshot tests possible.

**ADRs:** 001 native single module · 002 provider as message store · 003 no internet, GitHub Releases · 004 Roborazzi UI lock · 005 Lucide via compose-icons · (MMS parser: after the slice 12 spike)

**Features**
- [bubble-sms-app](bubble-sms-app.md)
- [Motion v1.1](bubble-motion.md)
- [Sender merge](sender-merge.md)
