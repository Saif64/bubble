//! Bubble's screens. Kotlin reads the texts and says what there is to show; this shows it, and says what was tapped.

pub mod chat;
pub mod composer;
pub mod hidden;
pub mod inbox;
pub mod kept;
pub mod kit;
pub mod look;
pub mod media;
pub mod new_message;
pub mod profile;
pub mod scheduled;
pub mod search;
pub mod settings;
pub mod sheets;
pub mod smart;
pub mod swipe;
pub mod welcome;

/// Every word on the screens, from Android's `strings.xml` (`build.rs`).
#[allow(dead_code)]
pub mod words {
    include!(concat!(env!("OUT_DIR"), "/strings.rs"));
}

use crate::ui::anim::{Motion, Spec};
use crate::ui::build::{Kind, NONE, Ui};
use crate::ui::hash;
use crate::ui::paint::{Flight, Way};
use crate::ui::style::{Moved, st};
use crate::ui::{Act, Env};
use crate::wire::{Answer, Args};
use look::{Choices, LIGHT, Look};

/// A screen on the back stack.
pub struct Open {
    pub key: String,
    pub id: u64,
    kind: i64,
    pub page: Page,
}

pub enum Page {
    /// Nothing to show yet.
    Blank,
    Inbox(Box<inbox::Inbox>),
    Chat(Box<chat::Chat>),
    NewMessage(Box<new_message::NewMessage>),
    Search(Box<search::Search>),
    Profile(Box<profile::Profile>),
    Media(Box<media::Media>),
    Codes(Box<smart::Codes>),
    Money(Box<smart::Money>),
    Fees(Box<smart::Fees>),
    Services(Box<smart::Services>),
    File(Box<smart::File>),
    Scheduled(Box<scheduled::Scheduled>),
    Hidden(Box<hidden::Hidden>),
    Locked(Box<hidden::Locked>),
    Welcome(Box<welcome::Welcome>),
    Settings(Box<settings::Settings>),
    NotDefault,
}

/// One screen giving way to another.
struct Change {
    from: u64,
    to: u64,
    forward: bool,
    place: Motion,
    /// A back swipe holds it.
    held: bool,
}

pub struct App {
    pub stack: Vec<Open>,
    /// Closed, and still on its way out.
    leaving: Option<Open>,
    change: Option<Change>,
    pub choices: Choices,
    pub night: bool,
    pub look: Look,
    /// What Kotlin is told, oldest first.
    pub said: Vec<Vec<u8>>,
    /// What screens that aren't there yet remembered before (`kept.rs`).
    kept: Vec<(u64, Vec<u8>)>,
}

impl Default for App {
    fn default() -> Self {
        App {
            stack: Vec::new(),
            leaving: None,
            change: None,
            choices: Choices::default(),
            night: false,
            look: LIGHT,
            said: Vec::new(),
            kept: Vec::new(),
        }
    }
}

/// What Kotlin tells the screens (`Screens.kt`'s `Tell`, in its order).
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Tell {
    /// The window: its size, density, text size, what the system covers, and whether animations run.
    Window,
    /// Night, then what was chosen under Appearance.
    Choices,
    /// The back stack: every screen's key and kind.
    Stack,
    /// What a screen shows.
    State,
    /// A back swipe: 0 it starts, 1 it goes on, 2 it is let go, 3 it is taken back; and how far, in thousandths.
    Back,
    /// A field's number and its words.
    Typed,
    /// The key at the bottom right of the keyboard.
    Entered,
    /// A field has the cursor, or lost it.
    Focused,
    /// A picture's number and its size, or none when it can't be had.
    Picture,
    /// A tab to open, by its place.
    Tab,
    /// What was kept while Android had thrown Bubble out of memory.
    Kept,
}

impl Tell {
    const ALL: [Tell; 11] = [
        Tell::Window,
        Tell::Choices,
        Tell::Stack,
        Tell::State,
        Tell::Back,
        Tell::Typed,
        Tell::Entered,
        Tell::Focused,
        Tell::Picture,
        Tell::Tab,
        Tell::Kept,
    ];

    pub fn number(n: i32) -> Option<Tell> {
        Tell::ALL.get(usize::try_from(n).ok()?).copied()
    }
}

/// A value Kotlin is told.
#[derive(Clone, Debug)]
pub enum Val {
    N(i64),
    T(String),
    L(Vec<i64>),
}

impl App {
    /// Takes in what Kotlin tells. None when it makes no sense.
    pub fn tell(&mut self, ui: &mut Ui, what: Tell, a: &mut Args) -> Option<()> {
        match what {
            Tell::Window => {
                let mut read = || Some(a.long()? as f32 / 1000.0);
                let env = Env {
                    w: read()?,
                    h: read()?,
                    density: read()?,
                    scale: read()?,
                    font_scale: read()?,
                    left: read()?,
                    top: read()?,
                    right: read()?,
                    bottom: read()?,
                    keyboard: read()?,
                    pace: read()?,
                };
                if (env.density, env.scale, env.font_scale) != (ui.env.density, ui.env.scale, ui.env.font_scale) {
                    ui.texts.clear();
                }
                ui.env = env;
            }
            Tell::Choices => {
                self.night = a.flag()?;
                self.choices = Choices::read(a)?;
                self.look = self.choices.look(self.night);
            }
            Tell::Stack => {
                let keys = a.list(|a| Some((a.text()?, a.long()?)))?;
                self.show(ui, keys);
            }
            Tell::State => {
                let key = a.text()?;
                let open = self.stack.iter_mut().find(|o| o.key == key)?;
                open.page.read(a)?;
            }
            Tell::Back => {
                let (phase, share) = (a.long()?, a.long()? as f32 / 1000.0);
                self.back(ui, phase, share);
            }
            Tell::Typed => {
                let (field, text) = (a.long()? as i32, a.text()?);
                // A keyboard can still be writing into a field that has just gone.
                if let Some(on) = ui.field_named(field).map(|f| f.on_text.clone()) {
                    on(self, ui, &text);
                }
            }
            Tell::Entered => {
                if let Some(act) = ui.field_named(a.long()? as i32).and_then(|f| f.on_action.clone()) {
                    (act.0)(self, ui);
                }
            }
            Tell::Focused => {
                let (field, on) = (a.long()? as i32, a.flag()?);
                if let Some(act) = ui.field_named(field).and_then(|f| f.on_focus.clone()) {
                    act(self, ui, on);
                }
            }
            Tell::Picture => {
                let id = a.long()? as i32;
                if let (Some(w), Some(h)) = (a.long(), a.long()) {
                    ui.picture_ready(id, w as f32, h as f32);
                }
            }
            Tell::Tab => {
                let tab = usize::try_from(a.long()?).ok()?;
                let route = self.stack.first()?.id;
                ui.paged_or_new(hash::add(route, inbox::PAGES), route).jump(tab);
            }
            Tell::Kept => kept::again(self, ui, a)?,
        }
        Some(())
    }

    fn show(&mut self, ui: &mut Ui, keys: Vec<(String, i64)>) {
        let before = self.stack.last().map(|o| o.id);
        let mut old = std::mem::take(&mut self.stack);
        for (key, kind) in keys {
            let open = match old.iter().position(|o| o.key == key) {
                Some(at) if old[at].kind == kind => old.remove(at),
                _ => {
                    let (id, mut page) = (hash::text(hash::start(), &key), Page::new(kind));
                    if let Some(at) = self.kept.iter().position(|(of, _)| *of == id)
                        && let Page::Chat(chat) = &mut page
                    {
                        chat.again(&mut Args(&self.kept.remove(at).1));
                    }
                    Open { id, key, kind, page }
                }
            };
            self.stack.push(open);
        }
        let after = self.stack.last().map(|o| o.id);
        let (Some(before), Some(after)) = (before, after) else { return };
        let gone = old.into_iter().rev().filter(|o| {
            let top = o.id == before;
            if !top {
                ui.forget(o.id);
            }
            top
        });
        let gone = gone.last();
        if before == after {
            return;
        }
        if let Some(leaving) = self.leaving.take() {
            ui.forget(leaving.id);
        }
        let forward = gone.is_none();
        self.leaving = gone;
        let mut place = Motion::at(0.0);
        // A swipe that was let go carries on from where it was.
        if let Some(change) = &self.change
            && change.held
            && change.to == after
        {
            place.snap(change.place.value(ui.now));
        }
        if ui.env.pace == 0.0 {
            self.change = None;
            self.land(ui);
            return;
        }
        place.go(1.0, Spec::SCREEN, ui.now);
        self.change = Some(Change { from: before, to: after, forward, place, held: false });
        ui.busy = true;
    }

    /// The last screen change is over.
    fn land(&mut self, ui: &mut Ui) {
        if let Some(gone) = self.leaving.take() {
            ui.forget(gone.id);
        }
    }

    fn back(&mut self, ui: &mut Ui, phase: i64, share: f32) {
        let leaves = ui.backs.is_empty() && self.stack.len() > 1;
        match phase {
            0 | 1 if leaves => {
                let (top, under) = (self.stack[self.stack.len() - 1].id, self.stack[self.stack.len() - 2].id);
                if !self.change.as_ref().is_some_and(|c| c.held) {
                    self.land(ui);
                    self.change = Some(Change { from: top, to: under, forward: false, place: Motion::at(0.0), held: true });
                }
                if let Some(change) = &mut self.change {
                    change.place.snap(share);
                }
            }
            2 => {
                if let Some(act) = ui.backs.last().cloned() {
                    (act.0)(self, ui);
                } else if let Some(top) = self.stack.last() {
                    let route = top.id;
                    self.say(route, BACK, Vec::new());
                }
            }
            3 => {
                if let Some(change) = self.change.as_mut().filter(|c| c.held) {
                    // Played back to where it started.
                    change.held = false;
                    (change.from, change.to) = (change.to, change.from);
                    change.forward = true;
                    let at = 1.0 - change.place.value(ui.now);
                    change.place.snap(at);
                    change.place.go(1.0, Spec::SCREEN, ui.now);
                }
            }
            _ => {}
        }
        ui.busy = true;
    }

    /// Whether Back does something here; otherwise it leaves the app, and Android shows how.
    pub fn wants_back(&self, ui: &Ui) -> bool {
        !ui.backs.is_empty() || self.stack.len() > 1
    }

    pub fn say(&mut self, route: u64, what: i64, values: Vec<Val>) {
        let Some(open) = self.stack.iter().chain(&self.leaving).find(|o| o.id == route) else { return };
        let out = Answer::default().text(Some(&open.key)).long(what);
        let out = values.iter().fold(out, |out, value| match value {
            Val::N(n) => out.long(*n),
            Val::T(text) => out.text(Some(text)),
            Val::L(list) => out.list(list, |out, n| out.long(*n)),
        });
        self.said.push(out.0);
    }

    pub fn page_mut(&mut self, route: u64) -> Option<&mut Page> {
        self.stack.iter_mut().find(|o| o.id == route).map(|o| &mut o.page)
    }

    /// The screen on top, and the one it takes over from while that is still in view.
    pub fn view(&mut self, ui: &mut Ui) {
        ui.look = self.look;
        ui.painter.ink = self.look.text;
        let now = ui.now;
        if let Some(change) = &mut self.change
            && !change.place.tick(now)
            && !change.held
        {
            self.change = None;
            self.land(ui);
        }
        let Some(top) = self.stack.last() else { return };
        let ground = self.look.background;
        ui.stack(st().full().bg(ground), |ui| match &self.change {
            None => screen(ui, top, Moved::default(), true),
            Some(change) => {
                ui.busy = true;
                let find = |id: u64| self.stack.iter().chain(&self.leaving).find(|o| o.id == id);
                let t = change.place.value(now).clamp(0.0, 1.0);
                let w = ui.env.w;
                // The one that comes or goes covers the other, which moves a quarter as far.
                let (over, under, out) = if change.forward { (change.to, change.from, 1.0 - t) } else { (change.from, change.to, t) };
                let below = Moved { x: (-w / 4.0 * (1.0 - out)).round(), alpha: out.max(0.001), ..Moved::default() };
                let above = Moved { x: (w * out).round(), ..Moved::default() };
                for (id, moved) in [(under, below), (over, above)] {
                    if let Some(open) = find(id) {
                        screen(ui, open, moved, id == top.id && !change.held);
                    }
                }
            }
        });
    }

    /// Once both screens are laid out: what is on both flies from one to the other.
    pub fn launch(&self, ui: &mut Ui) {
        ui.painter.flights.clear();
        let Some(change) = &self.change else { return };
        ui.painter.progress = change.place.value(ui.now).clamp(0.0, 1.0);
        let mut on = [Vec::new(), Vec::new()];
        for (side, route) in [(0, change.from), (1, change.to)] {
            if let Some(ix) = ui.nodes.iter().position(|n| n.id == route) {
                let (x, y) = (-ui.nodes[ix].x, -ui.nodes[ix].y);
                heroes(ui, ix as u32, x, y, true, &mut on[side]);
            }
        }
        for (key, from, place, way) in &on[0] {
            if let Some((_, to, end, _)) = on[1].iter().find(|(k, ..)| k == key) {
                let layers = [Some((*from, *place)), Some((*to, *end))];
                ui.painter.flights.entry(*key).or_insert(Flight { layers, way: *way });
            }
        }
    }
}

/// [what] for "Back was pressed here": below every screen's own numbers.
pub const BACK: i64 = -1;

/// The heroes in view under a piece: key, layer, place on its own screen, and how it flies.
type Heroes = Vec<(u64, u64, [f32; 4], Way)>;

fn heroes(ui: &Ui, ix: u32, x: f32, y: f32, root: bool, out: &mut Heroes) {
    let n = &ui.nodes[ix as usize];
    let m = if root { Moved::default() } else { n.s.moved.unwrap_or_default() };
    let (x, y) = (x + n.x + m.x, y + n.y + m.y);
    let (cx, cy) = (x + n.w / 2.0, y + n.h / 2.0);
    let seen = cx > 0.0 && cy > 0.0 && cx < ui.env.w && cy < ui.env.h;
    if n.s.clip && (x >= ui.env.w || y >= ui.env.h || x + n.w <= 0.0 || y + n.h <= 0.0) {
        return;
    }
    if let Some(key) = n.s.hero.filter(|_| seen) {
        let way = match n.kind {
            _ if n.s.grown => Way::Grown,
            Kind::Text { .. } => Way::Words,
            _ => Way::Picture,
        };
        out.push((key, n.id, [x, y, n.w, n.h], way));
    }
    let mut piece = n.first;
    while piece != NONE {
        heroes(ui, piece, x, y, false, out);
        piece = ui.nodes[piece as usize].next;
    }
}

fn screen(ui: &mut Ui, open: &Open, moved: Moved, top: bool) {
    ui.route = open.id;
    let backs = ui.backs.len();
    ui.named(open.id);
    ui.stack(st().full().kept().moved(moved), |ui| open.page.view(ui));
    if !top {
        ui.backs.truncate(backs);
    }
    ui.route = 0;
}

/// Does the same with whichever page it is.
macro_rules! whichever {
    ($any:expr, $page:ident => $what:expr, $blank:expr, $plain:expr) => {
        match $any {
            Page::Blank => $blank,
            Page::NotDefault => $plain,
            Page::Inbox($page) => $what,
            Page::Locked($page) => $what,
            Page::Welcome($page) => $what,
            Page::Chat($page) => $what,
            Page::NewMessage($page) => $what,
            Page::Search($page) => $what,
            Page::Profile($page) => $what,
            Page::Media($page) => $what,
            Page::Settings($page) => $what,
            Page::Codes($page) => $what,
            Page::Money($page) => $what,
            Page::Scheduled($page) => $what,
            Page::Hidden($page) => $what,
            Page::Fees($page) => $what,
            Page::Services($page) => $what,
            Page::File($page) => $what,
        }
    };
}

impl Page {
    /// By Kotlin's number for the kind (`Kind` in `Page.kt`, in its order).
    fn new(kind: i64) -> Page {
        match kind {
            1 => Page::Inbox(Box::default()),
            2 => Page::Locked(Box::default()),
            3 => Page::Welcome(Box::default()),
            4 => Page::NotDefault,
            5 => Page::Chat(Box::default()),
            6 => Page::NewMessage(Box::default()),
            7 => Page::Search(Box::default()),
            8 => Page::Profile(Box::default()),
            9 => Page::Media(Box::default()),
            10 => Page::Settings(Box::default()),
            11 => Page::Codes(Box::default()),
            12 => Page::Money(Box::default()),
            13 => Page::Scheduled(Box::default()),
            14 => Page::Hidden(Box::default()),
            15 => Page::Fees(Box::default()),
            16 => Page::Services(Box::default()),
            17 => Page::File(Box::default()),
            _ => Page::Blank,
        }
    }

    fn read(&mut self, a: &mut Args) -> Option<()> {
        whichever!(self, page => page.read(a), Some(()), Some(()))
    }

    fn view(&self, ui: &mut Ui) {
        whichever!(self, page => page.view(ui), {}, welcome::not_default(ui));
    }
}

/// Tells Kotlin [what] happened on the screen being made, when tapped.
pub fn tells(ui: &Ui, what: i64, values: Vec<Val>) -> Act {
    let route = ui.route;
    (move |app: &mut App, _: &mut Ui| app.say(route, what, values.clone())).into()
}
