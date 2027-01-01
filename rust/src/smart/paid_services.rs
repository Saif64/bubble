//! Reads the services operators charge for again and again (v2.8): a news alert, a caller tune. The text must say that
//! it was started, renewed, charged or stopped; "To subscribe send START" is an offer, and a data pack bought once
//! ends by itself.

use super::{money, senders};
use crate::text::{Search, any_case, group, last, normalize_digits, only, patterns, sentences_of, whole};
use fancy_regex::{Captures, Regex};
use std::ops::Range;

/// The number an answer carries: Kotlin's `ChargePeriod`, which is Day, Week, Month.
type Period = i64;

#[derive(Default)]
pub struct Service {
    pub name: Option<String>,
    pub cost: Option<i64>,
    pub period: Option<Period>,
    /// What to send, and where, to stop it: "STOP NA" to 21213.
    pub stop: Option<(String, String)>,
    pub stopped: bool,
}

const VAT: &str = r"(?:[\s+(),.&]|inc(?:l|luding|lusive)?|with|of|all|vat|sd|sc|tax(?:es)?|[0-9.]+%){0,14}";
const COMMAND: &str = r#"["'“‘]?([a-z0-9][a-z0-9 ]{0,39}?)["'”’]?"#;
const NUMBER: &str = "([0-9]{3,14})(?![0-9])";
/// Latin and Bangla letters after the first: every letter there is, sixty times over, took 13 MB.
const NAME: &str = r"((?<![\p{L}\p{M}0-9])\p{L}[A-Za-z\u{00C0}-\u{024F}\u{0980}-\u{09E3}0-9&'+ -]{0,59}?)";
const NAME_ENDS: &str = r"(?=\s+(?:service|subscription|has|have|is|was|at|for|on|with|and|from|by|daily|সার্ভিস|সেবা)|\s*[.,;:(!।]|\s*$)";

patterns! {
    /// Group 1 matches when the service ended.
    CHANGED = any_case(concat!(
        r"((?<![a-z])(?:de-?activated|un-?subscribed",
        r"|(?:service|subscription|been|was|is|now|successfully)\s+",
        r"(?:stopped|cancell?ed|discontinued|terminated))(?![a-z])",
        r"|(?:বন্ধ|বাতিল|নিষ্ক্রিয়|আনসাবস্ক্রাইব)\s+(?:(?:করা\s+)?হয়েছে|করেছেন))",
        r"|(?<![a-z-])(?:(?:re-?|auto-?)?(?:activated|renewed)",
        r"|(?:you(?:\s+have|'ve|\s+are)|been|successfully|now)\s+subscribed",
        r"|(?:service|subscription)(?:\s+has|\s+is|\s+was)?(?:\s+been)?\s+started)(?![a-z])",
        r"|(?:চালু|সক্রিয়|নবায়ন|রিনিউ|সাবস্ক্রাইব)\s+(?:(?:করা\s+)?হয়েছে|করেছেন)",
    ));
    CHARGED = any_case(r"(?<![a-z])charged(?![a-z])|(?:চার্জ|কাটা)\s+(?:করা\s+)?হয়েছে");
    /// Before the verb, these make it a wish, a condition or a plan.
    NOT_SO = any_case(concat!(
        r"(?<![a-z])(?:will|shall|would|if|unless|until|not|never|once|when|upon|to be|get|want",
        r"|can|cannot|may|might|could)(?![a-z])|যদি",
    ));
    INVITES = any_case(concat!(
        r"(?<![a-z])to\s+(?:subscribe|activate|start|register|join)(?![a-z])",
        r"|(?<![a-z])(?:start|sub)\s+(?:[a-z0-9]+\s+)?(?:to\s+[0-9]|লিখে)|(?:চালু|সাবস্ক্রাইব)\s+করতে",
    ));
    SERVICE = any_case(concat!(
        r"(?<![a-z])(?:service|subscription|(?:un)?subscribed|auto[- ]?renewal)(?![a-z])",
        r"|সার্ভিস|সাবস্ক্রিপশন|সাবস্ক্রাইব|সেবা",
    ));
    PACK = any_case(r"[0-9]\s*(?:mb|gb|min|mins|minutes?|sms)(?![a-z])|(?<![a-z])(?:packs?|bundles?)(?![a-z])|প্যাক|বান্ডেল|মিনিট");
    RENEWS = any_case(r"(?<![a-z])(?:auto(?:matic(?:ally)?)?[- ]?renew(?:ed|al|s)?|renewed|renews? automatically)(?![a-z])|নবায়ন|রিনিউ");
    RENEWS_NOT = any_case(concat!(
        r"(?<![a-z])(?:no|not|without|non)[- ](?:be[- ])?(?:auto(?:matic(?:ally)?)?[- ]?)?renew",
        r"|(?<![a-z])renew(?:al)?\s*(?::|is|has(?: not)? been)?\s*(?:off|disabled|not)(?![a-z])",
        r"|(?:নবায়ন|রিনিউ)\s+(?:হবে\s*না|হয়\s*না|(?:বন্ধ|অফ)(?!\s+কর(?:তে|ার)))",
    ));
    FREE = any_case(r"(?<![a-z])(?<!toll[ -])free(?![a-z])|ফ্রি|বিনামূল্যে");
    WAY_OUT = any_case(
        r"(?<![a-z])to\s+(?:stop|de-?activate|un-?subscribe|cancel|opt out|turn off)(?![a-z])|(?:বন্ধ|বাতিল|আনসাবস্ক্রাইব)\s+করতে",
    );
    // Both period patterns name day, week, month in this order, twice.
    PERIOD_AFTER = any_case(&format!(
        r"^{VAT}(?:(?:/|(?<![a-z])(?:per|a|every|each)\s|প্রতি)\s*(?:(day|দিন)|(week|7\s*days|সপ্তাহ)|(month|30\s*days|মাস))|(?<![a-z])(?:(daily|দৈনিক|প্রতিদিন)|(weekly|সাপ্তাহিক)|(monthly|মাসিক)))(?![a-z])",
    ));
    PERIOD_BEFORE = any_case(concat!(
        r"(?:(?<![a-z])(?:(daily)|(weekly)|(monthly))|(প্রতিদিন|প্রতি দিন|দৈনিক)|(প্রতি সপ্তাহে|সাপ্তাহিক)|(প্রতি মাসে|মাসিক))",
        r"\s*(?:(?:subscription|service|সার্ভিস)\s+)?(?:charge|fee|price|rate|cost|চার্জ|ফি|মূল্য)?",
        r"[\s:=-]{0,3}(?:(?:is|of|only|মাত্র)\s+)?$",
    ));
    /// "Tk 0.50/min" is what a call costs, not the service.
    PER_USE = any_case(r"^\s*/\s*(?:min|sec|sms|msg|message|call|mb|gb|pulse)");
    STOP_COMMAND = any_case(&format!(
        r"(?<![a-z])(?:send|type|write|sms|text)\s+(?:(?:an?\s+)?sms\s+)?{COMMAND}\s*(?:(?:,|&|and|then)?\s*(?:and\s+)?(?:send|sms)(?:\s+it)?\s+|\s)to\s+{NUMBER}",
    ));
    STOP_COMMAND_BN = any_case(&format!(
        r"(?<![a-z0-9]){COMMAND}\s*(?:লিখে|টাইপ করে)\s*(?:(?:sms|এসএমএস)\s*)?(?:(?:করুন|পাঠান|পাঠিয়ে দিন)[\s,:-]*)?{NUMBER}",
    ));
    STOP_WORD = any_case(r"(?<![a-z])(?:stop|unsub|off|cancel|deact|end|quit)|(?:stop|off)(?![a-z])");
    START_WORD = any_case(r"^(?:start|sub|on|yes|act|reg|join|buy)(?![a-z])");
    NAME_AFTER = any_case(&format!(
        r"(?:subscription\s+(?:to|of|for)|subscribed\s+(?:to|from)|charged(?:\s+(?:with\s+)?(?:tk|bdt|৳)\.?\s*[0-9.]+)?\s+for)\s+{NAME}{NAME_ENDS}",
    ));
    NAME_OF_SERVICE = any_case(&format!(
        r"{NAME}\s*(?:(?<![a-z])(?:service|subscription)(?![a-z])|সার্ভিস|সেবা|সাবস্ক্রিপশন)",
    ));
    NAME_BEFORE = any_case(&format!(r"{NAME}(?:\s+(?:has|have|is|was|been|now|successfully|auto))*\s*$"));
    FILLER = any_case(concat!(
        r"^(?:(?:dear|valued|customer|user|subscriber|sir|your|you|we|have|has|been|successfully|subscribed",
        r"|activated|renewed|the|our|this|আপনার|আপনি|প্রিয়|গ্রাহক|সফলভাবে)(?:\s+|$))+",
    ));
    NO_NAME = any_case(concat!(
        r"^(?:services?|subscription|auto[- ]?renewal|request|order|account|number|sim|it|vas|sms|plan|package",
        r"|connection|tk|bdt|taka|সার্ভিস|সেবা|টাকা)(?:\s.*)?$",
    ));
}

/// What [body] says of a service that charges, or that did and has ended; `None` when it isn't clear.
pub fn read(sender: &str, body: &str) -> Option<Service> {
    if !senders::is_business(sender) {
        return None;
    }
    let text = normalize_digits(body);
    let sentences = sentences_of(&text);
    let change = said(&CHANGED, &sentences);
    let changed = change.is_some();
    let (sentence, verb) = change.or_else(|| said(&CHARGED, &sentences))?;
    let name = name_in(sentence, whole(&verb));
    let named = SERVICE.has(&text);
    if verb.get(1).is_some() {
        return (name.is_some() || named).then(|| Service { name, stopped: true, ..Service::default() });
    }
    // A bank says "charged" of a card's purchases.
    if INVITES.has(&text) || !changed && senders::is_money(sender) {
        return None;
    }
    let (cost, period) = cost_in(&text);
    let stop = stop_in(&text);
    let renewed = RENEWS.has(&text) && !RENEWS_NOT.has(&text);
    let lasts = if PACK.has(&text) {
        stop.is_some() || renewed
    } else {
        period.is_some() || stop.is_some() || WAY_OUT.has(&text) || cost.is_some() && renewed
    };
    // Without a price, only an operator's service may be charging: not a free one, nor a bank's or an app's.
    if !lasts || cost.is_none() && (!named || FREE.has(&text) || senders::is_known(sender)) {
        return None;
    }
    Some(Service { name, cost, period, stop, stopped: false })
}

/// The first sentence where [verb] states a fact, and the verb in it.
fn said<'t>(verb: &Regex, sentences: &[&'t str]) -> Option<(&'t str, Captures<'t, str>)> {
    sentences.iter().find_map(|&s| {
        let found = verb.groups(s)?;
        let unsure = NOT_SO.has(&s[..whole(&found).start]) || money::has_failed(s);
        (!unsure).then_some((s, found))
    })
}

/// The cost and how often, or the one amount the text names; nothing when it names several.
fn cost_in(text: &str) -> (Option<i64>, Option<Period>) {
    let mut amounts = money::amounts(text);
    amounts.retain(|(at, minor)| *minor > 0 && !PER_USE.has(&text[at.end..]));
    let repeated: Vec<(i64, Period)> = amounts.iter().filter_map(|(at, minor)| Some((*minor, period_of(text, at)?))).collect();
    if repeated.is_empty() {
        return (only(amounts.into_iter().map(|(_, minor)| minor)), None);
    }
    only(repeated).map_or((None, None), |(cost, period)| (Some(cost), Some(period)))
}

fn period_of(text: &str, at: &Range<usize>) -> Option<Period> {
    let found = PERIOD_AFTER.groups(&text[at.end..]).or_else(|| PERIOD_BEFORE.groups(last(&text[..at.start], 48)))?;
    (0..6).find(|i| found.get(i + 1).is_some()).map(|i| i as i64 % 3)
}

/// What to send to stop the service, and to which number.
fn stop_in(text: &str) -> Option<(String, String)> {
    [&STOP_COMMAND, &STOP_COMMAND_BN].into_iter().find_map(|pattern| {
        pattern.all_groups(text).iter().find_map(|m| {
            let command = m.get(1)?;
            let from = whole(m).start - last(&text[..whole(m).start], 48).len();
            let stops = STOP_WORD.has(command.as_str()) || WAY_OUT.has(&text[from..command.start()]);
            let found = || Some((command.as_str().trim().to_string(), group(m, 2)?.to_string()));
            if stops && !START_WORD.has(command.as_str()) { found() } else { None }
        })
    })
}

/// The service's name as the sentence with the [verb] gives it; `None` rather than half a sentence.
fn name_in(sentence: &str, verb: Range<usize>) -> Option<String> {
    let found = [NAME_AFTER.groups(sentence), NAME_OF_SERVICE.groups(sentence), NAME_BEFORE.groups(&sentence[..verb.start])];
    found
        .iter()
        .flatten()
        .filter_map(|m| group(m, 1))
        .map(|name| FILLER.without(name).trim().to_string())
        .find(|name| name.chars().count() > 1 && !NO_NAME.has(name) && name.chars().filter(|c| c.is_whitespace()).count() < 4)
}
