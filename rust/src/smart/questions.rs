//! Tells, on the phone, whether a text from a person asks something: "Kobe asba", "আসবে কখন", "Dinner at 8?".

use super::links::{Kind, links_in};
use crate::text::{Search, any_case, exact, group, is_digit, is_letter, normalize_digits, patterns};

/// English asks with the first words of a sentence. "When you get home" and "How nice" only look like questions.
const ENGLISH: &str = concat!(
    r"^\s*(?:(?:what|where|why|who|how)(?:['’]?s",
    r"|(?! (?:a|an|the|my|your|i|we|he|she|they|you|it|ever|nice|sweet|cute|lovely|funny|beautiful|cool)(?![a-z])))",
    r"|when(?:['’]?s|\s*$| (?:is|are|r|will|do|does|did|can|could|should|would|was|were|to)",
    r"| u(?! (?:get|come|reach|go|are|r)(?![a-z])| (?:free|done|finish|have) .*(?<![a-z])me(?![a-z])))",
    r"|(?:can|could|will|are|do|did) (?:you|u)|is it)(?![a-z'’])",
);

/// "Parba na" says no, "parba naki" asks.
const BANGLISH: &str = concat!(
    r"(?<![a-z])(?:ki|kobe|kothay|kothai|keno|kemon|koto|kokhon|(?:jabe|asbe) naki",
    r"|(?:(?<!tumi )parba|parben|asba)(?! na(?![a-z])))(?![a-z])",
);

const BANGLA: &str = concat!(
    r"(?<![\u0980-\u09FF])(?:কি|কী|কবে|কোথায়|কেন|কেমন|কত|কখন|নাকি",
    r"|(?<!তুমি )(?:পারবে|পারবেন|পারবা)(?! না(?![\u0980-\u09FF])))(?![\u0980-\u09FF])",
);

patterns! {
    MARK = exact("[?؟？]");
    SENTENCE_END = exact(r"[?؟？.!।\n]+");
    QUESTION = any_case(&format!("{ENGLISH}|{BANGLISH}|{BANGLA}"));
    /// Sentences that hold a question word and ask nothing: "jani na kobe", "কী সুন্দর", "jodi parba", "bhalo achi ar ki".
    STATEMENT = any_case(concat!(
        r"(?<![a-z])(?:jani ?na|(?:ki|keno) jani|ke jane|jodi|(?:ki|kemon|keno) jeno",
        r"|(?:ki|koto) (?:sundor|shundor|moja|mojar|bhalo|valo|darun)|ar ki\s*$",
        r"|janabo|(?:bole|janiye) dibo|bujhi ?na|kemon jani",
        r"|ki (?:je|ar (?:kor(?:a|ar|bo)|bolbo|jani))|koto (?:din por(?!.*b(?:a|e|o|en)(?![a-z]))|kichu))(?![a-z])",
        r"|(?<![\u0980-\u09FF])(?:জানি ?না|(?:কি|কী|কেন) জানি|কে জানে|যদি|(?:কি|কী|কেমন|কেন) যেন",
        r"|(?:কি|কী|কত) (?:সুন্দর|মজা|মজার|ভালো|দারুণ)|আর কি\s*$",
        r"|জানাবো?|বুঝি ?না|কেমন জানি",
        r"|(?:কি|কী) (?:যে|আর (?:কর(?:া|ার|বো?)|বলবো?|জানি))",
        r"|কত (?:দিন পর(?!.*(?:বে|বেন|বা|বো?)(?![\u0980-\u09FF]))|কিছু)|(?:সে|ও|উনি|তারা) নাকি)(?![\u0980-\u09FF])",
    ));
    TAPBACK = exact(r"(?s)^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned) [“\x22](.+)[”\x22]$");
    REACTED = exact(r"(?s)^Reacted (\S+) to [“\x22](.+)[”\x22]$");
}

/// A reaction as iPhones send it over SMS, "Loved “See you at 8”": the verb or the emoji, and the message quoted.
pub fn reaction_of(body: &str) -> Option<(String, String)> {
    let trimmed = body.trim();
    let found = TAPBACK.groups(trimmed).or_else(|| REACTED.groups(trimmed))?;
    Some((group(&found, 1)?.to_string(), group(&found, 2)?.to_string()))
}

pub fn asks(body: &str) -> bool {
    if reaction_of(body).is_some() {
        return false;
    }
    // A link can hold a "?" of its own. It still counts as one word.
    let mut plain = normalize_digits(body);
    for link in links_in(&plain).iter().rev().filter(|l| l.kind == Kind::Web) {
        plain.replace_range(link.at.clone(), "link");
    }
    // "Ok?" alone needs no answer.
    if MARK.has(&plain) && plain.split_whitespace().filter(|w| w.contains(|c| is_letter(c) || is_digit(c))).count() > 1 {
        return true;
    }
    SENTENCE_END.pieces(&plain).iter().any(|s| QUESTION.has(s) && !STATEMENT.has(s))
}
