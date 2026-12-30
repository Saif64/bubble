//! Reads bKash, Nagad, Rocket and bank texts, in English or Bangla, on this phone only.

use super::money::{self, Direction};
use crate::text::{Search, any_case, exact, group, is_digit, last, normalize_digits, patterns, start};
use fancy_regex::Regex;

/// What a money SMS says, field by field. A field it doesn't say is `None`.
pub struct Receipt {
    pub amount: Option<i64>,
    pub direction: Option<Direction>,
    pub fee: Option<i64>,
    pub balance: Option<i64>,
    pub trx_id: Option<String>,
    /// The other number or the merchant, as written.
    pub party: Option<String>,
}

pub const NUMBER: &str = r"([0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?)";
pub const TAKA: &str = r"(?:(?:tk|bdt|taka)\.?|৳)?\s*";

patterns! {
    // Only an amount of money: "Cash Out charge 1.49%" is a rate, "free of charge. 16247" a hotline, "Card Fee 2026" a
    // year, and "Ref service charge 3500" the payer's own words.
    FEE = any_case(&format!(
        r"(?:(?<![a-z])(?:fee|charge)(?![a-z])|ফি|চার্জ)[\s:]*(?:is\s*)?(?:(?:(?:tk|bdt|taka)\.?|৳)\s*{NUMBER}|{NUMBER}(?:(?<=\.[0-9]{{2}})(?![0-9])|\s*(?:/-|(?:tk|bdt|taka)(?![a-z])(?!\.?[\s:]*[0-9])|টাকা)))(?![0-9.,]*\s*%)",
    ));
    BALANCE = any_case(&format!(r"(?:(?<![a-z])(?:balance|bal)(?![a-z])|ব্যালেন্স|ব্যালান্স)[\s:.]*(?:is\s*)?{TAKA}{NUMBER}"));
    TRX = any_case(r"(?:(?<![a-z])(?:trx ?id|txn ?id|transaction ?id)|ট্রানজেকশন আইডি)[\s:.#-]*([A-Z0-9]{6,20})");
    OTHER_NUMBER = any_case(r"(?<![a-z])(?:to|from)\s+(?:agent\s+|a/c\s+)?(\+?[0-9][0-9Xx*-]{5,}[0-9])");
    // A merchant is written capitalised ("at SHWAPNO"), which keeps "at 9:12" and "at the branch" out.
    MERCHANT = exact(r"\bat\s+([A-Z][A-Za-z0-9&'-]*(?:\s+[A-Z][A-Za-z0-9&'-]*){0,3})");
}

pub fn parse(body: &str) -> Receipt {
    let text = normalize_digits(body);
    let money = money::parse(&text);
    let amount = |pattern: &Regex| {
        let found = pattern.groups(&text)?;
        let number = (1..found.len()).find_map(|i| group(&found, i))?;
        money::to_minor(number)
    };
    let said = |pattern: &Regex| group(&pattern.groups(&text)?, 1).map(String::from);
    Receipt {
        amount: money.amount,
        direction: money.direction,
        fee: amount(&FEE),
        balance: amount(&BALANCE),
        trx_id: said(&TRX),
        party: said(&OTHER_NUMBER).or_else(|| said(&MERCHANT)),
    }
}

/// A number as the receipt shows it, "017••••512"; a name is left as it is.
pub fn mask_party(party: &str) -> String {
    if party.starts_with(|c| is_digit(c) || c == '+') && party.chars().count() > 7 {
        format!("{}••••{}", start(party, 3), last(party, 3))
    } else {
        party.to_string()
    }
}
