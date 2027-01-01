//! The pages a receipt list opens over itself: the balance trail, where the money went, and a receipt to share.

use super::money::{Money, Receipt, Summary};
use super::receipts::{Filter, amount_type, balance_line, button, card, chip, facts, headline, letter, perforation};
use super::{Chat, Said, act, change};
use crate::app::kit::{self, sp, taka};
use crate::app::look::{ORANGE, face_color};
use crate::app::{Val, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Ui};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Moved, Role, Style, pt, st};
use crate::ui::text::{Cut, ty};
use std::rc::Rc;

/// Which page is open, and what is chosen on it.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Open {
    Trail { range: usize },
    Places,
    Share { id: i64, balance: bool, account: bool, reference: bool },
}

/// The lines a balance can be called low under, in taka.
const LOW_LINES: [i64; 5] = [500, 1_000, 2_000, 5_000, 10_000];
pub const RANGES: [i64; 3] = [7, 30, 90];

/// The card to share, which the host makes a picture of.
pub const SHARED: u64 = hash::name("share.card");

fn close(ui: &Ui) -> Act {
    change(ui, |chat, _| chat.closing = chat.page.take())
}

/// A page's card: the receipts' surface, 16 in from the sides.
fn page_card(ui: &mut Ui, pad: f32, inside: impl FnOnce(&mut Ui)) {
    let s = card(ui, st().wide().m(pt(16.0), 0.0, pt(16.0), pt(12.0)), 24.0).pad(pad);
    ui.col(s, inside);
}

impl Chat {
    /// The page over the receipts: it slides in, and fades where it is when it closes.
    pub(super) fn receipt_page(&self, ui: &mut Ui, money: &Money) {
        let come = ui.to(ui.own(hash::name("receipt.page")), if self.page.is_some() { 1.0 } else { 0.0 }, Spec::SCREEN);
        let Some(page) = self.page.as_ref().or(self.closing.as_ref().filter(|_| come > 0.0)) else { return };
        let mut aside = 0.0;
        if self.page.is_some() {
            ui.backs.push(close(ui));
            aside = (1.0 - come) * ui.env.w / 6.0;
        }
        let moved = Moved { x: aside, alpha: come.clamp(0.0, 1.0), ..Moved::default() };
        ui.stack(st().full().over().covers().solid().plain().moved(moved), |ui| match (page, &money.summary) {
            (Open::Trail { range }, Some(s)) => trail(ui, s, *range),
            (Open::Places, Some(s)) => places(ui, s),
            (Open::Share { id, balance, account, reference }, _) => {
                if let Some(r) = money.receipts.iter().find(|r| r.id == *id) {
                    self.share(ui, r, [*balance, *account, *reference]);
                }
            }
            _ => {}
        });
    }

    /// One payment as a clean picture, with the balance and the account hidden unless the user shows them.
    fn share(&self, ui: &mut Ui, r: &Receipt, [balance, account, reference]: [bool; 3]) {
        let c = ui.look;
        let id = r.id;
        let plain = r.minor.map_or_else(|| r.amount.trim_start_matches(['+', '−', '-']).to_owned(), taka);
        let party = if r.incoming == Some(true) { words::share_from_party(headline(r)) } else { words::share_to_party(headline(r)) };
        let from = words::share_from_sms(&self.head.title);
        let shown: Vec<(&str, String)> = [
            (words::SHARE_PAID_WITH, &r.account, account),
            (words::SHARE_REFERENCE, &r.trx, reference),
            (words::RECEIPT_BALANCE, &r.balance, balance),
        ]
        .into_iter()
        .filter(|(_, value, on)| *on && !value.is_empty())
        .map(|(label, value, _)| (label, value.clone()))
        .collect();
        kit::page(ui, words::SHARE_TITLE, false, close(ui), |ui| {
            let inside = ui.env.w - 2.0 * (ui.px(pt(20.0)) + ui.px(pt(22.0)));
            let name = ui.own(SHARED);
            ui.named(name);
            let s = card(ui, st().wide().m(pt(20.0), pt(12.0), pt(20.0), pt(12.0)), 28.0).pad(pt(22.0)).kept();
            ui.col(s, |ui| {
                ui.row(st().wide().mid(), |ui| {
                    ui.text(words::SHARE_HEADER.to_uppercase(), ty(sp(12.0), c.second).bold(), st().grow());
                    ui.text(r.stamp.as_str(), ty(sp(12.0), c.second), st());
                });
                ui.text(plain.as_str(), amount_type(40.0, c.text), st().mt(pt(12.0)));
                ui.text(party.as_str(), ty(sp(15.0), c.text).semi(), st());
                perforation(ui, inside);
                facts(ui, &shown);
                ui.text(from.as_str(), ty(sp(12.0), c.third), st());
            });
            page_card(ui, pt(4.0), |ui| {
                let turn = |which: usize| -> kit::OnSwitch {
                    let now = [balance, account, reference];
                    Rc::new(move |app, ui, on| {
                        let mut next = now;
                        next[which] = on;
                        let [balance, account, reference] = next;
                        (change(ui, move |chat, _| chat.page = Some(Open::Share { id, balance, account, reference })).0)(app, ui);
                    })
                };
                let (has_account, has_trx) = (!r.account.is_empty(), !r.trx.is_empty());
                let note = Some(words::SHARE_SHOW_BALANCE_NOTE);
                switch(ui, words::SHARE_SHOW_BALANCE, note, balance, !has_account && !has_trx, turn(0));
                if has_account {
                    switch(ui, words::SHARE_SHOW_ACCOUNT, None, account, !has_trx, turn(1));
                }
                if has_trx {
                    switch(ui, words::SHARE_SHOW_REFERENCE, None, reference, true, turn(2));
                }
            });
            ui.row(st().wide().m(pt(16.0), pt(4.0), pt(16.0), pt(4.0)).gap(pt(8.0)), |ui| {
                let image = (move |_: &mut crate::app::App, ui: &mut Ui| ui.picture_of(name)).into();
                button(ui, words::SHARE_IMAGE, true, st().grow(), image);
                let lines = [Some(format!("{plain} {party}")), Some(r.stamp.clone())]
                    .into_iter()
                    .flatten()
                    .chain(shown.iter().map(|(label, value)| format!("{label}: {value}")))
                    .chain([from.clone()]);
                let copy = act(ui, Said::CopyText, vec![Val::T(lines.collect::<Vec<_>>().join("\n"))]);
                button(ui, words::SHARE_TEXT, false, st().grow(), copy);
            });
            ui.bit(st().h(pt(12.0)));
            kit::note(ui, words::SHARE_NOTE, st());
        });
    }
}

fn switch(ui: &mut Ui, label: &str, note: Option<&str>, on: bool, last: bool, turn: kit::OnSwitch) {
    let c = ui.look;
    ui.col(st().wide(), |ui| {
        ui.row(st().wide().min_h(pt(52.0)).px2(pt(14.0), pt(8.0)).mid(), |ui| {
            ui.col(st().grow(), |ui| {
                ui.text(label, ty(sp(15.0), c.text).semi(), st());
                if let Some(note) = note {
                    ui.text(note, ty(sp(13.0), c.second), st());
                }
            });
            kit::toggle(ui, on, label, turn);
        });
        if !last {
            ui.rule(pt(1.0), c.separator, st());
        }
    });
}

/// The balance over 7, 30 or 90 days, the jumps no text explains, and the low line.
fn trail(ui: &mut Ui, s: &Summary, range: usize) {
    let c = ui.look;
    kit::page(ui, words::TRAIL_TITLE, false, close(ui), |ui| {
        let ranges = RANGES.map(|days| words::trail_days(days, days));
        let labels: Vec<&str> = ranges.iter().map(String::as_str).collect();
        let pick = |ui: &Ui, i: usize| change(ui, move |chat, _| chat.page = Some(Open::Trail { range: i }));
        kit::segmented(ui, &labels, range, st().m(12.0, 8.0, 12.0, 8.0), pick);
        page_card(ui, pt(18.0), |ui| {
            ui.text(words::RECEIPT_BALANCE_NOW, ty(sp(13.0), c.second), st());
            ui.text(s.balance.map(taka).unwrap_or_default(), amount_type(40.0, c.text).shrink(sp(20.0)).cut(Cut::Clip), st());
            let Some(stretch) = s.stretches.get(range) else { return };
            let points = s.trail.get(stretch.from..).unwrap_or_default();
            if let (Some(first), Some(last)) = (points.first(), points.last())
                && points.len() > 1
            {
                let change = last.1 - first.1;
                let amount = taka(change.abs());
                let line = if change < 0 { words::trail_down(&amount, &stretch.first) } else { words::trail_up(&amount, &stretch.first) };
                ui.text(line, ty(sp(13.0), c.second), st());
                let gaps: Vec<usize> = s.gaps.iter().filter_map(|g| points.iter().position(|p| p.0 == g.id)).collect();
                let balances: Vec<i64> = points.iter().map(|p| p.1).collect();
                let w = ui.env.w - 2.0 * (ui.px(pt(16.0)) + ui.px(pt(18.0)));
                let h = ui.px(pt(150.0));
                balance_line(ui, &balances, s.low_alert.then_some(s.low_line), &gaps, w, h, st().mt(pt(14.0)));
                ui.row(st().wide().mt(pt(6.0)), |ui| {
                    ui.text(stretch.first.as_str(), ty(12.0, c.third), st().grow());
                    ui.text(stretch.last.as_str(), ty(12.0, c.third), st());
                });
            }
        });
        for gap in &s.gaps {
            page_card(ui, pt(18.0), |ui| {
                ui.row(st().wide().gap(pt(12.0)), |ui| {
                    let tile = st().size(pt(40.0)).round(pt(14.0)).bg(ORANGE.with_alpha(0.22)).center();
                    ui.stack(tile, |ui| ui.icon(Icon::Alert, pt(18.0), c.text, st()));
                    ui.col(st().grow(), |ui| {
                        ui.text(words::receipt_missing(1, 1), ty(sp(15.0), c.text).bold(), st());
                        let (from, to, missing) = (taka(gap.from), taka(gap.to), taka(gap.missing.abs()));
                        let text = if gap.missing > 0 {
                            words::trail_gap_out(&gap.day, &from, &to, &missing)
                        } else {
                            words::trail_gap_in(&gap.day, &from, &to, &missing)
                        };
                        ui.text(text, ty(sp(14.0), c.second).line(sp(19.0)), st().mt(pt(3.0)));
                        let known = act(ui, Said::KnowGap, vec![Val::N(gap.id)]);
                        button(ui, words::TRAIL_GAP_KNOWN, false, st().wide().mt(pt(12.0)), known);
                    });
                });
            });
        }
        page_card(ui, pt(18.0), |ui| {
            ui.row(st().wide().mid(), |ui| {
                ui.col(st().grow(), |ui| {
                    ui.text(words::TRAIL_LOW_TITLE, ty(sp(15.0), c.text).bold(), st());
                    ui.text(words::trail_low_note(taka(s.low_line)), ty(sp(13.0), c.second), st());
                });
                let route = ui.route;
                let turn = move |app: &mut crate::app::App, _: &mut Ui, on: bool| {
                    app.say(route, Said::LowAlert as i64, vec![Val::N(i64::from(on))]);
                };
                kit::toggle(ui, s.low_alert, words::TRAIL_LOW_TITLE, Rc::new(turn));
            });
            ui.scroll(Axis::X, st().wide().mt(pt(12.0)), |ui| {
                ui.row(st().gap(pt(8.0)), |ui| {
                    for line in LOW_LINES {
                        let minor = line * 100;
                        let pick = act(ui, Said::LowBalance, vec![Val::N(minor)]);
                        chip(ui, &taka(minor), minor == s.low_line, c.surface2, Role::Radio, pick);
                    }
                });
            });
        });
        kit::note(ui, words::TRAIL_NOTE, st());
    });
}

/// This month's spending by shop, or by kind of payment when no shop is named. A tap filters the receipts.
fn places(ui: &mut Ui, s: &Summary) {
    let c = ui.look;
    kit::page(ui, words::PLACES_TITLE, false, close(ui), |ui| {
        ui.bit(st().h(pt(12.0)));
        page_card(ui, pt(18.0), |ui| {
            ui.text(words::PLACES_TOTAL, ty(sp(13.0), c.second), st());
            ui.text(taka(s.month_out), amount_type(40.0, c.text).shrink(sp(20.0)).cut(Cut::Clip), st());
            if !s.places.is_empty() && s.month_out > 0 {
                ui.row(st().wide().h(pt(12.0)).mt(pt(12.0)).circle().clip().gap(pt(3.0)), |ui| {
                    for p in &s.places {
                        ui.bit(Style { weight: p.total.max(1) as f32, ..st().h(pt(12.0)).bg(face_color(&p.name)) });
                    }
                });
            }
            if let Some(diff) = s.last_month_out.map(|last| s.month_out - last).filter(|d| *d != 0) {
                let amount = taka(diff.abs());
                let text = if diff > 0 { words::places_more(&amount) } else { words::places_less(&amount) };
                ui.text(text, ty(sp(13.0), c.second), st().mt(pt(10.0)));
            }
        });
        if let Some(most) = s.places.iter().map(|p| p.total.max(1)).max() {
            page_card(ui, pt(4.0), |ui| {
                for (i, p) in s.places.iter().enumerate() {
                    if i > 0 {
                        ui.rule(pt(1.0), c.separator, st());
                    }
                    let name = p.name.clone();
                    let pick = change(ui, move |chat, _| {
                        chat.filter = Filter::Place(name.clone());
                        chat.closing = chat.page.take();
                    });
                    ui.col(st().wide().click(pick).role(Role::Button).px2(pt(14.0), pt(12.0)), |ui| {
                        ui.row(st().wide().gap(pt(12.0)).mid(), |ui| {
                            letter(ui, &p.name, pt(40.0), 17.0);
                            ui.col(st().grow(), |ui| {
                                ui.text(p.name.as_str(), ty(sp(15.0), c.text).semi().one(), st());
                                ui.text(words::places_count(p.count, p.count), ty(sp(13.0), c.second), st());
                            });
                            ui.col(st().cross(Cross::End), |ui| {
                                ui.text(taka(p.total), ty(sp(15.0), c.text).bold().figures(), st());
                                if let Some(before) = p.before {
                                    ui.text(words::places_was(taka(before)), ty(sp(12.0), c.third), st());
                                }
                            });
                        });
                        let s = st().wide().h(pt(6.0)).m(pt(52.0), pt(10.0), 0.0, 0.0).circle().clip().bg(c.separator);
                        ui.stack(s, |ui| {
                            ui.bit(st().share_w(p.total as f32 / most as f32).tall().circle().bg(face_color(&p.name)));
                        });
                    });
                }
            });
        }
        kit::note(ui, words::PLACES_NOTE, st());
    });
}
