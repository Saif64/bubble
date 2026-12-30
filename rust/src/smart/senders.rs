//! Known sender IDs (spec §10). Senders are compared as lowercase letters and digits only, so "BRAC BANK", "BracBank"
//! and "brac-bank" are the same sender.

use crate::text::{is_digit, is_letter};

/// Mobile financial services and their short codes.
const MFS: &[&str] =
    &["bkash", "nagad", "rocket", "upay", "mcash", "okwallet", "surecash", "tap", "cellfin", "nexuspay", "16247", "16167", "16216"];

/// Bank IDs that don't contain the word "bank" (those are matched by name).
const BANKS: &[&str] = &["dbbl", "ebl", "mtb", "ucb", "ucbl", "scb", "hsbc", "nrbc", "sibl", "tbl", "citytouch", "standardchartered"];

/// Services that send one-time codes but no money alerts.
const OTP_SERVICES: &[&str] = &[
    "google",
    "facebook",
    "fb",
    "whatsapp",
    "telegram",
    "microsoft",
    "apple",
    "amazon",
    "instagram",
    "x",
    "uber",
    "pathao",
    "daraz",
    "foodpanda",
    "shohoz",
    "chaldal",
    "rokomari",
    "obhai",
    "imo",
    "viber",
    "paypal",
];

const COURIERS: &[&str] =
    &["steadfast", "redx", "paperfly", "ecourier", "sundarban", "saparibahan", "pathaocourier", "carrybee", "deliverytiger"];

/// What stands in for the sender of a picture message that came without one.
const NAMELESS: &[&str] = &["unknown", "unknownsender"];

pub fn key(sender: &str) -> String {
    sender.to_lowercase().chars().filter(|c| c.is_ascii_lowercase() || c.is_ascii_digit()).collect()
}

pub fn is_courier(sender: &str) -> bool {
    COURIERS.contains(&key(sender).as_str())
}

pub fn is_money(sender: &str) -> bool {
    let key = key(sender);
    MFS.contains(&key.as_str()) || BANKS.contains(&key.as_str()) || key.contains("bank")
}

pub fn is_otp_service(sender: &str) -> bool {
    OTP_SERVICES.contains(&key(sender).as_str())
}

/// Any sender in the lists above.
pub fn is_known(sender: &str) -> bool {
    is_money(sender) || is_otp_service(sender)
}

/// A sender ID with letters in it; nobody can reply to one.
pub fn is_alphanumeric(sender: &str) -> bool {
    sender.chars().any(is_letter)
}

/// What SMS apps store when a picture message came with no sender: Bubble's "Unknown", others' "ʼUNKNOWN_SENDER!ʼ".
pub fn is_nameless(sender: &str) -> bool {
    NAMELESS.contains(&key(sender).as_str())
}

/// A numeric short code (up to 6 digits), which usually can't be replied to either.
pub fn is_short_code(sender: &str) -> bool {
    let digits = sender.strip_prefix('+').unwrap_or(sender);
    (1..=6).contains(&digits.chars().count()) && digits.chars().all(is_digit)
}

/// A business rather than a person's number.
pub fn is_business(sender: &str) -> bool {
    is_alphanumeric(sender) || is_short_code(sender)
}
