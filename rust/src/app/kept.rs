//! What is kept while Android has thrown Bubble out of memory: where every list and page was left, and what a chat
//! remembers itself. Anything that no longer makes sense by then is as it is on a first look.

use super::{App, Page};
use crate::ui::build::Ui;
use crate::ui::lists::Left;
use crate::wire::{Answer, Args};

/// What [again] brings back.
pub fn keep(app: &App, ui: &Ui) -> Vec<u8> {
    let chats: Vec<_> =
        app.stack.iter().filter_map(|o| if let Page::Chat(chat) = &o.page { Some((o.id, chat.keep())) } else { None }).collect();
    Answer::default()
        .list(&ui.left(), |out, (id, route, left)| {
            let (kind, value, key) = match *left {
                Left::List { key, off } => (0, off, key),
                Left::Page(at) => (1, at, 0),
                Left::Tab(tab) => (2, tab as f32, 0),
            };
            out.long(*id as i64).long(*route as i64).long(kind).long((value * 1000.0) as i64).long(key as i64)
        })
        .list(&chats, |out, (route, chat)| out.long(*route as i64).bytes(Some(chat)))
        .0
}

pub fn again(app: &mut App, ui: &mut Ui, a: &mut Args) -> Option<()> {
    let places = a.list(|a| {
        let (id, route, kind) = (a.long()? as u64, a.long()? as u64, a.long()?);
        let (value, key) = (a.long()? as f32 / 1000.0, a.long()? as u64);
        let left = match kind {
            0 => Left::List { key, off: value },
            1 => Left::Page(value),
            _ => Left::Tab(value.max(0.0) as usize),
        };
        Some((id, route, left))
    })?;
    for (id, route, left) in places {
        ui.leave(id, route, left);
    }
    app.kept = a.list(|a| Some((a.long()? as u64, a.bytes()?.to_vec())))?;
    Some(())
}
