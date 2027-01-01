//! Every text that waits to go out.

use super::look::RED;
use super::sheets::{self, Later};
use super::{Val, kit, swipe, tells, words};
use crate::ui::Act;
use crate::ui::build::Ui;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::Lay;
use crate::ui::style::st;
use crate::ui::text::ty;
use crate::wire::{Args, maybe};

/// What happened here (`ScheduledPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    Edit,
    /// Swiped away: asks first.
    Cancel,
    Confirm,
    Dismiss,
}

#[derive(Debug)]
struct Waiting {
    id: i64,
    name: String,
    time: String,
    body: String,
    failed: bool,
}

#[derive(Default)]
pub struct Scheduled {
    /// None until they are read.
    items: Option<Vec<Waiting>>,
    later: Option<Later>,
    /// One is about to be cancelled.
    asking: bool,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

impl Scheduled {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.items = maybe(a, |a| {
            a.list(|a| Some(Waiting { id: a.long()?, name: a.text()?, time: a.text()?, body: a.text()?, failed: a.flag()? }))
        })?;
        self.later = maybe(a, Later::read)?;
        self.asking = a.flag()?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let (env, c) = (ui.env, ui.look);
        ui.col(st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), 0.0), |ui| {
            let back = act(ui, Said::Back, vec![]);
            kit::page_bar(ui, None, back);
            ui.text(words::SCHEDULE_LIST_TITLE, ty(30.0, c.text).extra().spacing(-0.5), st().m(16.0, 4.0, 0.0, 8.0).heading());
            let Some(items) = &self.items else { return };
            if items.is_empty() {
                return kit::empty(ui, Icon::Scheduled, words::SCHEDULE_EMPTY_TITLE, words::SCHEDULE_EMPTY_BODY);
            }
            let lay = Lay { count: items.len() + 1, after: env.floor(), lively: true, ..Lay::default() };
            let key = |i: usize| items.get(i).map_or(hash::name("note"), |w| hash::add(hash::name("waiting"), w.id as u64));
            ui.list(hash::name("rows"), st().wide().grow(), lay, key, |ui, i| match items.get(i) {
                Some(waiting) => waiting.view(ui),
                None => kit::note(ui, words::SCHEDULE_LIST_NOTE, st()),
            });
        });
        if let Some(later) = &self.later {
            sheets::later(ui, later);
        }
        if self.asking {
            let (yes, no) = (act(ui, Said::Confirm, vec![]), act(ui, Said::Dismiss, vec![]));
            kit::confirm(ui, words::SCHEDULE_DELETE_MESSAGE, words::SCHEDULE_DELETE_ACTION, words::ACTION_CANCEL, yes, no);
        }
    }
}

impl Waiting {
    fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let cancel = act(ui, Said::Cancel, vec![Val::N(self.id)]);
        let left = swipe::look(ui, swipe::DELETE).map(|look| (look, cancel));
        let edit = act(ui, Said::Edit, vec![Val::N(self.id)]);
        swipe::row(ui, None, left, |ui| {
            ui.stack(st().wide().bg(c.background).p(12.0, 0.0, 12.0, 10.0), |ui| {
                ui.col(st().wide().round(18.0).clip().bg(c.surface).click(edit).px2(14.0, 12.0), |ui| {
                    ui.row(st().wide().gap(4.0).mid(), |ui| {
                        ui.text(self.name.as_str(), ty(14.0, c.text).bold().one(), st().grow());
                        let color = if self.failed { RED } else { c.accent };
                        ui.icon(Icon::Clock, 12.0, color, st());
                        ui.text(self.time.as_str(), ty(12.0, color).bold(), st());
                    });
                    ui.text(self.body.as_str(), ty(13.0, c.second), st().mt(4.0));
                });
            });
        });
    }
}
