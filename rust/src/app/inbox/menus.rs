//! What opens over the inbox: a chat's menu, Move to, Clean up, the filters, and the last word before a delete.

use super::{Inbox, Said, Shown, act};
use crate::app::kit::{self, Lead, Line};
use crate::app::look::RED;
use crate::app::{App, Page, Val, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Order, Ui, buzz};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Moved, Role, st};
use crate::ui::text::ty;
use std::rc::Rc;

/// "12 old offers · 8 expired codes".
pub fn clean_line(s: &Shown) -> String {
    let mut parts = Vec::new();
    if s.old_offers > 0 {
        parts.push(words::clean_up_offers(s.old_offers, s.old_offers));
    }
    if s.old_codes > 0 {
        parts.push(words::clean_up_codes(s.old_codes, s.old_codes));
    }
    parts.join(" · ")
}

/// Ticks under the finger, then does [act].
fn buzzing(which: i32, act: Act) -> Act {
    (move |app: &mut App, ui: &mut Ui| {
        ui.orders.push(Order::Buzz(which));
        (act.0)(app, ui);
    })
    .into()
}

impl Inbox {
    pub(super) fn overlays(&self, ui: &mut Ui) {
        let s = &self.shown;
        let dismiss = act(ui, Said::Dismiss, vec![]);
        if s.menu.is_some() {
            self.chat_menu(ui);
        }
        if s.moving {
            kit::sheet(ui, Some(words::MOVE_TO), 24.0, dismiss.clone(), |ui| {
                let to = [
                    (words::TAB_PEOPLE, Icon::Users, 0),
                    (words::TAB_MONEY, Icon::Money, 1),
                    (words::TAB_DELIVERIES, Icon::Delivery, 2),
                    (words::TAB_OTHER, Icon::Updates, 3),
                ];
                kit::group(ui, 24.0, |ui| {
                    for (i, (title, icon, tab)) in to.into_iter().enumerate() {
                        let lead = Lead::Icon(icon, ui.look.text);
                        let act = Some(act(ui, Said::Move, vec![Val::N(tab)]));
                        kit::line(ui, Line { title, lead, last: i == 3, act, ..Line::default() });
                    }
                });
            });
        }
        if s.cleaning && s.old_offers + s.old_codes > 0 {
            self.clean_up(ui, dismiss.clone());
        }
        if s.filter_open {
            self.filter_menu(ui);
        }
        if s.deleting > 0 {
            let n = s.deleting;
            let (message, action) = (words::delete_conversations_message(n, n), words::delete_conversations_action(n, n));
            let yes = act(ui, Said::ConfirmDelete, vec![]);
            kit::confirm(ui, &message, &action, words::ACTION_CANCEL, yes, dismiss);
        }
        if s.asking {
            let (close, lock) = (act(ui, Said::GuardDismissed, vec![]), act(ui, Said::GuardLock, vec![]));
            kit::guard(ui, close, lock);
        }
    }

    /// Pin, read, mute, move, select, hide or delete one chat.
    fn chat_menu(&self, ui: &mut Ui) {
        let Some((item, pinned)) = &self.shown.menu else { return };
        let text = ui.look.text;
        let thread = item.thread;
        let close = act(ui, Said::CloseMenu, vec![]);
        kit::sheet(ui, Some(&item.title), 24.0, close, |ui| {
            let does = |ui: &Ui, action: i64| act(ui, Said::Act, vec![Val::N(thread), Val::N(action)]);
            let on_it = |ui: &Ui, what: Said| act(ui, what, vec![Val::N(thread)]);
            kit::group(ui, 24.0, |ui| {
                let mut all: Vec<(&str, Icon, Color, Act)> = Vec::new();
                let pin = buzzing(if *pinned { buzz::TOGGLE_OFF } else { buzz::TOGGLE_ON }, does(ui, 0));
                all.push((if *pinned { words::PROFILE_UNPIN } else { words::PROFILE_PIN }, Icon::Pin, text, pin));
                if item.unread {
                    all.push((words::INBOX_MARK_READ, Icon::Delivered, text, buzzing(buzz::CONFIRM, does(ui, 1))));
                }
                let (quiet, bell) = if item.muted { (words::PROFILE_UNMUTE, Icon::Bell) } else { (words::PROFILE_MUTE, Icon::Mute) };
                all.push((quiet, bell, text, does(ui, 2)));
                all.push((words::MOVE_TO, Icon::Move, text, on_it(ui, Said::AskMove)));
                all.push((words::SELECT_TITLE, Icon::Check, text, on_it(ui, Said::LongPress)));
                all.push((words::MENU_HIDE, Icon::EyeOff, text, on_it(ui, Said::Hide)));
                all.push((words::SELECT_DELETE, Icon::Trash, RED, does(ui, 3)));
                let last = all.len() - 1;
                for (i, (title, icon, color, act)) in all.into_iter().enumerate() {
                    let lead = Lead::Icon(icon, color);
                    kit::line(ui, Line { title, color: Some(color), lead, last: i == last, act: Some(act), ..Line::default() });
                }
            });
        });
    }

    /// Which old texts go. No second question after it: Undo waits on the inbox.
    fn clean_up(&self, ui: &mut Ui, dismiss: Act) {
        let s = &self.shown;
        kit::sheet(ui, Some(words::CLEAN_UP_TITLE), 24.0, dismiss, |ui| {
            let counts = [s.old_offers, s.old_codes];
            let route = ui.route;
            let titles = [words::clean_up_offers(counts[0], counts[0]), words::clean_up_codes(counts[1], counts[1])];
            let shown: Vec<usize> = (0..2).filter(|&i| counts[i] > 0).collect();
            kit::group(ui, 24.0, |ui| {
                for &i in &shown {
                    let turn: kit::OnSwitch = Rc::new(move |app: &mut App, _: &mut Ui, on: bool| {
                        if let Some(Page::Inbox(inbox)) = app.page_mut(route) {
                            inbox.keep[i] = !on;
                        }
                    });
                    let last = Some(&i) == shown.last();
                    kit::line(ui, Line { title: &titles[i], switch: Some((!self.keep[i], turn)), last, ..Line::default() });
                }
            });
            kit::note(ui, words::CLEAN_UP_NOTE, st());
            let goes = |i: usize| counts[i] > 0 && !self.keep[i];
            let total: i64 = (0..2).filter(|&i| goes(i)).map(|i| counts[i]).sum();
            let clean = act(ui, Said::CleanUp, vec![Val::N(i64::from(goes(0))), Val::N(i64::from(goes(1)))]);
            let label = words::clean_up_delete(total, total);
            kit::primary(ui, &label, RED, Color::WHITE, total > 0, st().mx(16.0), clean);
        });
    }

    /// The smart inbox's menu, growing out of the filter button; the chosen line has a check.
    fn filter_menu(&self, ui: &mut Ui) {
        let s = &self.shown;
        let c = ui.look;
        let close = act(ui, Said::CloseFilter, vec![]);
        ui.backs.push(close.clone());
        ui.stack(st().full().over().covers(), |ui| {
            kit::shade(ui, 0.5, 1.0, close);
            let come = ui.entrance(hash::add(ui.inside(), 1), Spec::ENTRANCE);
            let scale = 0.8 + 0.2 * come;
            let moved = Moved { scale, scale_y: scale, alpha: come.clamp(0.0, 1.0), pivot: (1.0, 0.0), ..Moved::default() };
            let (top, bottom) = (ui.env.dp(ui.env.top), ui.env.dp(ui.env.bottom));
            let menu = st().m(0.0, 72.0 + top, 12.0, bottom).w(220.0).round(16.0).shadow(30.0, 12.0, 0.8).bg(c.surface2);
            ui.stack(menu.at(Cross::End, Cross::Start).moved(moved).solid().plain(), |ui| {
                ui.scroll(Axis::Y, st().wide().round(16.0), |ui| {
                    for (i, entry) in s.filters.iter().enumerate() {
                        let on = entry.key == s.filter;
                        let color = if on { c.accent } else { c.text };
                        let pick = act(ui, Said::PickFilter, vec![Val::T(entry.key.clone())]);
                        let row = st().wide().px2(14.0, 10.0).gap(10.0).mid().click(pick).role(Role::Button).selected(on);
                        ui.row(row, |ui| {
                            ui.icon(if on { Icon::Check } else { filter_icon(&entry.key) }, 16.0, color, st());
                            ui.text(entry.label.as_str(), ty(14.0, color), st().grow());
                            ui.text(entry.count.to_string(), ty(14.0, c.second), st());
                        });
                        if i + 1 < s.filters.len() {
                            ui.rule(0.0, c.surface3, st());
                        }
                    }
                });
            });
        });
    }
}

fn filter_icon(key: &str) -> Icon {
    match key {
        "People" => Icon::Users,
        "Codes" => Icon::Key,
        "Money" => Icon::Money,
        "Deliveries" => Icon::Delivery,
        "Bills" => Icon::Bill,
        "Updates" => Icon::Updates,
        "Promos" => Icon::Tag,
        "Unknown" => Icon::Unknown,
        "Blocked" => Icon::Block,
        "Scheduled" => Icon::Scheduled,
        "Hidden" => Icon::Lock,
        "Unread" => Icon::Unread,
        _ => Icon::Chat,
    }
}
