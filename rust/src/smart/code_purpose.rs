//! Reads what a code is for from its own text: "OTP for payment of Tk 1,250 to Foodpanda is 482913". An amount counts
//! only next to words that tie it to the code, so a fee, a limit, a balance or a payment already made says nothing.

use super::receipts::mask_party;
use super::{classifier, codes, money};
use crate::text::{Search, any_case, exact, group, is_digit, is_letter, last, normalize_digits, only, patterns, start};

/// What a one-time code lets through: an amount, and who gets it when the text names them.
#[derive(Debug, PartialEq)]
pub struct Purpose {
    pub amount: i64,
    /// A shop, or a number already masked.
    pub party: Option<String>,
}

/// How far around an amount the words about it may be. Keeps the patterns below off the rest of a long text.
const WINDOW: usize = 80;

const ACTION: &str = "payment|purchase|transaction|transfer|txn|send money|cash[ -]?out|withdrawal|recharge|top[- ]?up|add money";

/// Words that may stand between an action and its amount: "payment of", "Visa card transaction amount is".
const FILLER: &str = concat!(
    "of|for|is|worth|amount|the|your|an?|online|e-?commerce|mobile|merchant|bill|fund|bank|qr|pos|atm|card|credit|debit|",
    "prepaid|visa|mastercard|amex|bkash|nagad|rocket|upay|npsb|beftn|rtgs",
);
const ACTION_BN: &str = "পেমেন্ট|সেন্ড মানি|ক্যাশ আউট|লেনদেন|ট্রানজেকশন|ট্রান্সফার|রিচার্জ|কেনাকাটা|অ্যাড মানি|উত্তোলন|পাঠাতে";

/// A name is words that start with a capital, up to the first of these.
const NOT_A_NAME: &str = concat!(
    "do|don|never|not|your|you|is|if|valid|otp|code|pin|this|the|please|pls|dont|from|on|using|via|with|ref|card|expires?|",
    "use|will|by|for|it|time|date|tk|bdt|taka|atm|complete|confirm|proceed|verify|continue|call|a/c|x{2,}[0-9]*",
);

/// A number of at least eight digits that isn't a date, or a name.
fn party() -> String {
    let name = format!(r"(?!(?i:{NOT_A_NAME})(?![A-Za-z0-9]))[a-z]?[A-Z][A-Za-z0-9&'’.-]*");
    format!(r"((?![0-9]{{1,4}}-[0-9]{{1,2}}-)\+?[0-9][0-9Xx*-]{{7,18}}(?![0-9])|{name}(?: (?:& )?{name}){{0,5}})")
}

fn party_bn() -> String {
    format!(r"{}[ -]?(?:নম্বরে|নাম্বারে|এ|তে|কে)\s*", party())
}

patterns! {
    BEFORE = exact(&format!(
        r"(?<![A-Za-z])(?i:for|to (?:pay|send|transfer|withdraw)|{ACTION})(?![A-Za-z])(?:\s+(?i:{FILLER}|{ACTION})(?![A-Za-z])){{0,6}}(?:\s+(?i:to|at)\s+{})?(?:\s+(?i:of|for|worth))?[\s:,-]*$",
        party(),
    ));
    BEFORE_BN = exact(&format!(r"(?:{ACTION_BN})(?:ের|এর|র)?(?:\s*(?:জন্য|বাবদ|পরিমাণ))?[\s:,-]*$"));
    AFTER = any_case(&format!(r"^(?:\s+(?:{FILLER})(?![a-z])){{0,3}}\s+(?:{ACTION})(?![a-z])"));
    AFTER_BN = exact(&format!(
        r"^(?:র|এর)?\s*(?:{})?(?:(?:আপনার|অনলাইন|মোবাইল|কার্ড|বিল)\s+){{0,2}}(?:{ACTION_BN}|জন্য)",
        party_bn(),
    ));
    PARTY_AFTER = exact(&format!(
        r"^(?:\s+(?i:{FILLER}|{ACTION})(?![A-Za-z])){{0,4}}(?:\s+(?i:from|with|using|by|on|via)(?:\s+\S+){{1,5}}?)?\s+(?i:to|at)\s+(?i:(?:merchant|agent|a/c|account|number|no)[.:]?\s+){{0,2}}{}",
        party(),
    ));
    PARTY_BEFORE_BN = exact(&format!("{}$", party_bn()));
    /// What follows an amount that isn't the payment itself.
    NOT_THE_AMOUNT = any_case(r"^\s*(?:(?:off|fees?|charges?|vat|balance)(?![a-z])|ফি|চার্জ|ভ্যাট|ব্যালেন্স)");
    /// A code for a parcel or a refund lets no payment through. A text with a TrxID is about one already made.
    OTHER_USE = any_case(concat!(
        r"(?<![a-z])(?:refund(?:ed)?|reversal|reversed|returned|parcel|deliver(?:y|ed)?|rider|courier|tr?xn? ?id)(?![a-z])",
        r"|রিফান্ড|ফেরত|পার্সেল|ডেলিভারি|রাইডার|কুরিয়ার",
    ));
    TOLL_FREE = any_case(r"toll[ -]?free|টোল[ -]?ফ্রি");
    /// "Do not share" is in nearly every code text and says nothing against the payment.
    SHARING = any_case(concat!(
        r"(?:do not|don['’]?t|never) (?:ever )?(?:share|disclose|give|tell)",
        r"|(?:শেয়ার করবেন|বলবেন|দেবেন|দিবেন|জানাবেন) না",
    ));
    /// Where one statement ends. "Tk. 500" and "Md. Karim" go on, and "if" starts one of its own.
    STATEMENT_END = any_case(r"(?<!\b(?:tk|bdt|no|md|mst|mrs?|dr))\.(?=\s|$)|[!?।;\n]|,?\s+(?=(?:if(?![a-z])|যদি))");
    /// Conditions, limits, ranges, and payments that failed or are already made.
    UNSURE = any_case(concat!(
        r"(?<![a-z])(?:if|unless|not|never|can['’]?t|cannot|don['’]?t|without|failed|unsuccessful|declined|rejected|",
        r"cancel(?:l?ed)?|expired|successful(?:ly)?|completed|received|credited|debited|paid|due|last|previous|",
        r"limit|to (?:tk|bdt)|(?:or|and) (?:more|above)|will be(?! valid))(?![a-z])|(?<![\u0980-\u09FF])না(?![\u0980-\u09FF])",
        r"|যদি|হয়নি|হয় নি|ব্যর্থ|বাতিল|সফল|সম্পন্ন(?! করতে)|পেয়েছেন|লিমিট|সীমা|সর্বোচ্চ|সর্বনিম্ন",
    ));
}

/// `None` when the text has no code, or doesn't clearly say what it is for.
pub fn read(sender: &str, body: &str) -> Option<Purpose> {
    let text = normalize_digits(body);
    codes::extract(sender, &text)?;
    if OTHER_USE.has(&text) || classifier::is_offer(&TOLL_FREE.without(&text)) {
        return None;
    }
    let said = SHARING.without(&text);
    let found: Vec<Purpose> = STATEMENT_END.pieces(&said).into_iter().flat_map(linked).collect();
    // Two different amounts: no telling which one the code is for.
    let amount = only(found.iter().map(|p| p.amount))?;
    Some(Purpose { amount, party: only(found.into_iter().filter_map(|p| p.party)) })
}

/// The amounts one statement ties to the code.
fn linked(statement: &str) -> Vec<Purpose> {
    let mut found = Vec::new();
    if UNSURE.has(statement) {
        return found;
    }
    let mut from = 0;
    while let Some((at, minor)) = money::main_amount(&statement[from..]) {
        let end = from + at.end;
        let left = last(&statement[..from + at.start], WINDOW);
        let right = &statement[end..];
        let right = start(right.strip_prefix("/-").unwrap_or(right), WINDOW);
        let cue = BEFORE.groups(left);
        let tied = cue.is_some() || BEFORE_BN.has(left) || AFTER.has(right) || AFTER_BN.has(right);
        if tied && minor > 0 && !NOT_THE_AMOUNT.has(right) {
            let named = [cue, PARTY_AFTER.groups(right), PARTY_BEFORE_BN.groups(left), AFTER_BN.groups(right)];
            let party = named.iter().flatten().find_map(|m| group(m, 1).filter(|p| !p.is_empty()));
            found.push(Purpose { amount: minor, party: party.map(shown) });
        }
        // "01712345678 Tk 500" first reads as an amount of its own, so go on from the end of its digits.
        from = statement[..end].rfind(is_digit).map_or(end, |digit| digit + 1);
    }
    found
}

/// A number masked, a shouted name in plain capitals: "DARAZ" is "Daraz", and "BRAC" stays.
fn shown(party: &str) -> String {
    if !party.starts_with(is_letter) {
        return mask_party(party.trim_end_matches(['-', '*']));
    }
    let words = party.trim_end_matches(['.', '-', '\'', '’', '&']).split(' ').map(|word| {
        if word.chars().count() > 4 && !word.chars().any(char::is_lowercase) {
            let first = start(word, 1);
            format!("{first}{}", word[first.len()..].to_lowercase())
        } else {
            word.to_string()
        }
    });
    words.collect::<Vec<_>>().join(" ")
}
