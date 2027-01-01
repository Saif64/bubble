//! How arguments and answers cross to Kotlin (`Rust.kt` holds the other side). Every value starts with a byte that is
//! 0 for null and 1 for a value. Numbers are eight bytes, big-endian; text and bytes follow their length; a list is
//! its count and its values. Text comes in as UTF-16, which keeps a broken emoji one character long, and goes out as
//! UTF-8.

use std::ops::Range;

/// 255 parts of 153 characters. An MMS can hold far more text, and some readings take the square of its length.
const LONGEST_SMS: usize = 255 * 153;

/// Reads the arguments. `None` means null or malformed; every length is checked.
pub struct Args<'a>(pub &'a [u8]);

impl<'a> Args<'a> {
    fn take(&mut self, count: usize) -> Option<&'a [u8]> {
        let (taken, rest) = self.0.split_at_checked(count)?;
        self.0 = rest;
        Some(taken)
    }

    pub fn long(&mut self) -> Option<i64> {
        if self.take(1)? == [0] {
            return None;
        }
        Some(i64::from_be_bytes(self.take(8)?.try_into().ok()?))
    }

    pub fn flag(&mut self) -> Option<bool> {
        self.long().map(|n| n != 0)
    }

    pub fn bytes(&mut self) -> Option<&'a [u8]> {
        let length = self.long()?;
        self.take(usize::try_from(length).ok()?)
    }

    /// A text to read, as far as the longest SMS would go.
    pub fn text(&mut self) -> Option<String> {
        self.text_up_to(LONGEST_SMS)
    }

    pub fn whole_text(&mut self) -> Option<String> {
        self.text_up_to(usize::MAX)
    }

    fn text_up_to(&mut self, limit: usize) -> Option<String> {
        let units: Vec<u16> = self.bytes()?.as_chunks().0.iter().take(limit).map(|&b| u16::from_be_bytes(b)).collect();
        Some(String::from_utf16_lossy(&units))
    }

    pub fn list<T>(&mut self, mut read: impl FnMut(&mut Self) -> Option<T>) -> Option<Vec<T>> {
        let count = usize::try_from(self.long()?).ok()?;
        (0..count).map(|_| read(self)).collect()
    }
}

/// A value that may be missing: a flag, and the value after it.
pub fn maybe<T>(a: &mut Args, read: impl FnOnce(&mut Args) -> Option<T>) -> Option<Option<T>> {
    if a.flag()? { read(a).map(Some) } else { Some(None) }
}

/// The part of [text] between two places that Kotlin counts in UTF-16, or None when it is empty or outside the text.
pub fn part(text: &str, from: i64, to: i64) -> Option<Range<usize>> {
    let byte = |place: i64| {
        let mut units = 0;
        let start = text.char_indices().find(|(_, c)| {
            let found = units >= place;
            units += c.len_utf16() as i64;
            found
        });
        start.map_or(text.len(), |(at, _)| at)
    };
    let part = byte(from)..byte(to);
    (part.start < part.end).then_some(part)
}

/// Writes an answer.
#[derive(Default)]
pub struct Answer(pub Vec<u8>);

impl Answer {
    pub fn long(mut self, value: impl Into<Option<i64>>) -> Self {
        match value.into() {
            None => self.0.push(0),
            Some(n) => {
                self.0.push(1);
                self.0.extend(n.to_be_bytes());
            }
        }
        self
    }

    pub fn flag(self, value: bool) -> Self {
        self.long(i64::from(value))
    }

    pub fn bytes(self, value: Option<&[u8]>) -> Self {
        let mut this = self.long(value.map(|b| b.len() as i64));
        this.0.extend(value.unwrap_or_default());
        this
    }

    pub fn text(self, value: Option<&str>) -> Self {
        self.bytes(value.map(str::as_bytes))
    }

    pub fn list<T>(self, items: &[T], write: impl Fn(Self, &T) -> Self) -> Self {
        items.iter().fold(self.long(items.len() as i64), write)
    }

    pub fn done(self) -> Option<Vec<u8>> {
        Some(self.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_back_what_it_wrote() {
        let sent = Answer::default().long(-5).long(None).flag(true).bytes(Some(&[1, 2])).0;
        let mut args = Args(&sent);
        assert_eq!(args.long(), Some(-5));
        assert_eq!(args.long(), None);
        assert_eq!(args.flag(), Some(true));
        assert_eq!(args.bytes(), Some(&[1u8, 2][..]));
        assert_eq!(args.long(), None);
    }

    #[test]
    fn a_length_past_the_end_or_below_zero_reads_as_nothing() {
        for length in [3, -1, i64::MAX] {
            let mut sent = Answer::default().long(length).0;
            sent.extend([0, 65]);
            assert_eq!(Args(&sent).text(), None);
            assert_eq!(Args(&sent).list(|a| a.long()), None);
        }
    }

    #[test]
    fn a_part_after_an_emoji_or_bangla_is_found() {
        let text = "🍕 ৳১,২০০ ok";
        // The pizza is two UTF-16 units and four bytes.
        assert_eq!(&text[part(text, 3, 9).unwrap()], "৳১,২০০");
        assert_eq!((part(text, 40, 50), part(text, 5, 5)), (None, None));
    }

    #[test]
    fn half_an_emoji_stays_one_character() {
        let sent = Answer::default().bytes(Some(&[0xD8, 0x3D, 0, 0x3F])).0;
        assert_eq!(Args(&sent).text().as_deref(), Some("\u{FFFD}?"));
    }
}
