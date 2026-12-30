//! Bangla words by how they sound (v2.8), so "taka" typed in English letters finds "টাকা", and "bhalo" and "valo" both
//! find "ভালো". Banglish has no fixed spelling, so what people write either way or leave out isn't kept: s or sh, v or
//! bh, double letters, and any "o" but a word's first, which Bangla mostly doesn't write either.

use crate::text::{Search, exact, is_digit, is_letter, patterns};
use std::ops::Range;

/// Marks a sound in the search index. No text has this letter, so "ɓcar" (চার) is never taken for "car".
const MARK: char = 'ɓ';

/// From this many sounds a word may go on: "taka" finds "টাকার". Shorter ones begin too many other words.
const PREFIX_FROM: usize = 3;

/// The longest spelling first, so "chh" isn't read as "ch" and "h".
const LATIN_SOUNDS: &[(&str, &str)] = &[
    ("chh", "c"),
    ("kh", "x"),
    ("gh", "ɣ"),
    ("th", "θ"),
    ("dh", "ð"),
    ("ch", "c"),
    ("sh", "s"),
    ("jh", "j"),
    ("zh", "j"),
    ("bh", "v"),
    ("vh", "v"),
    ("ph", "f"),
    ("rh", "r"),
    ("ee", "i"),
    ("oo", "u"),
    ("z", "j"),
    ("y", "i"),
    ("q", "k"),
    ("x", "ks"),
];

patterns! {
    /// Written but not heard: the y of "gyan" and the w of "bishwas". A w is heard only before a vowel.
    SILENT_LATIN = exact("(?<=[b-df-hj-np-tvxz])[yw](?=[aeiou])|w(?![aeiou])");
    /// The w heard in "পাওয়া" and "দোয়া", whichever way Banglish writes it: pawa, paoa, paowa, dua, doa, doya.
    GLIDE = exact("[ou][iw]?(?=a)");
    /// Bangla letters and signs, without digits and ৳.
    BANGLA_WORD = exact("[\u{0981}-\u{09E3}\u{200C}\u{200D}]+");
}

fn sound_of(letter: char) -> &'static str {
    // kh, gh, th and dh are one letter each: "tak" must not begin to match "থাক".
    match letter {
        'ক' => "k",
        'খ' => "x",
        'গ' => "g",
        'ঘ' => "ɣ",
        'ঙ' | 'ং' => "ng",
        'চ' | 'ছ' => "c",
        'জ' | 'ঝ' | 'য' => "j",
        'ঞ' | 'ণ' | 'ন' => "n",
        'ট' | 'ত' | 'ৎ' => "t",
        'ঠ' | 'থ' => "θ",
        'ড' | 'দ' => "d",
        'ঢ' | 'ধ' => "ð",
        'প' => "p",
        'ফ' => "f",
        'ব' => "b",
        'ভ' => "v",
        'ম' => "m",
        // The letters with a dot (ড়, ঢ়, য়), written as one character here.
        'র' | '\u{09DC}' | '\u{09DD}' => "r",
        'ল' => "l",
        'শ' | 'ষ' | 'স' => "s",
        'হ' => "h",
        'আ' | '\u{09BE}' => "a",
        'ই' | 'ঈ' | '\u{09BF}' | '\u{09C0}' | '\u{09DF}' => "i",
        'উ' | 'ঊ' | '\u{09C1}' | '\u{09C2}' => "u",
        'ঋ' | '\u{09C3}' => "ri",
        'এ' | '\u{09C7}' => "e",
        'ঐ' | '\u{09C8}' => "oi",
        'অ' | 'ও' | '\u{09CB}' => "o",
        'ঔ' | '\u{09CC}' => "ou",
        _ => "",
    }
}

/// The Bangla words of [text] as they sound, each behind [MARK]: what the search index keeps after the text.
pub fn sounds_in(text: &str) -> String {
    let mut sounds: Vec<String> = Vec::new();
    for at in BANGLA_WORD.all(text) {
        let sound = bangla_sound(&text[at]);
        // One sound is too little to find anything by.
        if sound.chars().count() > 1 && !sounds.contains(&sound) {
            sounds.push(sound);
        }
    }
    sounds.iter().map(|s| format!(" {MARK}{s}")).collect()
}

fn goes_on(sound: &str) -> bool {
    sound.chars().count() >= PREFIX_FROM
}

/// The FTS phrase for a Bangla word that sounds like [typed]; `None` when that isn't a word in English letters.
pub fn sound_phrase(typed: &str) -> Option<String> {
    let sound = latin_sound(typed)?;
    let more = if goes_on(&sound) { "*" } else { "" };
    Some(format!("\"{MARK}{sound}{more}\""))
}

/// Where the first Bangla word of [text] is that [sound_phrase] finds for [typed].
pub fn find_by_sound(text: &str, typed: &str) -> Option<Range<usize>> {
    let sound = latin_sound(typed)?;
    BANGLA_WORD.all(text).into_iter().find(|at| {
        let word = bangla_sound(&text[at.clone()]);
        if goes_on(&sound) { word.starts_with(&sound) } else { word == sound }
    })
}

pub fn bangla_sound(word: &str) -> String {
    let letters: Vec<char> = word
        // Phones write these as one character or as two.
        .replace("\u{09A1}\u{09BC}", "\u{09DC}")
        .replace("\u{09A2}\u{09BC}", "\u{09DD}")
        .replace("\u{09AF}\u{09BC}", "\u{09DF}")
        .replace("\u{09C7}\u{09BE}", "\u{09CB}")
        .replace("\u{09C7}\u{09D7}", "\u{09CC}")
        // Letters that join into another sound, and a second letter that is only written, as in "জন্য".
        .replace("ক্ষ", "খ")
        .replace("জ্ঞ", "গ")
        .replace("অ্য", "")
        .replace("\u{09CD}য", "")
        .chars()
        .collect();
    let mut sounds = String::new();
    for (i, &c) in letters.iter().enumerate() {
        // The second letter of "বিশ্বাস" isn't heard either; after other letters, as in "লম্বা", it is.
        if c == 'ব' && i > 1 && letters[i - 1] == '\u{09CD}' && "সশজতদধ".contains(letters[i - 2]) {
            continue;
        }
        sounds.push_str(sound_of(c));
        // A consonant with no sign after it carries an unwritten "o": it keeps the k and kh of "কখন" two sounds.
        let signed = letters.get(i + 1).is_some_and(|next| ('\u{09BE}'..='\u{09CD}').contains(next));
        if ('ক'..='হ').contains(&c) && !signed {
            sounds.push('o');
        }
    }
    squeeze(&sounds)
}

pub fn latin_sound(word: &str) -> Option<String> {
    let lower = word.to_lowercase();
    let letters = lower.trim_matches(|c| !is_letter(c) && !is_digit(c));
    if letters.is_empty() || !letters.bytes().all(|b| b.is_ascii_lowercase()) {
        return None;
    }
    // English words, not Banglish: "call" would bring every "চালু", "card" every "চার".
    if letters.starts_with("ca") {
        return None;
    }
    // The wallets' own spellings: read as they stand, neither would sound like "বিকাশ" or "নগদ".
    let spoken = if let Some(rest) = letters.strip_prefix("bk") {
        format!("bik{rest}")
    } else if let Some(rest) = letters.strip_prefix("nagad") {
        format!("nogod{rest}")
    } else {
        letters.to_string()
    };
    let heard = SILENT_LATIN.without(&spoken);
    let mut rest = heard.as_str();
    let mut sounds = String::new();
    while let Some(letter) = rest.get(..1) {
        let (spelling, sound) = LATIN_SOUNDS.iter().copied().find(|(spelling, _)| rest.starts_with(spelling)).unwrap_or((letter, letter));
        sounds.push_str(sound);
        rest = &rest[spelling.len()..];
    }
    Some(squeeze(&sounds)).filter(|s| s.chars().count() > 1)
}

/// What both scripts leave out once every letter is a sound: any "o" but the first, the second of two like letters
/// ("kkh" is one long kh), and the g of "ব্যাংক", which is the n of bank.
fn squeeze(sounds: &str) -> String {
    let spoken: Vec<char> = GLIDE.pieces(sounds).join("w").chars().collect();
    let mut squeezed = String::new();
    for (i, &c) in spoken.iter().enumerate() {
        let next = spoken.get(i + 1).copied();
        let silent = match c {
            'o' => i > 0,
            'k' => next == Some('x'),
            'g' => next == Some('ɣ') || squeezed.ends_with('n') && matches!(next, Some('k' | 'x')),
            't' => next == Some('θ'),
            'd' => next == Some('ð'),
            _ => false,
        };
        if !silent && !squeezed.ends_with(c) {
            squeezed.push(c);
        }
    }
    squeezed
}
