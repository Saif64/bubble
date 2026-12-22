# v2.8: nine features from the texts

- Every reader is one object in `smart/` with a `read` that returns null when it isn't sure: `Fees`, `PaidServices`, `PersonMoney`, `CodePurposes`, `Questions`. `search/Sounds.kt` does the same for a word's sound. Each has its test beside it, in the shapes banks, wallets and operators use, with made-up numbers.
- No new table and no copy of a text (ADR-002). The index keeps how a text's Bangla words sound, so `SearchIndex.RULES` is 4 and every text is indexed once more after the update. A tick on Needs a reply is a message id in the settings.
- Clean up asks more than the tabs do. The tabs file "dial 16374" and "door code 4821" under Promos and Codes, which is fine for reading and wrong for deleting: `SmartClassifier.isClutter` decides what may go.
- `older()` in `SmartRepository` leaves a person's codes alone, for clean up and for automatic deletion.
- A text the operator delivers twice counts once a day (`deliveredOnce`): fees, money with a person and the money file. The month's totals still count both.
- `CodeGuard` holds one send and asks; the chat and New message share it. A reply typed in a notification and a text sent later aren't covered.
- New message starts afresh when it is opened with a text ready, so a second Stop isn't met by the first one's page.
- Two rounds of independent review before the PRs found 33 defects; all were fixed in the commits they belong to.
- Debt: the wording rules haven't met the owner's own texts.
