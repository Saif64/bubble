//! What opens over more than one screen: when to send, what to attach, a photo in full.

use super::kit::{self, Lead, Line};
use super::look::{BLUE, GREEN, ORANGE, PURPLE, RED};
use super::{App, Val, tells, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Fit, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Moved, st};

use crate::wire::Args;

/// What happened on them, above every screen's own numbers (`Shared` in `Page.kt`, in its order).
#[derive(Clone, Copy)]
pub enum Shared {
    LaterTime = 1000,
    LaterPick,
    LaterRepeat,
    LaterSave,
    LaterNow,
    LaterDelete,
    LaterClose,
    Photos,
    Camera,
    Contact,
    EditReplies,
}

pub fn act(ui: &Ui, what: Shared, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

/// The Send later sheet: what is chosen, and the quick times as they are called.
#[derive(Clone, Default, Debug)]
pub struct Later {
    pub times: Vec<(i64, String)>,
    pub at: Option<i64>,
    /// The chosen time when it is none of [times].
    pub own: Option<String>,
    /// Never, daily, weekly.
    pub repeat: usize,
    /// A text that waits already is being changed.
    pub editing: bool,
}

impl Later {
    pub fn read(a: &mut Args) -> Option<Later> {
        Some(Later {
            times: a.list(|a| Some((a.long()?, a.text()?)))?,
            at: a.long(),
            own: a.text(),
            repeat: usize::try_from(a.long()?).ok()?,
            editing: a.flag()?,
        })
    }
}

/// Quick times or any date and time, and a repeat. Editing a text that waits adds Send now and Delete.
pub fn later(ui: &mut Ui, l: &Later) {
    let title = if l.editing { words::SCHEDULE_EDIT_TITLE } else { words::SCHEDULE_TITLE };
    let close = act(ui, Shared::LaterClose, vec![]);
    let card = ui.look.surface2;
    kit::sheet(ui, Some(title), 24.0, close, |ui| {
        kit::group_in(ui, 12.0, card, |ui| {
            for (at, label) in &l.times {
                let pick = act(ui, Shared::LaterTime, vec![Val::N(*at)]);
                kit::line(ui, Line { title: label, act: Some(pick), check: l.at == Some(*at), ..Line::default() });
            }
            let pick = Some(act(ui, Shared::LaterPick, vec![]));
            let own = l.own.as_deref();
            let (check, chevron) = (own.is_some(), own.is_none());
            kit::line(ui, Line { title: words::SCHEDULE_PICK, value: own, act: pick, check, chevron, last: true, ..Line::default() });
        });
        kit::section(ui, words::SCHEDULE_REPEAT, 0.0);
        let repeats = [words::SCHEDULE_NEVER, words::SCHEDULE_DAILY, words::SCHEDULE_WEEKLY];
        kit::segmented(ui, &repeats, l.repeat, st().m(12.0, 8.0, 12.0, 8.0), |ui, i| act(ui, Shared::LaterRepeat, vec![Val::N(i as i64)]));
        let (color, ink) = (ui.look.accent, ui.look.on_accent);
        let save = act(ui, Shared::LaterSave, vec![]);
        let label = if l.editing { words::SCHEDULE_SAVE } else { words::SCHEDULE_ACTION };
        kit::primary(ui, label, color, ink, true, st().m(16.0, 8.0, 16.0, 0.0), save);
        if l.editing {
            ui.bit(st().h(12.0));
            kit::group_in(ui, 12.0, card, |ui| {
                let (now, delete) = (act(ui, Shared::LaterNow, vec![]), act(ui, Shared::LaterDelete, vec![]));
                kit::line(ui, Line { title: words::SCHEDULE_SEND_NOW, act: Some(now), ..Line::default() });
                let color = Some(RED);
                kit::line(ui, Line { title: words::SCHEDULE_DELETE, act: Some(delete), color, last: true, ..Line::default() });
            });
        }
    });
}

/// The + sheet: closed, open, or on the quick replies.
#[derive(Clone, Copy, PartialEq, Eq, Default, Debug)]
pub enum Attach {
    #[default]
    Closed,
    Menu,
    Replies,
}

/// Changes what the + sheet of the open screen shows.
type Turn<'a> = &'a dyn Fn(&Ui, Attach) -> Act;

/// Does [second] after [first].
pub fn then(first: Act, second: Act) -> Act {
    (move |app: &mut App, ui: &mut Ui| {
        (first.0)(app, ui);
        (second.0)(app, ui);
    })
    .into()
}

/// Photos, the camera, a contact, a quick reply, and sending it later when that can be.
pub fn attach(ui: &mut Ui, step: Attach, replies: &[String], send_later: Option<Act>, turn: Turn, reply: &dyn Fn(&Ui, &str) -> Act) {
    if step == Attach::Closed {
        return;
    }
    let close = turn(ui, Attach::Closed);
    let (card, second, accent) = (ui.look.surface2, ui.look.second, ui.look.accent);
    if step == Attach::Replies {
        kit::sheet(ui, Some(words::QUICK_REPLIES_TITLE), 24.0, close.clone(), |ui| {
            kit::group_in(ui, 12.0, card, |ui| {
                for words in replies {
                    let act = Some(then(close.clone(), reply(ui, words)));
                    kit::line(ui, Line { title: words, act, ..Line::default() });
                }
                let edit = Some(then(close.clone(), act(ui, Shared::EditReplies, vec![])));
                kit::line(ui, Line { title: words::QUICK_REPLIES_EDIT, act: edit, color: Some(accent), last: true, ..Line::default() });
            });
        });
        return;
    }
    kit::sheet(ui, None, 24.0, close.clone(), |ui| {
        kit::group_in(ui, 12.0, card, |ui| {
            let does = |ui: &Ui, what: Shared| Some(then(close.clone(), act(ui, what, vec![])));
            let (photos, camera, contact) = (does(ui, Shared::Photos), does(ui, Shared::Camera), does(ui, Shared::Contact));
            let mms = Some(words::ATTACH_MMS);
            let lead = Lead::Badge(Icon::Image, BLUE);
            kit::line(ui, Line { title: words::ATTACH_PHOTOS, value: mms, lead, act: photos, ..Line::default() });
            let lead = Lead::Badge(Icon::Camera, second);
            kit::line(ui, Line { title: words::ATTACH_CAMERA, lead, act: camera, ..Line::default() });
            let lead = Lead::Badge(Icon::Contact, ORANGE);
            kit::line(ui, Line { title: words::ATTACH_CONTACT, lead, act: contact, ..Line::default() });
            let (lead, last) = (Lead::Badge(Icon::Zap, PURPLE), send_later.is_none());
            let act = Some(turn(ui, Attach::Replies));
            kit::line(ui, Line { title: words::QUICK_REPLIES_TITLE, lead, act, last, ..Line::default() });
            if let Some(later) = send_later {
                let (lead, act) = (Lead::Badge(Icon::Scheduled, GREEN), Some(then(close.clone(), later)));
                kit::line(ui, Line { title: words::SCHEDULE_TITLE, lead, act, last: true, ..Line::default() });
            }
        });
    });
}

/// A photo about [px] wide, and a grey tile while there is none.
pub fn photo(ui: &mut Ui, from: &str, px: f32, fit: Fit, s: crate::ui::style::Style) {
    let (ground, ink) = (ui.look.surface2, ui.look.second);
    let s = s.role(crate::ui::style::Role::Image).label(words::PHOTO);
    match ui.picture(from, px) {
        Some(picture) => ui.show(picture, fit, s),
        None => {
            ui.stack(s.bg(ground).center(), |ui| ui.icon(Icon::Image, 28.0, ink, st()));
        }
    }
}

/// One photo over the whole screen. Back or the button closes it.
pub fn viewer(ui: &mut Ui, from: &str, close: Act) {
    ui.backs.push(close.clone());
    let key = hash::add(ui.inside(), hash::name("viewer"));
    let come = ui.entrance(key, Spec::ENTRANCE);
    let scale = 0.8 + 0.2 * come;
    let moved = Moved { scale, scale_y: scale, alpha: come.clamp(0.0, 1.0), ..Moved::default() };
    ui.stack(st().full().over().covers().bg(Color::BLACK).solid().plain().moved(moved), |ui| {
        photo(ui, from, 1600.0, Fit::Whole, st().full());
        let (top, left) = (ui.env.dp(ui.env.top), ui.env.dp(ui.env.left));
        let s = st().m(8.0 + left, 8.0 + top, 0.0, 0.0).at(Cross::Start, Cross::Start);
        ui.stack(s, |ui| kit::round_button(ui, Icon::Close, words::COLOUR_CLOSE, 38.0, 18.0, st(), close));
    });
}
