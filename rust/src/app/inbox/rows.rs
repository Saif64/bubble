//! Chats as rows: in a tab's frosted card, and in the filtered and select lists, where they swipe.

use super::data::{Group, Item, Row};
use super::{Inbox, Said, act, menu, open};
use crate::app::kit::{self, face_key, name_key, sp};
use crate::app::look::{BLUE, INDIGO, RED};
use crate::app::{App, Val, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::{Drag, Phase};
use crate::ui::style::{Cross, Main, Moved, Role, Shape, pt, st};
use crate::ui::text::{Cut, Span, Words, ty};

/// Rows, widgets and tiles all round to this.
pub const TILE: f32 = pt(26.0);

/// A row's second line: the newest text, unless a draft waits or the newest text didn't go out.
pub fn preview(ui: &Ui, item: &Item) -> Words {
    let marked = |line: String, color: Color| {
        let end = line.find(':').map_or(0, |at| at + 1);
        Words { spans: vec![Span::colored(0..end, color).weight(600)], text: line }
    };
    match &item.draft {
        Some(draft) => marked(words::inbox_draft(draft.replace('\n', " ")), ui.look.accent),
        None if item.failed => marked(words::inbox_not_sent(&item.snippet), RED),
        None => item.snippet.as_str().into(),
    }
}

/// A name keeps its start; a number keeps its last digits, which tell it apart.
pub fn name_cut(title: &str) -> Cut {
    if title.chars().any(char::is_alphabetic) { Cut::End } else { Cut::Middle }
}

pub fn mute_icon(ui: &mut Ui) {
    let color = ui.look.third;
    ui.icon(Icon::Mute, pt(14.0), color, st().label(words::INBOX_MUTED));
}

pub fn dot(ui: &mut Ui, size: f32) {
    let accent = ui.look.accent;
    ui.bit(st().size(size).circle().bg(accent));
}

/// One card drawn as rows, so each can move on its own: only the ends are round.
fn piece(first: bool, last: bool) -> Shape {
    let of = |on: bool| if on { TILE } else { 0.0 };
    Shape::Round([of(first), of(first), of(last), of(last)])
}

/// A section's name, with "Mark read" while anything in it is unread.
pub fn title(ui: &mut Ui, group: &Group) {
    let c = ui.look;
    let s = st().wide().mt(pt(10.0)).p(pt(20.0), pt(4.0), pt(12.0), pt(2.0)).min_h(pt(40.0));
    ui.row(s.mid().main(Main::Between), |ui| {
        ui.text(group.title.as_str(), ty(sp(17.0), c.text).bold(), st().heading());
        if !group.unread.is_empty() {
            let read = act(ui, Said::MarkRead, vec![Val::L(group.unread.clone())]);
            ui.stack(st().circle().press(read).pad(pt(8.0)), |ui| {
                ui.text(words::INBOX_MARK_READ, ty(sp(14.0), c.accent).semi(), st());
            });
        }
    });
}

/// A chat in a tab. These don't swipe, so a sideways swipe always changes tab; the menu has the same actions.
pub fn tab_row(ui: &mut Ui, group: &Group, i: usize, unknown: bool) {
    let Row { item, amount, incoming } = &group.rows[i];
    let c = ui.look;
    let more = group.count > group.rows.len() as i64;
    let shape = piece(i == 0, i + 1 == group.rows.len() && !more);
    let (tap, hold) = (open(ui, item.thread), menu(ui, item.thread));
    let card = st().wide().m(pt(16.0), 0.0, pt(16.0), 0.0).shape(shape).bg(c.glass).clip();
    ui.col(card, |ui| {
        if i > 0 {
            ui.rule(pt(1.0), c.separator, st().ml(pt(70.0)));
        }
        let s = st().wide().min_h(pt(66.0)).px2(pt(14.0), 0.0).mid().gap(pt(12.0));
        ui.row(s.click(tap).long_click(words::INBOX_MORE, hold), |ui| {
            kit::face(ui, &item.title, item.photo.as_deref(), pt(44.0), st().hero(face_key(item.thread)));
            ui.col(st().grow().px2(0.0, pt(11.0)), |ui| {
                let look = ty(sp(15.5), c.text).w(if item.unread { 700 } else { 600 }).one().cut(name_cut(&item.title));
                ui.text(item.title.as_str(), look, st().hero(name_key(item.thread)));
                let line = preview(ui, item);
                ui.text(line, ty(sp(13.0), c.second).one(), st());
            });
            if unknown && item.title.chars().filter(char::is_ascii_digit).count() > 4 && !item.title.chars().any(char::is_alphabetic) {
                let save = act(ui, Said::SaveContact, vec![Val::T(item.title.clone())]);
                ui.stack(st().circle().bg(c.ink).press(save).px2(pt(12.0), pt(7.0)), |ui| {
                    ui.text(words::TAB_SAVE_CONTACT, ty(sp(13.0), c.on_ink).bold(), st());
                });
            }
            ui.col(st().px2(0.0, pt(11.0)).cross(Cross::End).gap(pt(4.0)), |ui| {
                if !amount.is_empty() {
                    let color = if *incoming { c.money_in } else { c.text };
                    ui.text(amount.as_str(), ty(sp(14.0), color).bold().figures(), st());
                }
                ui.row(st().mid().gap(pt(6.0)), |ui| {
                    if item.muted {
                        mute_icon(ui);
                    }
                    ui.text(item.time.as_str(), ty(sp(12.0), c.third), st());
                });
                if item.unread {
                    dot(ui, pt(9.0));
                }
            });
        });
    });
}

/// "See all 42", under the rows that are shown.
pub fn more(ui: &mut Ui, group: &Group) {
    let c = ui.look;
    let shape = piece(group.rows.is_empty(), true);
    let all = act(ui, Said::PickFilter, vec![Val::T(group.see_all.clone())]);
    ui.col(st().wide().m(pt(16.0), 0.0, pt(16.0), 0.0).shape(shape).bg(c.glass).clip(), |ui| {
        ui.rule(pt(1.0), c.separator, st());
        ui.row(st().wide().press(all).min_h(pt(48.0)).px2(pt(16.0), pt(12.0)).mid().gap(pt(12.0)), |ui| {
            ui.icon(Icon::Plus, pt(16.0), c.second, st());
            ui.text(words::inbox_see_all(group.count), ty(sp(14.0), c.second), st().grow());
            ui.icon(Icon::Chevron, pt(16.0), c.third, st());
        });
    });
}

/// A swipe action's colours, icon and word.
#[derive(Clone, Copy)]
pub struct SwipeLook {
    pub fill: Color,
    pub ink: Color,
    pub icon: Icon,
    pub label: &'static str,
}

/// Pin, Read, Mute, Delete, Off.
pub fn swipe_look(ui: &Ui, action: i64) -> Option<SwipeLook> {
    let c = ui.look;
    let (fill, ink, icon, label) = match action {
        0 => (c.accent, c.on_accent, Icon::Pin, words::SELECT_PIN),
        1 => (BLUE, Color::WHITE, Icon::Delivered, words::SELECT_READ),
        2 => (INDIGO, Color::WHITE, Icon::Mute, words::SELECT_MUTE),
        3 => (RED, Color::WHITE, Icon::Trash, words::SELECT_DELETE),
        _ => return None,
    };
    Some(SwipeLook { fill, ink, icon, label })
}

/// The coloured block a swipe uncovers: an icon over a word.
pub fn swipe_block(ui: &mut Ui, look: SwipeLook) {
    ui.col(st().afloat().gap(3.0).mid(), |ui| {
        ui.icon(look.icon, 18.0, look.ink, st());
        ui.text(look.label, ty(11.0, look.ink).bold().one(), st());
    });
}

impl Inbox {
    /// A chat in a list: swipes, and a long press picks it.
    pub(super) fn chat_row(&self, ui: &mut Ui, item: &Item) {
        let s = &self.shown;
        let thread = item.thread;
        if s.selecting {
            self.chat_body(ui, item);
            return;
        }
        let (right, left) = (swipe_look(ui, s.swipe_right), swipe_look(ui, s.swipe_left));
        let on = |ui: &Ui, right: bool| act(ui, Said::Swipe, vec![Val::N(thread), Val::N(i64::from(right))]);
        let (to_right, to_left) = (right.map(|l| (l.label, on(ui, true))), left.map(|l| (l.label, on(ui, false))));
        let key = hash::add(ui.inside(), 5);
        let now = ui.now;
        let x = ui.slide(key).value(now);
        let trigger = ui.env.raw(64.0);
        let (can_right, can_left) = (right.is_some(), left.is_some());
        let acts: [Option<Act>; 2] = [to_right.as_ref().map(|(_, a)| a.clone()), to_left.as_ref().map(|(_, a)| a.clone())];
        let drag = Drag::new(Some(Axis::X), move |app: &mut App, ui: &mut Ui, p| {
            let now = ui.now;
            let place = ui.slide(key);
            let at = place.value(now);
            match p.phase {
                Phase::Start => {}
                Phase::Move => {
                    let most = p.w * 0.5;
                    place.snap((at + p.dx).clamp(if can_left { -most } else { 0.0 }, if can_right { most } else { 0.0 }));
                }
                Phase::End | Phase::Cancel => {
                    place.go(0.0, Spec::RETURN, now);
                    let done = if at > trigger {
                        &acts[0]
                    } else if at < -trigger {
                        &acts[1]
                    } else {
                        &None
                    };
                    if let Some(act) = done.clone().filter(|_| p.phase == Phase::End) {
                        (act.0)(app, ui);
                    }
                }
            }
        });
        let mut whole = st().wide().drag(drag);
        for (label, act) in [to_right, to_left].into_iter().flatten() {
            whole = whole.action(label, act);
        }
        ui.stack(whole, |ui| {
            if let Some(look) = if x > 0.0 { right } else { left }.filter(|_| x != 0.0) {
                let side = if x > 0.0 { Cross::Start } else { Cross::End };
                // The word stays in the middle of what is uncovered.
                let s = st().over().tall().px_w(x.abs()).at(side, Cross::Start).bg(look.fill).clip().silent();
                ui.stack(s, |ui| {
                    ui.col(st().full().center(), |ui| swipe_block(ui, look));
                });
            }
            ui.stack(st().wide().kept().moved(Moved { x, ..Moved::default() }), |ui| self.chat_body(ui, item));
        });
    }

    fn chat_body(&self, ui: &mut Ui, item: &Item) {
        let s = &self.shown;
        let c = ui.look;
        let thread = item.thread;
        let tap = if s.selecting { act(ui, Said::Toggle, vec![Val::N(thread)]) } else { open(ui, thread) };
        let hold = act(ui, Said::LongPress, vec![Val::N(thread)]);
        let chosen = s.selected.contains(&thread);
        let mut row = st().wide().bg(c.background).px2(14.0, 8.0).mid().gap(10.0).click(tap).long_click(words::SELECT_TITLE, hold);
        if s.selecting {
            row = row.checked(chosen).role(Role::Checkbox);
        }
        ui.row(row, |ui| {
            if s.selecting {
                let (fill, ring) = if chosen { (c.accent, c.accent) } else { (Color::CLEAR, c.muted) };
                ui.stack(st().size(26.0).circle().bg(fill).border(2.0, ring).center(), |ui| {
                    if chosen {
                        ui.icon(Icon::Check, 14.0, c.on_accent, st());
                    }
                });
            }
            kit::face(ui, &item.title, item.photo.as_deref(), 40.0, st().hero(face_key(thread)));
            ui.col(st().grow(), |ui| {
                ui.row(st().wide().cross(Cross::Baseline), |ui| {
                    if item.unread {
                        // On the middle of the name's small letters.
                        let lift = ui.env.dp(ui.env.sp(15.0)) * 0.5459 / 2.0;
                        ui.bit(st().size(8.0).m(0.0, 0.0, 6.0, lift - 4.0).circle().bg(c.accent));
                    }
                    ui.row(st().grow(), |ui| {
                        ui.text(item.title.as_str(), ty(15.0, c.text).bold().one(), st().give().hero(name_key(thread)));
                    });
                    if item.muted {
                        ui.stack(st().mr(6.0), mute_icon);
                    }
                    ui.text(item.time.as_str(), ty(12.0, c.second), st().own(Cross::Start));
                });
                let line = preview(ui, item);
                ui.text(line, ty(13.0, c.second).line(16.9).one(), st().mb(8.0));
                ui.rule(0.0, c.separator, st());
            });
        });
    }
}
