# Bubble v2.6: Coming up, and three fixes

**Released as 2.6.0** with the fixes below and the reader behind Coming up (PRs 9 to 14). The Coming up card in For you and the bell's new line are on `wip/record-coming-up`, not in 2.6.0.

**Asked for:** 2026-12-22 by the owner, who picked Coming up as the favourite from the v2.3 boards. Built in the v2.5 look.

## Coming up

A card in For you, under the unread stack: bills to pay, packs and cards that end, and journeys, soonest first, four at most. Each line has the day, the sender, "Due in 6 days · ৳2,340" and a bell. A tap opens the text's chat. With nothing ahead, no card. A bill listed here isn't repeated in the bill widget below.

**What counts** (`smart/ComingUp.kt`): a text from a business (a name or a short code) in the last 60 days that names a day in the next 60.

| Kind | Words before the date |
|---|---|
| Trip | journey, travel date, departure, departs, যাত্রা as a word of its own (যাত্রাবাড়ী is a place) |
| Due | due (not "due to"), last date, pay by / before / within, payable by, deadline, শেষ তারিখ, পরিশোধের তারিখ |
| Ends | expire, expiry, valid, validity, মেয়াদ, and only when the text says "your" or আপনার |

Left out: offers, one-time codes, hidden and blocked texts, a bill whose text says it is paid, and a bill whose exact amount has gone out from a bank or wallet since. Texts of one sender about the same day are one line, led by the newest, with the amount from whichever states it; two different amounts are two bills. A payment later reversed still counts as paid.

**Which date.** The next one in the same sentence as the word, within 60 characters, or in Bangla the one just before it. "Due date" and "last date" win over a bare "due", and "as on", "bill date", "from" and "থেকে" name another day. Only a bill takes the text's single date from anywhere.

**The bell** uses the existing "Remind me": 9 AM the day before, or 9 AM on the day once that has passed, and no bell after that. The line then says when it rings. One set earlier on any text of the same line shows too, and turning it off clears them all.

**Nothing is stored.** The list is read from the texts each time (ADR-002); only the reminder is kept, as before.

## Fixes

- **Month totals.** A bill still to pay and a payment that failed or was declined have no direction, so they are in neither total. "If the payment failed" and "will be debited" don't count as having happened, and a refund or a reversal is money in. The amount is the one after "Tk", not the year or bill number before it, and not a card's minimum. The same amount out of one sender's account and into another's within ten minutes is the user's own money moving, and is left out of both. The home and the Money list now use the same total.
- **Search.** `1500`, `1,500`, `150000`, `1,50,000` and `150,000` find each other's texts.
- **Meter tokens.** "Copy code" in the message menu copies a 20-digit token. A token is never filed as a code, so auto-deletion can't take it.
- **Dates.** "Due 28 Dec" was not read (only "due on 28 Dec" was), and the year of "24-Dec-2026" could be taken as a code. "24 Dec 10:30 PM" is this year, not 2010.
- **Codes.** A PNR, a ticket number and a card's last digits aren't codes.
- **Offers.** A toll-free number and "বাস ছাড়বে" don't make a text an offer.
- **Bangla spelling.** য় and ড় are read whether they are written as one character or two.
- **Balances.** The card no longer empties and fills each time the inbox comes back.

`SearchIndex.RULES` is 2, so every text is filed again once after the update.

## Not covered

Bangla month names, "in 3 days", a journey's time, a list of everything past the first four, and a bill paid in a different amount from the one asked.
