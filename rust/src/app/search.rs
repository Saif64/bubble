//! Search: everything, or one chat. Results come as they are typed for.

use super::kit::{self, Box1, Typed, floating};
use super::{App, Page, Val, tells, words};
use crate::ui::build::{Action, FieldKind, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::Lay;
use crate::ui::style::{Cross, st};
use crate::ui::text::{Span, Words, ty};
use crate::wire::{Args, maybe, part};
use std::ops::Range;
use std::rc::Rc;

/// What happened here (`SearchPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Cancel,
    Open,
    Typed,
}

const LIST: u64 = hash::name("search.list");
const QUERY: u64 = hash::name("search.query");

/// A chat whose name or number matches, or a message whose text does.
struct Hit {
    thread: i64,
    key: String,
    title: String,
    time: String,
    text: String,
    found: Option<Range<usize>>,
    photo: Option<String>,
}

#[derive(Default)]
pub struct Search {
    query: Typed,
    /// What was searched for; blank before typing.
    searched: String,
    chats: Vec<Hit>,
    messages: Vec<Hit>,
}

fn hit(a: &mut Args) -> Option<Hit> {
    let (thread, key, title, time, text) = (a.long()?, a.text()?, a.text()?, a.text()?, a.text()?);
    let found = maybe(a, |a| Some((a.long()?, a.long()?)))?.and_then(|(from, to)| part(&text, from, to));
    Some(Hit { thread, key, title, time, text, found, photo: a.text() })
}

/// A line of the list: a heading, or a result.
enum Line<'a> {
    Head(String),
    Hit(&'a Hit),
}

impl Search {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.searched = a.text()?;
        self.chats = a.list(hit)?;
        self.messages = a.list(hit)?;
        self.query.read(a)
    }

    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let env = ui.env;
        let s = st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), env.dp(env.keyboard));
        ui.col(s, |ui| {
            // 42dp tall like the field; the Cancel pill's 48dp touch target overflows it.
            ui.row(st().wide().m(12.0, 12.0, 12.0, 6.0).h(42.0).gap(8.0).mid(), |ui| {
                self.field(ui);
                let cancel = tells(ui, Said::Cancel as i64, vec![]);
                kit::pill(ui, words::ACTION_CANCEL, ty(14.0, c.accent).semi(), st(), cancel);
            });
            if !self.searched.trim().is_empty() && self.chats.is_empty() && self.messages.is_empty() {
                ui.col(st().wide().p(24.0, 110.0, 24.0, 0.0).mid(), |ui| {
                    let s = floating(ui, st().size(84.0).circle().center());
                    ui.stack(s, |ui| ui.icon(Icon::Search, 38.0, c.accent, st()));
                    ui.text(words::SEARCH_EMPTY_TITLE, ty(18.0, c.text).bold(), st().mt(16.0));
                    ui.text(words::search_empty_body(&self.searched), ty(13.0, c.second).center(), st().mt(4.0));
                });
            } else {
                self.results(ui);
            }
        });
    }

    /// The search pill, which flew up here from the inbox.
    fn field(&self, ui: &mut Ui) {
        let c = ui.look;
        let s = floating(ui, st().grow().h(42.0).round(21.0).p(14.0, 0.0, 12.0, 0.0).gap(8.0).mid());
        ui.row(s.grows(hash::name("search")), |ui| {
            ui.icon(Icon::Search, 16.0, c.second, st());
            let route = ui.route;
            let on_text: crate::ui::OnText = Rc::new(move |app: &mut App, _: &mut Ui, text: &str| {
                if let Some(Page::Search(page)) = app.page_mut(route) {
                    text.clone_into(&mut page.query.text);
                }
                app.say(route, Said::Typed as i64, vec![Val::T(text.to_owned())]);
            });
            let hide = (|_: &mut App, ui: &mut Ui| ui.orders.push(crate::ui::build::Order::HideKeyboard)).into();
            let field = Box1 {
                name: QUERY,
                look: ty(14.0, c.text).one(),
                hint: "",
                kind: FieldKind::Plain,
                action: Action::Search,
                // The keyboard comes up as the screen opens.
                focus: true,
                on_text,
                on_action: Some(hide),
            };
            kit::one_line(ui, &self.query, field, st().grow());
        });
    }

    fn results(&self, ui: &mut Ui) {
        let mut lines = Vec::new();
        let count = |all: &[Hit]| i64::try_from(all.len()).unwrap_or_default();
        for (hits, head) in
            [(&self.chats, words::search_chats(count(&self.chats))), (&self.messages, words::search_messages(count(&self.messages)))]
        {
            if !hits.is_empty() {
                lines.push(Line::Head(head));
                lines.extend(hits.iter().map(Line::Hit));
            }
        }
        let key = |i: usize| match &lines[i] {
            Line::Head(_) => hash::add(hash::name("head"), u64::from(i > 0)),
            Line::Hit(hit) => hash::text(hash::start(), &hit.key),
        };
        let lay = Lay { count: lines.len(), after: ui.env.floor() - ui.env.keyboard.max(0.0), ..Lay::default() };
        ui.list(LIST, st().wide().grow(), lay, key, |ui, i| match &lines[i] {
            Line::Head(words) => kit::section(ui, words, 10.0),
            Line::Hit(hit) => result(ui, hit),
        });
    }
}

/// A row as in the inbox; the match is bold and bright.
fn result(ui: &mut Ui, hit: &Hit) {
    let c = ui.look;
    let open = tells(ui, Said::Open as i64, vec![Val::N(hit.thread)]);
    ui.row(st().wide().click(open).px2(14.0, 8.0).gap(10.0).mid(), |ui| {
        kit::face(ui, &hit.title, hit.photo.as_deref(), 40.0, st());
        ui.col(st().grow(), |ui| {
            ui.row(st().wide().cross(Cross::Start), |ui| {
                ui.text(hit.title.as_str(), ty(15.0, c.text).bold().one(), st().grow());
                ui.text(hit.time.as_str(), ty(12.0, c.second), st());
            });
            let mut text: Words = hit.text.as_str().into();
            text.spans.extend(hit.found.clone().map(|at| Span { at, color: c.text, bg: Color::CLEAR, weight: 700, underline: false }));
            ui.text(text, ty(13.0, c.second).line(16.9).one(), st().mb(8.0));
            ui.rule(0.0, c.separator, st());
        });
    });
}
