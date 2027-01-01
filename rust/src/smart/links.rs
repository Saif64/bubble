//! What another app opens from a text: web addresses, emails and phone numbers.

use crate::text::{Search, any_case, exact, is_digit, normalize_digits, patterns};
use std::ops::Range;

/// The number an answer carries: Kotlin's `TextLink.Kind` in its order.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Kind {
    Web,
    Email,
    Phone,
}

pub struct Link {
    pub at: Range<usize>,
    pub kind: Kind,
    /// What the other app gets: a web address, an email or a number.
    pub target: String,
}

const TLDS: &str = "com|net|org|info|biz|io|co|app|dev|me|ly|gl|link|shop|store|online|site|xyz|news|tv|bd";

patterns! {
    EMAIL = exact(r"(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}");
    // Beginning before the address keeps the fast scan off the rest of an address already passed over.
    WEB = any_case(&format!(
        r#"(?:^|[^A-Za-z0-9@.-])\K(?:https?://[^\s<>"]+|(?:[a-z0-9-]+\.)+(?:{TLDS})(?![a-z0-9-]|\.[a-z])(?:[/?][^\s<>"]*)?)"#,
    ));
    /// Bangladeshi mobiles and landlines, and full international numbers. Never a USSD string, an amount or an ID.
    PHONE = exact(concat!(
        r"(?<![0-9A-Za-z*#+./-])(?:(?:\+?88)?0[1-9][0-9]{2,3}[- ]?[0-9]{5,6}|\+[1-9][0-9]{9,13})",
        r"(?![0-9A-Za-z*#-]|\.[0-9])",
    ));
    MOBILE = exact(r"(?<![0-9])(?:\+?88)?01[3-9][0-9]{8}(?![0-9])");
}

/// The links in digit-normalised [text], in order and never overlapping.
pub fn links_in(text: &str) -> Vec<Link> {
    let emails = EMAIL.all(text).into_iter().map(|at| Link { target: text[at.clone()].to_string(), at, kind: Kind::Email });
    let sites = WEB.all(text).into_iter().map(|at| {
        // A full stop or bracket after an address belongs to the sentence.
        let address = text[at.clone()].trim_end_matches(['.', ',', ';', ':', '!', '?', ')', ']', '\'', '।']);
        let whole = address.get(..4).is_some_and(|s| s.eq_ignore_ascii_case("http"));
        let target = if whole { address.to_string() } else { format!("https://{address}") };
        Link { at: at.start..at.start + address.len(), kind: Kind::Web, target }
    });
    let phones = PHONE.all(text).into_iter().map(|at| {
        let target = text[at.clone()].chars().filter(|&c| is_digit(c) || c == '+').collect();
        Link { at, kind: Kind::Phone, target }
    });
    let mut kept: Vec<Link> = Vec::new();
    for link in emails.chain(sites).chain(phones) {
        if kept.iter().all(|k| k.at.end <= link.at.start || link.at.end <= k.at.start) {
            kept.push(link);
        }
    }
    kept.sort_by_key(|l| l.at.start);
    kept
}

/// The first mobile number in [body]: whom to call about a delivery.
pub fn mobile_in(body: &str) -> Option<String> {
    let text = normalize_digits(body);
    MOBILE.first(&text).map(|at| text[at].to_string())
}
