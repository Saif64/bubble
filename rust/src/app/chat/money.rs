//! A money sender's texts as receipts, and what they add up to, as `ChatWire.kt` writes them.

use crate::wire::{Args, maybe};

/// One money text as a receipt, already formatted. Empty fields are left out.
#[derive(Clone, Default, Debug)]
pub struct Receipt {
    pub id: i64,
    /// "Cash In"; empty when the text doesn't say.
    pub title: String,
    pub time: String,
    /// Signed; empty when no amount could be read, so the text is shown instead.
    pub amount: String,
    /// None when neither the text nor its balance says which way the money went.
    pub incoming: Option<bool>,
    pub fee: String,
    pub balance: String,
    pub trx: String,
    /// The other side, its middle hidden when it is a number.
    pub party: String,
    pub text: String,
    pub minor: Option<i64>,
    /// The shop or number as people say it: "Foodpanda", "017••••512".
    pub name: String,
    /// What "Where it went" counts it under.
    pub place: String,
    /// The day it is listed under.
    pub day: String,
    pub clock: String,
    /// "••4412" when the text names an account or card.
    pub account: String,
    /// "Pay by 5 Jan" for a bill still to pay.
    pub due: String,
    /// The day and the time in full, for a receipt to share.
    pub stamp: String,
}

/// A balance that didn't follow from the one before: a text may be missing.
#[derive(Clone, Default, Debug)]
pub struct Gap {
    pub id: i64,
    pub day: String,
    pub from: i64,
    pub to: i64,
    /// What left with no text; negative when it came in with none.
    pub missing: i64,
}

/// Where the money went this month: one shop, or one kind of payment.
#[derive(Clone, Default, Debug)]
pub struct Place {
    pub name: String,
    pub count: i64,
    pub total: i64,
    /// By the same day last month.
    pub before: Option<i64>,
}

/// A stretch of the trail: where it starts, and the days at its ends.
#[derive(Clone, Default, Debug)]
pub struct Stretch {
    pub from: usize,
    pub first: String,
    pub last: String,
}

#[derive(Clone, Default, Debug)]
pub struct Summary {
    pub balance: Option<i64>,
    /// Each text and the balance it said, oldest first.
    pub trail: Vec<(i64, i64)>,
    /// How many balances followed exactly from the one before.
    pub checked: i64,
    pub gaps: Vec<Gap>,
    pub low_line: i64,
    pub low_alert: bool,
    pub month_out: i64,
    pub month_in: i64,
    pub month_fees: i64,
    pub last_month_out: Option<i64>,
    pub places: Vec<Place>,
    /// The last 7, 30 and 90 days of [trail].
    pub stretches: Vec<Stretch>,
}

impl Summary {
    pub fn low(&self) -> bool {
        self.balance.is_some_and(|b| b < self.low_line)
    }
}

#[derive(Clone, Default, Debug)]
pub struct Money {
    /// Newest first.
    pub receipts: Vec<Receipt>,
    pub summary: Option<Summary>,
}

impl Money {
    pub fn read(a: &mut Args) -> Option<Money> {
        let receipts = a.list(|a| {
            Some(Receipt {
                id: a.long()?,
                title: a.text()?,
                time: a.text()?,
                amount: a.text()?,
                incoming: a.flag(),
                fee: a.text()?,
                balance: a.text()?,
                trx: a.text()?,
                party: a.text()?,
                text: a.text()?,
                minor: a.long(),
                name: a.text()?,
                place: a.text()?,
                day: a.text()?,
                clock: a.text()?,
                account: a.text()?,
                due: a.text()?,
                stamp: a.text()?,
            })
        })?;
        Some(Money { receipts, summary: maybe(a, summary)? })
    }
}

fn summary(a: &mut Args) -> Option<Summary> {
    Some(Summary {
        balance: a.long(),
        trail: a.list(|a| Some((a.long()?, a.long()?)))?,
        checked: a.long()?,
        gaps: a.list(|a| Some(Gap { id: a.long()?, day: a.text()?, from: a.long()?, to: a.long()?, missing: a.long()? }))?,
        low_line: a.long()?,
        low_alert: a.flag()?,
        month_out: a.long()?,
        month_in: a.long()?,
        month_fees: a.long()?,
        last_month_out: a.long(),
        places: a.list(|a| Some(Place { name: a.text()?, count: a.long()?, total: a.long()?, before: a.long() }))?,
        stretches: a.list(|a| Some(Stretch { from: usize::try_from(a.long()?).ok()?, first: a.text()?, last: a.text()? }))?,
    })
}
