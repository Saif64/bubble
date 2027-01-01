//! The lines of a chat.

use super::data::{Bubble, File, Row, Status};
use super::{Chat, Said, act, change};
use crate::app::kit::{self, sp};
use crate::app::look::RED;
use crate::app::{Val, sheets, words};
use crate::ui::build::{Axis, Fit, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::{Drag, Phase};
use crate::ui::style::{Cross, Main, Moved, OnPoint, Role, Shape, Style, pt, st};
use crate::ui::text::{Span, Type, Words, ty};
use std::cell::Cell;
use std::rc::Rc;

/// Words inside the thread are set at 1.3 lines.
fn threaded(size: f32, color: Color) -> Type {
    ty(size, color).line(size * 1.3)
}

/// How a bubble is drawn.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Look {
    #[default]
    Normal,
    /// On its way, or not delivered.
    Dimmed,
    /// Waiting for its time: dashed.
    Scheduled,
}

/// A bubble's words and what is on them.
#[derive(Default)]
pub struct Spoken<'a> {
    pub text: &'a str,
    pub out: bool,
    pub tail: bool,
    pub look: Look,
    pub reaction: Option<&'a str>,
    /// How wide the room is that it takes its share of, in pixels.
    pub room: f32,
    pub own: Option<Color>,
    /// The words' own name.
    pub name: Option<u64>,
}

/// The name of a message's bubble, which the long-press menu lifts.
pub fn bubble_name(ui: &Ui, id: i64) -> u64 {
    ui.own(hash::add(hash::name("bubble"), id as u64))
}

/// A rounded bubble; the last of a run keeps a tight corner on its sender's side.
fn bubble_shape(out: bool, tail: bool) -> Shape {
    let round = pt(20.0);
    let tight = if tail { pt(6.0) } else { round };
    Shape::Round([round, round, if out { tight } else { round }, if out { round } else { tight }])
}

/// One bubble, as wide as its words, up to 76% of the room. [spans] marks some of them; [s] adds what a touch does.
pub fn bubble(ui: &mut Ui, b: Spoken, spans: Vec<Span>, s: Style) {
    let c = ui.look;
    let (fill, ink) = if b.out { kit::own_bubble(ui, b.own) } else { (c.incoming, c.text) };
    let room = ui.env.dp(b.room);
    let most = (room * 0.76 + 24.0).min(room);
    // The badge covers neither the bubble before nor this one's words.
    ui.stack(st().pt(if b.reaction.is_some() { 14.0 } else { 0.0 }), |ui| {
        let mut s = s.shape(bubble_shape(b.out, b.tail)).max_w(most).px2(12.0, 7.0);
        let mut ink = ink;
        match b.look {
            Look::Scheduled => {
                s = s.border(1.5, fill).dashed().px2(13.5, 8.5);
                ink = c.soft;
            }
            _ => s = s.bg(fill),
        }
        if b.look == Look::Dimmed {
            s = s.alpha(0.75);
        }
        // A white bubble on the light background needs its edge drawn.
        if !b.out && c.light {
            s = s.border(pt(1.0), c.border);
        }
        ui.stack(s, |ui| {
            if let Some(name) = b.name {
                ui.named(name);
            }
            ui.text(Words { text: b.text.to_owned(), spans }, ty(14.0, ink).line(18.2), st());
        });
        if let Some(emoji) = b.reaction {
            // Hangs past the corner, over the bubble's edge only, and takes no room.
            let x = if b.out { -ui.env.raw(20.0) } else { -ui.env.raw(12.0) };
            let moved = Moved { x, y: -ui.env.raw(14.0), ..Moved::default() };
            let side = if b.out { Cross::Start } else { Cross::End };
            let s = st().size(32.0).afloat().at(side, Cross::Start).circle().bg(c.surface3).border(2.0, c.background);
            ui.stack(s.moved(moved).center(), |ui| {
                ui.text(emoji, ty(13.0, c.text), st());
            });
        }
    });
}

/// A small line under a message, at the right.
fn meta(ui: &mut Ui, text: &str, color: Color, icon: Option<Icon>, s: Style) {
    ui.row(s.wide().p(0.0, 2.0, 4.0, 0.0).gap(4.0).main(Main::End).mid(), |ui| {
        if let Some(icon) = icon {
            ui.icon(icon, 12.0, color, st());
        }
        ui.text(text, threaded(11.0, color), st());
    });
}

impl Chat {
    pub(super) fn row(&self, ui: &mut Ui, row: &Row) {
        let c = ui.look;
        ui.col(st().wide().mx(pt(14.0)), |ui| match row {
            Row::Stamp { text, first } => {
                let text = if *first { words::chat_stamp_first(text) } else { text.clone() };
                ui.text(text, threaded(11.0, c.second).center(), st().wide().m(0.0, 4.0, 0.0, 8.0));
            }
            Row::Bubble(b) => self.message(ui, b),
            Row::Delivered { sim } => {
                let text = sim.map_or(words::CHAT_DELIVERED.to_owned(), |slot| words::chat_delivered_sim(slot));
                meta(ui, &text, c.second, Some(Icon::Delivered), st());
            }
            Row::Failed { id } => {
                let retry = act(ui, Said::Retry, vec![Val::N(*id)]);
                // Grey, not red: the line is an offer, and the badge beside the bubble is red already.
                meta(ui, words::CHAT_FAILED, c.second, None, st().click(retry).role(Role::Button));
            }
            Row::Scheduled { id, text, time, failed } => {
                let edit = act(ui, Said::EditScheduled, vec![Val::N(*id)]);
                ui.col(st().wide().pt(8.0).cross(Cross::End).click(edit).role(Role::Button), |ui| {
                    let b = Spoken { look: Look::Scheduled, ..self.plain(ui, text, true) };
                    bubble(ui, b, vec![], st());
                    ui.bit(st().h(2.0));
                    let (line, color) =
                        if *failed { (words::CHAT_SCHEDULED_FAILED.to_owned(), RED) } else { (words::chat_scheduled(time), c.second) };
                    meta(ui, &line, color, Some(Icon::Clock), st());
                });
            }
            Row::Info { out, entries } => info(ui, *out, entries),
        });
    }

    /// The room a message has across.
    fn room(ui: &Ui) -> f32 {
        ui.env.w - 2.0 * ui.px(pt(14.0))
    }

    pub(super) fn plain<'a>(&self, ui: &Ui, text: &'a str, out: bool) -> Spoken<'a> {
        Spoken { text, out, tail: false, look: Look::Normal, reaction: None, room: Self::room(ui), own: self.head.own, name: None }
    }

    fn message(&self, ui: &mut Ui, b: &Bubble) {
        let c = ui.look;
        let id = b.id;
        let failed = b.status == Status::Failed;
        // A new run starts lower, a failed message lower still.
        let top = match (b.gap, failed) {
            (false, _) => 0.0,
            (true, true) => 10.0,
            (true, false) => 8.0,
        };
        // Swiping a message left shows its info card; a screen reader gets it as an action.
        let info = act(ui, Said::Info, vec![Val::N(id)]);
        let swiped = info.clone();
        let far = -ui.env.raw(48.0);
        let pulled = Cell::new(0.0);
        let drag = Drag::new(Some(Axis::X), move |app, ui, p| match p.phase {
            Phase::Start => pulled.set(0.0),
            Phase::Move => pulled.set(pulled.get() + p.dx),
            Phase::End if pulled.get() < far => (swiped.0)(app, ui),
            _ => {}
        })
        .when(|_, _, by| by < 0.0);
        let side = if b.out { Cross::End } else { Cross::Start };
        ui.stack(st().wide().pt(top).drag(drag).plain().action(words::CHAT_INFO, info), |ui| {
            ui.col(st().at(side, Cross::Start), |ui| {
                let hold = act(ui, Said::LongPress, vec![Val::N(id)]);
                let mut s = st().gap(6.0).mid().long_click(words::CHAT_MORE_ACTIONS, hold);
                if failed {
                    s = s.click(act(ui, Said::Retry, vec![Val::N(id)])).click_label(words::CHAT_RETRY);
                }
                if !b.links.is_empty() {
                    s.touch().click_at = Some(links(ui, b));
                }
                for (_, target) in &b.links {
                    let open = act(ui, Said::OpenLink, vec![Val::N(id), Val::T(target.clone())]);
                    s = s.action(&words::chat_open_link(target), open);
                }
                ui.row(s, |ui| {
                    self.content(ui, b);
                    if failed {
                        let s = st().size(20.0).circle().bg(RED).label(words::CHAT_FAILED_BADGE).center();
                        ui.stack(s, |ui| {
                            ui.text("!", ty(12.0, c.text).w(900), st().silent());
                        });
                    }
                });
                if let Some((_, minor)) = &b.amount {
                    self.copy_chip(ui, id, *minor);
                }
                if b.reminded {
                    meta(ui, words::CHAT_REMINDER_SET, c.second, Some(Icon::Bell), st());
                }
            });
        });
    }

    /// A message's photos and files, then its words; or the offer to fetch an MMS that isn't here yet.
    fn content(&self, ui: &mut Ui, b: &Bubble) {
        let name = bubble_name(ui, b.id);
        let look = if b.status == Status::Fine { Look::Normal } else { Look::Dimmed };
        ui.named(name);
        ui.col(st().cross(if b.out { Cross::End } else { Cross::Start }), |ui| {
            for (i, (from, kind)) in b.files.iter().enumerate() {
                if *kind == File::Image {
                    let photo = from.clone();
                    let view = change(ui, move |chat, _| chat.viewing = Some(photo.clone()));
                    let s = st().w(170.0).h(120.0).mb(2.0).round(pt(20.0)).clip().click(view);
                    sheets::photo(ui, from, 600.0, Fit::Crop, s);
                } else {
                    let open = act(ui, Said::OpenFile, vec![Val::N(b.id), Val::N(i as i64)]);
                    let text = if *kind == File::Card { words::CHAT_CONTACT_CARD } else { words::CHAT_FILE };
                    bubble(ui, Spoken { look, ..self.plain(ui, text, b.out) }, vec![], st().click(open));
                }
            }
            if b.to_fetch {
                let fetch = act(ui, Said::Retry, vec![Val::N(b.id)]);
                let said = Spoken { tail: b.tail, ..self.plain(ui, words::CHAT_MMS_DOWNLOAD, b.out) };
                bubble(ui, said, vec![], st().click(fetch));
            } else if !b.text.is_empty() || b.files.is_empty() {
                let said = Spoken { tail: b.tail, look, reaction: b.reaction.as_deref(), ..self.plain(ui, &b.text, b.out) };
                bubble(ui, Spoken { name: Some(words_name(ui, b.id)), ..said }, spans(ui, b), st());
            }
        });
    }

    /// "Copy ৳1,200" under a received amount; it says Copied once tapped.
    fn copy_chip(&self, ui: &mut Ui, id: i64, minor: i64) {
        let c = ui.look;
        let copied = self.copied.contains(&id);
        let amount = kit::taka(minor);
        let label = if copied { words::chat_copied_amount(&amount) } else { words::chat_copy_amount(&amount) };
        let copy = act(ui, Said::CopyRowAmount, vec![Val::N(id)]);
        let mark = change(ui, move |chat, _| {
            chat.copied.insert(id);
        });
        let s = st().mt(pt(6.0)).circle().bg(c.surface).border(pt(1.0), c.border).press(sheets::then(mark, copy));
        ui.row(s.min_h(pt(32.0)).px2(pt(12.0), 0.0).gap(pt(6.0)).mid(), |ui| {
            ui.icon(if copied { Icon::Check } else { Icon::Copy }, pt(14.0), c.text, st());
            ui.text(label, ty(sp(13.0), c.text).semi(), st());
        });
    }
}

/// A received amount is marked, and links are underlined.
fn spans(ui: &Ui, b: &Bubble) -> Vec<Span> {
    let c = ui.look;
    let mut spans: Vec<Span> = b.links.iter().map(|(at, _)| Span::underlined(at.clone())).collect();
    if let Some((at, _)) = &b.amount {
        spans.push(Span { bg: c.lime, ..Span::colored(at.clone(), c.on_lime).weight(600) });
    }
    spans
}

/// A tap on a link opens it; a long press anywhere, a link included, opens the message's menu.
fn links(ui: &Ui, b: &Bubble) -> OnPoint {
    let (id, links, route, name) = (b.id, b.links.clone(), ui.route, words_name(ui, b.id));
    Rc::new(move |app, ui, x, y| {
        let Some(at) = ui.letter_in(name, x, y) else { return false };
        let Some((_, target)) = links.iter().find(|(range, _)| range.contains(&at)) else { return false };
        app.say(route, Said::OpenLink as i64, vec![Val::N(id), Val::T(target.clone())]);
        true
    })
}

/// The name of a message's words, which a tap on a link is looked up in.
fn words_name(ui: &Ui, id: i64) -> u64 {
    ui.own(hash::add(hash::name("words"), id as u64))
}

/// The card a left swipe opens: when it was sent and delivered, by which SIM, in how many parts.
fn info(ui: &mut Ui, out: bool, entries: &[(i64, String)]) {
    let c = ui.look;
    let side = if out { Cross::End } else { Cross::Start };
    ui.stack(st().wide().pt(14.0), |ui| {
        ui.col(st().w(200.0).round(16.0).shadow(30.0, 12.0, 0.8).bg(c.surface2).at(side, Cross::Start), |ui| {
            for (i, (field, value)) in entries.iter().enumerate() {
                if i > 0 {
                    ui.rule(0.0, c.surface3, st());
                }
                let (label, value) = match field {
                    0 => (words::CHAT_INFO_SENT, value.clone()),
                    1 => (words::CHAT_INFO_RECEIVED, value.clone()),
                    2 => (words::CHAT_INFO_DELIVERED, value.clone()),
                    3 => (words::CHAT_INFO_FROM, value.clone()),
                    4 => (words::CHAT_INFO_TO, value.clone()),
                    _ => (words::CHAT_INFO_PARTS, words::chat_info_parts_value(value)),
                };
                ui.row(st().wide().px2(14.0, 10.0).main(Main::Between), |ui| {
                    ui.text(label, threaded(14.0, c.second), st());
                    ui.text(value, threaded(14.0, c.text), st());
                });
            }
        });
    });
}
