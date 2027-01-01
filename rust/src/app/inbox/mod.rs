//! The inbox: the tabs and what is on them, the filtered and select lists, and the sheets over them.

mod cards;
mod data;
mod menus;
mod rows;
mod stack;
mod tabs;

use super::kit::{self, sp};
use super::{App, Page, Val, tells, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::Ui;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::{Lay, Listed};
use crate::ui::style::{Cross, GradientKind, Main, Role, Style, pt, st};
use crate::ui::style::{Fill, Gradient};
use crate::ui::text::ty;
use crate::wire::Args;
use data::ALL;
pub use data::Inbox as Shown;

/// The pager's name, for a tab asked for from outside.
pub const PAGES: u64 = hash::name("inbox.pages");
const LIST: u64 = hash::name("inbox.list");

/// What happened here (`inboxEvent` in `InboxWire.kt`, in its order).
#[derive(Clone, Copy)]
pub enum Said {
    Open,
    NewMessage,
    Search,
    Filter,
    Edit,
    Done,
    SelectAll,
    Toggle,
    LongPress,
    Swipe,
    Read,
    Pin,
    Mute,
    Delete,
    ConfirmDelete,
    Dismiss,
    Settings,
    PickFilter,
    CloseFilter,
    OpenPage,
    CopyCode,
    DeleteCode,
    Undo,
    AskCleanUp,
    CleanUp,
    ReplyDone,
    Reminder,
    Call,
    AskMove,
    Move,
    Menu,
    CloseMenu,
    Act,
    Hide,
    MarkRead,
    SaveContact,
    /// The chats are really there, not only the first frame.
    Drawn,
    /// The sheet about locking the phone first is closed, or its button pressed.
    GuardDismissed,
    GuardLock,
}

/// The inbox and the little it remembers itself.
#[derive(Default)]
pub struct Inbox {
    pub shown: Shown,
    /// Kinds left out of the next clean up: offers, codes.
    keep: [bool; 2],
    /// Kotlin knows that the chats are on screen.
    drawn: bool,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

fn open(ui: &Ui, thread: i64) -> Act {
    act(ui, Said::Open, vec![Val::N(thread)])
}

fn menu(ui: &Ui, thread: i64) -> Act {
    act(ui, Said::Menu, vec![Val::N(thread)])
}

/// Space that stays clear for the bar at the bottom.
const UNDER_BAR: f32 = 96.0;

impl Inbox {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        let shown = Shown::read(a)?;
        if !shown.cleaning {
            self.keep = [false; 2];
        }
        self.shown = shown;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let s = &self.shown;
        let c = ui.look;
        // "See all" and a filter open a list; back returns to the tabs.
        if s.filter != ALL && !s.filter_open && !s.selecting {
            ui.backs.push(act(ui, Said::PickFilter, vec![Val::T(ALL.to_owned())]));
        }
        if s.selecting {
            ui.backs.push(act(ui, Said::Done, vec![]));
        }
        if !s.loading && !self.drawn {
            let route = ui.route;
            ui.later.push(
                (move |app: &mut App, _: &mut Ui| {
                    if let Some(Page::Inbox(inbox)) = app.page_mut(route) {
                        inbox.drawn = true;
                    }
                    app.say(route, Said::Drawn as i64, Vec::new());
                })
                .into(),
            );
        }
        ui.stack(st().full().bg(c.background), |ui| {
            if s.tabbed() {
                glow(ui);
                self.tabs(ui);
            } else {
                self.list(ui);
            }
            if s.selecting {
                self.select_actions(ui);
            } else {
                self.bottom_bar(ui);
            }
            let floor = ui.env.dp(ui.env.bottom);
            let message = if s.cleaned > 0 { words::clean_up_done(s.cleaned, s.cleaned) } else { words::CODE_DELETED.to_owned() };
            let undo = act(ui, Said::Undo, vec![]);
            kit::undo_bar(ui, s.undo, &message, floor + 18.0 + pt(68.0), undo);
            self.overlays(ui);
        });
    }

    /// Edit at the left; the filter and the settings at the right.
    fn top_bar(&self, ui: &mut Ui) {
        let accent = ui.look.accent;
        ui.row(st().wide().p(14.0, 5.0, 9.0, 0.0).main(Main::Between).mid(), |ui| {
            let edit = act(ui, Said::Edit, vec![]);
            kit::pill(ui, words::INBOX_EDIT, ty(15.0, accent).semi(), st().my(5.0), edit);
            ui.row(st().gap(2.0), |ui| {
                let (filter, settings) = (act(ui, Said::Filter, vec![]), act(ui, Said::Settings, vec![]));
                kit::round_button(ui, Icon::Filter, words::INBOX_FILTER, 38.0, 18.0, st(), filter);
                kit::round_button(ui, Icon::Sliders, words::SETTINGS_TITLE, 38.0, 18.0, st(), settings);
            });
        });
    }

    fn select_bar(&self, ui: &mut Ui) {
        let c = ui.look;
        let count = self.shown.selected.len() as i64;
        ui.row(st().wide().p(14.0, 5.0, 14.0, 0.0).mid(), |ui| {
            let (done, all) = (act(ui, Said::Done, vec![]), act(ui, Said::SelectAll, vec![]));
            kit::pill(ui, words::SELECT_DONE, ty(15.0, c.accent).semi(), st().my(5.0), done);
            ui.text(words::select_count(count, count), ty(16.0, c.text).bold().center(), st().grow());
            kit::pill(ui, words::SELECT_ALL, ty(13.0, c.accent).semi(), st().my(5.0), all);
        });
    }

    /// The chats of one filter, or all of them to choose from.
    fn list(&self, ui: &mut Ui) {
        let s = &self.shown;
        let env = ui.env;
        // The bar, the title, the chats, and a word when there are none.
        let empty = !s.loading && s.chats.is_empty();
        let lay = Lay {
            count: 2 + s.chats.len() + usize::from(empty),
            before: env.top,
            after: env.bottom + env.px(UNDER_BAR),
            lively: true,
            ..Lay::default()
        };
        let key = |i: usize| match i {
            0 => hash::name("bar"),
            1 => hash::name("title"),
            i => s.chats.get(i - 2).map_or(hash::name("empty"), |chat| chat.thread as u64),
        };
        ui.list(LIST, st().full(), lay, key, |ui, i| match i {
            0 if s.selecting => self.select_bar(ui),
            0 => self.top_bar(ui),
            1 => {
                let size = if s.selecting { 24.0 } else { 30.0 };
                let look = ty(size, ui.look.text).extra().spacing(-0.5);
                let settings = act(ui, Said::Settings, vec![]);
                let held = st().m(16.0, 0.0, 0.0, 8.0).heading().action(words::SETTINGS_TITLE, settings.clone());
                ui.text(s.title.as_str(), look, held.long_click(words::SETTINGS_TITLE, settings).plain());
            }
            i => match s.chats.get(i - 2) {
                Some(chat) => self.chat_row(ui, chat),
                None => self.nothing(ui),
            },
        });
    }

    fn nothing(&self, ui: &mut Ui) {
        let c = ui.look;
        ui.col(st().wide().p(0.0, 110.0, 0.0, 0.0).mid(), |ui| {
            let compose = act(ui, Said::NewMessage, vec![]);
            kit::round_button(ui, Icon::Chat, words::INBOX_COMPOSE, 84.0, 38.0, st(), compose.clone());
            ui.text(words::INBOX_EMPTY_TITLE, ty(18.0, c.text).bold(), st().mt(16.0));
            ui.text(words::INBOX_EMPTY_BODY, ty(13.0, c.second), st().mt(4.0));
            let s = st().h(42.0).mt(18.0).round(21.0).bg(c.accent).click(compose).role(Role::Button);
            ui.row(s.px2(18.0, 0.0).gap(8.0).mid(), |ui| {
                ui.icon(Icon::Compose, 16.0, c.on_accent, st());
                ui.text(words::INBOX_COMPOSE, ty(14.0, c.on_accent).extra(), st());
            });
        });
    }

    /// Read, Pin, Mute, Move and Delete for the chosen chats.
    fn select_actions(&self, ui: &mut Ui) {
        let c = ui.look;
        let floor = ui.env.dp(ui.env.bottom);
        let s = st().wide().h(58.0).m(12.0, 0.0, 12.0, 18.0 + floor).round(29.0).main(Main::Around).mid();
        let s = kit::floating(ui, s.at(Cross::Start, Cross::End)).solid().plain();
        ui.row(s, |ui| {
            let all = [
                (Icon::Delivered, words::SELECT_READ, c.accent, Said::Read, vec![]),
                (Icon::Pin, words::SELECT_PIN, c.accent, Said::Pin, vec![]),
                (Icon::Mute, words::SELECT_MUTE, c.accent, Said::Mute, vec![]),
                (Icon::Move, words::MOVE_SHORT, c.accent, Said::AskMove, vec![Val::N(-1)]),
                (Icon::Trash, words::SELECT_DELETE, super::look::RED, Said::Delete, vec![]),
            ];
            for (icon, label, color, what, values) in all {
                let does = act(ui, what, values);
                ui.col(st().px2(8.0, 4.0).gap(3.0).mid().click(does).role(Role::Button), |ui| {
                    ui.icon(icon, 18.0, color, st());
                    ui.text(label, ty(11.0, color).semi(), st());
                });
            }
        });
    }

    /// The floating search pill and New, which folds to a circle while a list scrolls down.
    fn bottom_bar(&self, ui: &mut Ui) {
        let c = ui.look;
        let (floor, sides) = (ui.env.dp(ui.env.bottom), (ui.env.dp(ui.env.left), ui.env.dp(ui.env.right)));
        let folded = self.scrolls_down(ui);
        let s = st().wide().m(pt(16.0) + sides.0, 0.0, pt(16.0) + sides.1, 18.0 + floor).gap(pt(10.0)).mid();
        ui.row(s.at(Cross::Start, Cross::End), |ui| {
            let search = act(ui, Said::Search, vec![]);
            let s = kit::floating(ui, st().grow().min_h(pt(54.0)).round(pt(27.0))).press(search);
            ui.row(s.px2(pt(18.0), 0.0).gap(pt(10.0)).mid().grows(hash::name("search")), |ui| {
                ui.icon(Icon::Search, pt(19.0), c.second, st());
                ui.text(words::INBOX_SEARCH_MESSAGES, ty(sp(16.0), c.second).shrink(sp(10.0)), st().grow());
                ui.icon(Icon::Mic, pt(19.0), c.second, st());
            });
            let compose = act(ui, Said::NewMessage, vec![]);
            let s = st().min_h(pt(54.0)).circle().shadow(pt(20.0), pt(8.0), 0.3).bg(c.ink).px2(pt(17.0), 0.0).mid();
            ui.row(s.press(compose).label(words::INBOX_COMPOSE).grows(hash::name("compose")), |ui| {
                ui.icon(Icon::Compose, pt(20.0), c.on_ink, st());
                let key = hash::add(ui.inside(), 1);
                let open = ui.to(key, if folded { 0.0 } else { 1.0 }, Spec::DEFAULT);
                let shown = ui.to(key + 1, if folded { 0.0 } else { 1.0 }, Spec::FADE);
                if open > 0.0 {
                    let look = ty(sp(16.0), c.on_ink).bold().one();
                    let words = ui.size_of(words::INBOX_NEW, look);
                    let whole = words.w + ui.px(pt(12.0));
                    ui.stack(st().px_w((whole * open).round()).clip().cross(Cross::End).silent(), |ui| {
                        ui.stack(st().afloat().own(Cross::Start), |ui| {
                            ui.text(words::INBOX_NEW, look, st().m(pt(8.0), 0.0, pt(4.0), 0.0).alpha(shown.max(0.001)));
                        });
                        // Keeps the height of the words while they fold away.
                        ui.bit(st().px(0.0, words.h));
                    });
                }
            });
        });
    }

    /// Whether the list under the finger last went down, past its top.
    fn scrolls_down(&self, ui: &Ui) -> bool {
        let name = if self.shown.tabbed() { tabs::list_name(ui.page_at(PAGES).round() as usize) } else { LIST };
        ui.known::<Listed>(hash::add(ui.route, name)).is_some_and(|l| l.down && !l.at_start)
    }
}

/// Two soft lights behind the tabs: radial gradients as soft as a blur, drawn once. Nothing is blurred live.
fn glow(ui: &mut Ui) {
    let c = ui.look;
    if c.glow1.a() == 0.0 {
        return;
    }
    let light = |color: crate::ui::color::Color, center: (f32, f32), radius: f32| {
        let stops = vec![(0.0, color), (0.5, color.fade(0.45)), (1.0, color.with_alpha(0.0))];
        Fill::Gradient(Gradient { kind: GradientKind::Radial { center, radius }, stops })
    };
    ui.stack(st().full().over().kept(), |ui| {
        let lights = [light(c.glow1, (-0.05, 0.16), 0.95), light(c.glow2, (1.02, 0.62), 0.85)];
        for fill in lights {
            ui.bit(Style { bg: fill, ..st().full().over() });
        }
    });
}
