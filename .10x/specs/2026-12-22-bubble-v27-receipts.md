# Bubble v2.7: receipts, rethought

**Released as 2.7.0** (PR 16): everything below, with the version bump the owner asked for.

**Asked for:** 2026-12-22 by the owner, after people liked the bank receipts screen. Board: "bubble bank receipts, rethought". The owner picked the refined screen and all four ideas, with one change: the balance now is the biggest number, since what was spent is already known.

## The bug it fixes

A card text like "BDT 382.00 at FOODPANDA BANGLADESH … balance BDT 67.20" names no direction, so it showed as "Account notice" with no sign, and the month's totals left it out (they add only texts with a direction).

**Fix** (`smart/Ledger.kt`): the balance before decides. 449.20 − 382 = 67.20 is spending, 67.20 + 382 would be money in; a named fee may come off too. Exact, in poisha. A text that names another account than the one before starts its own run. In the index, only a money text with an amount, a balance and no direction looks up the one earlier balance text of its chat (`MessageRepository.balanceBefore`). `SearchIndex.RULES` is 3, so every text is filed again once. "spent" is now a word for money out.

The oldest text loaded in a chat has no balance before it, so its direction can stay unknown on the receipts screen; the index, which looks further back, still files it.

## The screen

Top to bottom: the balance now (44pt, the biggest number) with a line of the last 14 balances, a Low tag under the user's line, and "All N balances add up" or "1 text may be missing"; this month in one row (spent, came in, fees), which opens Where it went; filters (All, Spending, Money in, the top two places); the latest receipt in full (Share, Copy TrxID, See the SMS); older receipts by day, each day with its total. Shop names are tidied (`smart/Merchants.kt`): the country, city and company words a bank adds are dropped and capitals calmed, short names like KFC kept.

## The pages

- **Balance trail:** 7, 30 or 90 days, counted back from the newest balance. A jump no text explains is a gap: drawn in orange, with a card saying what went or came with no text, and "I know this one" to hide it (kept in settings by the text's id). Unnamed fees up to 3% or ৳50 on money out aren't gaps. The low line (৳500 to ৳10,000, ৳2,000 by default) and its switch live here.
- **Low balance in notifications:** a money text that leaves less than the line says "Balance low, ৳…" in front of its notification text. No extra notification and no background work.
- **Where it went:** this month's money out by place: the tidied shop name, or the kind of payment when no shop is named. Each place against the same day last month, when the loaded texts go back that far. A tap filters the receipts.
- **Share receipt:** the card drawn into a picture (`rememberGraphicsLayer`), saved in the cache's `shared/` folder and offered through the file provider. Balance and account digits are off by default, the reference on. Copy as text gives the same lines.
- **Wallets, cards and bills:** bill senders open as receipts too, when their texts carry amounts. A bill still to pay says "Bill due" and "Pay by 5 Jan"; fees count in the month's row.

## Cost

All of it is worked out off the main thread from texts already loaded, when they change. The line is one path drawn once per change; nothing animates while the screen sits still.
