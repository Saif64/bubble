# Bubble v2 · security (2026-12-13)

- No new permission, network access or dependency; the no-INTERNET gate runs on debug and release.
- Codes: the ticket copy is marked sensitive (`EXTRA_IS_SENSITIVE`), as before. The code is now visible on the inbox for up to 5 minutes; anyone looking at the unlocked phone could already read it in the list row.
- Delete: only through `SmartRepository.delete`, after a 5 s Undo window; a killed app deletes nothing.
- TrxID, amounts and phone numbers are copied without the sensitive flag (the user pastes them into other apps). Numbers are masked on receipts; the original SMS tab shows them in full.
- Receipt parsing runs on the phone; its regexes have no nested repetition, so a long SMS can't stall or overflow them.
- One bundled binary added: three OFL font files from the author's repository, pinned by commit.
