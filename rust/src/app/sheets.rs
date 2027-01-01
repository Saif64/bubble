//! What opens over more than one screen: when to send, what to attach, a photo in full.

use super::chat::thread::{self, Spoken};
use super::kit::{self, Box1, Lead, Line, Typed};
use super::look::{BLUE, GREEN, ORANGE, PURPLE, RED};
use super::{App, Val, tells, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Action, FieldKind, Fit, Mark, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::Drag;
use crate::ui::style::{Cross, Gradient, GradientKind, Main, Moved, Role, Style, st};
use crate::ui::text::ty;
use crate::wire::Args;
use std::rc::Rc;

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
    Coloured,
    Uncoloured,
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

/// The colour sheet, while it is open: what is chosen on the wheel. A screen has one (`Ui::lasting`).
#[derive(Clone, Copy, Default)]
struct Wheel {
    open: bool,
    hue: f32,
    saturation: f32,
    brightness: f32,
}

const WHEEL: u64 = hash::name("wheel");

/// Opens the colour sheet on [from].
pub fn open_colour(ui: &Ui, from: Color) -> Act {
    let (route, key) = (ui.route, ui.own(WHEEL));
    (move |_: &mut App, ui: &mut Ui| {
        let [hue, saturation, brightness] = from.to_hsv();
        // It is remembered with its screen, and forgotten with it.
        ui.route = route;
        *ui.lasting::<Wheel>(key) = Wheel { open: true, hue, saturation, brightness };
        ui.route = 0;
    })
    .into()
}

/// A wheel of colours (hue around, saturation outwards), brightness, the code and a live bubble. [what] tells the
/// colours of a screen apart; [default] offers going back to the app's.
pub fn colour(ui: &mut Ui, title: &str, what: i64, default: bool) {
    let key = ui.own(WHEEL);
    let wheel = *ui.lasting::<Wheel>(key);
    if !wheel.open {
        return;
    }
    let c = ui.look;
    let color = Color::hsv(wheel.hue, wheel.saturation, wheel.brightness);
    let change = move |how: &dyn Fn(&mut Wheel), ui: &mut Ui| how(ui.lasting::<Wheel>(key));
    let close: Act = (move |_: &mut App, ui: &mut Ui| change(&|w| w.open = false, ui)).into();
    kit::sheet(ui, None, 24.0, close.clone(), |ui| {
        ui.row(st().wide().m(16.0, 0.0, 16.0, 12.0).main(Main::Between).mid(), |ui| {
            kit::round_button(ui, Icon::Close, words::COLOUR_CLOSE, 34.0, 16.0, st(), close.clone());
            ui.text(title, ty(14.0, c.text).bold(), st().heading());
            let done = then(act(ui, Shared::Coloured, vec![Val::N(what), Val::N(i64::from(color.0 as i32))]), close.clone());
            ui.stack(st().click(done).role(Role::Button).pad(8.0), |ui| {
                ui.text(words::COLOUR_DONE, ty(14.0, c.accent).bold(), st());
            });
        });
        let pick = move |ui: &mut Ui, x: f32, y: f32, w: f32| {
            let (dx, dy) = (x - w / 2.0, y - w / 2.0);
            let (hue, saturation) = (dy.atan2(dx).to_degrees().rem_euclid(360.0), (dx.hypot(dy) / (w / 2.0)).min(1.0));
            change(&|w| (w.hue, w.saturation) = (hue, saturation), ui);
        };
        let side = ui.px(170.0);
        let mut s = st().size(170.0).own(Cross::Center).plain();
        s = s.drag(Drag::new(None, move |_, ui, p| pick(ui, p.x, p.y, p.w)));
        s.touch().click_at = Some(Rc::new(move |_, ui, x, y| {
            pick(ui, x, y, side);
            true
        }));
        ui.draw(s, wheel_marks(ui, &wheel, color, side));
        ui.col(st().wide().m(16.0, 16.0, 16.0, 0.0), |ui| {
            kit::control_label(ui, words::COLOUR_BRIGHTNESS, st());
            // Never fully dark: a black bubble would vanish into the black theme.
            let turn = Rc::new(move |_: &mut App, ui: &mut Ui, at: f32| change(&|w| w.brightness = at, ui));
            kit::slider(ui, wheel.brightness, (0.25, 1.0), words::COLOUR_BRIGHTNESS, turn, (|_: &mut App, _: &mut Ui| {}).into());
        });
        ui.row(st().wide().px2(16.0, 0.0).mid(), |ui| {
            let (room, own) = (ui.env.w, Some(color));
            ui.stack(st().grow(), |ui| {
                thread::bubble(ui, Spoken { text: words::COLOUR_PREVIEW, out: true, own, room, ..Spoken::default() }, vec![], st());
            });
            ui.text(format!("#{:06X}", color.0 & 0xFF_FFFF), ty(14.0, c.second).mono(), st());
        });
        kit::note(ui, words::COLOUR_NOTE, st().mt(10.0));
        if default {
            let back = then(act(ui, Shared::Uncoloured, vec![Val::N(what)]), close.clone());
            ui.stack(st().own(Cross::Center).click(back).role(Role::Button).pad(8.0), |ui| {
                ui.text(words::COLOUR_DEFAULT, ty(13.0, c.accent).bold(), st());
            });
        }
    });
}

/// The wheel, and a ring on the colour that is chosen.
fn wheel_marks(ui: &Ui, wheel: &Wheel, color: Color, side: f32) -> Vec<Mark> {
    let r = side / 2.0;
    let disc = |kind: GradientKind, stops: Vec<(f32, Color)>| Mark::Gradient {
        x: 0.0,
        y: 0.0,
        w: side,
        h: side,
        radius: r,
        fill: Gradient { kind, stops },
    };
    let (angle, reach) = (wheel.hue.to_radians(), wheel.saturation * r);
    let (x, y, knob) = (r + angle.cos() * reach, r + angle.sin() * reach, ui.env.raw(11.0));
    let ring =
        |color: Color, width: f32| Mark::Round { x: x - knob, y: y - knob, w: 2.0 * knob, h: 2.0 * knob, radius: knob, color, width };
    vec![
        disc(GradientKind::Sweep, kit::rainbow()),
        disc(GradientKind::Radial { center: (0.5, 0.5), radius: 0.5 }, vec![(0.0, Color::WHITE), (1.0, Color::WHITE.with_alpha(0.0))]),
        ring(color, 0.0),
        ring(Color::WHITE, ui.env.raw(3.0)),
    ]
}

/// Blocks a number, typed or picked from the contacts. [typed] is told the words, [block] that it is to be blocked.
pub fn block(ui: &mut Ui, value: &Typed, typed: crate::ui::OnText, pick: Act, block: Act, close: Act) {
    let c = ui.look;
    kit::sheet(ui, Some(words::BLOCK_TITLE), 28.0, close, |ui| {
        let s = st().wide().m(12.0, 2.0, 12.0, 12.0).min_h(52.0).round(22.0).p(14.0, 4.0, 4.0, 4.0).gap(8.0).mid();
        ui.row(kit::floating(ui, s), |ui| {
            let field = Box1 {
                name: hash::name("block"),
                look: ty(14.0, c.text).one(),
                hint: words::BLOCK_NUMBER_HINT,
                kind: FieldKind::Phone,
                action: Action::None,
                focus: false,
                on_text: typed,
                on_action: None,
            };
            kit::one_line(ui, value, field, st().grow());
            let s = st().size(34.0).circle().bg(c.surface2).click(pick).role(Role::Button).center();
            ui.stack(s.label(words::BLOCK_PICK_CONTACT).click_label(words::BLOCK_PICK_CONTACT), |ui| {
                ui.icon(Icon::Contact, 16.0, c.accent, st());
            });
        });
        ui.text(words::BLOCK_NUMBER_NOTE, ty(12.0, c.second).line(16.8), st().m(24.0, 0.0, 24.0, 14.0));
        let mut s = st().wide().m(16.0, 0.0, 16.0, 0.0).h(48.0).round(24.0).bg(RED).role(Role::Button).center();
        if value.text.trim().is_empty() {
            s.means().disabled = true;
        } else {
            s = s.click(block);
        }
        ui.stack(s, |ui| {
            ui.text(words::BLOCK_NUMBER_ACTION, ty(14.0, Color::WHITE).extra(), st());
        });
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
pub fn photo(ui: &mut Ui, from: &str, px: f32, fit: Fit, s: Style) {
    let (ground, ink) = (ui.look.surface2, ui.look.second);
    let s = s.role(Role::Image).label(words::PHOTO);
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
