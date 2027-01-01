//! The unread chats as a stack of big cards. A swipe up sends the top card away and the next one rises into its place;
//! a swipe down brings it back. Past either end the swipe is left to the page, so the list still scrolls.

use super::data::Card;
use super::{Said, act, menu, open};
use crate::app::kit::{self, face_key, name_key, sp};
use crate::app::{App, Val, words};
use crate::ui::anim::{Motion, Spec};
use crate::ui::build::{Axis, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::input::{Drag, Phase, Pull};
use crate::ui::style::{Cross, Moved, pt, st};
use crate::ui::text::ty;

/// How many cards show their edge under the top one, and how far they stick out.
const PEEKS: f32 = 2.0;
const PEEK: f32 = 9.0;
/// Shares of its height a leaving card has risen when it starts to fade, and when it is gone.
const SOLID: f32 = 0.45;
const GONE: f32 = 0.85;
const SHRINK: f32 = 0.05;
const SHADE: f32 = 0.22;
/// Share of the way to the next card that counts as going there when let go slowly.
const ENOUGH: f32 = 0.33;
/// Card heights per second that count as a flick.
const FLICK: f32 = 1.2;

/// One number drives it all: 1.4 means the second card is 40% on its way out.
struct Place {
    at: Motion,
    ids: Vec<i64>,
    /// The chat being looked at, or none on top: a text that arrives then shows at once, and otherwise moves nothing.
    looking: Option<i64>,
    start: f32,
    moved: f32,
}

impl Default for Place {
    fn default() -> Self {
        Place { at: Motion::at(0.0), ids: Vec::new(), looking: None, start: 0.0, moved: 0.0 }
    }
}

impl Place {
    fn go(&mut self, index: usize, speed: f32, now: f64) {
        let index = index.min(self.ids.len().saturating_sub(1));
        self.looking = if index == 0 { None } else { self.ids.get(index).copied() };
        self.at.throw(index as f32, speed, Spec::DEFAULT, now);
    }

    fn last(&self) -> f32 {
        self.ids.len().saturating_sub(1) as f32
    }
}

/// Where a finger that lets go leaves the stack: it started at [start] and is now at [from], going [speed] cards a
/// second.
fn target(start: f32, from: f32, speed: f32) -> f32 {
    if speed > FLICK {
        from.floor() + 1.0
    } else if speed < -FLICK {
        from.ceil() - 1.0
    } else if from > start {
        (from + 1.0 - ENOUGH).floor()
    } else {
        (from - 1.0 + ENOUGH).ceil()
    }
}

pub fn unread(ui: &mut Ui, cards: &[Card]) {
    let key = hash::name("inbox.stack");
    let now = ui.now;
    let ids: Vec<i64> = cards.iter().map(|c| c.item.thread).collect();
    let place = ui.lasting::<Place>(key);
    if place.ids != ids {
        let index = place.looking.and_then(|l| ids.iter().position(|&id| id == l)).unwrap_or(0);
        if index == 0 {
            place.looking = None;
        }
        if place.at.target != index as f32 {
            place.at.snap(index as f32);
        }
        place.ids = ids;
    }
    let moving = place.at.tick(now);
    let (at, aim, last) = (place.at.value(now), place.at.target, place.last());
    ui.busy |= moving;
    let pull = Drag::new(Some(Axis::Y), move |_: &mut App, ui: &mut Ui, p: Pull| {
        let now = ui.now;
        let place = ui.lasting::<Place>(key);
        let last = place.last();
        match p.phase {
            Phase::Start => (place.start, place.moved) = (place.at.value(now), 0.0),
            Phase::Move => {
                place.moved += p.dy;
                place.at.snap((place.start - place.moved / p.h).clamp(0.0, last));
            }
            Phase::End | Phase::Cancel => {
                let from = (place.start - place.moved / p.h).clamp(0.0, last);
                let speed = -p.vy / p.h;
                place.go(target(place.start, from, speed).clamp(0.0, last) as usize, speed, now);
            }
        }
    })
    .when(move |_, ui, down| {
        let now = ui.now;
        let place = ui.lasting::<Place>(key);
        if down < 0.0 { place.at.value(now) < place.last() } else { place.at.value(now) > 0.0 }
    });
    let step = move |by: i64| {
        move |_: &mut App, ui: &mut Ui| {
            let now = ui.now;
            let place = ui.lasting::<Place>(key);
            let to = (place.at.target as i64 + by).max(0) as usize;
            place.go(to, 0.0, now);
        }
    };
    let under = PEEK * last.min(PEEKS);
    let mut s = st().wide().m(pt(16.0), pt(11.0), pt(16.0), pt(5.0) + under).cross(Cross::Stretch).drag(pull);
    if aim < last {
        s = s.action(words::STACK_NEXT, step(1));
    }
    if aim > 0.0 {
        s = s.action(words::STACK_PREVIOUS, step(-1));
    }
    // As tall as the tallest card, so the page below never moves during a swipe.
    ui.stack(s, |ui| {
        for (i, card) in cards.iter().enumerate().rev() {
            // From the top: 0 is the top card, negative ones have left, positive ones wait.
            let depth = i as f32 - at;
            let moved = if depth <= -GONE || depth >= PEEKS + 1.0 {
                Moved { alpha: 0.0, ..Moved::default() }
            } else if depth < 0.0 {
                // Solid while it still covers the next card, then gone before it reaches what's above.
                Moved { sink: depth, alpha: ((GONE + depth) / (GONE - SOLID)).clamp(0.0, 1.0), ..Moved::default() }
            } else {
                let scale = 1.0 - SHRINK * depth;
                // The card after the last one that peeks fades in as it gets its turn.
                let alpha = (PEEKS + 1.0 - depth).clamp(0.0, 1.0);
                Moved { y: ui.env.raw(PEEK) * depth, scale, scale_y: scale, alpha, pivot: (0.5, 1.0), ..Moved::default() }
            };
            // Waiting cards sit in the shade of the ones above them.
            let shade = Color::BLACK.with_alpha(SHADE * depth.clamp(0.0, PEEKS));
            ui.key(card.item.thread as u64);
            let mut s = st().wide().kept().moved(moved).round(pt(24.0)).tint(shade);
            if aim as usize != i {
                // A screen reader gets the card on top, not the ones peeking out under it.
                s = s.silent();
            }
            ui.stack(s.cross(Cross::Stretch), |ui| featured(ui, card, i == 0));
        }
    });
}

/// One big card: the text itself, and a call button for a rider's number.
fn featured(ui: &mut Ui, card: &Card, flies: bool) {
    let c = ui.look;
    let (item, ink) = (&card.item, c.on_accent);
    let (tap, hold) = (open(ui, item.thread), menu(ui, item.thread));
    let s = st().wide().round(pt(24.0)).bg(c.accent).px2(pt(18.0), pt(16.0)).gap(pt(12.0));
    ui.col(s.click(tap).long_click(words::INBOX_MORE, hold).squash(), |ui| {
        ui.row(st().wide().mid().gap(pt(10.0)), |ui| {
            let mut face = st().circle().border(pt(2.0), ink.with_alpha(0.6));
            let mut name = st();
            if flies {
                (face, name) = (face.hero(face_key(item.thread)), name.hero(name_key(item.thread)));
            }
            kit::face(ui, &item.title, item.photo.as_deref(), pt(40.0), face);
            ui.col(st().grow(), |ui| {
                ui.text(item.title.as_str(), ty(sp(16.0), ink).bold().one(), name);
                let line = match &card.kind {
                    Some(kind) => format!("{kind} · {}", item.time),
                    None => item.time.clone(),
                };
                ui.text(line, ty(sp(12.0), ink.with_alpha(0.85)).one(), st());
            });
            ui.stack(st().circle().bg(c.lime).px2(pt(10.0), pt(4.0)), |ui| {
                ui.text(words::inbox_new_count(card.count), ty(sp(12.0), c.on_lime).bold(), st());
            });
        });
        ui.text(item.snippet.as_str(), ty(sp(18.0), ink).medium().line(sp(23.0)).lines(3), st());
        if let Some(number) = &card.call {
            let call = act(ui, Said::Call, vec![Val::T(number.clone())]);
            ui.stack(st().circle().bg(ink).press(call).px2(pt(16.0), pt(10.0)), |ui| {
                ui.text(words::inbox_call(number), ty(sp(14.0), c.accent).bold(), st());
            });
        }
    });
}

#[cfg(test)]
mod tests {
    use super::target;

    #[test]
    fn a_third_of_the_way_or_a_flick_is_enough() {
        assert_eq!(target(0.0, 0.34, 0.0), 1.0);
        assert_eq!(target(0.0, 0.2, 0.0), 0.0);
        assert_eq!(target(0.0, 0.1, 2.0), 1.0);
        assert_eq!(target(1.0, 0.6, 0.0), 0.0);
        assert_eq!(target(1.0, 0.9, 0.0), 1.0);
        assert_eq!(target(1.0, 0.9, -2.0), 0.0);
    }
}
