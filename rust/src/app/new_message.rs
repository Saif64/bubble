//! The New message sheet: who it goes to, the contacts that match, and the composer.

use super::chat::data::{self, Attached};
use super::composer::{self, Composer, Does};
use super::kit::{self, Box1, Typed, floating};
use super::sheets::{self, Attach, Later};
use super::{App, Page, Val, tells, words};
use crate::ui::Act;
use crate::ui::build::{Action, FieldKind, Ui};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::lists::Lay;
use crate::ui::style::{Cross, Role, Shape, st};
use crate::ui::text::{Span, Words, ty};
use crate::wire::{Args, maybe};
use std::rc::Rc;

/// What happened here (`NewMessagePage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Close,
    Pick,
    Remove,
    AddTyped,
    PickContact,
    Voice,
    Send,
    SendLater,
    SwitchSim,
    Typed,
    Use,
    RemoveAttachment,
    Query,
    SendCode,
    KeepCode,
}

/// The parts of its state.
const HEAD: i64 = 0;
const CONTACTS: i64 = 1;

const LIST: u64 = hash::name("new.list");
const QUERY: u64 = hash::name("new.to");

struct Contact {
    name: String,
    number: String,
    detail: String,
    photo: Option<String>,
}

#[derive(Default)]
pub struct NewMessage {
    /// Names and numbers.
    to: Vec<(String, String)>,
    sim: Option<String>,
    parts: Option<[i64; 3]>,
    can_send: bool,
    attached: Option<Attached>,
    replies: Vec<String>,
    code: Option<String>,
    later: Option<Later>,
    query: Typed,
    draft: Typed,
    contacts: Vec<Contact>,
    attach: Attach,
}

fn act(ui: &Ui, what: Said, values: Vec<Val>) -> Act {
    tells(ui, what as i64, values)
}

fn change(ui: &Ui, how: impl Fn(&mut NewMessage) + 'static) -> Act {
    let route = ui.route;
    (move |app: &mut App, _: &mut Ui| {
        if let Some(Page::NewMessage(page)) = app.page_mut(route) {
            how(page);
        }
    })
    .into()
}

/// A field's words are kept here too, and told.
fn typed(ui: &Ui, what: Said, of: fn(&mut NewMessage) -> &mut Typed) -> kit::OnText {
    let route = ui.route;
    Rc::new(move |app, _, text| {
        if let Some(Page::NewMessage(page)) = app.page_mut(route) {
            text.clone_into(&mut of(page).text);
        }
        app.say(route, what as i64, vec![Val::T(text.to_owned())]);
    })
}

impl NewMessage {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        match a.long()? {
            HEAD => {
                self.to = a.list(|a| Some((a.text()?, a.text()?)))?;
                self.sim = a.text();
                self.parts = maybe(a, data::parts)?;
                self.can_send = a.flag()?;
                self.attached = maybe(a, data::attached)?;
                self.replies = a.list(Args::text)?;
                self.code = a.text();
                self.later = maybe(a, Later::read)?;
                self.query.read(a)?;
                self.draft.read(a)?;
            }
            CONTACTS => {
                self.contacts =
                    a.list(|a| Some(Contact { name: a.text()?, number: a.text()?, detail: a.text()?, photo: a.text() }))?;
            }
            _ => return None,
        }
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let c = ui.look;
        let (top, left, right) = (ui.env.dp(ui.env.top), ui.env.dp(ui.env.left), ui.env.dp(ui.env.right));
        ui.stack(st().full().bg(c.background).grows(hash::name("compose")), |ui| {
            let s = st().full().mt(24.0 + top).p(left, 0.0, right, 0.0).shape(Shape::Round([22.0, 22.0, 0.0, 0.0])).bg(c.sheet);
            ui.col(s, |ui| {
                ui.bit(st().w(36.0).h(5.0).my(0.0).m(0.0, 7.0, 0.0, 5.0).round(3.0).bg(c.muted).own(Cross::Center));
                ui.row(st().wide().px2(9.0, 0.0).mid(), |ui| {
                    let close = act(ui, Said::Close, vec![]);
                    kit::round_button_in(ui, c.soft, Icon::Close, words::NEW_CLOSE, 38.0, 16.0, st(), close);
                    ui.text(words::NEW_TITLE, ty(16.0, c.text).bold().center(), st().grow().heading());
                    ui.bit(st().size(48.0));
                });
                self.to_field(ui);
                let look = ty(12.0, c.second).semi().spacing(0.4);
                ui.text(words::NEW_CONTACTS.to_uppercase(), look, st().m(18.0, 10.0, 18.0, 6.0).heading());
                self.list(ui);
            });
            self.composer(ui);
            self.overlays(ui);
        });
    }

    /// Who it goes to, and the field that finds them. A number can be typed in full.
    fn to_field(&self, ui: &mut Ui) {
        let c = ui.look;
        let s = floating(ui, st().wide().m(12.0, 8.0, 12.0, 6.0).min_h(52.0).round(22.0).p(14.0, 4.0, 4.0, 4.0).gap(8.0).mid());
        ui.row(s, |ui| {
            ui.row(st().grow().gap(8.0).wraps(4.0), |ui| {
                ui.text(words::NEW_TO, ty(14.0, c.second), st());
                for (name, number) in &self.to {
                    let remove = act(ui, Said::Remove, vec![Val::T(number.clone())]);
                    let s = st().round(14.0).bg(c.chip).click(remove).role(Role::Button).click_label(&words::new_remove(name));
                    ui.stack(s.px2(10.0, 5.0), |ui| {
                        ui.text(name.as_str(), ty(13.0, c.accent).semi().one(), st());
                    });
                }
                let field = Box1 {
                    name: QUERY,
                    look: ty(14.0, c.second).one(),
                    hint: "",
                    kind: FieldKind::Plain,
                    action: Action::Done,
                    focus: false,
                    on_text: typed(ui, Said::Query, |page| &mut page.query),
                    on_action: Some(act(ui, Said::AddTyped, vec![])),
                };
                kit::one_line(ui, &self.query, field, st().grow().my(4.0));
            });
            let pick = act(ui, Said::PickContact, vec![]);
            let s = st().size(34.0).circle().bg(c.surface2).click(pick).role(Role::Button).center();
            ui.stack(s.label(words::NEW_ADD_CONTACT).click_label(words::NEW_ADD_CONTACT), |ui| {
                ui.icon(Icon::Plus, 16.0, c.accent, st());
            });
        });
    }

    fn list(&self, ui: &mut Ui) {
        let c = ui.look;
        let after = {
            let id = composer::named(ui);
            ui.size_of_piece(id).1
        };
        let lay = Lay { count: self.contacts.len(), after, ..Lay::default() };
        let key = |i: usize| {
            let at: &Contact = &self.contacts[i];
            hash::text(hash::text(hash::start(), &at.name), &at.number)
        };
        ui.list(LIST, st().wide().grow(), lay, key, |ui, i| {
            let contact = &self.contacts[i];
            let pick = act(ui, Said::Pick, vec![Val::N(i as i64)]);
            ui.row(st().wide().click(pick).px2(16.0, 7.0).gap(10.0).mid(), |ui| {
                kit::face(ui, &contact.name, contact.photo.as_deref(), 36.0, st());
                ui.col(st().grow(), |ui| {
                    let mut name: Words = contact.name.as_str().into();
                    name.spans.extend(kit::find(&contact.name, &self.query.text).map(|at| Span::colored(at, c.accent)));
                    ui.text(name, ty(15.0, c.text).bold().one(), st());
                    ui.text(contact.detail.as_str(), ty(12.0, c.second).line(16.94).one(), st());
                });
            });
        });
    }

    fn composer(&self, ui: &mut Ui) {
        let does = Does {
            attach: turn(ui, Attach::Menu),
            voice: act(ui, Said::Voice, vec![]),
            send: act(ui, Said::Send, vec![]),
            later: self.attached.is_none().then(|| act(ui, Said::SendLater, vec![])),
            switch_sim: act(ui, Said::SwitchSim, vec![]),
            remove: act(ui, Said::RemoveAttachment, vec![]),
            typed: typed(ui, Said::Typed, |page| &mut page.draft),
            reply: Rc::new(|ui, text| act(ui, Said::Use, vec![Val::T(text.to_owned())])),
        };
        let all = Composer {
            draft: &self.draft,
            hint: if self.attached.is_some() { words::CHAT_FIELD_MMS } else { words::CHAT_FIELD_SMS },
            fade: ui.look.sheet,
            sim: self.sim.as_deref(),
            parts: self.parts,
            can_send: self.can_send,
            attached: self.attached.as_ref(),
            replies: &[],
            focus: false,
        };
        composer::composer(ui, all, does);
    }

    fn overlays(&self, ui: &mut Ui) {
        let reply = |ui: &Ui, text: &str| act(ui, Said::Use, vec![Val::T(text.to_owned())]);
        sheets::attach(ui, self.attach, &self.replies, None, &turn, &reply);
        if let Some(question) = &self.code {
            let (send, keep) = (act(ui, Said::SendCode, vec![]), act(ui, Said::KeepCode, vec![]));
            kit::confirm(ui, question, words::CODE_SEND_ANYWAY, words::CODE_DONT_SEND, send, keep);
        }
        if let Some(later) = &self.later {
            sheets::later(ui, later);
        }
    }
}

fn turn(ui: &Ui, step: Attach) -> Act {
    change(ui, move |page| page.attach = step)
}
