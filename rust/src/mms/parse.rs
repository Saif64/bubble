//! Reads the PDUs Bubble receives (OMA-TS-MMS_ENC §6): `m-notification-ind` from the WAP push and `m-retrieve-conf`
//! from `SmsManager.downloadMultimediaMessage`. Every read is checked against the end; `None` means malformed.

use super::constants::*;
use super::{Part, UTF_8, decode};

#[derive(Debug, PartialEq)]
pub enum Pdu {
    /// A new MMS is waiting at [location].
    Notification { transaction: String, location: String, from: Option<String>, subject: Option<String>, size: Option<i64> },
    /// A downloaded MMS. Group members are [from] plus [to] and [cc]; one of them is this phone's own number.
    Retrieved {
        transaction: Option<String>,
        message: Option<String>,
        from: Option<String>,
        to: Vec<String>,
        cc: Vec<String>,
        subject: Option<String>,
        /// Seconds since the epoch, as the MMSC stamped it.
        date: Option<i64>,
        content_type: String,
        parts: Vec<Part>,
    },
}

/// The parsed PDU, or `None` when it is malformed or of another message type.
pub fn parse(pdu: &[u8]) -> Option<Pdu> {
    let mut r = Reader { bytes: pdu, pos: 0 };
    if r.byte()? != MESSAGE_TYPE {
        return None;
    }
    let kind = r.byte()?;
    if kind != TYPE_NOTIFICATION_IND && kind != TYPE_RETRIEVE_CONF {
        return None;
    }
    let (mut transaction, mut location, mut message, mut from, mut subject) = (None, None, None, None, None);
    let (mut size, mut date, mut content) = (None, None, None);
    let (mut to, mut cc) = (Vec::new(), Vec::new());
    // Content-Type is the last header; the body follows it.
    while r.has_more() && content.is_none() {
        match r.byte()? {
            TRANSACTION_ID => transaction = Some(r.text()?),
            CONTENT_LOCATION => location = Some(r.text()?),
            MESSAGE_ID => message = Some(r.text()?),
            FROM => from = r.sender()?,
            SUBJECT => subject = Some(r.encoded_string()?),
            MESSAGE_SIZE => size = Some(r.integer()?),
            DATE => date = Some(r.integer()?),
            TO => to.push(address(r.encoded_string()?)),
            CC => cc.push(address(r.encoded_string()?)),
            CONTENT_TYPE => content = Some(r.content_type()?),
            other => r.skip_header(other)?,
        }
    }
    if kind == TYPE_NOTIFICATION_IND {
        return Some(Pdu::Notification { transaction: transaction?, location: location?, from, subject, size });
    }
    let content = content?;
    let parts = if content.media.starts_with("application/vnd.wap.multipart.") || content.media.starts_with("multipart/") {
        r.multipart()?
    } else {
        let data = r.bytes(r.remaining())?.to_vec();
        vec![Part { content_type: content.media.clone(), data, charset: content.charset, name: content.name, ..Part::default() }]
    };
    Some(Pdu::Retrieved { transaction, message, from, to, cc, subject, date, content_type: content.media, parts })
}

/// "+8801700000000/TYPE=PLMN" → "+8801700000000".
fn address(raw: String) -> String {
    const TYPE: &[u8] = b"/TYPE=";
    match raw.as_bytes().windows(TYPE.len()).position(|w| w.eq_ignore_ascii_case(TYPE)) {
        Some(at) => raw[..at].to_string(),
        None => raw,
    }
}

struct ContentType {
    media: String,
    charset: i64,
    name: Option<String>,
}

/// Reads WSP-encoded values (WAP-230-WSP §8.4).
struct Reader<'a> {
    bytes: &'a [u8],
    pos: usize,
}

impl<'a> Reader<'a> {
    fn has_more(&self) -> bool {
        self.pos < self.bytes.len()
    }

    fn remaining(&self) -> usize {
        self.bytes.len() - self.pos
    }

    fn peek(&self) -> Option<u8> {
        self.bytes.get(self.pos).copied()
    }

    fn byte(&mut self) -> Option<u8> {
        let b = self.peek()?;
        self.pos += 1;
        Some(b)
    }

    fn bytes(&mut self, count: usize) -> Option<&'a [u8]> {
        let end = self.end(count)?;
        let read = &self.bytes[self.pos..end];
        self.pos = end;
        Some(read)
    }

    /// The end of a value that is [length] bytes long, checked to lie inside the PDU.
    fn end(&self, length: usize) -> Option<usize> {
        (length <= self.remaining()).then(|| self.pos + length)
    }

    /// Moves to [end], failing if a value read past it.
    fn finish(&mut self, end: usize) -> Option<()> {
        if self.pos > end {
            return None;
        }
        self.pos = end;
        Some(())
    }

    fn uintvar(&mut self) -> Option<usize> {
        let mut value = 0u64;
        for _ in 0..5 {
            let b = self.byte()?;
            value = value << 7 | u64::from(b & 0x7F);
            if b & 0x80 == 0 {
                return (value <= i32::MAX as u64).then_some(value as usize);
            }
        }
        None
    }

    /// Value-length: a short length (0–30), or 31 followed by a uintvar.
    fn value_length(&mut self) -> Option<usize> {
        match self.byte()? {
            b @ 0..=30 => Some(usize::from(b)),
            31 => self.uintvar(),
            _ => None,
        }
    }

    /// Text-string or Quoted-string: up to a NUL, without a leading Quote (127) or quote mark.
    fn text(&mut self) -> Option<String> {
        if matches!(self.peek()?, 127 | b'"') {
            self.pos += 1;
        }
        let rest = &self.bytes[self.pos..];
        let length = rest.iter().position(|&b| b == 0)?;
        self.pos += length + 1;
        Some(decode(UTF_8, &rest[..length]))
    }

    /// Short-integer or Long-integer (up to 8 bytes).
    fn integer(&mut self) -> Option<i64> {
        let first = self.byte()?;
        if first >= 0x80 {
            return Some(i64::from(first & 0x7F));
        }
        if first > 8 {
            return None;
        }
        Some(self.bytes(usize::from(first))?.iter().fold(0, |value, &b| value << 8 | i64::from(b)))
    }

    /// Encoded-string-value: a Text-string, or Value-length, Charset and the text in that charset.
    fn encoded_string(&mut self) -> Option<String> {
        if !matches!(self.peek()?, 1..=31) {
            return self.text();
        }
        let length = self.value_length()?;
        let end = self.end(length)?;
        let charset = self.integer()?;
        // Bounded by the length rather than a NUL, so UTF-16 text with zero bytes survives.
        let raw = self.bytes(end.checked_sub(self.pos)?)?;
        let raw = raw.strip_prefix(&[127]).unwrap_or(raw);
        Some(decode(charset, raw.strip_suffix(&[0]).unwrap_or(raw)))
    }

    /// Skips one value of any WSP encoding: length-prefixed, short-integer or text.
    fn skip_value(&mut self) -> Option<()> {
        match self.peek()? {
            0..=31 => {
                let length = self.value_length()?;
                self.bytes(length).map(drop)
            }
            0x80.. => self.byte().map(drop),
            _ => self.text().map(drop),
        }
    }

    /// Skips the value of a header Bubble has no use for; below 128 [first] begins an application header's name.
    fn skip_header(&mut self, first: u8) -> Option<()> {
        if first < 0x80 {
            self.pos -= 1;
            self.text()?;
        }
        self.skip_value()
    }

    /// From: Value-length, then Address-present-token and the address, or Insert-address-token.
    fn sender(&mut self) -> Option<Option<String>> {
        let length = self.value_length()?;
        let end = self.end(length)?;
        let sender = if self.byte()? == ADDRESS_PRESENT { Some(address(self.encoded_string()?)) } else { None };
        self.finish(end)?;
        Some(sender)
    }

    /// Content-type-value: a well-known code, a media type string, or the general form with parameters.
    fn content_type(&mut self) -> Option<ContentType> {
        let bare = |media| Some(ContentType { media, charset: 0, name: None });
        match self.peek()? {
            0x80.. => return bare(well_known(self.integer()?)),
            1..=31 => {}
            _ => return bare(self.text()?),
        }
        let length = self.value_length()?;
        let end = self.end(length)?;
        let media = if matches!(self.peek()?, 0..=30 | 0x80..) { well_known(self.integer()?) } else { self.text()? };
        let (mut charset, mut name) = (0, None);
        while self.pos < end {
            match self.byte()? {
                P_CHARSET if matches!(self.peek()?, 32..=127) => {
                    charset = if self.text()?.eq_ignore_ascii_case("utf-8") { UTF_8 } else { 0 };
                }
                P_CHARSET => charset = self.integer()?,
                P_NAME | P_NAME_V14 | P_FILENAME | P_FILENAME_V14 if name.is_none() => name = Some(self.text()?),
                other => self.skip_header(other)?,
            }
        }
        self.finish(end)?;
        Some(ContentType { media, charset, name })
    }

    /// Multipart body (WAP-230-WSP §8.5): a count, then headers length, data length, headers and data per part.
    fn multipart(&mut self) -> Option<Vec<Part>> {
        let count = self.uintvar()?;
        // Each part takes at least three bytes, which also stops a huge count from allocating.
        if count > self.remaining() / 3 {
            return None;
        }
        (0..count).map(|_| self.part()).collect()
    }

    fn part(&mut self) -> Option<Part> {
        let headers_length = self.uintvar()?;
        let data_length = self.uintvar()?;
        let headers_end = self.end(headers_length)?;
        let content = self.content_type()?;
        let (mut content_id, mut content_location) = (None, None);
        while self.pos < headers_end {
            match self.byte()? {
                H_CONTENT_ID => content_id = Some(self.text()?),
                H_CONTENT_LOCATION => content_location = Some(self.text()?),
                other => self.skip_header(other)?,
            }
        }
        self.finish(headers_end)?;
        let data = self.bytes(data_length)?.to_vec();
        Some(Part { content_type: content.media, data, charset: content.charset, name: content.name, content_id, content_location })
    }
}

fn well_known(code: i64) -> String {
    usize::try_from(code).ok().and_then(|i| CONTENT_TYPES.get(i)).unwrap_or(&"application/octet-stream").to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The Kotlin reader took the second name for a header and refused the message.
    #[test]
    fn a_part_may_have_two_names() {
        let mut pdu = vec![MESSAGE_TYPE, TYPE_RETRIEVE_CONF, CONTENT_TYPE, 0xA3, 1];
        let content = [&[0x9E, P_NAME][..], b"a.jpg\0", &[P_FILENAME], b"b.jpg\0"].concat();
        pdu.extend([content.len() as u8 + 1, 2, content.len() as u8]);
        pdu.extend([&content[..], &[7, 8]].concat());
        let Some(Pdu::Retrieved { parts, .. }) = parse(&pdu) else { panic!("refused") };
        assert_eq!((parts[0].name.as_deref(), &parts[0].data[..]), (Some("a.jpg"), &[7, 8][..]));
    }

    /// Anyone can send any bytes; each must be read or refused, never crash.
    #[test]
    fn no_bytes_crash_it() {
        let mut seed = 0x2545_F491_4F6C_DD1Du64;
        let mut random = || {
            seed ^= seed << 13;
            seed ^= seed >> 7;
            seed ^= seed << 17;
            seed
        };
        for _ in 0..200_000 {
            let mut pdu = vec![MESSAGE_TYPE, if random() % 2 == 0 { TYPE_RETRIEVE_CONF } else { TYPE_NOTIFICATION_IND }];
            for _ in 0..random() % 60 {
                // Half the bytes are ones the format gives a meaning.
                let byte = random() as u8;
                pdu.push(if random() % 2 == 0 {
                    byte
                } else {
                    [0, 1, 2, 31, 127, 0x80, 0x84, 0x85, 0x89, 0x8E, 0x97, 0xA3, 0xB3, 0xC0][byte as usize % 14]
                });
            }
            parse(&pdu);
        }
    }
}
