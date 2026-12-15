# Staff engineer · index

**Standards for the Bubble codebase**
- Kotlin official code style; `ktlint` formatting enforced in CI from slice 0.
- No `@Suppress` or lint baseline added to hide new problems. Fix them or ask the owner.
- Never log message bodies, addresses or codes. All logs go through one wrapper that is a no-op in release builds.
- Strings in `res/values/strings.xml` (English) from day one, so Bangla can be added as a translation only.
- Version catalog (`gradle/libs.versions.toml`) for every dependency. Versions are verified against official release pages when added.
- Conventional Commit subjects, no attribution lines. Code goes through PRs (10 files or fewer of source, one slice each); docs go straight to main.

**Features**
- [bubble-sms-app](bubble-sms-app.md)
- [Motion v1.1](bubble-motion.md)
- [Bubble v2](bubble-v2.md)
- [bubble-v21](bubble-v21.md): v2.1, conventions kept.
