//! Quick replies: tap to change one, drag it by its grip, swipe it away.

use super::{Said, Settings, act, page};
use crate::app::kit::{self, Box1, Typed};
use crate::app::{App, Page, Val, swipe, words};
use crate::ui::Act;
use crate::ui::build::{Action, FieldKind, Ui};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::{Drag, Phase};
use crate::ui::style::{Cross, Role, st};
use crate::ui::text::ty;
use std::rc::Rc;

/// How high a row is: how far a reply is dragged to change place with the next.
const ROW: f32 = 42.0;

/// A reply on its way to another place.
struct Moving {
    from: usize,
    now: usize,
    /// How far the finger went.
    by: f32,
}

#[derive(Default)]
pub(super) struct Replies {
    pub items: Vec<String>,
    /// The one being changed; the one after the last is new.
    editing: Option<usize>,
    words: Typed,
    moving: Option<Moving>,
}

fn change(app: &mut App, route: u64, how: impl FnOnce(&mut Replies)) {
    if let Some(Page::Settings(page)) = app.page_mut(route) {
        how(&mut page.replies);
    }
}

fn changes(ui: &Ui, how: impl Fn(&mut Replies) + 'static) -> Act {
    let route = ui.route;
    (move |app: &mut App, _: &mut Ui| change(app, route, &how)).into()
}

/// Opens reply [at] to be changed, or a new one.
fn edit(ui: &Ui, at: usize) -> Act {
    changes(ui, move |all| {
        all.editing = Some(at);
        all.words = Typed { text: all.items.get(at).cloned().unwrap_or_default(), version: all.words.version + 1 };
    })
}

/// Held, then dragged: the others make way at once, and the new order is kept when it is let go.
fn grip(ui: &mut Ui, at: usize) {
    let (route, step) = (ui.route, ui.env.px(ROW));
    let drag = Drag::new(None, move |app: &mut App, _: &mut Ui, p| {
        let mut done = None;
        change(app, route, |all| match p.phase {
            Phase::Start => all.moving = Some(Moving { from: at, now: at, by: 0.0 }),
            Phase::Move => {
                let last = all.items.len().saturating_sub(1);
                let Some(m) = &mut all.moving else { return };
                m.by += p.dy;
                let to = (m.from as f32 + (m.by / step).round()).clamp(0.0, last as f32) as usize;
                if to != m.now {
                    let reply = all.items.remove(m.now);
                    all.items.insert(to, reply);
                    m.now = to;
                }
            }
            Phase::End | Phase::Cancel => done = all.moving.take().filter(|m| m.from != m.now),
        });
        if let Some(m) = done {
            app.say(route, Said::Move as i64, vec![Val::N(m.from as i64), Val::N(m.now as i64)]);
        }
    });
    let color = ui.look.muted;
    ui.icon(Icon::Grip, 20.0, color, st().drag(drag.held()).role(Role::Image).label(words::QUICK_REPLIES_MOVE));
}

impl Replies {
    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        page(ui, words::QUICK_REPLIES_TITLE, false, |ui| {
            ui.stack(st().wide().p(0.0, 0.0, 9.0, 8.0), |ui| {
                let add = edit(ui, self.items.len());
                kit::round_button(ui, Icon::Plus, words::QUICK_REPLIES_ADD, 38.0, 18.0, st().at(Cross::End, Cross::Start), add);
            });
            kit::group(ui, 12.0, |ui| {
                for (i, reply) in self.items.iter().enumerate() {
                    let erase = act(ui, Said::Erase, vec![Val::N(i as i64)]);
                    let left = swipe::look(ui, swipe::DELETE).map(|look| (look, erase));
                    let (tap, last) = (edit(ui, i), i + 1 == self.items.len());
                    swipe::row(ui, None, left, |ui| {
                        ui.col(st().wide().bg(c.surface).click(tap).role(Role::Button), |ui| {
                            ui.row(st().wide().min_h(ROW).px2(12.0, 0.0).gap(10.0).mid(), |ui| {
                                grip(ui, i);
                                ui.text(reply.as_str(), ty(14.0, c.text).lines(2), st().grow().my(8.0));
                            });
                            if !last {
                                ui.rule(0.0, c.separator, st());
                            }
                        });
                    });
                }
            });
            kit::note(ui, words::QUICK_REPLIES_NOTE, st());
        });
        if let Some(at) = self.editing {
            self.sheet(ui, at);
        }
    }

    fn sheet(&self, ui: &mut Ui, at: usize) {
        let (c, route) = (ui.look, ui.route);
        let close = changes(ui, |all| all.editing = None);
        kit::sheet(ui, Some(words::QUICK_REPLIES_ONE), 24.0, close.clone(), |ui| {
            let s = st().wide().m(12.0, 0.0, 12.0, 12.0).round(22.0).px2(14.0, 12.0);
            ui.stack(kit::floating(ui, s), |ui| {
                let typed = Box1 {
                    name: hash::name("reply"),
                    look: ty(14.0, c.text).one(),
                    hint: "",
                    kind: FieldKind::Message,
                    action: Action::None,
                    focus: false,
                    on_text: Rc::new(move |app, _, text| change(app, route, |all| all.words.text = text.to_owned())),
                    on_action: None,
                };
                kit::one_line(ui, &self.words, typed, st().wide());
            });
            let text = self.words.text.trim().to_owned();
            let save = move |app: &mut App, ui: &mut Ui| {
                if !text.is_empty() {
                    app.say(route, Said::Write as i64, vec![Val::N(at as i64), Val::T(text.clone())]);
                }
                (close.0)(app, ui);
            };
            kit::primary(ui, words::SCHEDULE_SAVE, c.accent, c.on_accent, true, st().mx(16.0), save);
        });
    }
}

impl Settings {
    /// Whether a reply is being dragged: what Kotlin says meanwhile waits.
    pub(super) fn dragging(&self) -> bool {
        self.replies.moving.is_some()
    }
}
