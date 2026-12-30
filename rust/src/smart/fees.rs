//! Reads the fees a bank's or wallet's text says it took (v2.8): the text is about the fee itself ("BDT 575.00 debited
//! for Annual Card Fee"), or a payment names its fee ("Fee Tk 5.00"). Never both, so no fee counts twice. A fee still
//! to come, waived or given back isn't one.
//! shortcut: VAT given as an amount of its own isn't added, add it if the totals should match a bank statement.

use super::{money, receipts};
use crate::text::{Search, any_case, normalize_digits, patterns, sentences_of, whole};

/// The number an answer carries: Kotlin's `FeeKind` in its order, which is also the order of [LABEL]'s groups.
pub const TRANSFER: i64 = 4;
const KINDS: std::ops::RangeInclusive<usize> = 0..=4;

/// A fee's kind and what was taken, in poisha.
pub type Fee = (i64, i64);

const FEE: &str = "(?:fees?|charges?|ফি|চার্জ)";
const TERM: &str = "(?:annual|yearly|renewal|replacement|issuance|reissue|maintenance|service|activation|late|payment|বার্ষিক|নবায়ন)";
const PERIOD: &str = "(?:half[- ]?yearly|yearly|annual|monthly|বার্ষিক|মাসিক)";
const ACCOUNT: &str = "(?:account|a/c|অ্যাকাউন্ট|একাউন্ট|হিসাব)";
const MONTH: &str = "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*";

/// A BRTA smart card or a student ID card is someone else's to charge for.
const NOT_ANOTHERS: &str = "(?<!(?:smart|nid|[^a-z]id|student|membership|licen[cs]e|passport|school|college) )";
const TAKEN: &str = "(?:debited|deducted|charged|reali[sz]ed|recovered|collected)";
const VAT: &str = r"(?:[0-9.]+%\s*)?vat";

/// What the fee is for: one group for each kind, in order.
fn label() -> String {
    let card = format!(
        r"((?:{TERM}\s+)?(?:(?:credit|debit|prepaid|visa)\s+){{0,2}}{NOT_ANOTHERS}(?:card|কার্ড|কার্ডের)\s+(?:{TERM}\s+){{0,3}}{FEE}|(?<!card ){NOT_ANOTHERS}(?:annual|yearly|renewal|late\s+payment|বার্ষিক)\s+(?:fees?|ফি))",
    );
    let sms = format!(
        r"((?:sms|এস\s?এম\s?এস)\s+(?:(?:banking|alerts?|notification|service|ব্যাংকিং|এলার্ট|অ্যালার্ট|সার্ভিস)\s+){{0,3}}{FEE}|{FEE}\s+(?:for|of)\s+sms)",
    );
    let excise = r"(excise(?:\s+duty)?|(?:আবগারি|এক্সাইজ)(?:\s+(?:শুল্ক|ডিউটি))?)";
    let account = format!(
        r"((?:{ACCOUNT}\s+)?(?:{PERIOD}\s+)?(?<!(?:flat|apartment|building|society) )(?:maintenance|service|ledger|cheque\s?book|statement|রক্ষণাবেক্ষণ|মেইনটেন্যান্স|সার্ভিস|চেক\s?বই)\s+{FEE}|{ACCOUNT}\s+(?:{PERIOD}\s+)?{FEE})",
    );
    let transfer = format!(
        r"((?:transfer|beftn|npsb|rtgs|eft|atm|withdrawal|cash[- ]?out|send\s?money|ট্রান্সফার|ক্যাশ\s?আউট|সেন্ড\s?মানি|উত্তোলন)\s+(?:(?:transfer|withdrawal|transaction|service)\s+){{0,2}}{FEE})",
    );
    format!(r"(?<![a-z\u0980-\u09FF])(?:{card}|{sms}|{excise}|{account}|{transfer})(?![a-z\u0980-\u09FF])")
}

patterns! {
    LABEL = any_case(&label());
    WAS_TAKEN = any_case(&format!(
        r"(?<![a-z]){TAKEN}(?![a-z])|(?:কাটা|কেটে নেওয়া|কেটে নেয়া|কর্তন|ডেবিট|আদায়|চার্জ)(?:\s+করা)?\s+হয়েছে",
    ));
    /// A sentence about what may come, or what holds for everyone.
    NOT_YET = any_case(concat!(
        r"(?<![a-z])(?:will|shall|would|if|unless|not|effective|applicable|payable|every|each|(?:may|might|can|could|to) be",
        r"|per (?:year|annum|month|transaction))(?![a-z])",
        r"|(?<![\u0980-\u09FF])(?:হবে|যদি|হলে|কার্যকর|প্রযোজ্য|প্রতি)(?![\u0980-\u09FF])",
    ));
    GIVEN_BACK = any_case(r"(?<![a-z])(?:refund(?:ed)?|reversed|reversal|waived?|waiver|exempted)(?![a-z])|ফেরত|রিফান্ড|মওকুফ");
    /// A school's or an embassy's fee is a payment, not something the bank kept.
    ANOTHERS_FEE = any_case(concat!(
        r"(?<![a-z])(?:tuition|admission|school|college|university|education|exam|registration|course|semester",
        r"|passport|toll|doctor|membership)\s+(?:[a-z]+\s+)?fees?(?![a-z])",
        r"|(?:টিউশন|ভর্তি|স্কুল|কলেজ|পরীক্ষার|রেজিস্ট্রেশন|সেমিস্টার)\s+ফি",
    ));
    /// What may stand between a fee's name and its amount: "SMS charge for Jan-Jun 2026 has been deducted BDT 115".
    LEADS_TO = any_case(&format!(
        r"^[\s:=(.-]{{0,4}}(?:(?:of|is|amount|amounting to|has been|was|{TAKEN}|বাবদ|হিসেবে|হিসাবে|for|the|year|period|month|quarter|{MONTH}|20[0-9]{{2}}|(?:with|incl\.?|including|\+)\s*{VAT})[\s:,/)-]{{1,3}}){{0,6}}$",
    ));
    /// Between an amount and a fee's name, these make the amount something else, or more than the fee.
    PARTS_FROM = any_case(&format!(
        r"(?<![a-z])(?:and|plus|with|incl(?:uding|usive)?)(?![a-z])(?!\.?\s*(?:of\s+)?{VAT})|(?<![a-z])(?:credited|deposited|received)(?![a-z])|[&+]|এবং|সহ|জমা",
    ));
}

/// The fees [body] says were taken; none when it isn't sure.
pub fn read(body: &str) -> Vec<Fee> {
    let text = normalize_digits(body);
    if GIVEN_BACK.has(&text) || money::has_failed(&text) {
        return Vec::new();
    }
    let said: Vec<&str> = sentences_of(&text).into_iter().filter(|s| !NOT_YET.has(s)).collect();
    let named: Vec<Fee> = said.iter().filter(|s| WAS_TAKEN.has(s)).flat_map(|s| named(s)).collect();
    if !named.is_empty() || ANOTHERS_FEE.has(&text) {
        return named;
    }
    let payment = receipts::parse(&said.join(" "));
    // Without a payment beside it, a bare "Fee" doesn't say whose it is.
    match (payment.fee, payment.direction, payment.amount) {
        (Some(fee), Some(_), Some(amount)) if (1..amount).contains(&fee) => vec![(TRANSFER, fee)],
        _ => Vec::new(),
    }
}

/// Each fee the sentence names, with the amount right after the name, or else the one before it.
fn named(sentence: &str) -> Vec<Fee> {
    let mut amounts = money::amounts(sentence);
    let mut fees = Vec::new();
    for name in LABEL.all_groups(sentence) {
        let label = whole(&name);
        let after = amounts.iter().position(|(at, _)| at.start >= label.end && LEADS_TO.has(&sentence[label.end..at.start]));
        let before = || amounts.iter().rposition(|(at, _)| at.end <= label.start && !PARTS_FROM.has(&sentence[at.end..label.start]));
        let Some(i) = after.or_else(before) else { continue };
        let (_, minor) = amounts.remove(i);
        let kind = KINDS.into_iter().find(|k| name.get(k + 1).is_some());
        fees.extend(kind.filter(|_| minor > 0).map(|k| (k as i64, minor)));
    }
    fees
}
