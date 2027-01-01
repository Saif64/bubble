//! What a chat shows, as `ChatWire.kt` writes it: in parts, so typing a letter doesn't send the texts again.

use crate::app::kit::Typed;
use crate::app::sheets::Later;
use crate::ui::color::Color;
use crate::ui::hash;
use crate::wire::{Args, maybe};
use std::ops::Range;

/// The bars, and what is being written.
#[derive(Clone, Default, Debug)]
pub struct Head {
    pub thread: i64,
    pub title: String,
    pub photo: Option<String>,
    /// It can be called, and answered with a quick reply.
    pub callable: bool,
    pub group: bool,
    /// The SIM it sends from, on a phone with two: its slot and its name.
    pub sim: Option<(i64, String)>,
    pub can_send: bool,
    /// Used, out of, and how many texts it takes, once it is more than one.
    pub parts: Option<[i64; 3]>,
    pub attached: Option<Attached>,
    pub replies: Vec<String>,
    /// The colour the user gave this person's chat.
    pub own: Option<Color>,
    pub paper: Paper,
}

#[derive(Clone, Default, Debug)]
pub struct Attached {
    pub from: String,
    pub image: bool,
}

/// What is behind the messages.
#[derive(Clone, Default, Debug)]
pub struct Paper {
    /// 0 nothing, 1 to 4 a gradient, 5 a photo.
    pub choice: i64,
    pub dim: f32,
    pub photo: Option<String>,
}

impl Paper {
    pub fn read(a: &mut Args) -> Option<Paper> {
        Some(Paper { choice: a.long()?, dim: a.long()? as f32 / 1000.0, photo: a.text() })
    }
}

pub fn attached(a: &mut Args) -> Option<Attached> {
    Some(Attached { from: a.text()?, image: a.flag()? })
}

pub fn parts(a: &mut Args) -> Option<[i64; 3]> {
    Some([a.long()?, a.long()?, a.long()?])
}

impl Head {
    pub fn read(a: &mut Args, draft: &mut Typed) -> Option<Head> {
        let head = Head {
            thread: a.long()?,
            title: a.text()?,
            photo: a.text(),
            callable: a.flag()?,
            group: a.flag()?,
            sim: maybe(a, |a| Some((a.long()?, a.text()?)))?,
            can_send: a.flag()?,
            parts: maybe(a, parts)?,
            attached: maybe(a, attached)?,
            replies: a.list(Args::text)?,
            own: a.long().map(|c| Color(c as u32)),
            paper: Paper::read(a)?,
        };
        draft.read(a)?;
        Some(head)
    }
}

/// How a text is doing.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Status {
    #[default]
    Fine,
    Waiting,
    Failed,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum File {
    Image,
    Card,
    Other,
}

#[derive(Clone, Default, Debug)]
pub struct Bubble {
    pub id: i64,
    pub text: String,
    pub out: bool,
    pub tail: bool,
    pub gap: bool,
    pub status: Status,
    pub reaction: Option<String>,
    pub files: Vec<(String, File)>,
    pub to_fetch: bool,
    /// Where the amount is in the text, and the amount.
    pub amount: Option<(Range<usize>, i64)>,
    /// Where the links are, and where each goes.
    pub links: Vec<(Range<usize>, String)>,
    pub reminded: bool,
}

/// A line of the thread, already decided: this only draws it.
#[derive(Clone, Debug)]
pub enum Row {
    Stamp { text: String, first: bool },
    Bubble(Box<Bubble>),
    Delivered { sim: Option<i64> },
    Failed { id: i64 },
    Scheduled { id: i64, text: String, time: String, failed: bool },
    Info { out: bool, entries: Vec<(i64, String)> },
}

/// A row and its name for good.
#[derive(Clone, Debug)]
pub struct Keyed {
    pub key: u64,
    pub row: Row,
}

/// The place in bytes of a place Kotlin counts in UTF-16.
struct Places<'a> {
    text: &'a str,
}

impl Places<'_> {
    fn byte(&self, unit: i64) -> usize {
        let mut units = 0;
        for (at, c) in self.text.char_indices() {
            if units >= unit {
                return at;
            }
            units += c.len_utf16() as i64;
        }
        self.text.len()
    }

    /// From one place to the one after the last, or None outside the text.
    fn range(&self, from: i64, to: i64) -> Option<Range<usize>> {
        let range = self.byte(from)..self.byte(to);
        (range.start < range.end).then_some(range)
    }
}

pub fn rows(a: &mut Args) -> Option<Vec<Keyed>> {
    a.list(|a| {
        let (kind, id) = (a.long()?, a.long()?);
        let row = match kind {
            0 => Row::Stamp { text: a.text()?, first: a.flag()? },
            1 => Row::Bubble(Box::new(bubble(a, id)?)),
            2 => Row::Delivered { sim: a.long() },
            3 => Row::Failed { id },
            4 => Row::Scheduled { id, text: a.text()?, time: a.text()?, failed: a.flag()? },
            _ => Row::Info { out: a.flag()?, entries: a.list(|a| Some((a.long()?, a.text()?)))? },
        };
        Some(Keyed { key: hash::add(hash::add(hash::start(), kind as u64), id as u64), row })
    })
}

fn bubble(a: &mut Args, id: i64) -> Option<Bubble> {
    let text = a.whole_text()?;
    let (out, tail, gap) = (a.flag()?, a.flag()?, a.flag()?);
    let status = [Status::Fine, Status::Waiting, Status::Failed][(a.long()?.clamp(0, 2)) as usize];
    let reaction = a.text();
    let files = a.list(|a| Some((a.text()?, [File::Image, File::Card, File::Other][a.long()?.clamp(0, 2) as usize])))?;
    let to_fetch = a.flag()?;
    let places = Places { text: &text };
    let amount = maybe(a, |a| Some((a.long()?, a.long()?, a.long()?)))?;
    let amount = amount.and_then(|(from, to, minor)| Some((places.range(from, to)?, minor)));
    let links = a.list(|a| Some((a.long()?, a.long()?, a.text()?)))?;
    let links = links.into_iter().filter_map(|(from, to, target)| Some((places.range(from, to)?, target))).collect();
    let reminded = a.flag()?;
    Some(Bubble { id, out, tail, gap, status, reaction, files, to_fetch, amount, links, reminded, text })
}

/// The message that was pressed long.
#[derive(Clone, Default, Debug)]
pub struct Menu {
    pub id: i64,
    pub text: String,
    pub out: bool,
    pub code: bool,
    pub amount: bool,
    pub reminded: bool,
    /// The bar's reactions: the six tapbacks, or the others.
    pub reactions: Vec<String>,
}

/// What opens over the chat.
#[derive(Clone, Default, Debug)]
pub struct Over {
    pub menu: Option<Menu>,
    pub deleting: bool,
    pub asking: bool,
    /// The question about a code that has just come.
    pub code: Option<String>,
    /// The quick times to be reminded at.
    pub remind: Option<Vec<(i64, String)>>,
    pub later: Option<Later>,
}

impl Over {
    pub fn read(a: &mut Args) -> Option<Over> {
        Some(Over {
            menu: maybe(a, |a| {
                Some(Menu {
                    id: a.long()?,
                    text: a.whole_text()?,
                    out: a.flag()?,
                    code: a.flag()?,
                    amount: a.flag()?,
                    reminded: a.flag()?,
                    reactions: a.list(Args::text)?,
                })
            })?,
            deleting: a.flag()?,
            asking: a.flag()?,
            code: a.text(),
            remind: maybe(a, |a| a.list(|a| Some((a.long()?, a.text()?))))?,
            later: maybe(a, Later::read)?,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_place_after_an_emoji_or_bangla_is_found() {
        let places = Places { text: "🍕 ৳১,২০০ ok" };
        // The pizza is two UTF-16 units and four bytes.
        assert_eq!(&places.text[places.range(3, 9).unwrap()], "৳১,২০০");
        assert_eq!(places.range(40, 50), None);
        assert_eq!(places.range(5, 5), None);
    }
}
