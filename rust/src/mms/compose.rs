//! Builds `m-send-req` PDUs (OMA-TS-MMS_ENC §6.1.1) for `SmsManager.sendMultimediaMessage`.

use super::constants::*;
use super::{Part, UTF_8};

/// A part with the name, Content-ID and Content-Location every sent part needs.
struct Entry {
    content_type: String,
    data: Vec<u8>,
    charset: i64,
    name: String,
    content_id: String,
    location: String,
}

/// [parts] in display order; a SMIL part that lays them out is added first. `None` when a recipient is neither a phone
/// number nor an e-mail address.
pub fn compose(transaction: &str, to: &[String], parts: Vec<Part>, subject: Option<&str>) -> Option<Vec<u8>> {
    let mut entries: Vec<Entry> = parts.into_iter().enumerate().map(|(i, part)| entry(i, part)).collect();
    let smil = Entry {
        content_type: "application/smil".into(),
        data: smil(&entries).into_bytes(),
        charset: 0,
        name: "smil.xml".into(),
        content_id: "<smil>".into(),
        location: "smil.xml".into(),
    };
    entries.insert(0, smil);

    let mut w = Writer::default();
    w.octets(&[MESSAGE_TYPE, TYPE_SEND_REQ, TRANSACTION_ID]).text(transaction);
    w.octets(&[MMS_VERSION, VERSION_1_2, FROM, 1, INSERT_ADDRESS]);
    for recipient in to {
        w.octets(&[TO]).encoded_string(&address(recipient)?);
    }
    if let Some(subject) = subject {
        w.octets(&[SUBJECT]).encoded_string(subject);
    }
    w.octets(&[MESSAGE_CLASS, CLASS_PERSONAL, CONTENT_TYPE]).length_prefixed(|w| {
        w.media(MULTIPART_RELATED).octets(&[P_START]).text("<smil>").octets(&[P_TYPE]).text("application/smil");
    });
    w.uintvar(entries.len());
    for e in &entries {
        let mut headers = Writer::default();
        headers.length_prefixed(|w| {
            w.media(&e.content_type).octets(&[P_NAME]).text(&e.name);
            if e.charset != 0 {
                w.octets(&[P_CHARSET]).integer(e.charset);
            }
        });
        headers.octets(&[H_CONTENT_ID]).quoted(&e.content_id).octets(&[H_CONTENT_LOCATION]).text(&e.location);
        w.uintvar(headers.0.len()).uintvar(e.data.len()).octets(&headers.0).octets(&e.data);
    }
    Some(w.0)
}

fn entry(index: usize, part: Part) -> Entry {
    let unnamed = || if part.content_type.starts_with("text/") { format!("text_{index}.txt") } else { format!("part_{index}") };
    let name = clean(&part.name.clone().unwrap_or_else(unnamed));
    let content_id = part.content_id.unwrap_or_else(|| format!("<{}>", name.rsplit_once('.').map_or(&*name, |(stem, _)| stem)));
    Entry {
        content_id: clean(&content_id),
        location: part.content_location.map_or_else(|| name.clone(), |l| clean(&l)),
        content_type: part.content_type,
        data: part.data,
        charset: part.charset,
        name,
    }
}

fn clean(value: &str) -> String {
    value.replace('\0', "")
}

/// A phone number as "+8801700000000/TYPE=PLMN"; an e-mail address as is.
fn address(raw: &str) -> Option<String> {
    let address = clean(raw.trim());
    if address.contains('@') {
        return Some(address);
    }
    let digits: String = address.chars().filter(char::is_ascii_digit).collect();
    let plus = if address.starts_with('+') { "+" } else { "" };
    (!digits.is_empty()).then(|| format!("{plus}{digits}/TYPE=PLMN"))
}

/// One `<par>` per part, image or video above text, as AOSP Messaging lays out slides.
fn smil(entries: &[Entry]) -> String {
    let slides: String = entries
        .iter()
        .map(|e| {
            let src = xml(&e.location);
            let element = match e.content_type.split('/').next() {
                Some("text") => format!(r#"<text src="{src}" region="Text"/>"#),
                Some("image") => format!(r#"<img src="{src}" region="Image"/>"#),
                Some("video") => format!(r#"<video src="{src}" region="Image"/>"#),
                Some("audio") => format!(r#"<audio src="{src}"/>"#),
                _ => format!(r#"<ref src="{src}"/>"#),
            };
            format!(r#"<par dur="5000ms">{element}</par>"#)
        })
        .collect();
    let image = r#"<region id="Image" fit="meet" top="0" left="0" height="80%" width="100%"/>"#;
    let text = r#"<region id="Text" fit="meet" top="80%" left="0" height="20%" width="100%"/>"#;
    format!("<smil><head><layout><root-layout/>{image}{text}</layout></head><body>{slides}</body></smil>")
}

fn xml(value: &str) -> String {
    value.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;")
}

/// Writes WSP-encoded values (WAP-230-WSP §8.4).
#[derive(Default)]
struct Writer(Vec<u8>);

impl Writer {
    fn octets(&mut self, bytes: &[u8]) -> &mut Self {
        self.0.extend(bytes);
        self
    }

    fn uintvar(&mut self, value: usize) -> &mut Self {
        let mut shift = 28;
        while shift > 0 && value >> shift == 0 {
            shift -= 7;
        }
        while shift > 0 {
            self.0.push((value >> shift) as u8 & 0x7F | 0x80);
            shift -= 7;
        }
        self.0.push(value as u8 & 0x7F);
        self
    }

    /// Text-string; a leading Quote (127) marks text whose first byte is 128 or more.
    fn text(&mut self, value: &str) -> &mut Self {
        if value.as_bytes().first().is_some_and(|b| !b.is_ascii()) {
            self.0.push(127);
        }
        self.octets(value.as_bytes()).octets(&[0])
    }

    fn quoted(&mut self, value: &str) -> &mut Self {
        self.octets(b"\"").octets(value.as_bytes()).octets(&[0])
    }

    /// Short-integer when it fits in 7 bits, else Long-integer.
    fn integer(&mut self, value: i64) -> &mut Self {
        if (0..=127).contains(&value) {
            return self.octets(&[0x80 | value as u8]);
        }
        let raw = value.to_be_bytes();
        let raw = &raw[value.leading_zeros() as usize / 8..];
        self.octets(&[raw.len() as u8]).octets(raw)
    }

    /// Plain Text-string for ASCII; otherwise Value-length, charset UTF-8 and the text.
    fn encoded_string(&mut self, value: &str) -> &mut Self {
        if value.is_ascii() {
            return self.text(value);
        }
        self.length_prefixed(|w| {
            w.integer(UTF_8).text(value);
        })
    }

    /// A well-known short-integer code, or the media type as text.
    fn media(&mut self, kind: &str) -> &mut Self {
        match CONTENT_TYPES.iter().position(|t| *t == kind) {
            Some(code) => self.integer(code as i64),
            None => self.text(kind),
        }
    }

    /// Writes what [write] adds behind its Value-length.
    fn length_prefixed(&mut self, write: impl FnOnce(&mut Writer)) -> &mut Self {
        let mut inner = Writer::default();
        write(&mut inner);
        if inner.0.len() <= 30 {
            self.0.push(inner.0.len() as u8);
        } else {
            self.octets(&[31]).uintvar(inner.0.len());
        }
        self.octets(&inner.0)
    }
}
