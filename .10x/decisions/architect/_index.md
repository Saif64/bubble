# Principal architect · index

**Principles**
- Android's Telephony provider is the truth for messages; everything Bubble adds is derived and disposable (ADR-002).
- The OTP receive path is write first, notify second, enrich last. Nothing after the write may block or cancel the notification.
- UI screens are stateless composables driven by one ViewModel `StateFlow` each, which is what makes ADR-004's screenshot tests possible.

**ADRs:** 001 native single module · 002 provider as message store · 003 no internet, GitHub Releases · 004 Roborazzi UI lock · 005 Lucide via compose-icons · 006 MMS PDU codec · 007 motion and predictive back · 008 sender merge · 009 expressive component motion · 010 v2 restyle in place

**Features**
- [bubble-sms-app](bubble-sms-app.md)
- [Motion v1.1](bubble-motion.md)
- [Sender merge](sender-merge.md)
- [Bubble v2](bubble-v2.md)
- [bubble-v21](bubble-v21.md): v2.1, one filing path, SQL-backed home.
