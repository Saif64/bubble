//! Settings: the list, and the pages its rows open.

mod looks;
mod replies;

use super::kit::{self, Lead, Line, OnSwitch, face};
use super::look::{BLUE, GREEN, INDIGO, ORANGE, PURPLE, TEAL};
use super::{App, Val, swipe, tells, words};
use crate::ui::Act;
use crate::ui::build::Ui;
use crate::ui::color::Color;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, st};
use crate::ui::text::ty;
use crate::wire::Args;
use replies::Replies;
use std::rc::Rc;

/// What happened here (`SettingsPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    /// Another page, by its place in [Which].
    Open,
    /// One of [Set] and what it is now.
    Set,
    /// A photo for the wallpaper.
    Photo,
    /// Android's own page for the notifications, or for one person's.
    System,
    /// A quick reply by its place: its words, gone, or moved to another place.
    Write,
    Erase,
    Move,
}

/// What can be set (`Setting` in `SettingsPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Set {
    Theme,
    Accent,
    Theirs,
    TextSize,
    HighContrast,
    Wallpaper,
    Dim,
    Icon,
    SwipeRight,
    SwipeLeft,
    ReactionsAsText,
    SendFrom,
    DeliveryReports,
    SmartCodes,
    SmartMoney,
    SmartPromos,
    SmartUnknown,
    CodeHours,
    PromosOut,
    PromoDays,
    CodeCopy,
    SilentPromos,
    SilentUnknown,
}

/// The pages (`SettingsPageId` in Kotlin, in its order).
#[derive(Clone, Copy, PartialEq, Eq, Default)]
enum Which {
    #[default]
    Main,
    Appearance,
    Notifications,
    Swipe,
    Reactions,
    SendFrom,
    SmartInbox,
    Wallpaper,
    Icon,
    Replies,
}

const ALL: [Which; 10] = [
    Which::Main,
    Which::Appearance,
    Which::Notifications,
    Which::Swipe,
    Which::Reactions,
    Which::SendFrom,
    Which::SmartInbox,
    Which::Wallpaper,
    Which::Icon,
    Which::Replies,
];

/// The user's choices, and what else a page has to show.
#[derive(Default)]
pub struct Settings {
    which: Which,
    theme: usize,
    accent: Option<Color>,
    theirs: usize,
    text_size: f32,
    high_contrast: bool,
    wallpaper: usize,
    dim: f32,
    /// The picked photo, while it is the wallpaper.
    photo: Option<String>,
    icon: usize,
    /// Kotlin's numbers for the swipe actions.
    swipe_right: i64,
    swipe_left: i64,
    reactions_as_text: bool,
    send_from: i64,
    delivery_reports: bool,
    smart: [bool; 4],
    code_hours: i64,
    promos_out: bool,
    promo_days: i64,
    /// What was deleted by itself, newest first.
    log: Vec<String>,
    code_copy: bool,
    silent_promos: bool,
    silent_unknown: bool,
    replies: Replies,
    /// Their number and name.
    sims: Vec<(i64, String)>,
    /// The people with a sound of their own.
    people: Vec<(String, String)>,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

fn open(ui: &Ui, page: Which) -> Act {
    act(ui, Said::Open, vec![Val::N(page as i64)])
}

fn set(ui: &Ui, what: Set, value: i64) -> Act {
    act(ui, Said::Set, vec![Val::N(what as i64), Val::N(value)])
}

fn switch(ui: &Ui, what: Set, on: bool) -> Option<(bool, OnSwitch)> {
    let route = ui.route;
    let turn = move |app: &mut App, _: &mut Ui, on: bool| {
        app.say(route, Said::Set as i64, vec![Val::N(what as i64), Val::N(i64::from(on))]);
    };
    Some((on, Rc::new(turn)))
}

fn badge(icon: Icon, color: Color) -> Lead {
    Lead::Badge(icon, color)
}

fn swipe_name(action: i64) -> &'static str {
    match action {
        0 => words::SELECT_PIN,
        1 => words::SELECT_READ,
        2 => words::SELECT_MUTE,
        swipe::DELETE => words::SELECT_DELETE,
        _ => words::SWIPE_OFF,
    }
}

impl Settings {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        let whole = |a: &mut Args| usize::try_from(a.long()?).ok();
        self.which = *ALL.get(whole(a)?)?;
        self.theme = whole(a)?;
        self.accent = a.long().map(|c| Color(c as u32));
        self.theirs = whole(a)?;
        self.text_size = a.long()? as f32 / 1000.0;
        self.high_contrast = a.flag()?;
        self.wallpaper = whole(a)?;
        self.dim = a.long()? as f32 / 1000.0;
        self.photo = a.text();
        self.icon = whole(a)?;
        (self.swipe_right, self.swipe_left) = (a.long()?, a.long()?);
        self.reactions_as_text = a.flag()?;
        self.send_from = a.long()?;
        self.delivery_reports = a.flag()?;
        for on in &mut self.smart {
            *on = a.flag()?;
        }
        self.code_hours = a.long()?;
        self.promos_out = a.flag()?;
        self.promo_days = a.long()?;
        self.log = a.list(Args::text)?;
        for on in [&mut self.code_copy, &mut self.silent_promos, &mut self.silent_unknown] {
            *on = a.flag()?;
        }
        let replies = a.list(Args::whole_text)?;
        // One that is being dragged stays under the finger.
        if !self.dragging() {
            self.replies.items = replies;
        }
        self.sims = a.list(|a| Some((a.long()?, a.text()?)))?;
        self.people = a.list(|a| Some((a.text()?, a.text()?)))?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        match self.which {
            Which::Main => self.main(ui),
            Which::Appearance => self.appearance(ui),
            Which::Notifications => self.notifications(ui),
            Which::Swipe => self.swipes(ui),
            Which::Reactions => self.reactions(ui),
            Which::SendFrom => self.sims(ui),
            Which::SmartInbox => self.smart(ui),
            Which::Wallpaper => self.papers(ui),
            Which::Icon => self.icons(ui),
            Which::Replies => self.replies.view(ui),
        }
    }

    fn main(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_TITLE, true, |ui| {
            let accent = ui.look.accent;
            let row = |ui: &Ui, title, icon, color, page| Line {
                title,
                lead: badge(icon, color),
                chevron: true,
                act: Some(open(ui, page)),
                ..Line::default()
            };
            kit::group(ui, 12.0, |ui| {
                let look = self.look_name();
                let line = row(ui, words::SETTINGS_APPEARANCE, Icon::Palette, accent, Which::Appearance);
                kit::line(ui, Line { value: Some(&look), ..line });
                let line = row(ui, words::SETTINGS_NOTIFICATIONS, Icon::Bell, ORANGE, Which::Notifications);
                kit::line(ui, Line { last: true, ..line });
            });
            kit::section(ui, words::SETTINGS_CHATS, 10.0);
            kit::group(ui, 12.0, |ui| {
                let swipes = [self.swipe_right, self.swipe_left].map(swipe_name).join(" · ");
                let line = row(ui, words::SETTINGS_SWIPE, Icon::Swipe, BLUE, Which::Swipe);
                kit::line(ui, Line { value: Some(&swipes), ..line });
                let how = if self.reactions_as_text { words::REACTIONS_AS_TEXT } else { words::REACTIONS_LOCAL_SHORT };
                let line = row(ui, words::SETTINGS_REACTIONS, Icon::React, PURPLE, Which::Reactions);
                kit::line(ui, Line { value: Some(how), ..line });
                let which = if self.send_from < 0 { words::SETTINGS_SEND_FROM_ASK } else { words::SETTINGS_SEND_FROM_FIXED };
                let line = row(ui, words::SETTINGS_SEND_FROM, Icon::Sim, INDIGO, Which::SendFrom);
                kit::line(ui, Line { value: Some(which), ..line });
                let reports = switch(ui, Set::DeliveryReports, self.delivery_reports);
                let (title, lead) = (words::SETTINGS_DELIVERY_REPORTS, badge(Icon::Delivered, TEAL));
                kit::line(ui, Line { title, lead, switch: reports, last: true, ..Line::default() });
            });
            kit::group(ui, 12.0, |ui| {
                let line = row(ui, words::SETTINGS_SMART_INBOX, Icon::Sparkles, accent, Which::SmartInbox);
                kit::line(ui, Line { last: true, ..line });
            });
        });
    }

    /// What swiping a chat does, with a row that shows it.
    fn swipes(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_SWIPE, false, |ui| {
            let c = ui.look;
            ui.row(st().wide().m(12.0, 18.0, 12.0, 14.0).round(14.0).clip().bg(c.surface).cross(Cross::Stretch), |ui| {
                let block = |ui: &mut Ui, action: i64| {
                    if let Some(look) = swipe::look(ui, action) {
                        ui.stack(st().w(64.0).bg(look.fill).center(), |ui| swipe::sign(ui, look, st()));
                    }
                };
                block(ui, self.swipe_right);
                ui.row(st().grow().pad(10.0).gap(10.0).mid(), |ui| {
                    face(ui, words::SWIPE_PREVIEW_NAME, None, 40.0, st());
                    ui.col(st().grow(), |ui| {
                        ui.text(words::SWIPE_PREVIEW_NAME, ty(14.0, c.text).bold(), st());
                        ui.text(words::SWIPE_PREVIEW_TEXT, ty(13.0, c.second).line(16.9).one(), st());
                    });
                });
                block(ui, self.swipe_left);
            });
            // Pin or Delete, then Read, Mute and Off.
            for (title, what, now, first) in [
                (words::SWIPE_RIGHT, Set::SwipeRight, self.swipe_right, 0),
                (words::SWIPE_LEFT, Set::SwipeLeft, self.swipe_left, swipe::DELETE),
            ] {
                let all = [first, 1, 2, 4];
                kit::section(ui, title, 10.0);
                choose(ui, &all.map(swipe_name), &all, now, what);
            }
            kit::note(ui, words::SWIPE_NOTE, st());
        });
    }

    fn reactions(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_REACTIONS, false, |ui| {
            ui.bit(st().h(18.0));
            kit::group(ui, 12.0, |ui| {
                for (title, text, last) in [(words::REACTIONS_AS_TEXT, true, false), (words::REACTIONS_LOCAL, false, true)] {
                    let pick = set(ui, Set::ReactionsAsText, i64::from(text));
                    kit::line(ui, Line { title, act: Some(pick), check: self.reactions_as_text == text, last, ..Line::default() });
                }
            });
            kit::note(ui, words::REACTIONS_NOTE, st());
        });
    }

    /// The same SIM as the conversation, or always one.
    fn sims(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_SEND_FROM, false, |ui| {
            ui.bit(st().h(12.0));
            kit::group(ui, 12.0, |ui| {
                let follow = (-1, words::SEND_FROM_FOLLOW.to_owned());
                let all: Vec<_> = [&follow].into_iter().chain(&self.sims).collect();
                for (i, (id, name)) in all.iter().enumerate() {
                    let on = if *id < 0 { self.send_from < 0 } else { self.send_from == *id };
                    let pick = set(ui, Set::SendFrom, *id);
                    kit::line(ui, Line { title: name, act: Some(pick), check: on, last: i + 1 == all.len(), ..Line::default() });
                }
            });
            kit::note(ui, words::SEND_FROM_NOTE, st());
        });
    }

    /// Categories on or off, when codes and promos delete themselves, and what was deleted.
    fn smart(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_SMART_INBOX, false, |ui| {
            let c = ui.look;
            ui.bit(st().h(12.0));
            kit::group(ui, 12.0, |ui| {
                let all = [
                    (words::FILTER_CODES, Icon::Key, c.accent, Set::SmartCodes),
                    (words::FILTER_MONEY, Icon::Money, GREEN, Set::SmartMoney),
                    (words::FILTER_PROMOS, Icon::Tag, c.second, Set::SmartPromos),
                    (words::FILTER_UNKNOWN, Icon::Unknown, c.third, Set::SmartUnknown),
                ];
                for (i, (title, icon, color, what)) in all.into_iter().enumerate() {
                    let on = switch(ui, what, self.smart[i]);
                    kit::line(ui, Line { title, lead: badge(icon, color), switch: on, last: i == 3, ..Line::default() });
                }
            });
            kit::section(ui, words::SMART_DELETE_CODES, 10.0);
            let hours = [1, 24, 7 * 24, 0];
            let names = hours.map(|h| match h {
                0 => words::SMART_NEVER.to_owned(),
                h if h > 24 => words::window_days(h / 24, h / 24),
                h => words::window_hours(h, h),
            });
            choose(ui, &names.each_ref().map(String::as_str), &hours, self.code_hours, Set::CodeHours);
            kit::section(ui, words::FILTER_PROMOS, 10.0);
            kit::group(ui, 12.0, |ui| {
                let out = switch(ui, Set::PromosOut, self.promos_out);
                kit::line(ui, Line { title: words::SMART_KEEP_OUT, switch: out, ..Line::default() });
                let days = [7, 30, 90, 0];
                let at = days.iter().position(|d| *d == self.promo_days).map_or(0, |at| (at + 1) % days.len());
                let value = match self.promo_days {
                    0 => words::SMART_NEVER.to_owned(),
                    days => words::window_days(days, days),
                };
                let (title, next) = (words::SMART_DELETE_PROMOS, set(ui, Set::PromoDays, days[at]));
                kit::line(ui, Line { title, value: Some(&value), act: Some(next), chevron: true, last: true, ..Line::default() });
            });
            kit::note(ui, words::SMART_NOTE, st());
            if !self.log.is_empty() {
                kit::section(ui, words::SMART_LOG, 10.0);
                kit::group(ui, 12.0, |ui| {
                    for (i, title) in self.log.iter().enumerate() {
                        kit::line(ui, Line { title, last: i + 1 == self.log.len(), ..Line::default() });
                    }
                });
            }
        });
    }

    /// Sound, vibration and pop-up belong to Android on a notification channel, so those open there.
    fn notifications(&self, ui: &mut Ui) {
        page(ui, words::SETTINGS_NOTIFICATIONS, false, |ui| {
            ui.bit(st().h(12.0));
            kit::group(ui, 12.0, |ui| {
                let system = act(ui, Said::System, vec![]);
                let title = words::NOTIFICATIONS_SOUND;
                kit::line(ui, Line { title, act: Some(system), chevron: true, last: true, ..Line::default() });
            });
            kit::section(ui, words::NOTIFICATIONS_SMART, 0.0);
            kit::group(ui, 12.0, |ui| {
                let all = [
                    (words::NOTIFICATIONS_CODE_COPY, Set::CodeCopy, self.code_copy),
                    (words::NOTIFICATIONS_SILENT_PROMOS, Set::SilentPromos, self.silent_promos),
                    (words::NOTIFICATIONS_SILENT_UNKNOWN, Set::SilentUnknown, self.silent_unknown),
                ];
                for (i, (title, what, on)) in all.into_iter().enumerate() {
                    let turn = switch(ui, what, on);
                    kit::line(ui, Line { title, switch: turn, last: i == 2, ..Line::default() });
                }
            });
            if !self.people.is_empty() {
                kit::section(ui, words::NOTIFICATIONS_PEOPLE, 0.0);
                kit::group(ui, 12.0, |ui| {
                    for (i, (id, name)) in self.people.iter().enumerate() {
                        let system = act(ui, Said::System, vec![Val::T(id.clone())]);
                        let last = i + 1 == self.people.len();
                        kit::line(ui, Line { title: name, act: Some(system), chevron: true, last, ..Line::default() });
                    }
                });
            }
            kit::note(ui, words::NOTIFICATIONS_NOTE, st());
        });
    }
}

#[track_caller]
fn page(ui: &mut Ui, title: &str, large: bool, inside: impl FnOnce(&mut Ui)) {
    let back = act(ui, Said::Back, vec![]);
    kit::page(ui, title, large, back, inside);
}

/// A segmented control over the values of one setting; the first is chosen when it is none of them.
fn choose(ui: &mut Ui, names: &[&str], values: &[i64], now: i64, what: Set) {
    let at = values.iter().position(|v| *v == now).unwrap_or(0);
    kit::segmented(ui, names, at, st().m(12.0, 8.0, 12.0, 8.0), |ui, i| set(ui, what, values[i]));
}
