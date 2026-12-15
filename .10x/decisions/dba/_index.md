# DBA · index

**Principles:** Android's Telephony provider is the message store (ADR-002). Room `bubble.db` holds only derived, disposable extras. Migrations are written and tested from schema version 1 (exported schemas checked in).

- [bubble-sms-app](bubble-sms-app.md)
- [bubble-v21](bubble-v21.md): v2.1, database version 6.
