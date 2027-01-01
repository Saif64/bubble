//! A chat: its messages, the composer under them, and for a money sender the receipts they add up to.

pub mod data;
mod menu;
mod money;
mod pages;
mod receipts;
pub mod thread;

use super::composer::{self, Composer, Does};
use super::kit::{self, Typed, sp};
use super::sheets::{self, Attach};
use super::{App, Page, Val, tells, words};
use crate::ui::Act;
use crate::ui::build::{Fit, Ui};
use crate::ui::color::{Color, rgb};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::{Lay, Listed};
use crate::ui::style::{Cross, Fill, Gradient, GradientKind, Moved, Role, pt, st};
use crate::ui::text::ty;
use crate::wire::{Answer, Args, maybe};
use data::{Head, Keyed, Over, Paper, Row};
use money::Money;
use receipts::Filter;
use std::collections::HashSet;
use std::rc::Rc;

/// What happened here (`chatEvent` in `ChatWire.kt`, in its order).
#[derive(Clone, Copy)]
pub enum Said {
    Back,
    Profile,
    Call,
    Voice,
    Send,
    SendLater,
    SwitchSim,
    Typed,
    Use,
    RemoveAttachment,
    Older,
    Retry,
    Info,
    LongPress,
    React,
    MoreReactions,
    Copy,
    CopyCode,
    CopyAmount,
    Forward,
    MenuInfo,
    Hide,
    AskDelete,
    ConfirmDelete,
    Dismiss,
    Remind,
    RemindAt,
    RemindPick,
    RemindClose,
    OpenFile,
    OpenLink,
    CopyRowAmount,
    EditScheduled,
    SendCode,
    KeepCode,
    GuardDismissed,
    GuardLock,
    CopyText,
    KnowGap,
    LowBalance,
    LowAlert,
}

pub const LIST: u64 = hash::name("chat.list");

/// The parts of its state (`ChatWire.kt`).
const HEAD: i64 = 0;
const ROWS: i64 = 1;
const MONEY: i64 = 2;
const OVER: i64 = 3;

#[derive(Default)]
pub struct Chat {
    head: Head,
    /// Oldest first.
    rows: Rc<Vec<Keyed>>,
    /// Goes up with every change of [rows].
    version: u64,
    money: Option<Money>,
    over: Over,
    draft: Typed,
    // What the screen remembers itself.
    attach: Attach,
    /// The photo open in full.
    viewing: Option<String>,
    /// The message open to copy a part of.
    selecting: Option<String>,
    /// Messages whose amount was copied.
    copied: HashSet<i64>,
    /// How many rows there were when older ones were last asked for.
    asked: usize,
    /// The messages rather than the receipts of a money sender.
    original: bool,
    filter: Filter,
    /// The receipt open in full, besides the newest.
    opened: Option<i64>,
    /// The receipts' own page over them.
    page: Option<pages::Open>,
    /// The one that fades out.
    closing: Option<pages::Open>,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

/// Changes what the open chat remembers itself.
fn change(ui: &Ui, how: impl Fn(&mut Chat, &mut Ui) + 'static) -> Act {
    let route = ui.route;
    (move |app: &mut App, ui: &mut Ui| {
        if let Some(Page::Chat(chat)) = app.page_mut(route) {
            how(chat, ui);
        }
    })
    .into()
}

impl Chat {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        match a.long()? {
            HEAD => self.head = Head::read(a, &mut self.draft)?,
            ROWS => {
                self.rows = Rc::new(data::rows(a)?);
                self.version += 1;
            }
            MONEY => {
                self.money = maybe(a, Money::read)?;
                if let Some(pages::Open::Share { id, .. }) = self.page
                    && !self.money.as_ref().is_some_and(|m| m.receipts.iter().any(|r| r.id == id))
                {
                    self.page = None;
                }
            }
            OVER => self.over = Over::read(a)?,
            _ => return None,
        }
        Some(())
    }

    /// What it remembers itself, for [Self::again].
    pub fn keep(&self) -> Vec<u8> {
        let (filter, place) = match &self.filter {
            Filter::All => (0, None),
            Filter::Out => (1, None),
            Filter::In => (2, None),
            Filter::Place(name) => (3, Some(name.as_str())),
        };
        let out = Answer::default().flag(self.original).long(filter).text(place).long(self.opened);
        let out = match self.page {
            None => out.long(None),
            Some(pages::Open::Trail { range }) => out.long(0).long(range as i64),
            Some(pages::Open::Places) => out.long(1),
            Some(pages::Open::Share { id, balance, account, reference }) => {
                out.long(2).long(id).flag(balance).flag(account).flag(reference)
            }
        };
        out.0
    }

    pub fn again(&mut self, a: &mut Args) -> Option<()> {
        self.original = a.flag()?;
        let (filter, place) = (a.long()?, a.bytes());
        self.filter = match filter {
            1 => Filter::Out,
            2 => Filter::In,
            3 => Filter::Place(String::from_utf8_lossy(place?).into_owned()),
            _ => Filter::All,
        };
        self.opened = a.long();
        self.page = Some(match a.long()? {
            0 => pages::Open::Trail { range: (a.long()? as usize).min(pages::RANGES.len() - 1) },
            1 => pages::Open::Places,
            _ => pages::Open::Share { id: a.long()?, balance: a.flag()?, account: a.flag()?, reference: a.flag()? },
        });
        Some(())
    }

    fn receipts(&self) -> Option<&Money> {
        self.money.as_ref().filter(|_| !self.original)
    }

    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let paper = &self.head.paper;
        // Over a wallpaper the header and the composer fade into a soft shade instead of the background colour.
        let fade = if paper.choice == 0 { c.background } else { Color::BLACK.with_alpha(0.45) };
        let blur = if self.over.menu.is_some() { 3.0 } else { 0.0 };
        ui.stack(st().full().bg(c.background), |ui| {
            // All that is behind the long-press menu goes out of focus.
            ui.stack(st().full().moved(Moved { blur, ..Moved::default() }), |ui| {
                wallpaper(ui, paper);
                match self.receipts() {
                    Some(money) => self.receipt_list(ui, money),
                    None => self.thread(ui),
                }
                self.header(ui, fade);
                // Nothing to type at a receipt.
                if self.receipts().is_none() {
                    self.composer(ui, fade);
                }
            });
            self.overlays(ui);
        });
    }

    fn header_height(&self, ui: &mut Ui) -> f32 {
        let id = ui.own(hash::name("header"));
        ui.size_of_piece(id).1
    }

    /// The messages, the newest at the bottom.
    fn thread(&self, ui: &mut Ui) {
        if self.rows.is_empty() {
            return;
        }
        let bars = (self.header_height(ui), {
            let id = composer::named(ui);
            ui.size_of_piece(id).1
        });
        let count = self.rows.len();
        let lay = Lay {
            count,
            before: bars.1 + ui.px(8.0),
            after: bars.0 + ui.px(8.0),
            gap: ui.px(2.0),
            up: true,
            far: true,
            lively: true,
            version: self.version,
        };
        let rows = Rc::clone(&self.rows);
        // A list counts from the newest.
        let id = ui.list(LIST, st().full(), lay, |i| rows[count - 1 - i].key, |ui, i| self.row(ui, &rows[count - 1 - i].row));
        // Older messages are asked for before the list runs out, so the scroll never has to wait.
        let near = ui.known::<Listed>(id).is_some_and(|l| l.first_row() > 0 && l.first_row() + NEAR_END > count);
        if near && self.asked != count {
            ui.later.push(change(ui, move |chat, _| chat.asked = count));
            ui.later.push(act(ui, Said::Older, vec![]));
        }
    }

    /// Back, the person, and the call. Messages fade out as they scroll up under it.
    fn header(&self, ui: &mut Ui, fade: Color) {
        let c = ui.look;
        let h = &self.head;
        let env = ui.env;
        let id = ui.own(hash::name("header"));
        ui.named(id);
        ui.col(st().wide().bg(fade).first(), |ui| {
            let (top, left, right) = (env.dp(env.top), env.dp(env.left), env.dp(env.right));
            let (side, over) = (pt(12.0), pt(6.0));
            ui.row(st().wide().p(side + left, over + top, side + right, over).gap(pt(10.0)).mid(), |ui| {
                let back = act(ui, Said::Back, vec![]);
                kit::round_button_in(ui, c.text, (Icon::Back, pt(20.0)), words::CHAT_BACK, pt(44.0), st(), back);
                let profile = act(ui, Said::Profile, vec![]);
                let s = st().grow().gap(pt(10.0)).mid().click(profile).click_label(words::CHAT_OPEN_PROFILE).role(Role::Button);
                ui.row(s, |ui| {
                    kit::face(ui, &h.title, h.photo.as_deref(), pt(40.0), st().hero(kit::face_key(h.thread)));
                    ui.col(st().give(), |ui| {
                        let look = ty(sp(18.0), c.text).display().bold().one();
                        ui.text(h.title.as_str(), look, st().hero(kit::name_key(h.thread)));
                        let kind = match &h.sim {
                            _ if h.group => words::CHAT_SUBTITLE_GROUP.to_owned(),
                            Some((slot, _)) => words::chat_subtitle_sim(*slot),
                            None => words::CHAT_SUBTITLE_SMS.to_owned(),
                        };
                        ui.text(kind, ty(sp(13.0), c.second).one(), st());
                    });
                });
                if h.callable {
                    let call = act(ui, Said::Call, vec![]);
                    kit::round_button_in(ui, c.text, (Icon::Call, pt(19.0)), words::CHAT_CALL, pt(44.0), st(), call);
                }
            });
            if self.money.is_some() {
                self.receipt_tabs(ui);
            }
            ui.rule(pt(1.0), c.separator, st());
        });
    }

    fn composer(&self, ui: &mut Ui, fade: Color) {
        let h = &self.head;
        let hint = match &h.attached {
            _ if h.group => words::CHAT_FIELD_GROUP,
            Some(_) => words::CHAT_FIELD_MMS,
            None => words::CHAT_FIELD_SMS,
        };
        let route = ui.route;
        let does = Does {
            attach: turn(ui, Attach::Menu),
            voice: act(ui, Said::Voice, vec![]),
            send: act(ui, Said::Send, vec![]),
            later: h.attached.is_none().then(|| act(ui, Said::SendLater, vec![])),
            switch_sim: act(ui, Said::SwitchSim, vec![]),
            remove: act(ui, Said::RemoveAttachment, vec![]),
            typed: Rc::new(move |app, _, text| {
                if let Some(Page::Chat(chat)) = app.page_mut(route) {
                    text.clone_into(&mut chat.draft.text);
                }
                app.say(route, Said::Typed as i64, vec![Val::T(text.to_owned())]);
            }),
            reply: Rc::new(|ui, text| act(ui, Said::Use, vec![Val::T(text.to_owned())])),
        };
        let all = Composer {
            draft: &self.draft,
            hint,
            fade,
            sim: h.sim.as_ref().map(|(_, label)| label.as_str()),
            parts: h.parts,
            can_send: h.can_send,
            attached: h.attached.as_ref(),
            // Only a number can answer: bKash and groups get none.
            replies: if h.callable && !h.group { &h.replies } else { &[] },
            focus: false,
        };
        composer::composer(ui, all, does);
    }

    fn overlays(&self, ui: &mut Ui) {
        let o = &self.over;
        if let Some(menu) = &o.menu {
            self.menu(ui, menu);
        }
        let dismiss = act(ui, Said::Dismiss, vec![]);
        if o.deleting {
            let yes = act(ui, Said::ConfirmDelete, vec![]);
            kit::confirm(ui, words::CHAT_DELETE_MESSAGE, words::CHAT_DELETE_ACTION, words::ACTION_CANCEL, yes, dismiss);
        }
        if let Some(money) = self.receipts() {
            self.receipt_page(ui, money);
        }
        let h = &self.head;
        // Scheduled texts are plain SMS.
        let later = (h.can_send && h.attached.is_none()).then(|| act(ui, Said::SendLater, vec![]));
        let reply = |ui: &Ui, text: &str| act(ui, Said::Use, vec![Val::T(text.to_owned())]);
        sheets::attach(ui, self.attach, &h.replies, later, &turn, &reply);
        if o.asking {
            let (close, lock) = (act(ui, Said::GuardDismissed, vec![]), act(ui, Said::GuardLock, vec![]));
            kit::guard(ui, close, lock);
        }
        if let Some(question) = &o.code {
            let (send, keep) = (act(ui, Said::SendCode, vec![]), act(ui, Said::KeepCode, vec![]));
            kit::confirm(ui, question, words::CODE_SEND_ANYWAY, words::CODE_DONT_SEND, send, keep);
        }
        if let Some(photo) = &self.viewing {
            let close = change(ui, |chat, _| chat.viewing = None);
            sheets::viewer(ui, photo, close);
        }
        if let Some(text) = &self.selecting {
            menu::select_text(ui, text);
        }
        if let Some(times) = &o.remind {
            menu::remind(ui, times);
        }
        if let Some(later) = &o.later {
            sheets::later(ui, later);
        }
    }
}

/// Older messages are asked for this many rows before the list runs out.
const NEAR_END: usize = 30;

fn turn(ui: &Ui, step: Attach) -> Act {
    change(ui, move |chat, _| chat.attach = step)
}

/// Four dark gradients to choose from.
pub const PAPERS: [(Color, Color); 4] =
    [(rgb(0x0F2A1C), rgb(0x04140C)), (rgb(0x1A2A3A), rgb(0x05080C)), (rgb(0x1A1F44), rgb(0x05070F)), (rgb(0x33241A), rgb(0x0D0805))];

/// What's behind a chat, darkened as the user chose.
pub fn wallpaper(ui: &mut Ui, paper: &Paper) {
    if paper.choice == 0 {
        return;
    }
    ui.stack(st().full().over().clip().kept(), |ui| {
        if let Some(&(from, to)) = usize::try_from(paper.choice - 1).ok().and_then(|i| PAPERS.get(i)) {
            let kind = GradientKind::Linear { from: (0.0, 0.0), to: (1.0, 1.0) };
            let bg = Fill::Gradient(Gradient { kind, stops: vec![(0.0, from), (1.0, to)] });
            ui.bit(st().full().bg(bg));
        } else if let Some(photo) = &paper.photo
            && let Some(picture) = ui.picture(photo, 1080.0)
        {
            ui.show(picture, Fit::Crop, st().full());
        }
        ui.bit(st().full().bg(Color::BLACK.with_alpha(paper.dim)).at(Cross::Start, Cross::Start));
    });
}
