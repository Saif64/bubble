//! Reads the last balance of each bank account and wallet from its texts, on this phone only. A text that states no
//! balance is skipped, so an account shows only once a text has told its balance. Only the last four digits of an
//! account number are ever kept.

use super::receipts::{NUMBER, TAKA};
use super::{money, senders};
use crate::text::{Search, any_case, group, is_digit, last, normalize_digits, patterns};
use std::collections::HashSet;

pub struct BalanceText {
    pub address: String,
    pub body: String,
    pub date: i64,
    pub thread: i64,
}

pub struct Balance {
    pub sender: String,
    pub account: Option<String>,
    pub amount: i64,
    pub date: i64,
    pub thread: i64,
}

patterns! {
    // "Balance Tk 1,234.56", "Avl Bal BDT 12,000.00", "Current balance is Tk 500", "ব্যালেন্স ৳৫০০".
    // "Minimum balance of Tk 500" and "balance transfer" don't match: only a colon, a dot or "is" may come between.
    BALANCE = any_case(&format!(
        r"(?:(?<![a-z])(?:balance|bal)(?![a-z])|ব্যালেন্স|ব্যালান্স)[\s:.]*(?:is\s*)?(?:now\s*)?{TAKA}{NUMBER}",
    ));
    // "A/C 1234***7890", "A/C No: XXXX1234", "Account ending 1234", "Card ending with 1234".
    ACCOUNT = any_case(
        r"(?<![a-z])(?:a/c|acc|acct|account|card)(?![a-z])(?:\s*(?:no|number|ending(?:\s+(?:with|in))?)\.?)?[\s:#.-]*([0-9Xx*•.]*[0-9]{2,})",
    );
}

/// One line per account, newest balance first; texts from senders that aren't banks or wallets are left out.
pub fn read(mut texts: Vec<BalanceText>) -> Vec<Balance> {
    let mut seen = HashSet::new();
    texts.sort_by_key(|t| std::cmp::Reverse(t.date));
    texts
        .into_iter()
        .filter(|t| senders::is_money(&t.address))
        .filter_map(|t| {
            let text = normalize_digits(&t.body);
            let amount = money::to_minor(group(&BALANCE.groups(&text)?, 1)?)?;
            Some(Balance { sender: name_of(t.address), account: account_of(&text), amount, date: t.date, thread: t.thread })
        })
        .filter(|b| seen.insert((senders::key(&b.sender), b.account.clone())))
        .collect()
}

/// The last digits of the account a text names, at most four.
pub fn account_of(text: &str) -> Option<String> {
    let found = ACCOUNT.groups(text)?;
    let number = group(&found, 1)?;
    let digits = &number[number.trim_end_matches(is_digit).len()..];
    (!digits.is_empty()).then(|| last(digits, 4).to_string())
}

/// The wallets' short codes by the names people know them by; any other sender as it writes itself.
fn name_of(sender: String) -> String {
    match senders::key(&sender).as_str() {
        "16247" => "bKash".into(),
        "16167" => "Nagad".into(),
        "16216" => "Rocket".into(),
        _ => sender,
    }
}
