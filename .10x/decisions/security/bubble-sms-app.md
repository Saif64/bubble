# Security · bubble-sms-app

**Threat model:** spec §11.

**Slice 0:** reviewed; one medium finding (unverified ktlint download), fixed in PR #1. See `.10x/reviews/2026-12-06-security-review.md`.

**Watch list for coming slices**
- Slice 1: `SMS_DELIVER` and `WAP_PUSH_DELIVER` receivers guarded by `BROADCAST_SMS` and `BROADCAST_WAP_PUSH`; `HeadlessSmsSendService` by `SEND_RESPOND_VIA_MESSAGE`.
- Slice 3: no message content in logs or crash output; notifications use a public version when previews are hidden.
- Slice 13: AES-256-GCM, PBKDF2-HMAC-SHA256 with at least 600,000 iterations, random salt and nonce, versioned format.
- Slice 14: pin Actions by commit SHA before signing secrets enter CI.
