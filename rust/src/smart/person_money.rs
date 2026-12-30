//! Reads what went between the user and one phone number, on the phone: payments out of the bank and wallet texts that
//! name the number, and requests out of the person's own texts. It takes only what a text states, and one that could
//! mean something else is left out.

use super::money::{self, Direction};
use super::receipts::{self, Receipt};
use crate::text::{Search, any_case, group, is_digit, is_letter, last, normalize_digits, patterns};

pub struct MoneyText {
    pub body: String,
    pub date: i64,
    pub thread: i64,
}

/// Money that went between the two, or money that person asked for.
#[derive(Clone, PartialEq)]
pub struct Line {
    pub amount: i64,
    /// `None` for a request: nothing has moved yet.
    pub direction: Option<Direction>,
    pub date: i64,
    pub thread: i64,
    /// When a request was paid.
    pub paid_on: Option<i64>,
}

/// One crore taka, more than a person asks for by text: the "amount" is a phone number or an ID.
const MOST_MINOR: i64 = 1_000_000_000;

patterns! {
    /// Nagad names the other side on a line of its own, "Sender: 017…"; the receipt reader knows only "to" and "from".
    LABELLED = any_case(r"(?<![a-z])(?:sender|receiver)\s*:\s*(\+?[0-9][0-9-]{8,}[0-9])");
    /// Sent back, only asked for, or still to come: not a payment between the two.
    UNSETTLED = any_case(concat!(
        r"(?<![a-z])(?:revers(?:ed|al)|refund(?:ed)?|returned|cancel(?:l?ed)|pending|requested",
        r"|(?:money|payment) request(?!.{0,60}success)",
        r"|(?:will|to) be (?:sent|paid|transferred|credited|debited|received)",
        r"|not (?:been |yet )?(?:sent|paid|transferred|credited|debited|received))(?![a-z])|ফেরত|বাতিল|রিফান্ড",
    ));
    /// Money that had gone out and came back.
    SENT_BACK = any_case(r"(?<![a-z])(?:revers(?:ed|al)|refunded)(?![a-z])|রিফান্ড");
    /// The payer's own words, which say nothing of the payment: "Ref refund".
    NOTE = any_case(r"(?<![a-z])ref(?![a-z])[\s:.]*[^.\n]*");
    // Pathao is also a ride: "Pathao e 250 taka" asks for nothing.
    ASKS = any_case(concat!(
        r"(?<![a-z])(?:lagbe|dorkar|pathao(?! (?:te|e|er|bike|car|ride|food|courier|parcel)(?![a-z]))|pathan|dao|den",
        r"|dite parb(?:a|e|en)|send me|(?:please|pls|plz|(?:can|could) (?:you|u)) (?:send|give|pay|lend|transfer|bkash|nagad)",
        r"|need(?! (?:to|ur|your)(?![a-z]))|(?:send|bkash|nagad) kor(?:o|en|un|ba|ben))(?![a-z])",
        r"|(?<![\u0980-\u09FF])(?:লাগবে|দরকার|পাঠাও|পাঠান|দাও|দেন|দিতে (?:পারবা|পারবে|পারবেন))(?![\u0980-\u09FF])",
        r"|^\s*send (?=tk|bdt|৳|[0-9])",
    ));
    /// The money has moved already, isn't needed, or is the writer's own to send: "you'll get 500 taka, number dao".
    ASKS_NOTHING = any_case(concat!(
        r"(?<![a-z])(?:sent|paid|received|gave|got (?:the|your|my|it)|path(?:iye(?:ch|s)|ai(?:ch|s))[a-z]*|pathalam|pathabo",
        r"|diye(?:ch|s)[a-z]*|di(?:s|ch)i|dilam|(?:taka|tk) (?:dibo|debo)",
        r"|peye(?:ch|s)[a-z]*|pai(?:s|ch)(?:i|o|en|e|ilam)|pelam",
        r"|(?:lagbe|dorkar) ?(?:na|nai|nei|hobe na)|no need|(?:not|don['’]?t) (?:need|send)|you need|did (?:you|u) send",
        r"|(?:send|bkash|nagad|pay(?! korbo)|transfer) (?:kor(?:lam|bo)|kor(?:e|i)?(?:ch|s)[a-z]*|kore (?:dilam|dibo|debo))",
        r"|transferred|given|parb(?:e|a|en) na|(?:tomar|apnar) (?:ki )?(?:(?:[0-9,]+ ?)?(?:taka|tk) )?(?:lagbe|dorkar|lagle)",
        r"|(?:will|[a-z]+['’]ll|to|i|we|i can) send|paba|paben|(?:i|we) owe|(?:number|numbar) (?:ta )?(?:dao|den)",
        r"|your (?:[a-z]+ )?number)(?![a-z])",
        r"|(?:বিকাশ|সেন্ড|মানি|নগদ|রিচার্জ|পেমেন্ট|ট্রান্সফার) (?:করেছি|করছি|করলাম)",
        r"|পারবে(?:ন)? না|(?:তোমার|আপনার) (?:কি|কী)(?![\u0980-\u09FF])",
        r"|পাঠিয়েছ|পাঠাইছ|পাঠাইসি|পাঠালাম|পাঠাব|দিয়েছ|দিছি|দিলাম|টাকা (?:দিব|দেব)|পেয়েছ|পাইছ|পাইসি|পেলাম",
        r"|(?<![\u0980-\u09FF])(?:পাবা|পাবে|পাবেন|(?:নম্বর|নাম্বার)(?:টা)? (?:দাও|দেন))(?![\u0980-\u09FF])",
        r"|(?:লাগবে|দরকার) (?:না|নাই|নেই)(?![\u0980-\u09FF])|দিতে (?:পারব|পারবো|পারি|চাই)(?![\u0980-\u09FF])",
    ));
    /// What makes "Tk 5" more than five taka, or the number a day or a time: "Tk 5 lakh", "taka 5 tarikh er age".
    NOT_THE_AMOUNT = any_case(concat!(
        r"^\s*(?:(?:k|hajar|hazar|thousand|lakh|lac|crore|koti|ta|tarikh|th|st|nd|rd|din|days?|am|pm)(?![a-z])",
        r"|হাজার|লাখ|লক্ষ|কোটি|টা|তারিখ|দিন)|^[:/.-][0-9]",
    ));
    /// The first half of "500-600 taka".
    RANGE_START = any_case(r"[0-9]\s*(?:-|–|/|to|theke|থেকে)\s*$");
}

/// The last ten digits, which are the same however a number is written. `None` for a name, a short code or a masked
/// number.
pub fn key(number: &str) -> Option<String> {
    let digits: String = number.chars().filter(|&c| is_digit(c)).collect();
    let whole = digits.chars().count() >= 10 && !number.contains(|c| is_letter(c) || c == '*');
    whole.then(|| last(&digits, 10).to_string())
}

/// Payments with [number] in the bank and wallet texts [money], and requests in the person's own [texts], newest first.
pub fn read(number: &str, money: &[MoneyText], texts: &[MoneyText]) -> Vec<Line> {
    let Some(person) = key(number) else { return Vec::new() };
    let mut about: Vec<(&MoneyText, Receipt)> = money
        .iter()
        .map(|text| (text, receipts::parse(&text.body)))
        .filter(|(text, said)| party_of(text, said).and_then(|p| key(&p)).as_ref() == Some(&person))
        .collect();
    let mut payments: Vec<Line> = about.iter().filter_map(|(text, said)| payment(text, said)).collect();
    // One that came back takes the payment it undoes off the list.
    about.sort_by_key(|(text, _)| text.date);
    for (text, said) in about {
        if !SENT_BACK.has(&NOTE.without(&text.body)) {
            continue;
        }
        let undone = |p: &Line| p.direction == Some(Direction::Out) && Some(p.amount) == said.amount && p.date <= text.date;
        // Of two at the same time the first goes, so the search for the newest runs backwards.
        if let Some(i) = (0..payments.len()).rev().filter(|&i| undone(&payments[i])).max_by_key(|&i| payments[i].date) {
            payments.remove(i);
        }
    }
    let asked = settled(texts.iter().filter_map(request).collect(), &payments);
    payments.extend(asked);
    payments.sort_by_key(|p| std::cmp::Reverse(p.date));
    payments
}

fn party_of(text: &MoneyText, receipt: &Receipt) -> Option<String> {
    let labelled = || group(&LABELLED.groups(&normalize_digits(&text.body))?, 1).map(String::from);
    receipt.party.clone().or_else(labelled)
}

fn payment(text: &MoneyText, receipt: &Receipt) -> Option<Line> {
    if UNSETTLED.has(&NOTE.without(&text.body)) {
        return None;
    }
    Some(Line { amount: receipt.amount?, direction: Some(receipt.direction?), date: text.date, thread: text.thread, paid_on: None })
}

fn request(text: &MoneyText) -> Option<Line> {
    let body = normalize_digits(&text.body);
    if !ASKS.has(&body) || ASKS_NOTHING.has(&body) {
        return None;
    }
    let (at, amount) = money::main_amount(&body)?;
    if !(1..=MOST_MINOR).contains(&amount) || RANGE_START.has(&body[..at.start]) {
        return None;
    }
    let rest = &body[at.end..];
    if body[..at.end].ends_with(is_digit) && NOT_THE_AMOUNT.has(rest) {
        return None;
    }
    // With two amounts, which one is asked for is a guess.
    if money::main_amount(rest).is_some_and(|(_, other)| other != amount) {
        return None;
    }
    Some(Line { amount, direction: None, date: text.date, thread: text.thread, paid_on: None })
}

/// Each payment out settles the oldest request still open for exactly its amount.
fn settled(mut requests: Vec<Line>, payments: &[Line]) -> Vec<Line> {
    requests.sort_by_key(|r| r.date);
    let mut paid: Vec<&Line> = payments.iter().filter(|p| p.direction == Some(Direction::Out)).collect();
    paid.sort_by_key(|p| p.date);
    for p in paid {
        if let Some(r) = requests.iter_mut().find(|r| r.paid_on.is_none() && r.amount == p.amount && r.date < p.date) {
            r.paid_on = Some(p.date);
        }
    }
    requests
}
