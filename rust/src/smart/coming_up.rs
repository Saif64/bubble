//! Reads the day a business's text is about, on the phone: a bill to pay, a pack or card that ends, a journey. Like
//! [notices] it takes only what the text states. Offers, codes and bills already paid aren't coming up.

use super::{classifier, codes, money, notices, senders};
use crate::text::{Search, any_case, normalize_digits, patterns};
use fancy_regex::Regex;

/// The number an answer carries: Kotlin's `UpcomingKind` in its order.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Kind {
    Due,
    Ends,
    Trip,
}

pub struct Upcoming {
    pub kind: Kind,
    pub day: i64,
    /// What there is to pay, when the text says.
    pub amount: Option<i64>,
}

patterns! {
    // যাত্রা on its own: যাত্রাবাড়ী is a place.
    TRIP = any_case(r"(?<![a-z])(?:journey|travel date|departure|departs)(?![a-z])|(?<![\u0980-\u09FF])যাত্রার?(?![\u0980-\u09FF])");
    ENDS = any_case(r"(?<![a-z])(?:expir(?:e|es|y|ing)|valid(?:ity)?)(?![a-z])|মেয়াদ");
    /// "Valid till" is an offer's wording too; only the user's own pack or card is coming up.
    YOURS = any_case(r"(?<![a-z])your(?![a-z])|আপনার");
}

/// A day more than [ahead] days off isn't coming up yet.
pub fn read(sender: &str, body: &str, today: i64, ahead: i64) -> Option<Upcoming> {
    // A person's "pay by Friday" is a chat, and a stranger's is often a scam.
    if !senders::is_business(sender) {
        return None;
    }
    let text = normalize_digits(body);
    // In this order: a ticket may also say what is due, and a bill how long it is valid.
    let cues: [(Kind, &[&Regex]); 3] = [(Kind::Trip, &[&TRIP]), (Kind::Due, &[&notices::DUE_DATE, &notices::DUE]), (Kind::Ends, &[&ENDS])];
    let (kind, words) = cues.into_iter().find(|(_, words)| words.iter().any(|w| w.has(&text)))?;
    let day = notices::date_by(words, &text, today, kind == Kind::Due)?;
    if !(today..=today + ahead).contains(&day)
        || classifier::is_offer(&text)
        || codes::extract(sender, &text).is_some()
        || kind == Kind::Ends && !YOURS.has(&text)
    {
        return None;
    }
    if kind != Kind::Due {
        return Some(Upcoming { kind, day, amount: None });
    }
    let money = money::parse(&text);
    money.direction.is_none().then_some(Upcoming { kind, day, amount: money.amount })
}
