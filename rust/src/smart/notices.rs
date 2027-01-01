//! Reads parcels and bills out of texts, on the phone. Only what a text states is taken: no status is guessed from
//! wording that isn't there, and a date without a year is placed in the next twelve months.

use super::{codes, day, money};
use crate::text::{Search, any_case, exact, group, last, length_up_to, normalize_digits, patterns, start, whole};
use fancy_regex::Regex;
use std::ops::Range;

/// Month names as texts write them, whole: "Marium" and "market" aren't March.
pub const MONTH: &str =
    "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?";
const MONTHS: [&str; 12] = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"];

/// How many of a courier's texts a parcel shows.
const PARCEL_LINES: usize = 3;

/// A code older than this has done its job.
const CODE_AGE_MS: i64 = 3 * 24 * 60 * 60 * 1000;

/// How far a date may be from the word it belongs to.
const REACH: usize = 60;

const FIRST_SENTENCE: usize = 90;

patterns! {
    SENTENCE_END = exact(r"(?<=[.!?।])\s+");
    /// Wording that names the last day to pay.
    pub DUE_DATE = any_case(
        r"(?<![a-z])(?:due date|last date|pay(?:able)? (?:by|before|within)|deadline)(?![a-z])|শেষ তারিখ|পরিশোধের তারিখ",
    );
    /// Looser: "total due as on 22 Dec" isn't the last day, so [DUE_DATE] is tried first.
    pub DUE = any_case(r"(?<![a-z])due(?! to)(?![a-z])");
    BEFORE = any_case(r"(?<![a-z])(?:before|within)(?![a-z])");
    /// 22/12/2026, 22-12-26, 22.12.2026
    NUMERIC = exact(r"(?<![0-9])([0-3]?[0-9])[/.-]([01]?[0-9])[/.-]([0-9]{2}|[0-9]{4})(?![0-9])");
    /// 22 Dec 2026, 22-Dec-26, 22nd December, Dec 22, 2026. Month names only, or "due 22 Dec" would read as "due 22".
    /// Two digits are a year only when they aren't the time: "24 Dec 10:30 PM".
    WORDED = any_case(&format!(
        r"(?<![0-9])([0-3]?[0-9])(?:st|nd|rd|th)?[\s-]*({MONTH})(?![a-z])(?:\.?[\s,-]*([0-9]{{4}})|[\s,'-]*([0-9]{{2}})(?![0-9:.]|\s*(?:[ap]\.?m|hour|hrs|টা)))?(?![0-9])|(?<![a-z])({MONTH})(?![a-z])\.?\s+([0-3]?[0-9])(?:st|nd|rd|th)?(?:,?\s*([0-9]{{4}}))?(?![0-9:])",
    ));
    /// The day a bill was made or a pack began, not the day it is about.
    OTHER_DAY = any_case(
        r"(?:(?<![a-z])(?:as (?:on|of|at)|from|(?:bill|issue|statement) date|dated|issued(?: on)?)|বিলের তারিখ)[\s:.-]*$",
    );
    FROM_BANGLA = exact(r"^\s*(?:তারিখ\s*)?(?:থেকে|হতে)");
    /// A new sentence is about something else; the dot of "Tk. 500" doesn't start one.
    NEW_SENTENCE = any_case(r"(?<!tk|no)[.!?।]\s");
}

/// A parcel as its courier's texts tell it (v2.4): the newest first sentence leads, the texts before it follow.
pub struct Parcel {
    pub lines: Vec<(String, i64)>,
    /// What the rider asks for, lifted out of whichever recent text carries it.
    pub code: Option<String>,
}

/// [texts] are a courier's texts, oldest first, as `(sender, body, date)`. [now] bounds how old the rider's code may be.
pub fn parcel(texts: &[(String, String, i64)], now: i64) -> Option<Parcel> {
    if texts.is_empty() {
        return None;
    }
    let newest = || texts.iter().rev();
    Some(Parcel {
        lines: newest().take(PARCEL_LINES).map(|(_, body, date)| (first_sentence(body), *date)).collect(),
        code: newest()
            .filter(|(_, _, date)| now - date <= CODE_AGE_MS)
            .find_map(|(sender, body, _)| codes::extract(sender, &normalize_digits(body))),
    })
}

/// The text's first sentence, or its first 90 characters, on one line.
pub fn first_sentence(body: &str) -> String {
    let flat = body.split_whitespace().collect::<Vec<_>>().join(" ");
    let first = SENTENCE_END.first(&flat).map_or(flat.as_str(), |at| &flat[..at.start]);
    if first.chars().count() <= FIRST_SENTENCE { first.to_string() } else { format!("{}…", start(first, FIRST_SENTENCE - 1).trim_end()) }
}

/// A bill's amount and due date. [today] places a date that has no year.
pub fn bill(body: &str, today: i64) -> (Option<i64>, Option<i64>) {
    let text = normalize_digits(body);
    (money::parse(&text).amount, date_by(&[&DUE_DATE, &DUE, &BEFORE], &text, today, true))
}

/// The date that belongs to one of [cues], the first of them that has one: the next date in the same sentence, or in
/// Bangla the one just before. With [anywhere], a text's only date counts wherever it stands.
pub fn date_by(cues: &[&Regex], text: &str, today: i64, anywhere: bool) -> Option<i64> {
    let dates = dates(text, today);
    let days: Vec<_> =
        dates.iter().filter(|(at, _)| !OTHER_DAY.has(last(&text[..at.start], 24)) && !FROM_BANGLA.has(&text[at.end..])).collect();
    let same_sentence = |from: usize, to: usize| {
        text.get(from..to).is_some_and(|between| length_up_to(between, REACH + 1) <= REACH && !NEW_SENTENCE.has(between))
    };
    let found: Vec<Range<usize>> = cues.iter().flat_map(|cue| cue.all(text)).collect();
    let beside = found.iter().find_map(|cue| {
        let bangla = text[cue.clone()].starts_with(|c| ('\u{0980}'..='\u{09FF}').contains(&c));
        let next = days.iter().find(|(at, _)| same_sentence(cue.end, at.start));
        let before = || days.iter().rfind(|(at, _)| bangla && same_sentence(at.end, cue.start));
        next.or_else(before).map(|(_, day)| *day)
    });
    let lone = || (anywhere && dates.len() == 1 && days.len() == 1 && !found.is_empty()).then(|| days[0].1);
    beside.or_else(lone)
}

/// Every date in [text] and where it stands, in order.
fn dates(text: &str, today: i64) -> Vec<(Range<usize>, i64)> {
    let mut found: Vec<(Range<usize>, i64)> = Vec::new();
    for n in NUMERIC.all_groups(text) {
        let [d, m, y] = [1, 2, 3].map(|i| group(&n, i).unwrap_or_default());
        found.extend(make(d, m.parse().unwrap_or(0), y, today).map(|day| (whole(&n), day)));
    }
    for w in WORDED.all_groups(text) {
        let either = |options: &[usize]| options.iter().find_map(|&i| group(&w, i)).unwrap_or_default();
        let name = start(either(&[2, 5]), 3).to_lowercase();
        let month = MONTHS.iter().position(|m| *m == name).map_or(0, |i| i as i64 + 1);
        found.extend(make(either(&[1, 6]), month, either(&[3, 4, 7]), today).map(|day| (whole(&w), day)));
    }
    found.sort_by_key(|(at, _)| at.start);
    found
}

fn make(d: &str, month: i64, year: &str, today: i64) -> Option<i64> {
    let y = match year.len() {
        4 => year.parse().ok()?,
        2 => 2000 + year.parse::<i64>().ok()?,
        _ => day::year_month_day(today).0,
    };
    let date = day::of(y, month, d.parse().ok()?)?;
    // Without a year, a date long past is next year's.
    Some(if year.is_empty() && date < day::plus_months(today, -1) { day::plus_months(date, 12) } else { date })
}
