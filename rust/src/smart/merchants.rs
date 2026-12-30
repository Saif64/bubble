//! Shop names as people say them (v2.7): banks write "FOODPANDA BANGLADESH" and "AMANA FUNVILLE LTD DHAKA", the
//! receipts say "Foodpanda" and "Amana Funville".

use super::receipts::mask_party;
use crate::text::{is_digit, is_letter, start};

/// Words a bank adds after the name: the country, the city, the kind of company.
const TAIL: &[&str] = &[
    "BANGLADESH",
    "BD",
    "BGD",
    "LTD",
    "LIMITED",
    "PLC",
    "PVT",
    "PRIVATE",
    "INC",
    "CO",
    "COM",
    "DHAKA",
    "DHK",
    "CTG",
    "CHATTOGRAM",
    "CHITTAGONG",
    "SYLHET",
    "KHULNA",
    "RAJSHAHI",
    "GAZIPUR",
    "SAVAR",
];

/// Short words in capitals are names in their own right: KFC, BFC, DBBL.
const ACRONYM: usize = 3;

pub fn tidy(party: &str) -> String {
    let trimmed = party.trim();
    if trimmed.starts_with(|c| is_digit(c) || c == '+') {
        return mask_party(trimmed);
    }
    let mut words: Vec<&str> = trimmed.split(' ').filter(|w| !w.is_empty()).collect();
    while words.len() > 1 && TAIL.contains(&words[words.len() - 1].trim_end_matches(['.', ',']).to_uppercase().as_str()) {
        words.pop();
    }
    // Only a name written all in capitals is changed; "bKash" and "Shwapno" stay as their senders spell them.
    if trimmed.chars().any(char::is_lowercase) {
        return words.join(" ");
    }
    let calm = words.into_iter().map(|w| {
        if w.chars().filter(|&c| is_letter(c)).count() <= ACRONYM {
            return w.to_string();
        }
        let lower = w.to_lowercase();
        let first = start(&lower, 1);
        first.to_uppercase() + &lower[first.len()..]
    });
    calm.collect::<Vec<_>>().join(" ")
}
