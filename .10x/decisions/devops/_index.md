# DevOps · index

**Principles:** every Action pinned to a full commit SHA with its version in a comment, verified with `gh api`; least-privilege `permissions` per job; no untrusted event field inside `run:`; every downloaded tool checked against a published SHA-256; the owner alone holds the signing key.

- [bubble-sms-app](bubble-sms-app.md): CI, signed-release pipeline, signing config, release docs (slice 14) · status: built, first live run waits on the owner's signing secrets and the `v1.0.0` tag.
- [v1.0.1](bubble-motion.md)
- [bubble-v21](bubble-v21.md): v2.1, tag v2.1.0.
