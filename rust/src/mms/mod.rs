//! The MMS PDUs Bubble reads and writes (OMA-TS-MMS_ENC, WAP-230-WSP), after AOSP's `PduParser` and `PduComposer`
//! (ADR-006).

pub mod compose;
mod constants;
pub mod parse;

/// One part of an MMS: text, an image, SMIL or anything else.
#[derive(Debug, Default, PartialEq)]
pub struct Part {
    pub content_type: String,
    pub data: Vec<u8>,
    /// The IANA MIBenum of the text encoding (106 = UTF-8), or 0 when not given.
    pub charset: i64,
    pub name: Option<String>,
    pub content_id: Option<String>,
    pub content_location: Option<String>,
}

pub const UTF_8: i64 = 106;

/// [bytes] in the character set with that MIBenum; UTF-8 when it is missing or unknown.
pub fn decode(charset: i64, bytes: &[u8]) -> String {
    let utf16 = |bytes: &[u8], unit: fn([u8; 2]) -> u16| {
        let units: Vec<u16> = bytes.as_chunks().0.iter().map(|&b| unit(b)).collect();
        // Half a character at the end shows as one that can't be read.
        String::from_utf16_lossy(&units) + if bytes.len() % 2 == 1 { "\u{FFFD}" } else { "" }
    };
    match (charset, bytes) {
        (3, _) => bytes.iter().map(|&b| if b.is_ascii() { b as char } else { '\u{FFFD}' }).collect(),
        (4, _) => bytes.iter().map(|&b| b as char).collect(),
        (1015, [0xFF, 0xFE, rest @ ..]) => utf16(rest, u16::from_le_bytes),
        (1015, [0xFE, 0xFF, rest @ ..]) => utf16(rest, u16::from_be_bytes),
        (1000 | 1013 | 1015, _) => utf16(bytes, u16::from_be_bytes),
        _ => String::from_utf8_lossy(bytes).into_owned(),
    }
}
