//! The tabs, Windows Phone style: one row of big names that slides with the finger, and a page of cards under each.

use super::data::{Group, Home};
use super::{Inbox, PAGES, Said, UNDER_BAR, act, cards, rows, stack};
use crate::app::kit::sp;
use crate::app::{App, Val, words};
use crate::ui::anim::Spec;
use crate::ui::build::{Mark, Ui};
use crate::ui::hash;
use crate::ui::lists::{Lay, Listed};
use crate::ui::style::{Cross, Moved, pt, st};
use crate::ui::text::ty;

const NAMES: [&str; 6] =
    [words::TAB_FOR_YOU, words::TAB_PEOPLE, words::TAB_MONEY, words::TAB_DELIVERIES, words::TAB_UNKNOWN, words::TAB_OTHER];
const FOR_YOU: usize = 0;
pub const MONEY: usize = 2;
const DELIVERIES: usize = 3;
const UNKNOWN: usize = 4;
const OTHER: usize = 5;

/// For you shows this many balances; Money shows them all.
const FOR_YOU_BALANCES: usize = 3;
const AHEAD_SHOWN: usize = 4;

/// What flies in can be read this many times sooner than it lands.
const READABLE: f32 = 2.0;

pub fn list_name(tab: usize) -> u64 {
    hash::add(hash::name("inbox.tab"), tab as u64)
}

/// One piece of a tab's page.
enum Piece<'a> {
    Date,
    Balances,
    Pinned,
    Ticket,
    Stack,
    CaughtUp,
    Questions,
    Ahead,
    Widgets,
    Scheduled,
    Bill,
    Month,
    Tiles,
    CleanUp,
    Parcel,
    Empty,
    Title(&'a Group),
    Row(&'a Group, usize),
    More(&'a Group),
    Pages,
}

impl Inbox {
    pub(super) fn tabs(&self, ui: &mut Ui) {
        let s = &self.shown;
        // The names fly in the first time; the page follows as soon as there are chats.
        let come = ui.once(hash::name("inbox.names"), true, Spec::SLOW);
        let filled = ui.once(hash::name("inbox.filled"), s.home.is_some(), Spec::SLOW);
        let pages = hash::add(ui.route, PAGES);
        let settled = ui.paged(pages).map_or(0, |(_, p)| p.place.map_or(0, |m| m.target.round() as usize));
        if settled != 0 {
            let to_first = move |_: &mut App, ui: &mut Ui| {
                let now = ui.now;
                if let Some((_, paged)) = ui.paged(pages) {
                    paged.go(0, now);
                }
            };
            ui.backs.push(to_first.into());
        }
        let top = ui.env.top;
        ui.col(st().full(), |ui| {
            ui.bit(st().px(0.0, top));
            self.top_bar(ui);
            self.names(ui, come, pages);
            let away = (1.0 - filled) * ui.env.raw(220.0);
            let moved = Moved { x: away, alpha: (filled * READABLE).clamp(0.001, 1.0), ..Moved::default() };
            let mut page = st().wide().grow();
            if filled < 1.0 {
                page = page.moved(moved);
            }
            ui.pages(PAGES, page.kept(), NAMES.len(), filled >= 1.0, |ui, tab| self.page(ui, tab));
        });
    }

    /// The names: the current one bright and at the start, the others dimmed, a dot counting what's unread.
    fn names(&self, ui: &mut Ui, come: f32, pages: u64) {
        let c = ui.look;
        let at = ui.page_at(PAGES);
        let look = ty(sp(36.0), c.text).display().spacing(sp(-1.2)).one();
        let small = ty(sp(11.0), c.on_accent).bold();
        let unread = |i: usize| self.shown.home.as_ref().and_then(|h| h.unread.get(i).copied()).unwrap_or(0);
        // Where each name starts.
        let gap = ui.px(pt(16.0));
        let mut starts = [0.0f32; NAMES.len()];
        for i in 1..NAMES.len() {
            let badge = match unread(i - 1) {
                0 => ui.px(pt(3.0)),
                n => (ui.size_of(&n.to_string(), small).w + 2.0 * ui.px(pt(5.0))).max(ui.px(pt(18.0))) + ui.px(pt(3.0)),
            };
            starts[i] = starts[i - 1] + ui.size_of(NAMES[i - 1], look).w + badge + gap;
        }
        let from = at.floor() as usize;
        let next = (from + 1).min(NAMES.len() - 1);
        let slide = -(starts[from] + (starts[next] - starts[from]) * (at - from as f32));
        ui.col(st().wide().p(0.0, pt(6.0), 0.0, 0.0), |ui| {
            let h = ui.size_of(NAMES[0], look).h;
            ui.stack(st().wide().px_h(h).clip(), |ui| {
                let moved = Moved { x: slide, ..Moved::default() };
                ui.row(st().afloat().kept().ml(pt(20.0)).gap(pt(16.0)).moved(moved), |ui| {
                    for (i, name) in NAMES.iter().enumerate() {
                        // One after another, the first time.
                        let late = (1.0 - come) * ui.env.raw(160.0 + 60.0 * i as f32);
                        let fly = Moved { x: late, alpha: (come * READABLE).clamp(0.0, 1.0), flat: true, ..Moved::default() };
                        let pick = move |_: &mut App, ui: &mut Ui| {
                            let now = ui.now;
                            if let Some((_, paged)) = ui.paged(pages) {
                                paged.go(i, now);
                            }
                        };
                        let count = unread(i);
                        let mut s = st().gap(pt(3.0)).round(pt(12.0)).press(pick).selected(at.round() as usize == i);
                        if come < 1.0 {
                            s = s.moved(fly);
                        }
                        ui.row(s, |ui| {
                            // The swipe dims the names it leaves, and never the counts: those are why one looks over.
                            let away = (i as f32 - at).abs().min(1.0);
                            ui.text(*name, look.color(c.text.fade(1.0 - 0.55 * away)), st());
                            if count > 0 {
                                let s = st().mt(pt(5.0)).min_w(pt(18.0)).circle().bg(c.accent).px2(pt(5.0), pt(1.0)).center();
                                ui.stack(s, |ui| {
                                    ui.text(count.to_string(), small.center(), st());
                                });
                            } else {
                                // Room for one, so the names don't jump when it comes.
                                ui.bit(st());
                            }
                        });
                    }
                });
            });
            self.dots(ui, at);
        });
    }

    /// A dot per tab; the wide one slides with the swipe.
    fn dots(&self, ui: &mut Ui, at: f32) {
        let c = ui.look;
        let raw = |v: f32| ui.env.raw(pt(v));
        let (gap, small, wide, h) = (raw(4.0), raw(8.0), raw(24.0), raw(4.0));
        let mut x = 0.0;
        let marks = (0..NAMES.len())
            .map(|i| {
                let grow = (1.0 - (i as f32 - at).abs()).clamp(0.0, 1.0);
                let w = small + (wide - small) * grow;
                let color = if grow > 0.5 { c.text } else { c.third.with_alpha(0.45) };
                let mark = Mark::Round { x, y: 0.0, w, h, radius: h / 2.0, color, width: 0.0 };
                x += w + gap;
                mark
            })
            .collect();
        let width = 24.0 + (NAMES.len() - 1) as f32 * 12.0;
        ui.draw(st().m(pt(20.0), pt(10.0), 0.0, pt(4.0)).w(pt(width)).h(pt(4.0)), marks);
    }

    fn page(&self, ui: &mut Ui, tab: usize) {
        let Some(home) = &self.shown.home else { return };
        let pieces = if tab == FOR_YOU { self.for_you(home) } else { self.senders(tab, home) };
        let name = list_name(tab);
        // A scrolled page fades out just under the names, where it would end in a hard line.
        let strip = pt(22.0);
        let gone = ui.known::<Listed>(hash::add(ui.route, name)).map_or(0.0, Listed::scrolled);
        let melt = (gone / ui.env.raw(strip)).clamp(0.0, 1.0);
        let lay =
            Lay { count: pieces.len(), before: ui.px(pt(6.0)), after: ui.env.bottom + ui.px(UNDER_BAR), gap: 0.0, up: false, lively: true };
        ui.list(name, st().full().melt(strip, melt), lay, |i| pieces[i].key(), |ui, i| self.piece(ui, tab, home, &pieces[i]));
    }

    /// The pinned faces, the fresh code, the unread chats as a stack of cards, then the widgets.
    fn for_you(&self, home: &Home) -> Vec<Piece<'_>> {
        let s = &self.shown;
        let mut all = vec![Piece::Date];
        let mut add = |when: bool, piece| {
            if when {
                all.push(piece);
            }
        };
        add(!s.balances.is_empty(), Piece::Balances);
        add(!home.pinned.is_empty(), Piece::Pinned);
        add(true, Piece::Ticket);
        add(!home.stack.is_empty(), Piece::Stack);
        add(home.stack.is_empty() && s.ticket.is_none() && s.questions.is_empty(), Piece::CaughtUp);
        add(!s.questions.is_empty(), Piece::Questions);
        add(!s.ahead.is_empty(), Piece::Ahead);
        add(home.month.is_some() || home.delivery.is_some(), Piece::Widgets);
        add(home.scheduled > 0, Piece::Scheduled);
        // A bill Coming up already lists isn't shown twice; another one from the same sender still is.
        let listed = home.bill.as_ref().is_some_and(|bill| {
            let amount = s.bill.as_ref().and_then(|(_, amount)| amount.as_ref());
            s.ahead
                .iter()
                .take(AHEAD_SHOWN)
                .any(|a| a.thread == bill.item.thread && a.due.as_ref().is_some_and(|due| amount.is_none_or(|amount| amount == due)))
        });
        add(home.bill.is_some() && !listed, Piece::Bill);
        all
    }

    /// Money opens with the balances, the code and the month; then each group is one frosted card of rows.
    fn senders<'a>(&'a self, tab: usize, home: &'a Home) -> Vec<Piece<'a>> {
        let s = &self.shown;
        let mut all = Vec::new();
        match tab {
            MONEY => {
                if !s.balances.is_empty() {
                    all.push(Piece::Balances);
                }
                all.push(Piece::Ticket);
                if home.month.is_some() {
                    all.push(Piece::Month);
                }
            }
            OTHER => {
                all.push(Piece::Tiles);
                if s.old_offers + s.old_codes > 0 {
                    all.push(Piece::CleanUp);
                }
            }
            DELIVERIES if home.delivery.is_some() && s.parcel.is_some() => all.push(Piece::Parcel),
            _ => {}
        }
        let groups = home.groups.get(tab).map_or(&[][..], Vec::as_slice);
        if groups.is_empty() {
            all.push(Piece::Empty);
        }
        for group in groups {
            all.push(Piece::Title(group));
            all.extend((0..group.rows.len()).map(|i| Piece::Row(group, i)));
            if group.count > group.rows.len() as i64 {
                all.push(Piece::More(group));
            }
        }
        if tab == MONEY {
            all.push(Piece::Pages);
        }
        all
    }

    fn piece(&self, ui: &mut Ui, tab: usize, home: &Home, piece: &Piece) {
        let s = &self.shown;
        let c = ui.look;
        match piece {
            Piece::Date => {
                let unread: i64 = home.unread.iter().skip(1).sum();
                let line = if unread > 0 { format!("{} · {}", home.date, words::tab_unread(unread, unread)) } else { home.date.clone() };
                ui.text(line, ty(sp(14.0), c.second).semi(), st().m(pt(20.0), pt(10.0), pt(20.0), pt(10.0)));
            }
            Piece::Balances if tab == FOR_YOU => {
                let shown = &s.balances[..s.balances.len().min(FOR_YOU_BALANCES)];
                cards::balances(ui, shown, s.balances.len(), true);
            }
            Piece::Balances => {
                ui.bit(st().h(pt(10.0)));
                cards::balances(ui, &s.balances, s.balances.len(), false);
            }
            Piece::Pinned => cards::pinned(ui, &home.pinned),
            Piece::Ticket => cards::ticket_slot(ui, s.ticket.as_ref(), if tab == FOR_YOU { pt(6.0) } else { pt(10.0) }),
            Piece::Stack => stack::unread(ui, &home.stack),
            Piece::CaughtUp => {
                let look = ty(sp(26.0), c.text).display();
                ui.text(words::DIGEST_NOTHING, look, st().m(pt(20.0), pt(16.0), pt(20.0), pt(16.0)).heading());
            }
            Piece::Questions => cards::questions(ui, &s.questions),
            Piece::Ahead => cards::ahead(ui, &s.ahead[..s.ahead.len().min(AHEAD_SHOWN)]),
            Piece::Widgets => {
                let row = st().wide().m(pt(16.0), pt(6.0), pt(16.0), pt(6.0)).gap(pt(10.0)).cross(Cross::Stretch);
                ui.row(row, |ui| {
                    if let Some(month) = &home.month {
                        cards::month(ui, month);
                    }
                    if let Some(row) = &home.delivery {
                        cards::delivery(ui, row, s.parcel.as_ref());
                    }
                });
            }
            Piece::Scheduled => {
                let line = words::tab_scheduled(home.scheduled, home.scheduled);
                let to = act(ui, Said::PickFilter, vec![Val::T("Scheduled".to_owned())]);
                cards::wide(ui, crate::ui::icons::Icon::Scheduled, words::FILTER_SCHEDULED, &line, to);
            }
            Piece::Bill => {
                if let (Some(row), Some((line, _))) = (&home.bill, &s.bill) {
                    let to = super::open(ui, row.item.thread);
                    cards::wide(ui, crate::ui::icons::Icon::Bill, &row.item.title, line, to);
                }
            }
            Piece::Month => {
                if let Some(month) = &home.month {
                    ui.row(st().wide().m(pt(16.0), pt(8.0), pt(16.0), pt(8.0)).gap(pt(10.0)), |ui| {
                        cards::stat(ui, words::MONEY_IN, &format!("+{}", month.money_in), true);
                        cards::stat(ui, words::MONEY_OUT, &month.money_out, false);
                    });
                }
            }
            Piece::Tiles => cards::tiles(ui, home, s.hidden),
            Piece::CleanUp => {
                let to = act(ui, Said::AskCleanUp, vec![]);
                cards::wide(ui, crate::ui::icons::Icon::Trash, words::CLEAN_UP_TITLE, &super::menus::clean_line(s), to);
            }
            Piece::Parcel => {
                if let (Some(row), Some(parcel)) = (&home.delivery, &s.parcel) {
                    cards::parcel(ui, row, parcel);
                }
            }
            Piece::Empty => {
                ui.text(words::TAB_EMPTY, ty(sp(15.0), c.second), st().m(pt(20.0), pt(40.0), pt(20.0), pt(40.0)));
            }
            Piece::Title(group) => rows::title(ui, group),
            Piece::Row(group, i) => rows::tab_row(ui, group, *i, tab == UNKNOWN),
            Piece::More(group) => rows::more(ui, group),
            Piece::Pages => cards::money_pages(ui),
        }
    }
}

impl Piece<'_> {
    /// Names it for good, so it keeps its place while others come and go.
    fn key(&self) -> u64 {
        let of = |group: &Group, n: u64| hash::add(hash::text(n, &group.title), hash::text(0, &group.see_all));
        match self {
            Piece::Title(group) => of(group, 1),
            Piece::More(group) => of(group, 2),
            Piece::Row(group, i) => hash::add(of(group, 3), group.rows[*i].item.thread as u64),
            Piece::Date => 100,
            Piece::Balances => 101,
            Piece::Pinned => 102,
            Piece::Ticket => 103,
            Piece::Stack => 104,
            Piece::CaughtUp => 105,
            Piece::Questions => 106,
            Piece::Ahead => 107,
            Piece::Widgets => 108,
            Piece::Scheduled => 109,
            Piece::Bill => 110,
            Piece::Month => 111,
            Piece::Tiles => 112,
            Piece::CleanUp => 113,
            Piece::Parcel => 114,
            Piece::Empty => 115,
            Piece::Pages => 116,
        }
    }
}

/// Goes to the Money tab, from a card of For you.
pub fn to_money(ui: &Ui) -> crate::ui::Act {
    let pages = hash::add(ui.route, PAGES);
    (move |_: &mut App, ui: &mut Ui| {
        let now = ui.now;
        if let Some((_, paged)) = ui.paged(pages) {
            paged.go(MONEY, now);
        }
    })
    .into()
}
