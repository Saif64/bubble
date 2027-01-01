//! Chats as rows: in a tab's frosted card, and in the filtered and select lists, where they swipe.

use super::data::{Group, Item, Row};
use super::{Inbox, Said, act, menu, open};
use crate::app::kit::{self, face_key, name_key, sp};
use crate::app::look::RED;
use crate::app::{Val, swipe, words};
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

impl Inbox {
    /// A chat in a list: swipes, and a long press picks it.
    pub(super) fn chat_row(&self, ui: &mut Ui, item: &Item) {
        let s = &self.shown;
        let thread = item.thread;
        if s.selecting {
            self.chat_body(ui, item);
            return;
        }
        let on = |ui: &Ui, right: bool| act(ui, Said::Swipe, vec![Val::N(thread), Val::N(i64::from(right))]);
        let right = swipe::look(ui, s.swipe_right).map(|l| (l, on(ui, true)));
        let left = swipe::look(ui, s.swipe_left).map(|l| (l, on(ui, false)));
        swipe::row(ui, right, left, |ui| self.chat_body(ui, item));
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
