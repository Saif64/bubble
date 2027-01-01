//! The long-press menu over a chat, and the sheets it leads to.

use super::data::Menu;
use super::thread::{Spoken, bubble, bubble_name};
use super::{Chat, Said, act, change};
use crate::app::kit::{self, Lead, Line};
use crate::app::look::RED;
use crate::app::{Val, composer, sheets, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Action, Axis, Field, FieldKind, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Main, Moved, Role, st};
use crate::ui::text::ty;
use std::rc::Rc;

/// How much the message grows as it is lifted.
const LIFT: f32 = 1.04;

impl Chat {
    /// Everything else out of focus behind a shade, the message lifted in place, reactions above it and actions below.
    /// The group moves up or down only as far as it must to stay on screen.
    pub(super) fn menu(&self, ui: &mut Ui, menu: &Menu) {
        let dismiss = act(ui, Said::Dismiss, vec![]);
        ui.backs.push(dismiss.clone());
        let name = bubble_name(ui, menu.id);
        let [left, top, w, h] = ui.place_of(name);
        ui.stack(st().full().over().covers(), |ui| {
            kit::shade(ui, 0.6, 1.0, dismiss);
            if w == 0.0 {
                return;
            }
            let env = ui.env;
            let (bar, actions) = (ui.own(hash::name("menu.bar")), ui.own(hash::name("menu.actions")));
            let ((bar_w, bar_h), (list_w, list_h)) = (ui.size_of_piece(bar), ui.size_of_piece(actions));
            let grown = (h * (LIFT - 1.0) / 2.0).round();
            let mut bar_top = top.round() - grown - ui.px(4.0) - bar_h;
            let mut list_top = top.round() + h + grown + ui.px(12.0);
            let least = env.top + ui.px(8.0);
            let most = env.h - env.bottom - ui.px(16.0);
            let mut shift = (least - bar_top).max(0.0);
            shift -= (list_top + list_h + shift - most).max(0.0);
            // With a long message the reactions lie over it, rather than above the screen.
            bar_top = (bar_top + shift).max(least);
            list_top += shift;
            // On a phone on its side not every action fits: they scroll.
            let list_most = (most - least - bar_h - h - 2.0 * grown - ui.px(16.0)).max(ui.px(160.0));
            let x = |width: f32| if menu.out { left + w - width } else { left };
            // The reactions and the actions spring out of the bubble's own side.
            let come = ui.entrance(hash::add(ui.inside(), 31), Spec::ENTRANCE);
            let side = if menu.out { 1.0 } else { 0.0 };
            // Moved there, not put there: a margin would leave them less room to be as big as they are.
            let pop = |x: f32, y: f32, pivot: f32| {
                let scale = 0.8 + 0.2 * come;
                st().moved(Moved { x, y, scale, scale_y: scale, alpha: come.clamp(0.0, 1.0), pivot: (side, pivot), ..Moved::default() })
            };
            ui.named(bar);
            ui.stack(pop(x(bar_w), bar_top, 1.0), |ui| reactions(ui, menu));
            let lifted = Moved { x: left, y: top.round() + shift, scale: LIFT, scale_y: LIFT, pivot: (side, 0.5), ..Moved::default() };
            ui.stack(st().w(env.dp(w)).moved(lifted), |ui| {
                let side = if menu.out { Cross::End } else { Cross::Start };
                ui.stack(st().at(side, Cross::Start), |ui| {
                    // As wide as it was in the thread.
                    let said = Spoken { room: self.plain(ui, "", menu.out).room, ..self.plain(ui, &menu.text, menu.out) };
                    bubble(ui, said, vec![], st().solid().plain());
                });
            });
            ui.named(actions);
            let list = pop(x(list_w), list_top, 0.0).max_h(env.dp(list_most));
            let list = list.round(16.0).shadow(30.0, 12.0, 0.8).bg(ui.look.surface2).solid().plain();
            ui.stack(list, |ui| {
                ui.scroll(Axis::Y, st().round(16.0), |ui| self.actions(ui, menu));
            });
        });
    }

    /// Reply, Copy, Copy code or amount when there is one, Forward, Info, Hide, Delete.
    fn actions(&self, ui: &mut Ui, menu: &Menu) {
        let c = ui.look;
        ui.col(st().min_w(190.0).cross(Cross::Stretch), |ui| {
            let dismiss = act(ui, Said::Dismiss, vec![]);
            let on = |ui: &Ui, what: Said| act(ui, what, vec![]);
            let route = ui.route;
            let write: Act = (move |_: &mut crate::app::App, ui: &mut Ui| ui.focus(route, composer::FIELD)).into();
            let mut all: Vec<(&str, Icon, Act)> = vec![
                (words::MENU_REPLY, Icon::Reply, sheets::then(dismiss.clone(), write)),
                (words::MENU_COPY, Icon::Copy, on(ui, Said::Copy)),
            ];
            if menu.code {
                all.push((words::MENU_COPY_CODE, Icon::Key, on(ui, Said::CopyCode)));
            }
            if menu.amount {
                all.push((words::MENU_COPY_AMOUNT, Icon::Money, on(ui, Said::CopyAmount)));
            }
            if !menu.text.trim().is_empty() {
                let text = menu.text.clone();
                let select = change(ui, move |chat, _| chat.selecting = Some(text.clone()));
                all.push((words::MENU_SELECT_TEXT, Icon::SelectText, sheets::then(select, dismiss)));
            }
            let remind = if menu.reminded { words::MENU_REMIND_CANCEL } else { words::MENU_REMIND };
            all.push((remind, Icon::Bell, on(ui, Said::Remind)));
            all.push((words::MENU_FORWARD, Icon::Forward, on(ui, Said::Forward)));
            all.push((words::MENU_INFO, Icon::Info, on(ui, Said::MenuInfo)));
            all.push((words::MENU_HIDE, Icon::EyeOff, on(ui, Said::Hide)));
            all.push((words::MENU_DELETE, Icon::Trash, on(ui, Said::AskDelete)));
            let last = all.len() - 1;
            for (i, (label, icon, does)) in all.into_iter().enumerate() {
                let color = if i == last { RED } else { c.text };
                ui.col(st().cross(Cross::Stretch), |ui| {
                    let s = st().px2(14.0, 10.0).gap(10.0).main(Main::Between).mid().click(does).role(Role::Button);
                    ui.row(s, |ui| {
                        ui.text(label, ty(14.0, color), st());
                        ui.icon(icon, 18.0, color, st());
                    });
                    if i < last {
                        ui.bit(st().px_h(1.0).bg(c.surface3));
                    }
                });
            }
        });
    }
}

/// Six reactions and a "more" button on a raised pill.
fn reactions(ui: &mut Ui, menu: &Menu) {
    let c = ui.look;
    let s = st().round(24.0).shadow(24.0, 8.0, 0.7).bg(c.surface2).px2(8.0, 6.0).gap(2.0).solid().plain();
    ui.row(s, |ui| {
        for emoji in &menu.reactions {
            let react = act(ui, Said::React, vec![Val::T(emoji.clone())]);
            ui.stack(st().size(30.0).center().click(react).role(Role::Button), |ui| {
                ui.text(emoji.as_str(), ty(20.0, c.text), st());
            });
        }
        let more = act(ui, Said::MoreReactions, vec![]);
        let s = st().size(30.0).center().click(more).role(Role::Button).label(words::REACT_MORE).click_label(words::REACT_MORE);
        ui.stack(s, |ui| ui.icon(Icon::React, 20.0, c.soft, st()));
    });
}

/// The message as text to select from: press and hold to copy a part of it, like a TrxID or an address.
pub fn select_text(ui: &mut Ui, text: &str) {
    let close = change(ui, |chat, _| chat.selecting = None);
    let c = ui.look;
    kit::sheet(ui, Some(words::MENU_SELECT_TEXT), 24.0, close, |ui| {
        ui.scroll(Axis::Y, st().wide().max_h(360.0), |ui| {
            let field = Field {
                name: hash::name("selecting"),
                text: text.to_owned(),
                version: 1,
                look: ty(16.0, c.text).line(23.0),
                hint: String::new(),
                hint_color: Color::CLEAR,
                cursor: c.accent,
                kind: FieldKind::Message,
                max_lines: 0,
                focus: false,
                action: Action::None,
                fixed: true,
                on_text: Rc::new(|_, _, _| {}),
                on_action: None,
                on_focus: None,
            };
            ui.field(field, st().wide().m(20.0, 8.0, 20.0, 8.0));
        });
    });
}

/// When to bring a message back: tonight, tomorrow morning or evening, or a picked time.
pub fn remind(ui: &mut Ui, times: &[(i64, String)]) {
    let close = act(ui, Said::RemindClose, vec![]);
    let accent = ui.look.accent;
    kit::sheet(ui, Some(words::MENU_REMIND), 24.0, close, |ui| {
        kit::group(ui, 24.0, |ui| {
            for (at, label) in times {
                let pick = Some(act(ui, Said::RemindAt, vec![Val::N(*at)]));
                kit::line(ui, Line { title: label, lead: Lead::Icon(Icon::Clock, accent), act: pick, ..Line::default() });
            }
            let pick = Some(act(ui, Said::RemindPick, vec![]));
            let lead = Lead::Icon(Icon::Scheduled, accent);
            kit::line(ui, Line { title: words::REMIND_PICK, lead, act: pick, last: true, ..Line::default() });
        });
    });
}
