//! Sorts one SMS into a smart inbox category, on the device and deterministically (spec §10).
//!
//! Order: Codes, Money, Deliveries, Bills, Promos, Updates for businesses; Unknown or People for numbers. A business
//! text is a promo only when it reads like one. The caller applies block rules and a saved "Move to …".

use super::money::{self, Direction};
use super::{codes, senders};
use crate::text::{Search, any_case, normalize_digits, patterns, sentences_of};

/// The number an answer carries: Kotlin's `SmartCategory` in its order.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Category {
    People,
    Codes,
    Money,
    Deliveries,
    Bills,
    Updates,
    Promos,
    Unknown,
}

pub struct Smart {
    pub category: Category,
    pub code: Option<String>,
    pub amount: Option<i64>,
    pub direction: Option<Direction>,
}

patterns! {
    PROMO_WORDS = any_case(concat!(
        r"(?<![a-z])(?:offer|discount|cashback|bonus|(?<!toll[ -]|feel )free|win|winner|gift|deal|sale|limited",
        r"|unsubscribe|dial|pack|buy|reward|campaign|prize|exclusive)(?![a-z])",
        r"|[0-9]\s*(?:mb|gb|%)|\*[0-9]+[*#0-9]*#|অফার|ডিসকাউন্ট|ক্যাশব্যাক|বোনাস|ফ্রি|জিতুন|উপহার|প্যাক|ডায়াল|ক্যাম্পেইন|পুরস্কার|ছাড়(?!া|বে)",
    ));
    /// Wording only an offer uses: it makes a text a promo even when it also mentions a delivery or a bill. Not a
    /// toll-free number, and not a bus that leaves ("ছাড়বে").
    OFFER_WORDS = any_case(concat!(
        r"(?<![a-z])(?:offer|discount|cashback|bonus",
        r"|(?<!toll[ -]|feel )free|win|winner|won|prize|voucher|sale|campaign|promo)(?![a-z])",
        r"|অফার|ডিসকাউন্ট|ক্যাশব্যাক|বোনাস|ফ্রি|জিতুন|ক্যাম্পেইন|পুরস্কার|ছাড়(?!া|বে)",
    ));
    DELIVERY_WORDS = any_case(concat!(
        r"(?<![a-z])(?:parcel|shipment|consignment|courier|out for delivery|delivery (?:man|agent|hero|rider)",
        r"|(?:your|the) (?:order|rider|package)|(?:been|be|is) delivered)(?![a-z])",
        r"|পার্সেল|কুরিয়ার|ডেলিভারি|আপনার অর্ডার",
    ));
    BILL_WORDS = any_case(concat!(
        r"(?<![a-z])(?:bill|due date|last date|overdue|payable|prepaid token|meter)(?![a-z])",
        r"|(?<![a-z])(?:your|new|main|current)(?: [a-z]+)? balance",
        r"|(?<![a-z])(?:recharge|top[- ]?up).{0,40}(?:success|complet)",
        r"|(?<![a-z])your .{0,40}expire",
        r"|বিল|রিচার্জ.{0,40}সফল|মেয়াদ.{0,20}শেষ",
    ));
    /// Codes that are used up the minute they come.
    ONE_TIME = any_case(r"(?<![a-z])(?:otp|one[- ]?time|verification|verify)(?![a-z])|ওটিপি|ভেরিফিকেশন|যাচাই");
    /// A card's new PIN or a statement's password is needed again.
    LASTING = any_case(r"(?<![a-z])(?<!one[- ]?time[- ]|verification )(?:pin|password)\s*(?:is(?![a-z])|:)");
    /// Shop wording [OFFER_WORDS] leaves out: those also decide how a text is filed.
    CUT_PRICE = any_case(r"%\s*off(?![a-z])|(?<![a-z])buy (?:1|one) get(?![a-z])");
    /// A ticket, a booking or a bill is needed until its day, even when it names a discount.
    BOOKED = any_case(concat!(
        r"(?<![a-z])(?:pnr|journey|(?:ticket|booking|order|appointment).{0,60}confirmed",
        r"|(?:total|min(?:imum)?|payment) due|(?:due|last) date)(?![a-z])|কনফার্ম|নিশ্চিত (?:করা )?হ|যাত্রার|শেষ তারিখ",
    ));
}

pub fn is_offer(text: &str) -> bool {
    OFFER_WORDS.has(text)
}

/// True when Clean up may offer to delete a promo ([promo]) or a code: only what is surely an offer or a used-up code.
/// "Dial 16374" files a ticket under Promos too, and a booking's code is needed until the day.
pub fn is_clutter(promo: bool, sender: &str, body: &str) -> bool {
    let text = normalize_digits(body);
    if promo {
        return (is_offer(&text) || CUT_PRICE.has(&text)) && !BOOKED.has(&text);
    }
    // The number must stand beside the word for it: "Never share your OTP. For help call us at 16221" holds no code.
    !is_offer(&text)
        && !LASTING.has(&text)
        && sentences_of(&text).iter().any(|s| {
            ONE_TIME.has(s) && codes::extract(sender, s).is_some() || senders::is_otp_service(sender) && codes::extract("", s).is_some()
        })
}

/// [body] is the full text in English, Bangla or both; [known] says that [sender] is a contact, and [answered] that
/// the user has ever sent them a message.
pub fn classify(sender: &str, body: &str, known: bool, answered: bool) -> Smart {
    let text = normalize_digits(body);
    let plain = |category| Smart { category, code: None, amount: None, direction: None };
    if let Some(code) = codes::extract(sender, &text) {
        return Smart { code: Some(code), ..plain(Category::Codes) };
    }
    let promo = PROMO_WORDS.has(&text);
    if senders::is_money(sender) && !(promo && !money::is_transaction(&text)) {
        let money = money::parse(&text);
        return Smart { amount: money.amount, direction: money.direction, ..plain(Category::Money) };
    }
    let business = senders::is_alphanumeric(sender) || senders::is_short_code(sender) && !known;
    let stranger = !business && !known && !answered;
    let offer = is_offer(&text);
    let delivery = !offer && (DELIVERY_WORDS.has(&text) || senders::is_courier(sender));
    plain(if delivery && (business || stranger) {
        Category::Deliveries
    } else if stranger {
        Category::Unknown
    } else if !business {
        Category::People
    } else if !offer && BILL_WORDS.has(&text) {
        Category::Bills
    } else if promo || offer {
        Category::Promos
    } else {
        Category::Updates
    })
}
