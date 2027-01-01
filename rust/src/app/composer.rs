//! The floating composer: quick replies, then one solid pill with +, the field, the part counter and send, and the
//! SIM and an attachment above it when they apply. A chat and a new message share it.

use super::chat::data::Attached;
use super::kit::{self, Typed, floating, sp};
use super::{sheets, words};
use crate::ui::Act;
use crate::ui::OnText;
use crate::ui::anim::Spec;
use crate::ui::build::{Action, Axis, Field, FieldKind, Fit, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Fill, Gradient, GradientKind, Main, Moved, Role, pt, st};
use crate::ui::text::ty;
use std::rc::Rc;

/// The field, by name, so Reply can give it the cursor.
pub const FIELD: u64 = hash::name("message");

pub struct Composer<'a> {
    pub draft: &'a Typed,
    pub hint: &'a str,
    /// The colour what's behind fades into.
    pub fade: Color,
    pub sim: Option<&'a str>,
    pub parts: Option<[i64; 3]>,
    pub can_send: bool,
    pub attached: Option<&'a Attached>,
    /// Only for an empty field, so a tap can never replace what was typed.
    pub replies: &'a [String],
    pub focus: bool,
}

/// What its buttons do.
pub struct Does {
    pub attach: Act,
    pub voice: Act,
    pub send: Act,
    /// Scheduled texts are plain SMS: a photo can't wait with one, and leaving it behind would surprise.
    pub later: Option<Act>,
    pub switch_sim: Act,
    pub remove: Act,
    pub typed: OnText,
    pub reply: Use,
}

/// What puts a quick reply in the message.
type Use = Rc<dyn Fn(&Ui, &str) -> Act>;

/// The name of the composer's own piece: how tall it is decides how far the list goes on under it.
pub fn named(ui: &Ui) -> u64 {
    ui.own(hash::name("composer"))
}

pub fn composer(ui: &mut Ui, c: Composer, does: Does) {
    let look = ui.look;
    let (floor, left, right) = (ui.env.dp(ui.env.floor()), ui.env.dp(ui.env.left), ui.env.dp(ui.env.right));
    let kind = GradientKind::Linear { from: (0.0, 0.0), to: (0.0, 1.0) };
    let fade = Fill::Gradient(Gradient { kind, stops: vec![(0.0, c.fade.with_alpha(0.0)), (0.3, c.fade), (1.0, c.fade)] });
    let id = named(ui);
    ui.named(id);
    ui.col(st().wide().bg(fade).p(left, 12.0, right, 14.0 + floor).at(Cross::Start, Cross::End), |ui| {
        if !c.replies.is_empty() && c.draft.text.is_empty() && c.attached.is_none() {
            ui.scroll(Axis::X, st().wide(), |ui| {
                ui.row(st().px2(pt(12.0), pt(4.0)).gap(pt(8.0)), |ui| {
                    for reply in c.replies {
                        let s = st().circle().bg(look.surface).border(pt(1.0), look.border).press((does.reply)(ui, reply));
                        ui.stack(s.px2(pt(14.0), pt(9.0)), |ui| {
                            ui.text(reply, ty(sp(14.0), look.text).semi().one(), st());
                        });
                    }
                });
            });
        }
        if let Some(sim) = c.sim {
            ui.stack(st().m(pt(16.0), 0.0, 0.0, pt(7.0)), |ui| {
                small_pill(ui, &words::chat_from_sim(sim), Icon::Sim, Some(does.switch_sim.clone()));
            });
        }
        if let Some(attached) = c.attached {
            ui.row(st().m(pt(16.0), 0.0, 0.0, pt(7.0)).gap(pt(6.0)).mid(), |ui| {
                if attached.image {
                    sheets::photo(ui, &attached.from, 600.0, Fit::Crop, st().size(64.0).round(12.0).clip());
                } else {
                    small_pill(ui, words::CHAT_CONTACT_CARD, Icon::Contact, None);
                }
                kit::round_button(ui, Icon::Close, words::CHAT_REMOVE_ATTACHMENT, 28.0, 14.0, st(), does.remove.clone());
            });
        }
        // A long draft grows the pill upwards; the buttons stay on its last line.
        let s = floating(ui, st().wide().mx(pt(12.0)).round(pt(28.0)).pad(pt(6.0)).gap(pt(6.0)).cross(Cross::End));
        ui.row(s, |ui| {
            let s = st().size(pt(44.0)).circle().bg(look.background).press(does.attach.clone());
            ui.stack(s.label(words::CHAT_ATTACH).click_label(words::CHAT_ATTACH).center(), |ui| {
                ui.icon(Icon::Plus, pt(20.0), look.text, st());
            });
            // The counter sits under the words, so the field keeps the pill's full width.
            ui.col(st().grow().min_h(pt(44.0)).main(Main::Center), |ui| {
                let typed = Rc::clone(&does.typed);
                let field = Field {
                    name: FIELD,
                    text: c.draft.text.clone(),
                    version: c.draft.version as u32,
                    look: ty(14.0, look.text),
                    hint: c.hint.to_owned(),
                    hint_color: look.third,
                    cursor: look.accent,
                    kind: FieldKind::Message,
                    max_lines: 5,
                    focus: c.focus,
                    action: Action::None,
                    fixed: false,
                    on_text: typed,
                    on_action: None,
                    on_focus: None,
                };
                ui.field(field, st().wide().m(pt(4.0), pt(8.0), pt(4.0), pt(8.0)));
                if let Some([used, out_of, count]) = c.parts {
                    let s = st().own(Cross::End).m(0.0, 0.0, pt(4.0), pt(4.0));
                    ui.text(words::chat_parts(used, out_of, count), ty(sp(12.0), look.third).figures().one(), s);
                }
            });
            send_or_mic(ui, &c, &does);
        });
    });
}

/// The mic while the field is empty; Send, popping in, once there is something to send.
fn send_or_mic(ui: &mut Ui, c: &Composer, does: &Does) {
    let look = ui.look;
    // A photo on its own can be sent too.
    let typing = !c.draft.text.is_empty() || c.attached.is_some();
    let key = ui.own(hash::name("send"));
    let to = if typing { 1.0 } else { 0.0 };
    let (grown, shown) = (ui.to(key, to, Spec::FAST), ui.to(key + 1, to, Spec::FAST_FADE));
    ui.stack(st().size(pt(44.0)), |ui| {
        let size = |t: f32| 0.4 + 0.6 * t;
        if !typing || shown < 1.0 {
            let scale = size(1.0 - grown);
            let moved = Moved { scale, scale_y: scale, alpha: 1.0 - shown, ..Moved::default() };
            let s = st().size(pt(44.0)).moved(moved);
            ui.stack(if typing { s.silent() } else { s }, |ui| {
                let s = st().size(pt(44.0)).circle().press(does.voice.clone()).label(words::CHAT_VOICE).center();
                ui.stack(s, |ui| ui.icon(Icon::Mic, pt(19.0), look.second, st()));
            });
        }
        if typing || shown > 0.0 {
            let scale = size(grown);
            let moved = Moved { scale, scale_y: scale, alpha: shown, ..Moved::default() };
            let s = st().size(pt(44.0)).moved(moved);
            ui.stack(if typing { s } else { s.silent() }, |ui| {
                let mut s = st().size(pt(44.0)).circle().bg(look.accent).label(words::CHAT_SEND).role(Role::Button).center();
                if c.can_send {
                    s = s.press(does.send.clone()).click_label(words::CHAT_SEND);
                    if let Some(later) = &does.later {
                        // A long press schedules instead.
                        s = s.long_click(words::SCHEDULE_TITLE, later.clone());
                    }
                } else {
                    s.means().disabled = true;
                }
                ui.stack(s, |ui| ui.icon(Icon::Send, pt(20.0), look.on_accent, st()));
            });
        }
    });
}

/// A 12sp label on a floating surface: the SIM, or a contact card that waits.
fn small_pill(ui: &mut Ui, label: &str, icon: Icon, act: Option<Act>) {
    let soft = ui.look.soft;
    let mut s = floating(ui, st().round(12.0).px2(10.0, 5.0).gap(6.0).mid());
    if let Some(act) = act {
        s = s.click(act).role(Role::Button);
    }
    ui.row(s, |ui| {
        ui.icon(icon, 14.0, soft, st());
        ui.text(label, ty(12.0, soft).one(), st().max_w(220.0));
    });
}
