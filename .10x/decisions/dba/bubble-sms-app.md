# DBA · bubble-sms-app

**Slice 0:** no database. Nothing to migrate.

**Next:** Room arrives in slice 5 (`thread_prefs`, then `block_rule`), using KSP (no kapt under built-in Kotlin). Before that slice: verify the KSP release that matches Kotlin 2.5.0, enable `exportSchema` into `app/schemas/`, and add a migration test harness. The table shapes are in spec §8.
