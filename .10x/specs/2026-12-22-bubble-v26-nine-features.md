# Bubble v2.8: nine features

**Shipped in:** 2.8.0. It was planned as 2.6; 2.6.0 (Coming up) and 2.7.0 (receipts) went out first. 2.7.0 brought sharing a receipt, so of feature 3 only opening an older one is from here.

**Asked for:** 2026-12-22 by the owner, from a list of nine ideas: "build all these". Condition from the same day: the design on `main` stays as it is. New things use its cards, rows, sheets and colours, and add no new look.

## Rules for all nine

- Read on the phone, from the texts. Bubble's database gets no copy of a text (ADR-002) and no new table. No `INTERNET` (ADR-003).
- Hidden and blocked texts appear in none of them.
- A reader takes only what a text states. When it isn't sure, it says nothing.
- Heavy reads run off the main thread, and the inbox never waits for them.
- Long and Bangla names stay on one line and never push an amount off the row. Touch targets are 48dp.

## 1. Stop paid services

A page listing the services an operator says it is charging for: name, cost ("৳2.78 a day"), the date of the newest text about it, and **Stop**. Stop opens New message with the number and the text filled in ("STOP NA" to 21213). **The user sends it; Bubble never does.**

- Counts: a text from a short code or a name, in the last 90 days, that says a service was started, renewed or charged, and gives a recurring cost or a way to stop it. "Send START to…" is an offer and doesn't count.
- A later text saying the service was stopped takes it off the list. The newest text about a service wins.
- The stop number must be a short code (at most six digits) and the stop text short and plain. Otherwise no button: a tap on the row opens the chat.

## 2. Money with a person

The profile of someone with a number shows what went between you this year: sent, received, then the newest payments. Bank and wallet texts are matched by the number they name (`+8801…`, `8801…` and `01…` are the same). A masked number matches nobody.

- A payment that was sent back is taken off, and a text the operator delivered twice counts once.
- When the person asked for an exact amount ("1200 taka lagbe", "৳1,200 pathao", "১২০০ টাকা দাও"), the request is listed. It says **Paid** with the date once exactly that amount went to that number afterwards; one payment settles one request.
- Nothing to show, no section.

## 3. Share a receipt

Sharing itself is in `2026-12-22-bubble-v27-receipts.md`. Older receipts open in full on a tap, so they can be shared too, and "See the SMS" goes to that receipt's own text.

## 4. What a code is for

- The code ticket says what the text says the code will do: "৳25,000 to Daraz". Nothing when the text doesn't say.
- Sending a text that contains a code from the last 15 minutes asks first: which sender's code it is, what it is for, and that whoever has it can use it. **Don't send** keeps the draft. This holds in a chat and in New message. A reply typed in a notification isn't covered unless it can be done without losing what was typed.

## 5. Needs a reply

A card in For you with at most three questions from people: the newest text of the chat is theirs, it is read, it asks something, and it came in the last seven days. A tap opens the chat. A tick takes it off the list for good; answering does too.

- A question: a question mark, or a question word in English, Bangla or Banglish.
- Muted chats, businesses and unknown numbers stay out.

## 6. Banglish search

Typing "taka" also finds "টাকা", and "bhalo" and "valo" both find "ভালো". What is typed is still searched as typed. Bangla words are indexed once more by how they sound, so every text is indexed again once after the update (`SearchIndex.RULES` 4). The found word is highlighted.

## 7. Clean up

In Other, under the tiles: "Clean up · 12 old offers, 8 expired codes". Only there when there is something to clear. A tap opens a sheet with the two kinds, each of which can be left out, and one button that says how many texts go. Undo stays for a few seconds, and nothing is deleted before it ends.

- Offers older than 7 days; codes older than a day. Never MMS, and never a text with a reminder on it.
- Only a business's text that is surely an offer or a one-time code. A ticket that says "dial 16374" is filed under offers, and a booking's door code under codes; both are still needed, so neither counts.
- One Undo at a time, as everywhere in the inbox: deleting something else while a clean up waits finishes the clean up at once.

## 8. Bank fees this year

A page with the year's total and its parts: card fees, SMS charges, excise duty, account charges, and transfer and cash-out fees. Under it, the texts they came from. Only fees a bank or wallet says it took: not one it will take, waived or gave back.

## 9. Money file

A page to save the money texts of any dates as a CSV file, which Excel and Google Sheets open: date, time, bank or wallet, what it was, in, out, fee, balance, other party, TrxID. This month, last month, this year and last year are one tap; any other dates can be picked. The user chooses where it is saved. Bangla opens correctly, and no cell can run as a formula.

## Where they open

1, 8 and 9 are three rows in one card at the end of the Money tab. 2 is in the profile, 3 in the receipts, 4 on the code ticket and when sending, 5 in For you, 6 in search, 7 in Other.

## Not covered

Services stopped by a USSD code, payments matched by a masked number, a request without a currency word, code warnings for texts sent later, and any wording the readers haven't seen. The wording rules come from typical texts, not from the owner's own; real texts with changed numbers would sharpen them.
