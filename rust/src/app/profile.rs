//! Who a chat is with, and what goes only for them.

use super::kit::{self, End, Lead, Line, Typed};
use super::look::RED;
use super::{App, Page, Val, sheets, tells, words};
use crate::ui::Act;
use crate::ui::build::{Axis, Ui};
use crate::ui::color::Color;
use crate::ui::icons::Icon;
use crate::ui::style::{Main, st};
use crate::ui::text::{Cut, ty};
use crate::wire::{Args, maybe};
use std::rc::Rc;

/// What happened here (`ProfilePage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    Edit,
    Call,
    CopyNumber,
    Search,
    OpenChat,
    ToggleMute,
    TogglePin,
    Sound,
    PhotosAndLinks,
    Block,
    Hide,
    Delete,
    ConfirmDelete,
    Typed,
    ConfirmBlock,
    PickContact,
    DismissSheet,
    GuardDismissed,
    GuardLock,
}

/// A payment or a request between the two of you.
#[derive(Debug)]
struct Paid {
    thread: i64,
    /// Sent; None for a request.
    out: Option<bool>,
    amount: String,
    date: String,
    /// The day a request was paid.
    paid: Option<String>,
}

#[derive(Debug)]
struct Money {
    sent: Option<String>,
    received: Option<String>,
    lines: Vec<Paid>,
}

#[derive(Default)]
pub struct Profile {
    thread: i64,
    title: String,
    photo: Option<String>,
    detail: String,
    number: Option<String>,
    callable: bool,
    /// One person or sender, rather than a group.
    single: bool,
    pinned: bool,
    muted: bool,
    blocked: bool,
    hidden: bool,
    own: Option<Color>,
    sound: Option<String>,
    money: Option<Money>,
    blocking: bool,
    deleting: bool,
    /// Hiding was asked for on a phone without a lock.
    asking: bool,
    block: Typed,
}

fn act(ui: &Ui, what: Said) -> Act {
    tells(ui, what as i64, vec![])
}

impl Profile {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.thread = a.long()?;
        self.title = a.text()?;
        self.photo = a.text();
        self.detail = a.text()?;
        self.number = a.text();
        for flag in [&mut self.callable, &mut self.single, &mut self.pinned, &mut self.muted, &mut self.blocked, &mut self.hidden] {
            *flag = a.flag()?;
        }
        self.own = a.long().map(|c| Color(c as u32));
        self.sound = a.text();
        self.money = maybe(a, |a| {
            let (sent, received) = (a.text(), a.text());
            let lines = a.list(|a| Some(Paid { thread: a.long()?, out: a.flag(), amount: a.text()?, date: a.text()?, paid: a.text() }))?;
            Some(Money { sent, received, lines })
        })?;
        self.blocking = a.flag()?;
        self.deleting = a.flag()?;
        self.asking = a.flag()?;
        self.block.read(a)
    }

    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let env = ui.env;
        ui.stack(st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), 0.0), |ui| {
            ui.scroll(Axis::Y, st().full(), |ui| {
                // The 48dp touch targets overflow the bar, so 9dp puts the back button's circle 14dp in.
                ui.row(st().wide().m(9.0, 10.0, 14.0, 0.0).h(39.0).main(Main::Between).mid(), |ui| {
                    let back = act(ui, Said::Back);
                    kit::small_button(ui, c.accent, Icon::Back, words::CHAT_BACK, 38.0, 20.0, st().ml(5.0), back);
                    // A group has no one contact to edit.
                    if self.single {
                        kit::pill(ui, words::PROFILE_EDIT, ty(15.0, c.accent).semi(), st(), act(ui, Said::Edit));
                    }
                });
                self.header(ui);
                self.actions(ui);
                self.rows(ui);
                // The last row scrolls clear of the navigation bar.
                ui.bit(st().h(env.dp(env.bottom)));
            });
        });
        self.sheets(ui);
    }

    fn header(&self, ui: &mut Ui) {
        let c = ui.look;
        // 12dp under the header, less the buttons' 5dp touch margin.
        ui.col(st().wide().p(0.0, 2.0, 0.0, 7.0).mid(), |ui| {
            kit::face(ui, &self.title, self.photo.as_deref(), 92.0, st().hero(kit::face_key(self.thread)));
            let look = ty(24.0, c.text).extra().center();
            ui.text(self.title.as_str(), look, st().m(16.0, 8.0, 16.0, 0.0).hero(kit::name_key(self.thread)).heading());
            ui.text(self.detail.as_str(), ty(13.0, c.second).center(), st());
        });
    }

    /// Four labelled buttons, spread evenly.
    fn actions(&self, ui: &mut Ui) {
        let soft = ui.look.soft;
        ui.row(st().wide().p(20.0, 0.0, 20.0, 14.0).main(Main::Around), |ui| {
            let button = |ui: &mut Ui, icon: Icon, label: &str, what: Said| {
                ui.col(st().mid(), |ui| {
                    kit::round_button(ui, icon, label, 38.0, 18.0, st(), act(ui, what));
                    ui.text(label, ty(11.0, soft).center(), st());
                });
            };
            if self.callable {
                button(ui, Icon::Call, words::PROFILE_CALL, Said::Call);
            }
            button(ui, Icon::Search, words::PROFILE_SEARCH, Said::Search);
            button(ui, Icon::Mute, if self.muted { words::PROFILE_UNMUTE } else { words::PROFILE_MUTE }, Said::ToggleMute);
            button(ui, Icon::Pin, if self.pinned { words::PROFILE_UNPIN } else { words::PROFILE_PIN }, Said::TogglePin);
        });
    }

    fn rows(&self, ui: &mut Ui) {
        let c = ui.look;
        if let Some(number) = &self.number {
            kit::group(ui, 12.0, |ui| {
                let copy = Some(act(ui, Said::CopyNumber));
                // Its last digits are the ones that tell it apart.
                let (value, cut, end) = (Some(number.as_str()), Cut::Middle, End::Icon(Icon::Copy, words::PROFILE_COPY_NUMBER));
                kit::line(ui, Line { title: words::PROFILE_NUMBER, value, cut, end, act: copy, last: true, ..Line::default() });
            });
        }
        if let Some(money) = &self.money {
            this_year(ui, money);
        }
        kit::section(ui, &words::profile_just_for(&self.title), 2.0);
        kit::group(ui, 12.0, |ui| {
            let own = self.own.unwrap_or(c.accent);
            let pick = Some(sheets::open_colour(ui, own));
            let (title, end, last) = (words::PROFILE_BUBBLE_COLOUR, End::Dot(own), !self.single);
            kit::line(ui, Line { title, end, last, act: pick, chevron: true, ..Line::default() });
            // Android keeps a sound for one sender, not for a group.
            if self.single {
                let (title, act) = (words::PROFILE_SOUND, Some(act(ui, Said::Sound)));
                let value = Some(self.sound.as_deref().unwrap_or(words::PROFILE_SOUND_DEFAULT));
                kit::line(ui, Line { title, value, act, chevron: true, last: true, ..Line::default() });
            }
        });
        kit::group(ui, 12.0, |ui| {
            let (title, act) = (words::PROFILE_PHOTOS_LINKS, Some(act(ui, Said::PhotosAndLinks)));
            kit::line(ui, Line { title, act, chevron: true, last: true, ..Line::default() });
        });
        kit::group(ui, 12.0, |ui| {
            let (title, icon) = if self.hidden { (words::PROFILE_UNHIDE, Icon::Eye) } else { (words::PROFILE_HIDE, Icon::EyeOff) };
            let hide = Some(act(ui, Said::Hide));
            kit::line(ui, Line { title, act: hide, lead: Lead::Small(icon, c.text), ..Line::default() });
            let red = Some(RED);
            if self.single {
                let title = if self.blocked { words::profile_unblock(&self.title) } else { words::profile_block(&self.title) };
                let (act, lead) = (Some(act(ui, Said::Block)), Lead::Small(Icon::Block, RED));
                kit::line(ui, Line { title: &title, act, lead, color: red, ..Line::default() });
            }
            let (act, lead) = (Some(act(ui, Said::Delete)), Lead::Small(Icon::Trash, RED));
            kit::line(ui, Line { title: words::PROFILE_DELETE, act, lead, color: red, last: true, ..Line::default() });
        });
    }

    fn sheets(&self, ui: &mut Ui) {
        let close = act(ui, Said::DismissSheet);
        if self.blocking {
            let route = ui.route;
            let typed: kit::OnText = Rc::new(move |app: &mut App, _: &mut Ui, text: &str| {
                if let Some(Page::Profile(page)) = app.page_mut(route) {
                    text.clone_into(&mut page.block.text);
                }
                app.say(route, Said::Typed as i64, vec![Val::T(text.to_owned())]);
            });
            sheets::block(ui, &self.block, typed, act(ui, Said::PickContact), act(ui, Said::ConfirmBlock), close.clone());
        }
        if self.deleting {
            let (message, action) = (words::delete_conversations_message(1, 1), words::delete_conversations_action(1, 1));
            kit::confirm(ui, &message, &action, words::ACTION_CANCEL, act(ui, Said::ConfirmDelete), close);
        }
        if self.asking {
            kit::guard(ui, act(ui, Said::GuardDismissed), act(ui, Said::GuardLock));
        }
        sheets::colour(ui, words::COLOUR_TITLE_THEIRS, 0, self.own.is_some());
    }
}

/// What was sent and received this year, then the newest payments and requests.
fn this_year(ui: &mut Ui, money: &Money) {
    kit::section(ui, words::PROFILE_THIS_YEAR, 2.0);
    kit::group(ui, 12.0, |ui| {
        for (title, value) in [(words::PROFILE_MONEY_SENT, &money.sent), (words::PROFILE_MONEY_RECEIVED, &money.received)] {
            if value.is_some() {
                kit::line(ui, Line { title, value: value.as_deref(), ..Line::default() });
            }
        }
        for (i, line) in money.lines.iter().enumerate() {
            let asked = words::profile_money_asked(&line.amount);
            let title = match line.out {
                Some(true) => words::PROFILE_MONEY_SENT,
                Some(false) => words::PROFILE_MONEY_RECEIVED,
                None => &asked,
            };
            let settled = line.paid.as_ref().map_or(words::PROFILE_MONEY_UNPAID.to_owned(), |day| words::profile_money_paid(day));
            let detail = if line.out.is_some() { line.date.clone() } else { format!("{} · {settled}", line.date) };
            let open = tells(ui, Said::OpenChat as i64, vec![Val::N(line.thread)]);
            let value = line.out.map(|_| line.amount.as_str());
            let (detail, last) = (Some(detail.as_str()), i + 1 == money.lines.len());
            kit::line(ui, Line { title, detail, value, act: Some(open), last, ..Line::default() });
        }
    });
}
