//! Helpers for patterns and for counting in characters.

use fancy_regex::{Captures, Regex, RegexOptionsBuilder};
use std::ops::Range;

/// Patterns, each compiled the first time it is used.
macro_rules! patterns {
    ($($(#[$doc:meta])* $visible:vis $name:ident = $pattern:expr;)*) => {
        $($(#[$doc])* $visible static $name: std::sync::LazyLock<fancy_regex::Regex> = std::sync::LazyLock::new(|| $pattern);)*

        #[cfg(test)]
        #[test]
        fn the_fast_scan_misses_nothing() {
            $(crate::text::tests::finds_the_same_without_it(&$name);)*
        }
    };
}
pub(crate) use patterns;

/// [pattern] as written. Phones and banks send য় and ড় as one character or as a letter and a dot, and a pattern
/// compares characters, so either spelling in it matches both.
pub fn exact(pattern: &str) -> Regex {
    let either =
        pattern.replace("\u{09AF}\u{09BC}", "(?:\u{09AF}\u{09BC}|\u{09DF})").replace("\u{09A1}\u{09BC}", "(?:\u{09A1}\u{09BC}|\u{09DC})");
    // The fast scan finds where a match could be, and the pattern itself is tried only there: a tenth of the time. The
    // crate calls it experimental, so every pattern is tested with and without it.
    RegexOptionsBuilder::new().seek(true).build(either).expect("a pattern in this crate")
}

/// Like [exact], for upper and lower case alike.
pub fn any_case(pattern: &str) -> Regex {
    exact(&format!("(?i){pattern}"))
}

/// A search that gives up (the engine limits how long it backtracks) counts as finding nothing, so no text can hang it.
pub trait Search {
    fn has(&self, text: &str) -> bool;
    fn first(&self, text: &str) -> Option<Range<usize>>;
    fn all(&self, text: &str) -> Vec<Range<usize>>;
    fn groups<'t>(&self, text: &'t str) -> Option<Captures<'t, str>>;
    fn all_groups<'t>(&self, text: &'t str) -> Vec<Captures<'t, str>>;
    fn without(&self, text: &str) -> String;
    fn pieces<'t>(&self, text: &'t str) -> Vec<&'t str>;
}

impl Search for Regex {
    fn has(&self, text: &str) -> bool {
        self.is_match(text).unwrap_or(false)
    }

    fn first(&self, text: &str) -> Option<Range<usize>> {
        self.find(text).ok().flatten().map(|m| m.range())
    }

    fn all(&self, text: &str) -> Vec<Range<usize>> {
        self.find_iter(text).map_while(Result::ok).map(|m| m.range()).collect()
    }

    fn groups<'t>(&self, text: &'t str) -> Option<Captures<'t, str>> {
        self.captures(text).ok().flatten()
    }

    fn all_groups<'t>(&self, text: &'t str) -> Vec<Captures<'t, str>> {
        self.captures_iter(text).map_while(Result::ok).collect()
    }

    fn without(&self, text: &str) -> String {
        self.pieces(text).concat()
    }

    fn pieces<'t>(&self, text: &'t str) -> Vec<&'t str> {
        let mut from = 0;
        let mut pieces = Vec::new();
        for at in self.all(text) {
            pieces.push(&text[from..at.start]);
            from = at.end;
        }
        pieces.push(&text[from..]);
        pieces
    }
}

/// The text of group [index]; `None` when it took no part in the match.
pub fn group<'t>(found: &Captures<'t, str>, index: usize) -> Option<&'t str> {
    found.get(index).map(|m| m.as_str())
}

pub fn whole(found: &Captures<'_, str>) -> Range<usize> {
    found.get(0).expect("a match has a group 0").range()
}

/// The last [count] characters of [text].
pub fn last(text: &str, count: usize) -> &str {
    let from = text.char_indices().rev().take(count).last().map_or(text.len(), |(i, _)| i);
    &text[from..]
}

/// The first [count] characters of [text].
pub fn start(text: &str, count: usize) -> &str {
    &text[..text.char_indices().nth(count).map_or(text.len(), |(i, _)| i)]
}

/// A place in [text] as Kotlin counts it.
pub fn utf16(text: &str, at: usize) -> i64 {
    text[..at].encode_utf16().count() as i64
}

/// The length of [text] as Kotlin counts it, but at most [limit]: a long text can hold thousands of codes and of words for
/// one, and the way between every two is measured.
pub fn length_up_to(text: &str, limit: usize) -> usize {
    // No UTF-16 unit takes more than three bytes here.
    if text.len() > 3 * limit { limit } else { text.encode_utf16().take(limit).count() }
}

pub fn is_digit(c: char) -> bool {
    c.is_ascii_digit() || ('০'..='৯').contains(&c)
}

patterns! {
    LETTER = exact(r"\p{L}");

    // "Tk. 500", "A/C No. 12" and "incl. VAT" go on, and "Reason: SMS charge" belongs to the debit before it. Beginning at
    // the full stop keeps the fast scan off blank lines: a text of nothing else took it seconds.
    SENTENCE_END = any_case(
        r"[.!?।](?<!(?<![a-z])(?:tk|bdt|taka|no|a/c|incl)\.)\K\s+(?!(?:reason|purpose|details?|narration|remarks?|particulars)(?![a-z]))",
    );
}

/// `char::is_alphabetic` takes a Bangla vowel sign for a letter too.
pub fn is_letter(c: char) -> bool {
    c.is_ascii_alphabetic() || !c.is_ascii() && LETTER.has(c.encode_utf8(&mut [0; 4]))
}

/// Bangla digits (০–৯) as ASCII digits, one character for one character.
pub fn normalize_digits(text: &str) -> String {
    text.chars()
        .map(|c| match c {
            '০'..='৯' => char::from(b'0' + (c as u32 - '০' as u32) as u8),
            _ => c,
        })
        .collect()
}

/// [text] as its sentences, each with its full stop, so "If …" in one doesn't cast doubt on another.
pub fn sentences_of(text: &str) -> Vec<&str> {
    SENTENCE_END.pieces(text)
}

/// The one distinct value in [items]; `None` when there are none or several.
pub fn only<T: PartialEq>(items: impl IntoIterator<Item = T>) -> Option<T> {
    let mut items = items.into_iter();
    let first = items.next()?;
    items.all(|other| other == first).then_some(first)
}

#[cfg(test)]
pub mod tests {
    use super::*;

    /// On every line of the Kotlin tests, which hold the texts Bubble has learned to read.
    pub fn finds_the_same_without_it(pattern: &Regex) {
        static LINES: std::sync::LazyLock<Vec<String>> = std::sync::LazyLock::new(|| {
            let tests = concat!(env!("CARGO_MANIFEST_DIR"), "/../app/src/test/kotlin/io/github/saif64/bubble/smart");
            let files = std::fs::read_dir(tests).unwrap().map(|file| std::fs::read_to_string(file.unwrap().path()).unwrap());
            files.flat_map(|file| file.lines().map(normalize_digits).collect::<Vec<_>>()).collect()
        });
        let plain = Regex::new(pattern.as_str()).unwrap();
        assert!(LINES.len() > 1000);
        for line in LINES.iter() {
            assert_eq!(pattern.all(line), plain.all(line), "{pattern} in {line}");
        }
    }

    #[test]
    fn counts_in_characters() {
        assert_eq!(last("টাকা ৫০", 2), "৫০");
        assert_eq!(last("ab", 5), "ab");
        assert_eq!(last("ab", 0), "");
        assert_eq!(start("টাকা", 1), "ট");
        assert_eq!(start("ab", 5), "ab");
        assert_eq!(utf16("😀 5", "😀 ".len()), 3);
        assert_eq!([length_up_to("😀 টা", 9), length_up_to("😀 টা", 4), length_up_to("টাকাটাকা", 2)], [5, 4, 2]);
    }

    #[test]
    fn both_spellings_match() {
        let pattern = any_case("হয়নি");
        assert!(pattern.has("হ\u{09AF}\u{09BC}নি") && pattern.has("হ\u{09DF}নি"));
    }

    #[test]
    fn only_one_value() {
        assert_eq!(only([5, 5]), Some(5));
        assert_eq!(only([5, 6]), None);
        assert_eq!(only(Vec::<i32>::new()), None);
    }
}
