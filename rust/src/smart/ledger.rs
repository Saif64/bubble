//! Reads a sender's balances in order (v2.7). A bank's card text may say "BDT 382.00 at FOODPANDA … balance BDT 67.20"
//! without a word for which way the money went; the balance before it does: 449.20 − 382 = 67.20 is spending. Works on
//! poisha, so a match is exact.

use super::money::Direction;

pub struct Entry {
    pub amount: Option<i64>,
    pub direction: Option<Direction>,
    pub fee: Option<i64>,
    pub balance: Option<i64>,
    pub account: Option<String>,
}

/// A balance that doesn't follow from the one before: [missing] is what left with no text (negative: what came in).
#[derive(Debug, PartialEq)]
pub struct Gap {
    pub index: usize,
    pub from: i64,
    pub to: i64,
    pub missing: i64,
}

pub struct Reading {
    pub directions: Vec<Option<Direction>>,
    pub gaps: Vec<Gap>,
    /// Whether each text's balance followed from the one before.
    pub verified: Vec<bool>,
}

/// Fees and VAT a text doesn't name stay this small: a gap below it isn't worth a warning.
const UNNAMED_FEE_PERCENT: i64 = 3;
const UNNAMED_FEE_FLOOR: i64 = 5_000;

/// Out when [after] is [before] less the amount (and its fee), In when it is more; `None` when neither adds up.
pub fn direction(before: i64, amount: i64, fee: Option<i64>, after: i64) -> Option<Direction> {
    if amount <= 0 {
        return None;
    }
    let change = after.wrapping_sub(before);
    let fee = fee.unwrap_or(0);
    if change == -amount || change == -amount - fee {
        Some(Direction::Out)
    } else if change == amount || change == amount - fee {
        Some(Direction::In)
    } else {
        None
    }
}

/// [entries] oldest first. A text for another account starts its own run of balances.
pub fn read(entries: &[Entry]) -> Reading {
    let mut directions: Vec<_> = entries.iter().map(|e| e.direction).collect();
    let mut gaps = Vec::new();
    let mut verified = vec![false; entries.len()];
    let mut running: Option<i64> = None;
    let mut account: Option<&str> = None;
    for (i, e) in entries.iter().enumerate() {
        if let Some(named) = e.account.as_deref() {
            if account.is_some_and(|a| a != named) {
                running = None;
            }
            account = Some(named);
        }
        let before = running;
        let amount = e.amount.filter(|a| *a > 0);
        if let (None, Some(before), Some(amount), Some(balance)) = (directions[i], before, amount, e.balance) {
            directions[i] = direction(before, amount, e.fee, balance);
        }
        let fee = e.fee.unwrap_or(0);
        // Hostile amounts may add up past what a number holds; they wrap round, as they did in Kotlin.
        let expected = before.and_then(|before| match (amount, directions[i]) {
            (None, _) => Some(before),
            (Some(a), Some(Direction::Out)) => Some(before.wrapping_sub(a).wrapping_sub(fee)),
            (Some(a), Some(Direction::In)) => Some(before.wrapping_add(a).wrapping_sub(fee)),
            (Some(_), None) => None,
        });
        if let (Some(before), Some(expected), Some(amount), Some(balance)) = (before, expected, amount, e.balance) {
            let missing = expected.wrapping_sub(balance);
            if missing == 0 || is_unnamed_fee(missing, amount, directions[i]) {
                verified[i] = true;
            } else {
                gaps.push(Gap { index: i, from: before, to: balance, missing });
            }
        }
        running = e.balance.or(expected);
    }
    Reading { directions, gaps, verified }
}

fn is_unnamed_fee(missing: i64, amount: i64, direction: Option<Direction>) -> bool {
    let most = (amount.wrapping_mul(UNNAMED_FEE_PERCENT) / 100).max(UNNAMED_FEE_FLOOR);
    direction == Some(Direction::Out) && missing > 0 && missing <= most
}
