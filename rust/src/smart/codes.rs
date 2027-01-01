//! Finds a one-time code (spec §9, §10): a 4–8 digit token, or 3+3 digits split by a space or hyphen, within 40
//! characters of a code keyword. From a known sender (bank, MFS or OTP service) the keyword may be further away, or
//! replaced by wording such as "valid for 3 minutes".

use super::notices::MONTH;
use super::senders;
use crate::text::{Search, any_case, exact, is_digit, last, length_up_to, normalize_digits, patterns, start};
use std::ops::Range;

const WINDOW: usize = 40;

patterns! {
    KEYWORD = any_case(r"(?<![A-Za-z])(?:code|otp|pin|passcode|verification|one[- ]?time)(?![A-Za-z])|কোড|ওটিপি|পিন|ভেরিফিকেশন");
    /// "promo code", "zip code" and the like name a code nobody needs to copy.
    NOT_A_CODE = any_case(
        r"(?:promo|coupon|voucher|referral|discount|gift|zip|postal|area|country|প্রোমো|কুপন|ভাউচার|রেফারেল|ডিসকাউন্ট)[\s-]*(?:code|কোড)",
    );
    CODE_CONTEXT = any_case(
        r"(?<![A-Za-z])(?:verify|valid|expires?|minutes?|log ?in|sign ?in|confirm\w*|password|do not share|don't share)(?![A-Za-z])|মিনিট|মেয়াদ",
    );
    TOKEN = exact(r"(?<![0-9])(?:[0-9]{4,8}|[0-9]{3}[- ][0-9]{3})(?![0-9])");
    /// Currency next to the digits makes them an amount.
    CURRENCY_BEFORE = exact(r"(?:(?<![a-z])(?:tk|bdt|taka)\.?|৳|টাকা)[\s:]*$");
    CURRENCY_AFTER = exact(r"^\s*(?:/-|(?:tk|bdt|taka)(?![a-z])|টাকা)");
    /// Labels that make the digits a phone number, a transaction or an account.
    LABEL_BEFORE = exact(concat!(
        r"(?:(?<![a-z])(?:trx ?id|txn ?id|trx|txn|ref|invoice|order|call|dial|hotline|helpline|a/c|account|id",
        r"|pnr|ticket(?: no)?|ending(?: with| in)?)|কল|ডায়াল|হটলাইন|হেল্পলাইন|আইডি)[\s:.#-]*$",
    ));
    /// The year of "24-Dec-2026" isn't a code; the code in "Dear Marium, 482913" is.
    MONTH_BEFORE = exact(&format!(r"(?<![a-z])(?:{MONTH})[\s,.'-]*$"));
    METER_WORDS = any_case(r"(?<![a-z])(?:tokens?|meter|prepaid)(?![a-z])|টোকেন|মিটার");
    METER_TOKEN = exact(r"(?<![0-9])(?:[0-9]{4}[ -]?){4}[0-9]{4}(?![0-9])");
}

fn digits(text: &str) -> String {
    text.chars().filter(|&c| is_digit(c)).collect()
}

/// A prepaid meter's 20-digit token as the meter takes it, one per line when a text carries several.
pub fn meter_token(text: &str) -> Option<String> {
    let tokens: Vec<String> = METER_TOKEN.all(text).into_iter().map(|at| digits(&text[at])).collect();
    (!tokens.is_empty() && METER_WORDS.has(text)).then(|| tokens.join("\n"))
}

pub fn extract(sender: &str, text: &str) -> Option<String> {
    // Four digits of a meter token aren't a code, and a token mustn't be deleted with old codes.
    if meter_token(text).is_some() {
        return None;
    }
    let tokens: Vec<_> = TOKEN.all(text).into_iter().filter(|at| plausible(text, at)).collect();
    let first = tokens.first()?;
    let excluded = NOT_A_CODE.all(text);
    let keywords: Vec<_> = KEYWORD.all(text).into_iter().filter(|k| !excluded.iter().any(|not| not.contains(&k.start))).collect();
    let near = tokens
        .iter()
        .filter_map(|t| Some((t, keywords.iter().map(|k| gap(text, t, k)).min()?)))
        .filter(|(_, gap)| *gap <= WINDOW)
        .min_by_key(|(_, gap)| *gap)
        .map(|(t, _)| t);
    let known = || senders::is_known(sender) && (!keywords.is_empty() || CODE_CONTEXT.has(text));
    let found = near.or_else(|| known().then_some(first))?;
    Some(digits(&text[found.clone()]))
}

/// How far apart [a] and [b] stand.
fn gap(text: &str, a: &Range<usize>, b: &Range<usize>) -> usize {
    let (from, to) = if b.end <= a.start { (b.end, a.start) } else { (a.end, b.start) };
    text.get(from..to).map_or(0, |between| length_up_to(between, WINDOW + 1))
}

fn plausible(text: &str, at: &Range<usize>) -> bool {
    let joins = |c: char| ".,:/-".contains(c);
    let (left, right) = (&text[..at.start], &text[at.end..]);
    let mut back = left.chars().rev();
    let mut ahead = right.chars();
    let (b1, b2) = (back.next(), back.next());
    let (a1, a2) = (ahead.next(), ahead.next());
    // Part of a longer number: a time, a date, a decimal or a grouped amount.
    if b1.is_some_and(joins) && b2.is_some_and(is_digit) || a1.is_some_and(joins) && a2.is_some_and(is_digit) {
        return false;
    }
    // Part of an ID such as "A/C XXXX1234", a phone number, a USSD string or a percentage.
    if b1.is_some_and(|c| c.is_ascii_alphabetic() || "+*".contains(c)) || a1.is_some_and(|c| c.is_ascii_alphabetic() || "%#*".contains(c)) {
        return false;
    }
    let before = last(left, 16).to_lowercase();
    if CURRENCY_BEFORE.has(&before) || LABEL_BEFORE.has(&before) {
        return false;
    }
    let token = &text[at.clone()];
    if token.len() == 4 && token.starts_with("20") && MONTH_BEFORE.has(&before) {
        return false;
    }
    !CURRENCY_AFTER.has(&start(right, 8).to_lowercase())
}

/// True when [body] holds [code], spaced or not: "482 913", "৪৮২৯১৩", "482-913". A longer number that only contains it
/// doesn't count: a phone number, an amount or a date.
pub fn holds_code(body: &str, code: &str) -> bool {
    if code.is_empty() || !code.chars().all(|c| c.is_ascii_digit()) {
        return false;
    }
    let text: Vec<char> = normalize_digits(body).chars().collect();
    let digit = |at: Option<usize>| at.and_then(|at| text.get(at)).is_some_and(char::is_ascii_digit);
    let joins = |at: Option<usize>| at.and_then(|at| text.get(at)).is_some_and(|c| ".,-".contains(*c));
    (0..text.len()).any(|from| {
        let mut at = from;
        for (i, wanted) in code.chars().enumerate() {
            if i > 0 {
                at += text[at..].iter().take(3).take_while(|c| c.is_whitespace() || **c == '-').count();
            }
            if text.get(at) != Some(&wanted) {
                return false;
            }
            at += 1;
        }
        let before = |back: usize| from.checked_sub(back);
        !(digit(before(1)) || joins(before(1)) && digit(before(2)) || digit(Some(at)) || joins(Some(at)) && digit(Some(at + 1)))
    })
}
