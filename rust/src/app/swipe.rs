//! Rows that do something when they are swiped aside.

use super::look::{BLUE, INDIGO, RED};
use super::{App, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::{Drag, Phase};
use crate::ui::style::{Cross, Moved, Style, st};
use crate::ui::text::ty;

/// A swipe action's colours, icon and word.
#[derive(Clone, Copy)]
pub struct Look {
    pub fill: Color,
    pub ink: Color,
    pub icon: Icon,
    pub label: &'static str,
}

/// Kotlin's number for Delete; the others are Pin, Read, Mute before it and Off after.
pub const DELETE: i64 = 3;

pub fn look(ui: &Ui, action: i64) -> Option<Look> {
    let c = ui.look;
    let (fill, ink, icon, label) = match action {
        0 => (c.accent, c.on_accent, Icon::Pin, words::SELECT_PIN),
        1 => (BLUE, Color::WHITE, Icon::Delivered, words::SELECT_READ),
        2 => (INDIGO, Color::WHITE, Icon::Mute, words::SELECT_MUTE),
        DELETE => (RED, Color::WHITE, Icon::Trash, words::SELECT_DELETE),
        _ => return None,
    };
    Some(Look { fill, ink, icon, label })
}

/// What is on the coloured block a swipe uncovers: an icon over a word.
pub fn sign(ui: &mut Ui, look: Look, s: Style) {
    ui.col(s.gap(3.0).mid(), |ui| {
        ui.icon(look.icon, 18.0, look.ink, st());
        ui.text(look.label, ty(11.0, look.ink).bold().one(), st());
    });
}

/// A row that follows the finger to either side, as far as its middle, and does what is uncovered there once it is let
/// go past 64dp. Screen readers get the same as actions. What is [inside] covers the blocks: it has a background.
#[track_caller]
pub fn row(ui: &mut Ui, right: Option<(Look, Act)>, left: Option<(Look, Act)>, inside: impl FnOnce(&mut Ui)) {
    let key = hash::add(ui.inside(), 5);
    let now = ui.now;
    let x = ui.slide(key).value(now);
    let trigger = ui.env.raw(64.0);
    let (can_right, can_left) = (right.is_some(), left.is_some());
    let (do_right, do_left) = (right.as_ref().map(|(_, act)| act.clone()), left.as_ref().map(|(_, act)| act.clone()));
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
                    &do_right
                } else if at < -trigger {
                    &do_left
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
    for (look, act) in [&right, &left].into_iter().flatten() {
        whole = whole.action(look.label, act.clone());
    }
    ui.stack(whole, |ui| {
        if let Some((look, _)) = if x > 0.0 { &right } else { &left }.as_ref().filter(|_| x != 0.0) {
            let side = if x > 0.0 { Cross::Start } else { Cross::End };
            // The word stays in the middle of what is uncovered.
            let s = st().over().tall().px_w(x.abs()).at(side, Cross::Start).bg(look.fill).clip().silent();
            ui.stack(s, |ui| {
                ui.col(st().full().center(), |ui| sign(ui, *look, st().afloat()));
            });
        }
        ui.stack(st().wide().kept().moved(Moved { x, ..Moved::default() }), inside);
    });
}
