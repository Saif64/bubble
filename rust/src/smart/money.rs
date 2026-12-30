//! Reads the main amount and its direction from a money SMS (spec §9, §10). Amounts are exact poisha (1 Tk = 100);
//! fees and balances are skipped.

use crate::text::{Search, any_case, exact, group, last, patterns, whole};
use std::ops::Range;

/// The number an answer carries: Kotlin's `MoneyDirection` in its order.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Direction {
    In,
    Out,
}

#[derive(Debug, PartialEq)]
pub struct Money {
    pub amount: Option<i64>,
    pub direction: Option<Direction>,
}

/// Where an amount sits, currency included, and its value in poisha.
pub type Amount = (Range<usize>, i64);

// Lakh (1,00,000.00) and international (100,000.00) groupings both reduce to "digits and commas".
const NUMBER: &str = r"[0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?";

// At the same position the first alternative wins, so "payment received" beats "payment".
const IN: &str =
    "payment received|received payment|money received|received|credited|cash[ -]?in|deposit(?:ed)?|add(?:ed)? money|refund(?:ed)?";
const OUT: &str = "send money|sent|spent|cash[ -]?out|payment|paid|debited|purchase|recharge|withdrawn|withdrawal|transferred|bill";

// Without "কার্ড" after it: a bill for a credit card is no credit.
const IN_BN: &str = r"পেয়েছেন|ক্যাশ ইন|জমা|ক্রেডিট(?!\s*কার্ড)|রিফান্ড|অ্যাড মানি";
const OUT_BN: &str = r"সেন্ড মানি|ক্যাশ আউট|পেমেন্ট|ডেবিট(?!\s*কার্ড)|পাঠিয়েছেন|রিচার্জ|উত্তোলন|বিল";

patterns! {
    PREFIXED = any_case(&format!(r"(?:(?<![A-Za-z])(?:tk|bdt|taka)\.?|৳)[\s:]*({NUMBER})"));
    // In "bill for Nov-2026 Tk 2,340" the amount is after the "Tk", not before it.
    SUFFIXED = any_case(&format!(r"({NUMBER})\s*(?:/-|(?:tk|bdt|taka)(?![A-Za-z])(?!\.?[\s:]*(?:[1-9]|0\.))|টাকা)"));
    /// An amount right after one of these is a fee, a balance or a card's minimum, not the money that moved.
    SECONDARY_LABEL = exact(concat!(
        r"(?:(?<![a-z])(?:fee|fees|charge|charges|vat|balance|bal|avl|available|limit",
        r"|min(?:imum)?(?: payment| amount)?(?: due| payable)|minimum(?: payment| amount)?)|ফি|চার্জ|ভ্যাট|ব্যালেন্স|ব্যালান্স)[\s:.-]*(?:is\s*)?$",
    ));
    /// What is left, or what may be spent: no money that was asked for or moved.
    BALANCE_LABEL = exact(r"(?:(?<![a-z])(?:balance|bal|avl|available|limit)|ব্যালেন্স|ব্যালান্স)[\s:.-]*(?:is\s*)?(?:now\s*)?$");
    DIRECTION = any_case(&format!(r"(?<![a-z])(?:({IN})|({OUT}))(?![a-z])|({IN_BN})|({OUT_BN})"));
    /// What a text says of another day or another case: "if the payment failed", "will be debited".
    UNREAL = any_case(r"(?<![a-z])(?:(?:if|unless|in case)(?![a-z])[^.,;!?।]{0,80}|(?:will|shall|to) be(?: [a-z]+){0,2})");
    /// Money that came back, whatever the text says of the payment it was for.
    RETURNED = any_case(
        r"(?<![a-z])(?<!not |not been )(?:refunded|reversed|refund(?! request).{0,60} (?:received|credited|successful|completed|processed))(?![a-z])",
    );
    /// No money moved.
    FAILED = any_case(concat!(
        r"(?<![a-z])(?:failed|unsuccessful|declined|rejected|insufficient",
        r"|not (?:yet )?(?:been )?(?:successful|completed|processed|received|credited|debited|paid))(?![a-z])",
        r"|could not be|ব্যর্থ|অসফল|হয়নি",
    ));
    /// A bill or a card statement asks for money; nothing is paid yet, unless the text also says so in [MOVED].
    OWED = any_case(r"(?<![a-z])(?:due(?! to)|outstanding|payable|last date|pay by|pay before)(?![a-z])|বকেয়া|শেষ তারিখ");
    MOVED = any_case(concat!(
        r"(?<![a-z])(?:received|credited|debited|(?<!already )paid|successful|successfully|trx ?id|txn ?id",
        r"|thank you for (?:your )?pay(?:ment|ing)",
        r"|refunded|withdrawn|purchase|transferred|deposited)(?![a-z])|সফল|পেয়েছেন|(?:ডেবিট|ক্রেডিট)(?!\s*কার্ড)",
        r"|পরিশোধিত|পরিশোধ (?:করা )?হয়েছে|পরিশোধ করেছেন|জমা হয়েছে",
    ));
    TRANSACTION = any_case(r"(?<![a-z])(?:trx ?id|txn ?id|transaction|balance|successful)(?![a-z])|ব্যালেন্স|ট্রানজেকশন|সফল");
}

pub fn parse(text: &str) -> Money {
    Money { amount: main_match(text).and_then(|(_, number)| to_minor(number)), direction: direction(text) }
}

/// True when the SMS reports a completed transaction (as opposed to an offer from the same sender).
pub fn is_transaction(text: &str) -> bool {
    TRANSACTION.has(text)
}

fn numbers<'t>(pattern: &fancy_regex::Regex, text: &'t str) -> Vec<(Range<usize>, &'t str)> {
    pattern.all_groups(text).iter().map(|m| (whole(m), group(m, 1).unwrap_or_default())).collect()
}

/// The first amount that isn't a fee or a balance.
fn main_match(text: &str) -> Option<(Range<usize>, &str)> {
    let mut found = numbers(&PREFIXED, text);
    found.extend(numbers(&SUFFIXED, text));
    found.sort_by_key(|(at, _)| at.start);
    found.into_iter().find(|(at, _)| !SECONDARY_LABEL.has(&last(&text[..at.start], 32).to_lowercase()))
}

/// The main amount, for highlighting it.
pub fn main_amount(text: &str) -> Option<Amount> {
    let (at, number) = main_match(text)?;
    Some((at, to_minor(number)?))
}

/// Every amount in [text], fees too but no balances, in order.
pub fn amounts(text: &str) -> Vec<Amount> {
    let mut found = numbers(&PREFIXED, text);
    // In "2026 BDT 575" the currency is the second number's.
    let after: Vec<_> = numbers(&SUFFIXED, text)
        .into_iter()
        .filter(|(s, _)| !found.iter().any(|(b, _)| s.contains(&b.start) || b.contains(&s.start)))
        .collect();
    found.extend(after);
    found.sort_by_key(|(at, _)| at.start);
    found
        .into_iter()
        .filter(|(at, _)| !BALANCE_LABEL.has(&last(&text[..at.start], 24).to_lowercase()))
        .filter_map(|(at, number)| Some((at, to_minor(number)?)))
        .collect()
}

/// True when the text says that something didn't go through.
pub fn has_failed(text: &str) -> bool {
    FAILED.has(&UNREAL.without(text))
}

/// `None` when the text doesn't say, and when no money moved: a payment that failed, or a bill still to pay.
fn direction(text: &str) -> Option<Direction> {
    let stated = UNREAL.without(text);
    if RETURNED.has(&stated) {
        return Some(Direction::In);
    }
    if FAILED.has(&stated) || OWED.has(&stated) && !MOVED.has(&stated) {
        return None;
    }
    let found = DIRECTION.groups(&stated)?;
    let came_in = group(&found, 1).or(group(&found, 3)).is_some();
    Some(if came_in { Direction::In } else { Direction::Out })
}

/// "1,00,000.5" → 10000050. `None` when it can't be held exactly in poisha.
pub fn to_minor(number: &str) -> Option<i64> {
    let (whole, fraction) = number.split_once('.').unwrap_or((number, ""));
    let (poisha, finer) = fraction.split_at(fraction.len().min(2));
    if finer.bytes().any(|c| c != b'0') {
        return None;
    }
    let units = whole.replace(',', "");
    let units = units.trim_start_matches('0');
    if units.len() > 16 {
        return None;
    }
    format!("{units}{poisha:0<2}").parse().ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn exact_poisha() {
        for (number, minor) in [
            ("1,00,000.00", Some(10_000_000)),
            ("100,000.00", Some(10_000_000)),
            ("500", Some(50_000)),
            ("500.5", Some(50_050)),
            ("0.75", Some(75)),
            ("0", Some(0)),
            ("12.300", Some(1_230)),
            // Fractions of poisha aren't guessed.
            ("12.345", None),
            ("99999999999999999999", None),
        ] {
            assert_eq!(to_minor(number), minor, "{number}");
        }
    }

    #[test]
    fn a_transaction_is_no_offer() {
        assert!(is_transaction("TrxID BFK7Q2XW1P"));
        assert!(is_transaction("ব্যালেন্স ৳1,250.00"));
        assert!(!is_transaction("Get 10% cashback"));
    }
}
