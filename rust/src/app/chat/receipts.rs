//! A money sender's texts as receipts, newest first: the balance now on top, as the biggest number, then this month,
//! filters, the latest receipt in full, and older ones by day.

use super::money::{Money, Receipt, Summary};
use super::pages::Open;
use super::thread::bubble;
use super::{Chat, NEAR_END, Said, act, change};
use crate::app::kit::{self, sp, taka};
use crate::app::look::{ORANGE, face_color, initial};
use crate::app::{Val, sheets, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Mark, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::{Lay, Listed};
use crate::ui::path::Step;
use crate::ui::style::{Cross, Len, Moved, Role, Shape, Style, pt, st};
use crate::ui::text::{Cut, Type, ty};

/// What the list shows: all of them, one way, or one place.
#[derive(Clone, PartialEq, Eq, Default, Debug)]
pub enum Filter {
    #[default]
    All,
    Out,
    In,
    Place(String),
}

impl Filter {
    fn keeps(&self, r: &Receipt) -> bool {
        match self {
            Filter::All => true,
            Filter::Out => r.incoming == Some(false),
            Filter::In => r.incoming == Some(true),
            Filter::Place(name) => r.place == *name,
        }
    }
}

/// One piece of the list.
enum Line<'a> {
    Balance(&'a Summary),
    Month(&'a Summary),
    Filters(Vec<String>),
    /// A day, and what it came to.
    Day(&'a str, Option<i64>),
    Plain(&'a Receipt),
    Row {
        receipt: &'a Receipt,
        first: bool,
        last: bool,
    },
    /// In full: the newest, or the older one that was opened.
    Full {
        receipt: &'a Receipt,
        newest: bool,
    },
}

impl Line<'_> {
    fn key(&self) -> u64 {
        let named = |name: &str, id: u64| hash::add(hash::name(name), id);
        match self {
            Line::Balance(_) => hash::name("balance"),
            Line::Month(_) => hash::name("month"),
            Line::Filters(_) => hash::name("filters"),
            Line::Day(label, _) => hash::text(hash::name("day"), label),
            Line::Plain(r) => named("plain", r.id as u64),
            Line::Full { receipt, newest: true } => named("latest", receipt.id as u64),
            Line::Row { receipt, .. } | Line::Full { receipt, .. } => named("receipt", receipt.id as u64),
        }
    }
}

/// The older receipts under days, each day with what it came to, the newest receipt's day counting it too.
fn by_day<'a>(older: &[&'a Receipt], newest: Option<&'a Receipt>, opened: Option<i64>, out: &mut Vec<Line<'a>>) {
    // Texts without an amount and the receipt open in full break the card, so its ends are rounded around them.
    let is_row = |r: Option<&&Receipt>| r.is_some_and(|r| !r.amount.is_empty() && Some(r.id) != opened);
    for day in older.chunk_by(|a, b| a.day == b.day) {
        let label = &day[0].day;
        if !label.is_empty() {
            let counted = day.iter().copied().chain(newest.filter(|n| n.day == *label));
            let signed: Vec<i64> = counted.filter_map(|r| Some(if r.incoming? { r.minor? } else { -r.minor? })).collect();
            out.push(Line::Day(label, (!signed.is_empty()).then(|| signed.iter().sum())));
        }
        for (i, r) in day.iter().enumerate() {
            out.push(if r.amount.is_empty() {
                Line::Plain(r)
            } else if Some(r.id) == opened {
                Line::Full { receipt: r, newest: false }
            } else {
                let before = i.checked_sub(1).and_then(|i| day.get(i));
                Line::Row { receipt: r, first: !is_row(before), last: !is_row(day.get(i + 1)) }
            });
        }
    }
}

fn lines<'a>(money: &'a Money, filter: &Filter, opened: Option<i64>) -> Vec<Line<'a>> {
    let mut all = Vec::new();
    if let Some(s) = &money.summary {
        if s.balance.is_some() {
            all.push(Line::Balance(s));
        }
        if s.month_out > 0 || s.month_in > 0 {
            all.push(Line::Month(s));
        }
    }
    if money.receipts.iter().filter(|r| !r.amount.is_empty()).count() > 2 {
        let places = money.summary.iter().flat_map(|s| s.places.iter().take(2)).map(|p| p.name.clone());
        all.push(Line::Filters(places.collect()));
    }
    let shown: Vec<&Receipt> = money.receipts.iter().filter(|r| filter.keeps(r)).collect();
    let newest = shown.iter().copied().find(|r| !r.amount.is_empty());
    if let Some(receipt) = newest {
        all.push(Line::Full { receipt, newest: true });
    }
    let older: Vec<&Receipt> =
        shown.into_iter().filter(|r| newest.is_none_or(|n| n.id != r.id) && (*filter == Filter::All || !r.amount.is_empty())).collect();
    by_day(&older, newest, opened, &mut all);
    all
}

/// The surface every card of the receipts lies on.
pub fn card(ui: &Ui, s: Style, radius: f32) -> Style {
    let c = ui.look;
    s.round(radius).clip().bg(c.surface).border(pt(1.0), c.border)
}

/// Equal figures, in the heading face: a big amount.
pub fn amount_type(size: f32, color: Color) -> Type {
    ty(sp(size), color).display().figures()
}

pub fn title(r: &Receipt) -> &str {
    match r.incoming {
        _ if !r.title.is_empty() => &r.title,
        Some(true) => words::MONEY_RECEIVED,
        Some(false) => words::MONEY_PAID,
        None => words::MONEY_NOTICE,
    }
}

/// The shop or person when the text names one, else the kind of payment.
pub fn headline(r: &Receipt) -> &str {
    if r.name.is_empty() { title(r) } else { &r.name }
}

/// The torn edge between the amount and the details, with a notch on each side of the card, whose inside is [width]
/// pixels wide.
pub fn perforation(ui: &mut Ui, width: f32) {
    let c = ui.look;
    let (h, hole, side) = (ui.env.raw(pt(2.0)), ui.env.raw(pt(10.0)), ui.px(pt(18.0)));
    let notch = |x: f32| Mark::Round {
        x: x - hole,
        y: h / 2.0 - hole,
        w: 2.0 * hole,
        h: 2.0 * hole,
        radius: hole,
        color: c.background,
        width: 0.0,
    };
    let line = Mark::Line { from: (0.0, h / 2.0), to: (width, h / 2.0), width: h, color: c.border, dash: (h * 4.0, h * 3.0) };
    ui.draw(st().wide().px_h(h).m(0.0, pt(16.0), 0.0, pt(16.0)), vec![line, notch(-side), notch(width + side)]);
}

/// Two facts side by side, and as many rows of them as it takes.
pub fn facts(ui: &mut Ui, all: &[(&str, String)]) {
    let c = ui.look;
    for pair in all.chunks(2) {
        ui.row(st().wide().mb(pt(12.0)).gap(pt(16.0)), |ui| {
            for (label, value) in pair {
                ui.col(st().grow(), |ui| {
                    ui.text(*label, ty(sp(12.0), c.third), st());
                    let look = ty(sp(14.0), c.text).semi().figures();
                    let look = if *label == words::RECEIPT_TRX || *label == words::SHARE_REFERENCE { look.mono() } else { look };
                    ui.text(value.as_str(), look, st().mt(pt(3.0)));
                });
            }
            if pair.len() == 1 {
                ui.bit(st().grow());
            }
        });
    }
}

/// A pill of a button: solid, or only its edge.
pub fn button(ui: &mut Ui, label: &str, filled: bool, s: Style, act: Act) {
    let c = ui.look;
    let s = if filled { s.bg(c.ink) } else { s.border(pt(1.0), c.border) };
    ui.stack(s.circle().min_h(pt(44.0)).press(act).center(), |ui| {
        ui.text(label, ty(sp(14.0), if filled { c.on_ink } else { c.text }).semi().center().one(), st());
    });
}

/// A chip that can be on.
pub fn chip(ui: &mut Ui, label: &str, on: bool, ground: Color, role: Role, act: Act) {
    let c = ui.look;
    let s = st().min_h(pt(36.0)).circle().bg(if on { c.ink } else { ground }).border(pt(1.0), if on { Color::CLEAR } else { c.border });
    ui.stack(s.click(act).role(role).selected(on).px2(pt(14.0), 0.0).center(), |ui| {
        ui.text(label, ty(sp(13.0), if on { c.on_ink } else { c.text }).semi().one(), st());
    });
}

/// A letter on its own colour.
pub fn letter(ui: &mut Ui, name: &str, size: f32, letters: f32) {
    ui.stack(st().size(size).round(size * 0.34).bg(face_color(name)).center().silent(), |ui| {
        ui.text(initial(name), ty(sp(letters), Color::WHITE).display(), st());
    });
}

/// A named shop gets its letter on its colour; a payment with no name gets its direction.
fn tile(ui: &mut Ui, r: &Receipt, size: f32) {
    let c = ui.look;
    if r.name.chars().any(char::is_alphabetic) {
        letter(ui, &r.name, size, 18.0);
        return;
    }
    let tint = if r.incoming == Some(true) { c.money_in } else { c.text };
    let icon = match r.incoming {
        _ if !r.due.is_empty() => Icon::Bill,
        Some(true) => Icon::MoneyIn,
        Some(false) => Icon::MoneyOut,
        None => Icon::Money,
    };
    ui.stack(st().size(size).round(size * 0.34).bg(tint.with_alpha(0.12)).center(), |ui| ui.icon(icon, pt(20.0), tint, st()));
}

/// Balances as one drawn line, oldest on the left, with the low line dashed when there is one, and the stretches no
/// text explains marked. Drawn once per change: nothing moves while it is there.
pub fn balance_line(ui: &mut Ui, points: &[i64], low: Option<i64>, gaps: &[usize], w: f32, h: f32, s: Style) {
    let c = ui.look;
    let px = |dp: f32| ui.env.raw(dp);
    let (Some(&least), Some(&most)) = (points.iter().min(), points.iter().max()) else { return };
    let least = low.map_or(least, |l| least.min(l));
    let most = most.max(low.unwrap_or(0) + 1).max(least + 1);
    let inset = px(6.0);
    let x = |i: usize| inset + i as f32 * (w - 2.0 * inset) / (points.len() - 1).max(1) as f32;
    let y = |v: i64| inset + (most - v) as f32 / (most - least) as f32 * (h - 2.0 * inset);
    let mut marks = Vec::new();
    if let Some(low) = low {
        let (from, to) = ((0.0, y(low)), (w, y(low)));
        marks.push(Mark::Line { from, to, width: px(1.5), color: c.third, dash: (px(4.0), px(4.0)) });
    }
    let steps = points.iter().enumerate().map(|(i, &v)| if i == 0 { Step::Move(x(i), y(v)) } else { Step::Line(x(i), y(v)) });
    marks.push(Mark::Curve { steps: steps.collect(), color: c.accent, width: px(2.5) });
    for &i in gaps.iter().filter(|&&i| i > 0 && i < points.len()) {
        let steps = vec![Step::Move(x(i - 1), y(points[i - 1])), Step::Line(x(i), y(points[i]))];
        marks.push(Mark::Curve { steps, color: ORANGE, width: px(3.5) });
    }
    let (ex, ey) = (x(points.len() - 1), y(points[points.len() - 1]));
    for (r, color) in [(px(6.0), c.surface), (px(4.0), c.accent)] {
        marks.push(Mark::Round { x: ex - r, y: ey - r, w: 2.0 * r, h: 2.0 * r, radius: r, color, width: 0.0 });
    }
    ui.draw(Style { w: Len::Px(w), h: Len::Px(h), ..s }.silent(), marks);
}

/// The balance line on the card shows this many of the newest balances.
const SPARK: usize = 14;

impl Chat {
    /// "Receipts | Original SMS", its thumb sliding.
    pub(super) fn receipt_tabs(&self, ui: &mut Ui) {
        let c = ui.look;
        let receipts = !self.original;
        let (edge, pad) = (ui.px(pt(16.0)), ui.px(pt(3.0)));
        let half = (ui.env.w - 2.0 * (edge + pad)) / 2.0;
        let key = ui.own(hash::name("receipt.tabs"));
        let x = ui.to(key, if receipts { 0.0 } else { 1.0 }, Spec::DEFAULT) * half;
        let s = st().wide().m(pt(16.0), 0.0, pt(16.0), pt(10.0)).circle().bg(c.surface).border(pt(1.0), c.border);
        ui.stack(s.pad(pt(3.0)), |ui| {
            ui.bit(st().px_w(half).h(pt(40.0)).circle().bg(c.ink).moved(Moved { x, flat: true, ..Moved::default() }));
            ui.row(st().wide().h(pt(40.0)), |ui| {
                for (i, label) in [words::RECEIPTS_TAB, words::RECEIPTS_ORIGINAL].into_iter().enumerate() {
                    let on = (i == 0) == receipts;
                    let pick = change(ui, move |chat, _| chat.original = i == 1);
                    ui.stack(st().grow().tall().circle().click(pick).role(Role::Tab).selected(on).center(), |ui| {
                        ui.text(label, ty(sp(14.0), if on { c.on_ink } else { c.second }).semi().one(), st());
                    });
                }
            });
        });
    }

    pub(super) fn receipt_list(&self, ui: &mut Ui, money: &Money) {
        let all = lines(money, &self.filter, self.opened);
        let after = ui.env.bottom + ui.px(24.0);
        let before = self.header_height(ui) + ui.px(8.0);
        let lay = Lay { count: all.len(), before, after, ..Lay::default() };
        let id = ui.list(hash::name("receipts"), st().full(), lay, |i| all[i].key(), |ui, i| self.line(ui, &all[i]));
        // Counted in rows still to come: a phone's height of them is ten or so.
        let near = ui.known::<Listed>(id).is_some_and(|l| l.first_row() > 0 && l.first_row() + NEAR_END + 10 > all.len());
        let count = self.rows.len();
        if near && self.asked != count {
            ui.later.push(change(ui, move |chat, _| chat.asked = count));
            ui.later.push(act(ui, Said::Older, vec![]));
        }
    }

    fn line(&self, ui: &mut Ui, line: &Line) {
        let side = pt(16.0);
        match line {
            Line::Balance(s) => balance_card(ui, s),
            Line::Month(s) => month_card(ui, s),
            Line::Filters(places) => self.filters(ui, places),
            Line::Day(label, total) => day_heading(ui, label, *total),
            Line::Plain(r) => {
                ui.stack(st().wide().m(side, pt(6.0), side, pt(6.0)), |ui| {
                    bubble(ui, self.plain(ui, &r.text, false), vec![], st());
                });
            }
            Line::Row { receipt, first, last } => receipt_row(ui, receipt, *first, *last),
            Line::Full { receipt, newest } => self.full(ui, receipt, *newest),
        }
    }

    /// All, Spending, Money in, and the two places most spent at this month.
    fn filters(&self, ui: &mut Ui, places: &[String]) {
        let mut chips = vec![
            (Filter::All, words::RECEIPT_FILTER_ALL),
            (Filter::Out, words::RECEIPT_FILTER_OUT),
            (Filter::In, words::RECEIPT_FILTER_IN),
        ];
        chips.extend(places.iter().map(|p| (Filter::Place(p.clone()), p.as_str())));
        if let Filter::Place(picked) = &self.filter
            && !places.contains(picked)
        {
            chips.push((self.filter.clone(), picked));
        }
        let ground = ui.look.surface;
        ui.scroll(Axis::X, st().wide(), |ui| {
            ui.row(st().p(pt(16.0), 0.0, pt(16.0), pt(12.0)).gap(pt(8.0)), |ui| {
                for (filter, label) in chips {
                    let on = filter == self.filter;
                    let next = if on { Filter::All } else { filter };
                    let pick = change(ui, move |chat, _| chat.filter = next.clone());
                    chip(ui, label, on, ground, Role::Tab, pick);
                }
            });
        });
    }

    fn full(&self, ui: &mut Ui, r: &Receipt, newest: bool) {
        let c = ui.look;
        let id = r.id;
        let inside = ui.env.w - 2.0 * (ui.px(pt(16.0)) + ui.px(pt(18.0)));
        let mut s = card(ui, st().wide().m(pt(16.0), 0.0, pt(16.0), pt(16.0)), 28.0).pad(pt(18.0));
        if !newest {
            s = s.click(change(ui, |chat, _| chat.opened = None)).click_label(words::RECEIPT_CLOSE);
        }
        ui.col(s, |ui| {
            ui.row(st().wide().gap(pt(12.0)).mid(), |ui| {
                tile(ui, r, pt(44.0));
                ui.col(st().grow(), |ui| {
                    ui.text(headline(r), ty(sp(16.0), c.text).bold().one(), st());
                    let line = if r.name.is_empty() { r.time.clone() } else { format!("{} · {}", title(r), r.time) };
                    ui.text(line, ty(sp(13.0), c.second).one(), st());
                });
            });
            let color = if r.incoming == Some(true) { c.money_in } else { c.text };
            ui.text(r.amount.as_str(), amount_type(32.0, color), st().mt(pt(12.0)));
            perforation(ui, inside);
            let named = r.name.chars().any(char::is_alphabetic);
            let party = if r.incoming == Some(true) { words::RECEIPT_FROM } else { words::RECEIPT_TO };
            // A name is in the title already.
            let other = if named { "" } else { r.party.as_str() };
            let all = [
                (words::RECEIPT_DUE, r.due.as_str()),
                (words::RECEIPT_BALANCE, &r.balance),
                (words::RECEIPT_FEE, &r.fee),
                (party, other),
                (words::RECEIPT_ACCOUNT, &r.account),
                (words::RECEIPT_TRX, &r.trx),
            ];
            let shown = all.iter().filter(|(_, value)| !value.is_empty());
            facts(ui, &shown.map(|(label, value)| (*label, (*value).to_owned())).collect::<Vec<_>>());
            ui.row(st().wide().gap(pt(8.0)).mid(), |ui| {
                let share =
                    change(ui, move |chat, _| chat.page = Some(Open::Share { id, balance: false, account: false, reference: true }));
                let s = st().size(pt(44.0)).circle().border(pt(1.0), c.border).press(share).label(words::SHARE_TITLE).center();
                ui.stack(s, |ui| ui.icon(Icon::Share, pt(18.0), c.text, st()));
                if !r.trx.is_empty() {
                    // Tapped once, it says so.
                    let copied = self.copied.contains(&id);
                    let mark = change(ui, move |chat, _| {
                        chat.copied.insert(id);
                    });
                    let copy = act(ui, Said::CopyText, vec![Val::T(r.trx.clone())]);
                    let label = if copied { words::RECEIPT_COPIED } else { words::RECEIPT_COPY_TRX };
                    button(ui, label, true, st().grow(), sheets::then(mark, copy));
                }
                let (route, list) = (ui.route, ui.own(super::LIST));
                let see = change(ui, move |chat, ui| {
                    chat.original = true;
                    let key = chat.rows.iter().find(|r| matches!(&r.row, super::Row::Bubble(b) if b.id == id)).map(|r| r.key);
                    if let Some(key) = key {
                        ui.listed_or_new(list, route).go_to(key, false);
                    }
                });
                button(ui, words::RECEIPT_SEE_SMS, false, st().grow(), see);
            });
        });
    }
}

/// The balance now, the biggest number on the screen, with its line and whether the balances add up. Opens the trail.
fn balance_card(ui: &mut Ui, s: &Summary) {
    let c = ui.look;
    let Some(balance) = s.balance else { return };
    let open = change(ui, |chat, _| chat.page = Some(Open::Trail { range: 1 }));
    let inside = ui.env.w - 2.0 * (ui.px(pt(16.0)) + ui.px(pt(18.0)));
    let k = card(ui, st().wide().m(pt(16.0), pt(4.0), pt(16.0), pt(10.0)), 28.0).press(open).click_label(words::TRAIL_TITLE);
    ui.col(k.pad(pt(18.0)), |ui| {
        ui.row(st().wide().mid(), |ui| {
            ui.text(words::RECEIPT_BALANCE_NOW, ty(sp(13.0), c.second), st().grow());
            if s.low() {
                let look = ty(sp(12.0), c.text).bold();
                ui.text(words::RECEIPT_LOW, look, st().circle().bg(ORANGE.with_alpha(0.28)).px2(pt(9.0), pt(3.0)));
            }
        });
        ui.text(taka(balance), amount_type(44.0, c.text).shrink(sp(22.0)).cut(Cut::Clip), st().mt(pt(2.0)).heading());
        let points: Vec<i64> = s.trail.iter().skip(s.trail.len().saturating_sub(SPARK)).map(|p| p.1).collect();
        if points.len() > 1 {
            let h = ui.px(pt(52.0));
            balance_line(ui, &points, s.low().then_some(s.low_line), &[], inside, h, st().mt(pt(10.0)));
        }
        ui.row(st().wide().mt(pt(10.0)).mid(), |ui| {
            let missing = s.gaps.len() as i64;
            if missing > 0 {
                status(ui, Icon::Alert, &words::receipt_missing(missing, missing), ORANGE);
            } else if s.checked > 0 {
                status(ui, Icon::Check, &words::receipt_add_up(s.checked, s.checked), c.money_in);
            }
            ui.bit(st().grow());
            ui.icon(Icon::Trail, pt(18.0), c.second, st());
        });
    });
}

fn status(ui: &mut Ui, icon: Icon, text: &str, tint: Color) {
    let ink = ui.look.text;
    ui.row(st().gap(pt(5.0)).mid(), |ui| {
        ui.icon(icon, pt(15.0), tint, st());
        ui.text(text, ty(sp(13.0), ink).semi(), st());
    });
}

/// This month in a line: spent, came in, fees. Opens "Where it went".
fn month_card(ui: &mut Ui, s: &Summary) {
    let c = ui.look;
    let open = change(ui, |chat, _| chat.page = Some(Open::Places));
    let k = card(ui, st().wide().m(pt(16.0), 0.0, pt(16.0), pt(12.0)), 22.0).press(open).click_label(words::PLACES_TITLE);
    ui.row(k.px2(pt(16.0), pt(12.0)).gap(pt(16.0)).mid(), |ui| {
        let figure = |ui: &mut Ui, label: &str, value: i64, tint: Color| {
            ui.col(st(), |ui| {
                ui.text(label, ty(sp(12.0), c.second).one(), st());
                ui.text(taka(value), ty(sp(16.0), tint).bold().figures().one(), st());
            });
        };
        figure(ui, words::RECEIPT_MONTH_OUT, s.month_out, c.text);
        if s.month_in > 0 {
            figure(ui, words::RECEIPT_MONTH_IN, s.month_in, c.money_in);
        }
        if s.month_fees > 0 {
            figure(ui, words::RECEIPT_FEES, s.month_fees, c.text);
        }
        ui.bit(st().grow());
        ui.icon(Icon::Chevron, pt(16.0), c.third, st());
    });
}

/// "Sunday" with what the day came to, "−৳2,562.50".
fn day_heading(ui: &mut Ui, label: &str, total: Option<i64>) {
    let look = ty(sp(13.0), ui.look.second).semi();
    ui.row(st().wide().m(pt(22.0), pt(8.0), pt(22.0), pt(8.0)), |ui| {
        ui.text(label, look, st().grow().heading());
        if let Some(total) = total {
            ui.text(kit::signed(total), look.figures(), st());
        }
    });
}

/// One older receipt: a row in its day's card. A tap opens it in full.
fn receipt_row(ui: &mut Ui, r: &Receipt, first: bool, last: bool) {
    let c = ui.look;
    let id = r.id;
    let (top, bottom) = (if first { pt(24.0) } else { 0.0 }, if last { pt(24.0) } else { 0.0 });
    let open = change(ui, move |chat, _| chat.opened = Some(id));
    let s = st().wide().m(pt(16.0), 0.0, pt(16.0), if last { pt(6.0) } else { 0.0 });
    let s = s.shape(Shape::Round([top, top, bottom, bottom])).clip().bg(c.surface).click(open);
    ui.col(s.click_label(words::RECEIPT_OPEN).role(Role::Button), |ui| {
        if !first {
            ui.rule(pt(1.0), c.separator, st());
        }
        ui.row(st().wide().px2(pt(16.0), pt(12.0)).gap(pt(12.0)).mid(), |ui| {
            tile(ui, r, pt(40.0));
            ui.col(st().grow(), |ui| {
                ui.text(headline(r), ty(sp(15.0), c.text).semi().one(), st());
                let when = [&r.due, &r.clock, &r.time].into_iter().find(|t| !t.is_empty()).map_or("", String::as_str);
                let line = if r.name.is_empty() { when.to_owned() } else { format!("{} · {when}", title(r)) };
                ui.text(line, ty(sp(13.0), c.second).one(), st());
            });
            ui.col(st().cross(Cross::End), |ui| {
                let color = if r.incoming == Some(true) { c.money_in } else { c.text };
                ui.text(r.amount.as_str(), ty(sp(15.0), color).bold().figures(), st());
                if !r.balance.is_empty() {
                    ui.text(r.balance.as_str(), ty(sp(12.0), c.third).figures(), st());
                }
            });
        });
    });
}
