//! Before Bubble is the phone's SMS app, and after another app took over.

use super::{kit, tells, words};
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Ui};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::Scrolled;
use crate::ui::style::{Cross, Main, Shadow, Style, st};
use crate::ui::text::ty;
use crate::wire::Args;

/// What happened on either (`WelcomePage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    SetDefault,
    OpenAppInfo,
}

/// [blocked] once a request came back without the role: then a card explains Android's restricted settings.
#[derive(Default)]
pub struct Welcome {
    blocked: bool,
}

/// As tall as the screen, and longer only when large text needs it: then it scrolls, and the button is never clipped.
fn page(ui: &mut Ui, inside: impl FnOnce(&mut Ui)) -> u64 {
    let (env, c) = (ui.env, ui.look);
    let (top, bottom) = (env.dp(env.top), env.dp(env.floor()));
    let id = ui.own(hash::name("page"));
    ui.stack(st().full().bg(c.background).p(env.dp(env.left), top, env.dp(env.right), bottom), |ui| {
        ui.named(id);
        ui.scroll(Axis::Y, st().full(), |ui| {
            let least = env.dp(env.h) - top - bottom;
            ui.col(st().wide().min_h(least).px2(20.0, 0.0).main(Main::Between).mid(), inside);
        });
    });
    id
}

fn mark(s: Style) -> Style {
    s.size(96.0).round(30.0).center()
}

impl Welcome {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.blocked = a.flag()?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let share = ui.to(ui.own(hash::name("help")), if self.blocked { 1.0 } else { 0.0 }, Spec::DEFAULT);
        let id = page(ui, |ui| {
            ui.col(st().wide().mid(), |ui| {
                let mut s = mark(st().mt(70.0)).bg(c.accent);
                s.shadow = Some(Shadow { blur: 40.0, down: 12.0, color: c.accent.with_alpha(0.35) });
                ui.stack(s, |ui| ui.icon(Icon::Chat, 48.0, c.on_accent, st()));
                ui.text(words::APP_NAME, ty(32.0, c.text).extra(), st().mt(18.0).heading());
                ui.text(words::WELCOME_TAGLINE, ty(14.0, c.second), st().mt(4.0));
                let promises = [
                    (Icon::Lock, words::WELCOME_PROMISE_OFFLINE),
                    (Icon::Key, words::WELCOME_PROMISE_SORTED),
                    (Icon::Palette, words::WELCOME_PROMISE_YOURS),
                ];
                ui.col(st().wide().mt(34.0).px2(10.0, 0.0).gap(16.0), |ui| {
                    for (icon, promise) in promises {
                        ui.row(st().wide().gap(12.0).mid(), |ui| {
                            ui.icon(icon, 20.0, c.accent, st());
                            ui.text(promise, ty(14.0, c.text), st().give());
                        });
                    }
                });
            });
            ui.col(st().wide().p(0.0, 24.0, 0.0, 40.0).mid(), |ui| {
                if share > 0.0 {
                    ui.stack(st().wide().unfold(share).alpha(share.clamp(0.0, 1.0)), help);
                }
                let set = tells(ui, Said::SetDefault as i64, vec![]);
                kit::primary(ui, words::WELCOME_SET_DEFAULT, c.accent, c.on_accent, true, st(), set);
                ui.text(words::WELCOME_FOOTNOTE, ty(12.0, c.second).center(), st().mt(10.0));
            });
        });
        // On a short screen the help lands below the fold: the page follows it down as it opens.
        let open = self.blocked && share == 1.0;
        let shown = std::mem::replace(ui.lasting::<bool>(ui.own(hash::name("shown"))), open);
        if self.blocked && !shown {
            ui.lasting::<Scrolled>(id).at = f32::MAX;
        }
    }
}

/// Android's restricted settings, step by step, with a way straight to the switch.
fn help(ui: &mut Ui) {
    let c = ui.look;
    ui.col(st().wide().mb(16.0).round(20.0).bg(c.surface).pad(16.0).gap(8.0).live(), |ui| {
        ui.text(words::WELCOME_BLOCKED_TITLE, ty(16.0, c.text).bold(), st());
        ui.text(words::WELCOME_BLOCKED_BODY, ty(14.0, c.second), st());
        for (i, step) in [words::WELCOME_BLOCKED_STEP1, words::WELCOME_BLOCKED_STEP2, words::WELCOME_BLOCKED_STEP3].iter().enumerate() {
            ui.row(st().wide().gap(10.0), |ui| {
                ui.text((i + 1).to_string(), ty(14.0, c.accent).bold(), st());
                ui.text(*step, ty(14.0, c.text), st().give());
            });
        }
        let info = tells(ui, Said::OpenAppInfo as i64, vec![]);
        kit::primary(ui, words::WELCOME_OPEN_APP_INFO, c.surface2, c.text, true, st().mt(4.0), info);
    });
}

/// Another app became the SMS app. Nothing is deleted; one tap asks for the role again.
pub fn not_default(ui: &mut Ui) {
    let c = ui.look;
    page(ui, |ui| {
        ui.col(st().wide().mid(), |ui| {
            ui.stack(mark(st().mt(120.0)).bg(c.surface), |ui| ui.icon(Icon::Chat, 48.0, c.accent, st()));
            ui.text(words::NOT_DEFAULT_TITLE, ty(22.0, c.text).extra().center(), st().m(4.0, 20.0, 4.0, 0.0).heading());
            ui.text(words::NOT_DEFAULT_BODY, ty(14.0, c.second).line(19.6).center(), st().m(10.0, 8.0, 10.0, 0.0));
        });
        let make = tells(ui, Said::SetDefault as i64, vec![]);
        kit::primary(ui, words::NOT_DEFAULT_ACTION, c.accent, c.on_accent, true, st().own(Cross::Center).m(0.0, 24.0, 0.0, 40.0), make);
    });
}
