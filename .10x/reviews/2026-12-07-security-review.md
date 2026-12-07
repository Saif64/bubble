# Security review · v1.0.1 (2026-12-07)

- No new permissions; `checkDebugNoInternet` / `checkReleaseNoInternet` pass.
- `ContactLookup` registers its contacts observer lazily, only once READ_CONTACTS is granted (the provider refuses observers without it).
- Data loss: the "Delete N codes/promos" prompt is gone. Deletion runs only for a window the user picks in Smart inbox settings. Migration keeps a v1.0.0 window only if the user had agreed to it; otherwise Never (`DeletionWindowTest`).
- Large Room reads run in a transaction, so a concurrent write can't produce a corrupted or crashing read.
Verdict: no findings.
