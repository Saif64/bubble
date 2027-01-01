//! Codes and money, and the pages Money opens: this year's fees, the services that charge, and the texts as a file.

use super::kit::{self, Line, face, taka_color};
use super::{Val, tells, words};
use crate::ui::Act;
use crate::ui::build::Ui;
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::Lay;
use crate::ui::style::{Cross, Main, Role, Style, st};
use crate::ui::text::{Type, ty};
use crate::wire::{Args, maybe};

/// What happened on any of these pages (`SmartPages.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    Filter,
    /// A text was tapped: its chat.
    Open,
    /// A code or a service, by its message.
    Copy,
    Stop,
    /// A quick choice of days.
    Quick,
    From,
    To,
    Save,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

/// Big digits, then what the code is for.
#[derive(Debug)]
struct Code {
    thread: i64,
    id: i64,
    digits: String,
    detail: String,
    /// Older than what is deleted by itself.
    faded: bool,
}

/// One money text.
#[derive(Debug)]
struct Paid {
    thread: i64,
    id: i64,
    title: String,
    amount: String,
    incoming: bool,
    sender: String,
    detail: String,
}

impl Paid {
    fn read(a: &mut Args) -> Option<Paid> {
        Some(Paid {
            thread: a.long()?,
            id: a.long()?,
            title: a.text()?,
            amount: a.text()?,
            incoming: a.flag()?,
            sender: a.text()?,
            detail: a.text()?,
        })
    }
}

#[derive(Default)]
pub struct Codes {
    cards: Vec<Code>,
    /// After how many hours they delete themselves; 0 for never.
    hours: i64,
}

#[derive(Default)]
pub struct Money {
    label: String,
    money_in: String,
    money_out: String,
    /// The part of it that came in.
    share: f32,
    rows: Vec<Paid>,
}

#[derive(Debug)]
struct Year {
    year: String,
    total: String,
    kinds: Vec<(usize, String)>,
    rows: Vec<Paid>,
}

#[derive(Default)]
pub struct Fees(Option<Year>);

/// A service that charges again and again.
#[derive(Debug)]
struct Service {
    thread: i64,
    id: i64,
    sender: String,
    name: String,
    cost: Option<String>,
    /// A day, a week, a month.
    period: Option<i64>,
    date: String,
    /// The text says how to stop it by SMS.
    stops: bool,
}

#[derive(Default)]
pub struct Services(Option<Vec<Service>>);

#[derive(Default)]
pub struct File {
    /// Which of the quick choices has the tick.
    quick: Option<usize>,
    from: String,
    to: String,
    /// How many texts that is, once they are read.
    count: Option<i64>,
}

/// Back on the left, the filter menu on the right, a large title, then the rows. Only the rows move.
fn page(ui: &mut Ui, title: &str, filter: bool, count: usize, key: impl Fn(usize) -> u64, row: impl Fn(&mut Ui, usize)) {
    let (env, c) = (ui.env, ui.look);
    ui.col(st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), 0.0), |ui| {
        ui.row(st().wide().m(14.0, 10.0, 14.0, 0.0).h(39.0).main(Main::Between).mid(), |ui| {
            let back = act(ui, Said::Back, vec![]);
            kit::small_button(ui, c.accent, (Icon::Back, 20.0), words::CHAT_BACK, 38.0, st(), back);
            if filter {
                let filter = act(ui, Said::Filter, vec![]);
                kit::small_button(ui, c.accent, (Icon::Filter, 18.0), words::INBOX_FILTER, 38.0, st(), filter);
            }
        });
        ui.text(title, ty(30.0, c.text).extra().spacing(-0.5), st().m(16.0, 4.0, 0.0, 8.0).heading());
        let lay = Lay { count, after: env.floor(), ..Lay::default() };
        ui.list(hash::name("rows"), st().wide().grow(), lay, key, row);
    });
}

fn small(color: Color) -> Type {
    ty(12.0, color)
}

fn card_style(ui: &Ui) -> Style {
    st().wide().m(12.0, 0.0, 12.0, 10.0).round(18.0).clip().bg(ui.look.surface).px2(14.0, 12.0)
}

/// A solid pill in a row: Copy, Stop.
fn chip(ui: &mut Ui, fill: Color, side: f32, label: &str, act: Act, inside: impl FnOnce(&mut Ui)) {
    let s = st().round(14.0).bg(fill).px2(side, 7.0).gap(6.0).mid().click(act).role(Role::Button).click_label(label);
    ui.row(s, inside);
}

impl Codes {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        let card = |a: &mut Args| Some(Code { thread: a.long()?, id: a.long()?, digits: a.text()?, detail: a.text()?, faded: a.flag()? });
        self.cards = a.list(card)?;
        self.hours = a.long()?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let none = usize::from(self.cards.is_empty());
        let card = |i: usize| i.checked_sub(none).and_then(|i| self.cards.get(i));
        let key = |i: usize| card(i).map_or(i as u64, |c| hash::add(hash::name("code"), c.id as u64));
        page(ui, words::FILTER_CODES, true, self.cards.len() + none + 1, key, |ui, i| match card(i) {
            Some(code) => code.view(ui),
            None if i < none => kit::empty(ui, Icon::Key, words::CODES_EMPTY_TITLE, words::CODES_EMPTY_BODY),
            None => {
                let words = match self.hours {
                    0 => words::CODES_NOTE_NEVER.to_owned(),
                    hours => words::codes_note(words::window_hours(hours, hours)),
                };
                kit::note(ui, &words, st().mt(4.0));
            }
        });
    }
}

impl Code {
    fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let s = card_style(ui).alpha(if self.faded { 0.55 } else { 1.0 }).click(act(ui, Said::Open, vec![Val::N(self.thread)]));
        ui.col(s, |ui| {
            ui.row(st().wide().mid(), |ui| {
                ui.text(self.digits.as_str(), ty(26.0, c.text).extra().spacing(4.0), st().grow());
                let (fill, ink) = if self.faded { (c.surface3, c.soft) } else { (c.accent, c.on_accent) };
                let copy = act(ui, Said::Copy, vec![Val::N(self.id)]);
                chip(ui, fill, 12.0, words::MENU_COPY, copy, |ui| {
                    ui.icon(Icon::Copy, 14.0, ink, st());
                    ui.text(words::MENU_COPY, ty(13.0, ink).bold(), st());
                });
            });
            ui.text(self.detail.as_str(), small(c.second), st().mt(4.0));
        });
    }
}

/// A tap opens the chat. A long title gives way to the amount.
fn money_row(ui: &mut Ui, row: &Paid) {
    let c = ui.look;
    let open = act(ui, Said::Open, vec![Val::N(row.thread)]);
    ui.row(st().wide().px2(14.0, 8.0).gap(10.0).mid().click(open), |ui| {
        face(ui, &row.sender, None, 40.0, st());
        ui.col(st().grow(), |ui| {
            ui.row(st().wide().gap(8.0), |ui| {
                ui.text(row.title.as_str(), ty(15.0, c.text).bold().one(), st().grow());
                ui.text(row.amount.as_str(), ty(14.0, taka_color(ui, row.incoming)).bold(), st());
            });
            ui.text(row.detail.as_str(), ty(13.0, c.second).line(16.9).one(), st().mb(8.0));
            ui.rule(0.0, c.separator, st());
        });
    });
}

impl Money {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        (self.label, self.money_in, self.money_out) = (a.text()?, a.text()?, a.text()?);
        self.share = a.long()? as f32 / 1000.0;
        self.rows = a.list(Paid::read)?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let last = self.rows.len() + 1;
        let key = |i: usize| if (1..last).contains(&i) { hash::add(hash::name("money"), self.rows[i - 1].id as u64) } else { i as u64 };
        page(ui, words::FILTER_MONEY, true, last + 1, key, |ui, i| match i {
            0 => self.month(ui),
            i if i < last => money_row(ui, &self.rows[i - 1]),
            _ => kit::note(ui, words::MONEY_NOTE, st().mt(8.0)),
        });
    }

    fn month(&self, ui: &mut Ui) {
        let c = ui.look;
        ui.col(card_style(ui), |ui| {
            ui.text(self.label.as_str(), small(c.second), st());
            ui.row(st().wide().mt(6.0).main(Main::Between), |ui| {
                // "In" and "Out" sit in the line of the 14sp words round them.
                let label = small(c.second).line(16.94);
                ui.col(st(), |ui| {
                    ui.text(words::MONEY_IN, label, st());
                    ui.text(self.money_in.as_str(), ty(20.0, c.money_in).bold(), st());
                });
                ui.col(st().cross(Cross::End), |ui| {
                    ui.text(words::MONEY_OUT, label, st());
                    ui.text(self.money_out.as_str(), ty(20.0, c.text).bold(), st());
                });
            });
            ui.stack(st().wide().mt(8.0).h(6.0).round(3.0).clip().bg(c.surface3), |ui| {
                ui.bit(st().share_w(self.share).h(6.0).bg(c.money_in));
            });
        });
    }
}

const KINDS: [&str; 5] = [words::FEES_CARD, words::FEES_SMS, words::FEES_EXCISE, words::FEES_ACCOUNT, words::FEES_TRANSFER];

impl Fees {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.0 = maybe(a, |a| {
            Some(Year {
                year: a.text()?,
                total: a.text()?,
                kinds: a.list(|a| Some((usize::try_from(a.long()?).ok()?, a.text()?)))?,
                rows: a.list(Paid::read)?,
            })
        })?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        // Never says "none" before the texts are read.
        let Some(year) = &self.0 else { return page(ui, words::FEES_TITLE, false, 0, |i| i as u64, |_, _| {}) };
        if year.rows.is_empty() {
            let none = |ui: &mut Ui, _| kit::empty(ui, Icon::Bill, words::FEES_EMPTY_TITLE, words::FEES_EMPTY_BODY);
            return page(ui, words::FEES_TITLE, false, 1, |i| i as u64, none);
        }
        let last = year.rows.len() + 1;
        let key = |i: usize| if (1..last).contains(&i) { hash::add(hash::name("fee"), year.rows[i - 1].id as u64) } else { i as u64 };
        page(ui, words::FEES_TITLE, false, last + 1, key, |ui, i| match i {
            0 => year.card(ui),
            i if i < last => money_row(ui, &year.rows[i - 1]),
            _ => kit::note(ui, words::FEES_NOTE, st().mt(8.0)),
        });
    }
}

impl Year {
    /// The total and what it is made of.
    fn card(&self, ui: &mut Ui) {
        let c = ui.look;
        ui.col(card_style(ui), |ui| {
            ui.text(self.year.as_str(), small(c.second), st());
            ui.text(self.total.as_str(), ty(20.0, c.text).bold(), st().m(0.0, 6.0, 0.0, 4.0));
            for (kind, amount) in &self.kinds {
                ui.row(st().wide().px2(0.0, 4.0).gap(8.0), |ui| {
                    ui.text(KINDS.get(*kind).copied().unwrap_or_default(), ty(14.0, c.second), st().grow());
                    ui.text(amount.as_str(), ty(14.0, c.text).semi(), st());
                });
            }
        });
    }
}

impl Services {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.0 = maybe(a, |a| {
            a.list(|a| {
                Some(Service {
                    thread: a.long()?,
                    id: a.long()?,
                    sender: a.text()?,
                    name: a.text()?,
                    cost: a.text(),
                    period: a.long(),
                    date: a.text()?,
                    stops: a.flag()?,
                })
            })
        })?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let Some(rows) = &self.0 else { return page(ui, words::PAID_TITLE, false, 0, |i| i as u64, |_, _| {}) };
        let none = usize::from(rows.is_empty());
        let service = |i: usize| i.checked_sub(none).and_then(|i| rows.get(i));
        let key = |i: usize| service(i).map_or(i as u64, |s| hash::add(hash::name("service"), s.id as u64));
        page(ui, words::PAID_TITLE, false, rows.len() + none + 1, key, |ui, i| match service(i) {
            Some(service) => service.view(ui),
            None if i < none => kit::empty(ui, Icon::Updates, words::PAID_EMPTY_TITLE, words::PAID_EMPTY_BODY),
            None => kit::note(ui, words::PAID_NOTE, st().mt(8.0)),
        });
    }
}

impl Service {
    fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let open = act(ui, Said::Open, vec![Val::N(self.thread)]);
        ui.row(st().wide().px2(14.0, 8.0).gap(10.0).mid().click(open), |ui| {
            face(ui, &self.sender, None, 40.0, st());
            ui.col(st().grow(), |ui| {
                // Room for a finger on Stop.
                ui.row(st().wide().min_h(if self.stops { 48.0 } else { 0.0 }).gap(8.0).mid(), |ui| {
                    ui.col(st().grow().pb(8.0), |ui| {
                        ui.text(self.name.as_str(), ty(15.0, c.text).bold().one(), st());
                        // Large text on a narrow phone needs a second line for the date, which stays in one piece.
                        let date = self.date.replace(' ', "\u{a0}");
                        let line = self.cost().into_iter().chain([date]).collect::<Vec<_>>().join(" · ");
                        ui.text(line, ty(13.0, c.second).line(16.9).lines(2), st());
                    });
                    if self.stops {
                        let stop = act(ui, Said::Stop, vec![Val::N(self.id)]);
                        chip(ui, c.accent, 14.0, &words::paid_stop_service(&self.name), stop, |ui| {
                            ui.text(words::PAID_STOP, ty(13.0, c.on_accent).bold().one(), st());
                        });
                    }
                });
                ui.rule(0.0, c.separator, st());
            });
        });
    }

    fn cost(&self) -> Option<String> {
        let cost = self.cost.as_ref()?;
        Some(match self.period {
            Some(0) => words::paid_per_day(cost),
            Some(1) => words::paid_per_week(cost),
            Some(2) => words::paid_per_month(cost),
            _ => cost.clone(),
        })
    }
}

impl File {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.quick = a.long().and_then(|i| usize::try_from(i).ok());
        (self.from, self.to) = (a.text()?, a.text()?);
        self.count = a.long();
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        page(
            ui,
            words::FILE_TITLE,
            false,
            1,
            |i| i as u64,
            |ui, _| {
                ui.col(st().wide(), |ui| self.choices(ui));
            },
        );
    }

    fn choices(&self, ui: &mut Ui) {
        kit::group(ui, 12.0, |ui| {
            let quick = [words::FILE_THIS_MONTH, words::FILE_LAST_MONTH, words::FILE_THIS_YEAR, words::FILE_LAST_YEAR];
            for (i, title) in quick.into_iter().enumerate() {
                let pick = Some(act(ui, Said::Quick, vec![Val::N(i as i64)]));
                kit::line(ui, Line { title, act: pick, check: self.quick == Some(i), last: i == 3, ..Line::default() });
            }
        });
        kit::group(ui, 12.0, |ui| {
            let (from, to) = (act(ui, Said::From, vec![]), act(ui, Said::To, vec![]));
            let day = |title, value, act, last| Line { title, value: Some(value), act: Some(act), chevron: true, last, ..Line::default() };
            kit::line(ui, day(words::FILE_FROM, &self.from, from, false));
            kit::line(ui, day(words::FILE_TO, &self.to, to, true));
        });
        kit::note(ui, &self.count.map(|n| words::file_texts(n, n)).unwrap_or_default(), st());
        let (color, ink, any) = (ui.look.accent, ui.look.on_accent, self.count.is_some_and(|n| n > 0));
        let save = act(ui, Said::Save, vec![]);
        kit::primary(ui, words::SCHEDULE_SAVE, color, ink, any, st().m(12.0, 8.0, 12.0, 8.0), save);
        kit::note(ui, words::FILE_NOTE, st());
    }
}
