//! What is hidden, each with a way back, and what stands in for it until the phone's lock is opened (ADR-014).

use super::kit::{self, face};
use super::{Val, tells, words};
use crate::ui::Act;
use crate::ui::build::Ui;
use crate::ui::icons::Icon;
use crate::ui::style::{Main, Role, st};
use crate::ui::text::ty;
use crate::wire::{Args, maybe};

/// What happened here (`HiddenPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    Open,
    Unhide,
}

/// A chat, or a message with all its words.
#[derive(Debug)]
struct Row {
    key: String,
    title: String,
    photo: Option<String>,
    text: String,
    time: String,
}

impl Row {
    fn read(a: &mut Args) -> Option<Row> {
        Some(Row { key: a.text()?, title: a.text()?, photo: a.text(), text: a.whole_text()?, time: a.text()? })
    }
}

/// The chats, then the messages; None until they are read.
#[derive(Default)]
pub struct Hidden(Option<(Vec<Row>, Vec<Row>)>);

impl Hidden {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.0 = maybe(a, |a| Some((a.list(Row::read)?, a.list(Row::read)?)))?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let back = tells(ui, Said::Back as i64, vec![]);
        kit::page(ui, words::FILTER_HIDDEN, true, back, |ui| {
            let Some((chats, messages)) = &self.0 else { return };
            if chats.is_empty() && messages.is_empty() {
                return kit::empty(ui, Icon::EyeOff, words::HIDDEN_EMPTY_TITLE, words::HIDDEN_EMPTY_BODY);
            }
            for (all, title, whole) in [(chats, words::HIDDEN_CHATS, false), (messages, words::HIDDEN_MESSAGES, true)] {
                if !all.is_empty() {
                    kit::section(ui, title, 10.0);
                    kit::group(ui, 12.0, |ui| {
                        for (i, row) in all.iter().enumerate() {
                            row.view(ui, whole);
                            if i + 1 < all.len() {
                                ui.rule(0.0, ui.look.separator, st());
                            }
                        }
                    });
                }
            }
            kit::note(ui, words::HIDDEN_NOTE, st());
        });
    }
}

impl Row {
    /// A chat opens; a message is [whole] here already.
    fn view(&self, ui: &mut Ui, whole: bool) {
        let c = ui.look;
        let tell = |ui: &Ui, what: Said| tells(ui, what as i64, vec![Val::T(self.key.clone())]);
        let mut s = st().wide().p(12.0, 10.0, 0.0, 10.0).gap(10.0).mid();
        if !whole {
            s = s.click(tell(ui, Said::Open)).role(Role::Button);
        }
        ui.row(s, |ui| {
            face(ui, &self.title, self.photo.as_deref(), 36.0, st());
            ui.col(st().grow(), |ui| {
                ui.row(st().wide().gap(8.0), |ui| {
                    ui.text(self.title.as_str(), ty(14.0, c.text).bold().one(), st().grow());
                    ui.text(self.time.as_str(), ty(12.0, c.second), st());
                });
                let look = ty(13.0, c.second).line(16.9);
                ui.text(self.text.as_str(), if whole { look } else { look.one() }, st().mt(2.0));
            });
            let unhide = words::hidden_unhide(&self.title);
            let s = st().click(tell(ui, Said::Unhide)).role(Role::Button).label(unhide.as_str()).click_label(unhide.as_str());
            ui.stack(s.pad(14.0), |ui| ui.icon(Icon::Eye, 20.0, c.accent, st()));
        });
    }
}

/// What happened on the locked page (`LockedPage` in `HiddenPage.kt`).
#[derive(Clone, Copy)]
enum Asked {
    Leave,
    Unlock,
}

/// None while it isn't known yet whether it has to be locked: nothing shows then. Otherwise whether the phone has a lock.
#[derive(Default)]
pub struct Locked(Option<bool>);

impl Locked {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.0 = a.flag();
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let (env, c) = (ui.env, ui.look);
        // Back leaves for the inbox: the screens before may be locked as well, and would each ask again.
        let leave: Act = tells(ui, Asked::Leave as i64, vec![]);
        ui.backs.push(leave.clone());
        let s = st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), env.dp(env.floor()));
        let Some(secure) = self.0 else { return ui.bit(s) };
        ui.col(s.main(Main::Between), |ui| {
            ui.col(st().wide(), |ui| {
                ui.stack(st().m(9.0, 10.0, 0.0, 0.0), |ui| {
                    kit::round_button(ui, Icon::Back, words::CHAT_BACK, 38.0, 20.0, st(), leave);
                });
                let body = if secure { words::HIDDEN_LOCKED_BODY } else { words::HIDDEN_NEEDS_LOCK };
                kit::empty(ui, Icon::Lock, words::HIDDEN_LOCKED_TITLE, body);
            });
            let unlock = tells(ui, Asked::Unlock as i64, vec![]);
            let label = if secure { words::HIDDEN_UNLOCK } else { words::HIDDEN_SET_LOCK };
            kit::primary(ui, label, c.accent, c.on_accent, true, st().m(20.0, 24.0, 20.0, 24.0), unlock);
        });
    }
}
