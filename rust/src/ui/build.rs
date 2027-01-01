//! Saying what the screen looks like: each call adds a piece to the tree, and what happens inside the closure goes
//! inside the piece. Pieces are told apart by where in the code they are made, as in Compose, or by a key.

use super::anim::{Motion, Spec, Time};
use super::color::{Color, mix};
use super::hash::{self, Map};
use super::icons::Icon;
use super::input::Fingers;
use super::layout::Room;
use super::paint::Painter;
use super::style::{Len, Moved, Style, st};
use super::text::{Ask, Laid, Texts, Type, Words};
use super::{Act, Env};
use crate::app::look::Look;
use std::any::Any;
use std::panic::Location;

pub const NONE: u32 = u32::MAX;

/// What Android does for the screens.
pub trait Host {
    fn lay(&mut self, ask: Ask) -> Laid;
    /// Which byte of a laid out text is at a point, if the point is on a letter.
    fn letter_at(&mut self, id: i32, text: &str, x: f32, y: f32) -> Option<usize>;
    /// Starts loading a picture about [px] wide, or answers at once when it has it.
    fn load(&mut self, id: i32, from: &str, px: i32) -> Option<(f32, f32)>;
    /// How tall a text field is at this width.
    fn field(&mut self, field: &Field, id: i32, size: f32, line: f32, width: f32) -> f32;
}

/// A text field. Android's own, so every keyboard, the selection handles and the paste menu are what they are elsewhere.
#[derive(Clone)]
pub struct Field {
    /// Names it for good: the host keeps one field per name.
    pub name: u64,
    pub text: String,
    /// Goes up when [text] was changed here rather than typed, so the host takes it over.
    pub version: u32,
    pub look: Type,
    pub hint: String,
    pub hint_color: Color,
    pub cursor: Color,
    pub kind: FieldKind,
    /// More than one line; at most this many before it scrolls.
    pub max_lines: u16,
    /// The keyboard opens with it.
    pub focus: bool,
    pub action: Action,
    /// Only to select and copy from.
    pub fixed: bool,
    pub on_text: std::rc::Rc<dyn Fn(&mut super::App, &mut Ui, &str)>,
    pub on_action: Option<Act>,
    pub on_focus: Option<std::rc::Rc<dyn Fn(&mut super::App, &mut Ui, bool)>>,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum FieldKind {
    /// Sentences: capitals, corrections, emoji.
    Message,
    /// Names and searches.
    Plain,
    Phone,
    Number,
    Password,
}

/// The key at the bottom right of the keyboard.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Action {
    None,
    Search,
    Done,
    Next,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Fit {
    /// Fills the box, losing what sticks out.
    Crop,
    /// All of it, with room left over.
    Whole,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Axis {
    X,
    Y,
}

pub enum Kind {
    Stack,
    Row,
    Column,
    Text {
        words: Words,
        look: Type,
        laid: Laid,
    },
    Icon(Icon, Color),
    Picture {
        id: i32,
        size: (f32, f32),
        fit: Fit,
    },
    /// Drawn by hand, in pixels of its box.
    Draw(Vec<Mark>),
    Field {
        field: Box<Field>,
        id: i32,
    },
    /// Holds one thing longer than itself.
    Scroll {
        axis: Axis,
    },
    /// Its pieces were measured and placed as they were made ([`super::lists`]).
    Placed,
}

/// Something drawn by hand.
#[derive(Clone, PartialEq, Debug)]
pub enum Mark {
    Line {
        from: (f32, f32),
        to: (f32, f32),
        width: f32,
        color: Color,
        /// How long its dashes are, and the room between them; 0 draws it whole.
        dash: (f32, f32),
    },
    /// A box with round corners; a [width] of 0 fills it.
    Round {
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        radius: f32,
        color: Color,
        width: f32,
    },
    Curve {
        steps: Vec<super::path::Step>,
        color: Color,
        width: f32,
    },
    Gradient {
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        radius: f32,
        fill: super::style::Gradient,
    },
}

pub struct Node {
    pub id: u64,
    pub parent: u32,
    pub first: u32,
    pub last: u32,
    pub next: u32,
    pub s: Style,
    pub kind: Kind,
    /// Its place in its parent and its size, edge to edge, in pixels.
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
    /// From its top to the baseline of its first words, or NaN without any.
    pub base: f32,
}

struct Moving {
    motion: Motion,
    used: u64,
}

pub struct Ui {
    pub env: Env,
    pub now: Time,
    pub frame: u64,
    pub nodes: Vec<Node>,
    open: u32,
    /// Where in the code the pieces of each open box were made, and how many times each place was passed.
    seen: Vec<(u64, u32)>,
    first_seen: usize,
    key: Option<u64>,
    exact: Option<u64>,
    /// The screen being made: what it remembers goes when it does.
    pub route: u64,
    /// Lives as long as it is on screen.
    moving: Map<Moving>,
    /// Lives as long as its screen does: where a list was, which page was open.
    pub(super) lasting: Map<(u64, Box<dyn Any>)>,
    pub texts: Texts,
    pub host: Box<dyn Host>,
    pub pictures: Map<PictureState>,
    next_picture: i32,
    pub fingers: Fingers,
    pub painter: Painter,
    /// Something is in motion, so there will be another frame.
    pub busy: bool,
    /// A size was guessed wrong while the tree was made; make it once more.
    pub again: bool,
    /// The next moment something happens by itself.
    pub wake: Option<Time>,
    pub orders: Vec<Order>,
    /// What Back does here; the last one goes first.
    pub backs: Vec<Act>,
    /// To be done once the tree is made.
    pub later: Vec<Act>,
    pub look: Look,
    /// Pieces whose size or place the tree itself depends on, as they were last.
    watched: Map<Watched>,
    /// The piece a tap is being given to.
    pub(super) tapped: Option<u64>,
}

/// x y w h in the window, and whether its place matters or only its size.
#[derive(Default)]
struct Watched {
    at: [f32; 4],
    place: bool,
    used: u64,
}

pub struct PictureState {
    pub id: i32,
    /// None while it loads, or when it can't be had.
    pub size: Option<(f32, f32)>,
    used: u64,
    cost: f32,
}

/// What the host is asked to do besides drawing.
#[derive(Clone, PartialEq, Debug)]
pub enum Order {
    /// A tick under the finger: Android's number for it.
    Buzz(i32),
    /// Gives a field the cursor and opens the keyboard.
    Focus(i32),
    HideKeyboard,
    /// Forgets a picture.
    Drop(i32),
    /// Makes a picture of a layer, by its number, for the screen to share.
    Picture(i32),
}

/// Android's `HapticFeedbackConstants`.
pub mod buzz {
    pub const LONG_PRESS: i32 = 0;
    pub const CONFIRM: i32 = 16;
    pub const GESTURE: i32 = 13;
    pub const TOGGLE_ON: i32 = 21;
    pub const TOGGLE_OFF: i32 = 22;
}

impl Ui {
    pub fn new(host: Box<dyn Host>) -> Ui {
        Ui {
            env: Env::default(),
            now: 0.0,
            frame: 1,
            nodes: Vec::with_capacity(1024),
            open: NONE,
            seen: Vec::new(),
            first_seen: 0,
            key: None,
            exact: None,
            route: 0,
            moving: Map::default(),
            lasting: Map::default(),
            texts: Texts::default(),
            host,
            pictures: Map::default(),
            next_picture: 0,
            fingers: Fingers::default(),
            painter: Painter::default(),
            busy: false,
            again: false,
            wake: None,
            orders: Vec::new(),
            backs: Vec::new(),
            later: Vec::new(),
            look: crate::app::look::LIGHT,
            watched: Map::default(),
            tapped: None,
        }
    }

    /// Starts the tree afresh, with one box as big as the window.
    pub fn begin(&mut self) {
        self.nodes.clear();
        self.seen.clear();
        self.backs.clear();
        self.later.clear();
        self.first_seen = 0;
        self.key = None;
        self.route = 0;
        self.again = false;
        self.open = NONE;
        self.add(1, st().full(), Kind::Stack);
        self.open = 0;
    }

    /// Lays the whole tree out.
    pub fn settle(&mut self) {
        let Env { w, h, .. } = self.env;
        self.measure(0, Room { min_w: w, max_w: w, min_h: h, max_h: h });
        for n in &mut self.nodes {
            if let Some(moved) = &mut n.s.moved {
                moved.y += std::mem::take(&mut moved.sink) * n.h;
            }
        }
        for (id, watched) in &mut self.watched {
            let Some(ix) = self.nodes.iter().position(|n| n.id == *id).filter(|_| watched.used == self.frame) else { continue };
            let mut at = [0.0, 0.0, self.nodes[ix].w, self.nodes[ix].h];
            if watched.place {
                (at[0], at[1]) = corner(&self.nodes, ix as u32);
            }
            if at.iter().zip(&watched.at).any(|(a, b)| (a - b).abs() > 0.5) {
                watched.at = at;
                self.again = true;
            }
        }
    }

    /// Asks for a picture of the piece called [id], which has to be a layer of its own.
    pub fn picture_of(&mut self, id: u64) {
        if let Some(layer) = self.painter.layer_of(id) {
            self.orders.push(Order::Picture(layer));
        }
    }

    /// The name of a piece of the open screen, for [Self::named].
    pub fn own(&self, name: u64) -> u64 {
        hash::add(self.route, name)
    }

    /// How big the piece called [id] is. The tree is made once more when it turns out to be another size.
    pub fn size_of_piece(&mut self, id: u64) -> (f32, f32) {
        let frame = self.frame;
        let watched = self.watched.entry(id).or_default();
        watched.used = frame;
        (watched.at[2], watched.at[3])
    }

    /// Where the piece called [id] is in the window: x y w h.
    pub fn place_of(&mut self, id: u64) -> [f32; 4] {
        let frame = self.frame;
        let watched = self.watched.entry(id).or_default();
        (watched.used, watched.place) = (frame, true);
        watched.at
    }

    fn add(&mut self, id: u64, s: Style, kind: Kind) -> u32 {
        let ix = self.nodes.len() as u32;
        let parent = self.open;
        self.nodes.push(Node { id, parent, first: NONE, last: NONE, next: NONE, s, kind, x: 0.0, y: 0.0, w: 0.0, h: 0.0, base: f32::NAN });
        if parent != NONE {
            let last = std::mem::replace(&mut self.nodes[parent as usize].last, ix);
            if last == NONE {
                self.nodes[parent as usize].first = ix;
            } else {
                self.nodes[last as usize].next = ix;
            }
        }
        ix
    }

    pub fn inside(&self) -> u64 {
        self.nodes[self.open as usize].id
    }

    /// The name of the piece about to be made at this place in the code.
    fn name(&mut self, at: &Location) -> u64 {
        if let Some(id) = self.exact.take() {
            return id;
        }
        let inside = self.inside();
        if let Some(key) = self.key.take() {
            return hash::add(hash::add(inside, 7), key);
        }
        let place = hash::add(hash::text(0, at.file()), u64::from(at.line()) << 32 | u64::from(at.column()));
        let count = match self.seen[self.first_seen..].iter_mut().find(|(p, _)| *p == place) {
            Some((_, count)) => {
                *count += 1;
                *count
            }
            None => {
                self.seen.push((place, 0));
                0
            }
        };
        hash::add(hash::add(inside, place), u64::from(count))
    }

    /// Names the next piece by [key], so it stays the same one wherever it moves among its siblings.
    pub fn key(&mut self, key: u64) -> &mut Self {
        self.key = Some(key);
        self
    }

    /// Names the next piece exactly [id].
    pub fn named(&mut self, id: u64) {
        self.exact = Some(id);
    }

    pub(super) fn fill(&mut self, ix: u32, inside: impl FnOnce(&mut Ui)) {
        let open = std::mem::replace(&mut self.open, ix);
        let first_seen = std::mem::replace(&mut self.first_seen, self.seen.len());
        inside(self);
        self.seen.truncate(self.first_seen);
        self.first_seen = first_seen;
        self.open = open;
    }

    pub(super) fn put(&mut self, at: &Location, mut s: Style, kind: Kind) -> u32 {
        let id = self.name(at);
        if s.touch.as_ref().is_some_and(|t| t.squash) {
            let down = self.fingers.pressed(id);
            let scale = self.to(hash::add(id, 3), if down { 0.95 } else { 1.0 }, Spec::FAST);
            if scale != 1.0 {
                let moved = s.moved.unwrap_or_default();
                s.moved = Some(Moved { scale: moved.scale * scale, scale_y: moved.scale_y * scale, ..moved });
            }
        }
        self.add(id, s, kind)
    }

    /// Things on top of each other.
    #[track_caller]
    pub fn stack(&mut self, s: Style, inside: impl FnOnce(&mut Ui)) -> u64 {
        let ix = self.put(Location::caller(), s, Kind::Stack);
        self.fill(ix, inside);
        self.nodes[ix as usize].id
    }

    #[track_caller]
    pub fn row(&mut self, s: Style, inside: impl FnOnce(&mut Ui)) -> u64 {
        let ix = self.put(Location::caller(), s, Kind::Row);
        self.fill(ix, inside);
        self.nodes[ix as usize].id
    }

    #[track_caller]
    pub fn col(&mut self, s: Style, inside: impl FnOnce(&mut Ui)) -> u64 {
        let ix = self.put(Location::caller(), s, Kind::Column);
        self.fill(ix, inside);
        self.nodes[ix as usize].id
    }

    /// A plain piece with nothing in it: a dot, a line, some room.
    #[track_caller]
    pub fn bit(&mut self, s: Style) {
        self.put(Location::caller(), s, Kind::Stack);
    }

    /// A line across, one pixel high unless [dp] says more.
    #[track_caller]
    pub fn rule(&mut self, dp: f32, color: Color, s: Style) {
        let s = if dp == 0.0 { s.px_h(1.0) } else { s.h(dp) };
        self.put(Location::caller(), Style { w: Len::Share(1.0), ..s }.bg(color), Kind::Stack);
    }

    #[track_caller]
    pub fn text(&mut self, words: impl Into<Words>, look: Type, s: Style) -> u64 {
        let ix = self.put(Location::caller(), s, Kind::Text { words: words.into(), look, laid: Laid::default() });
        self.nodes[ix as usize].id
    }

    /// An icon [dp] big.
    #[track_caller]
    pub fn icon(&mut self, icon: Icon, dp: f32, color: Color, s: Style) {
        self.put(Location::caller(), s.size(dp), Kind::Icon(icon, color));
    }

    #[track_caller]
    pub fn draw(&mut self, s: Style, marks: Vec<Mark>) {
        self.put(Location::caller(), s, Kind::Draw(marks));
    }

    #[track_caller]
    pub fn field(&mut self, field: Field, s: Style) {
        let id = self.field_id(field.name);
        self.put(Location::caller(), s, Kind::Field { field: Box::new(field), id });
    }

    /// The host's number for the field called [name] on the screen being made.
    fn field_id(&self, name: u64) -> i32 {
        let name = self.own(name);
        (name ^ name >> 32) as i32
    }

    /// Gives the field called [name] on screen [route] the cursor, and opens the keyboard.
    pub fn focus(&mut self, route: u64, name: u64) {
        let name = hash::add(route, name);
        self.orders.push(Order::Focus((name ^ name >> 32) as i32));
    }

    /// The picture at [from], about [px] wide in memory, or None while there is none to show.
    pub fn picture(&mut self, from: &str, px: f32) -> Option<(i32, (f32, f32))> {
        let key = hash::add(hash::text(hash::start(), from), px as u64);
        if let Some(known) = self.pictures.get_mut(&key) {
            known.used = self.frame;
            return known.size.map(|size| (known.id, size));
        }
        self.next_picture += 1;
        let id = self.next_picture;
        let size = self.host.load(id, from, px as i32);
        self.pictures.insert(key, PictureState { id, size, used: self.frame, cost: size.map_or(0.0, |(w, h)| w * h * 4.0) });
        size.map(|size| (id, size))
    }

    /// The host has loaded picture [id].
    pub fn picture_ready(&mut self, id: i32, w: f32, h: f32) {
        if let Some(known) = self.pictures.values_mut().find(|p| p.id == id) {
            known.size = Some((w, h));
            known.cost = w * h * 4.0;
        }
    }

    /// Puts a picture from [Self::picture] on the screen.
    #[track_caller]
    pub fn show(&mut self, (id, size): (i32, (f32, f32)), fit: Fit, s: Style) {
        self.put(Location::caller(), s, Kind::Picture { id, size, fit });
    }

    /// Something longer than the room it has; the finger moves it.
    #[track_caller]
    pub fn scroll(&mut self, axis: Axis, s: Style, inside: impl FnOnce(&mut Ui)) -> u64 {
        let ix = self.put(Location::caller(), s.clip(), Kind::Scroll { axis });
        self.move_scrolled(self.nodes[ix as usize].id);
        self.fill(ix, |ui| {
            let s = if axis == Axis::X { st() } else { st().wide() };
            let content = ui.put(Location::caller(), s.kept(), if axis == Axis::X { Kind::Row } else { Kind::Column });
            ui.fill(content, inside);
        });
        self.nodes[ix as usize].id
    }

    // What is remembered between frames.

    /// [key]'s number, moving to [target] whenever that changes. The first time it is there at once.
    pub fn to(&mut self, key: u64, target: f32, spec: Spec) -> f32 {
        let moving = self.moving.entry(key).or_insert_with(|| Moving { motion: Motion::at(target), used: 0 });
        moving.used = self.frame;
        if moving.motion.target != target {
            if self.env.pace == 0.0 {
                moving.motion.snap(target);
            } else {
                moving.motion.go(target, spec, self.now);
            }
        }
        self.busy |= moving.motion.tick(self.now);
        moving.motion.value(self.now)
    }

    /// 0 when [key] is first shown, then to 1.
    pub fn entrance(&mut self, key: u64, spec: Spec) -> f32 {
        let key = hash::add(key, 11);
        let (now, pace) = (self.now, self.env.pace);
        let moving = self.moving.entry(key).or_insert_with(|| {
            let mut motion = Motion::at(if pace == 0.0 { 1.0 } else { 0.0 });
            motion.go(1.0, spec, now);
            Moving { motion, used: 0 }
        });
        moving.used = self.frame;
        self.busy |= moving.motion.tick(now);
        moving.motion.value(now)
    }

    /// The number a finger moves: it stays where it was put until it is sent somewhere.
    pub fn motion(&mut self, key: u64) -> &mut Motion {
        self.motion_from(key, Motion::at(0.0))
    }

    /// [Self::motion] in pixels, which has arrived once it is a quarter of one away.
    pub fn slide(&mut self, key: u64) -> &mut Motion {
        self.motion_from(key, Motion::pixels(0.0))
    }

    fn motion_from(&mut self, key: u64, start: Motion) -> &mut Motion {
        let moving = self.moving.entry(key).or_insert(Moving { motion: start, used: 0 });
        moving.used = self.frame;
        self.busy |= moving.motion.tick(self.now);
        &mut moving.motion
    }

    pub fn moved_by(&mut self, key: u64) -> f32 {
        let now = self.now;
        self.motion(key).value(now)
    }

    /// 0 until [when] is first true on this screen, then to 1, once: not again when the screen is come back to.
    pub fn once(&mut self, key: u64, when: bool, spec: Spec) -> f32 {
        let (now, pace) = (self.now, self.env.pace);
        let motion = self.lasting::<Option<Motion>>(key).get_or_insert(Motion::at(0.0));
        if when && motion.target != 1.0 {
            if pace == 0.0 {
                motion.snap(1.0);
            } else {
                motion.go(1.0, spec, now);
            }
        }
        let moving = motion.tick(now);
        let at = motion.value(now);
        self.busy |= moving;
        at
    }

    /// How big [words] are on one line.
    pub fn size_of(&mut self, words: &str, look: Type) -> Laid {
        let (env, frame) = (self.env, self.frame);
        let host = &mut self.host;
        self.texts.lay(&words.into(), look, f32::INFINITY, &env, frame, &mut |ask| host.lay(ask))
    }

    /// Where the pager called [name] on this screen is.
    pub fn page_at(&self, name: u64) -> f32 {
        self.known::<super::lists::Paged>(hash::add(self.route, name)).map_or(0.0, |p| p.at(self.now))
    }

    /// A colour on its way to [target].
    pub fn color_to(&mut self, key: u64, from: Color, to: Color, on: bool, spec: Spec) -> Color {
        let share = self.to(key, if on { 1.0 } else { 0.0 }, spec);
        mix(from, to, share)
    }

    /// What the open screen remembers under [key] for as long as it is there.
    pub fn lasting<T: Default + 'static>(&mut self, key: u64) -> &mut T {
        let route = self.route;
        let (_, kept) = self.lasting.entry(key).or_insert_with(|| (route, Box::new(T::default())));
        if !kept.is::<T>() {
            *kept = Box::new(T::default());
        }
        kept.downcast_mut().expect("just made")
    }

    pub fn known<T: 'static>(&self, key: u64) -> Option<&T> {
        self.lasting.get(&key)?.1.downcast_ref()
    }

    /// The pager called [id] on screen [route], also before it was ever shown.
    pub fn paged_or_new(&mut self, id: u64, route: u64) -> &mut super::lists::Paged {
        let before = std::mem::replace(&mut self.route, route);
        self.lasting::<super::lists::Paged>(id);
        self.route = before;
        self.lasting::<super::lists::Paged>(id)
    }

    pub fn field_named(&self, id: i32) -> Option<&Field> {
        self.nodes.iter().find_map(|n| match &n.kind {
            Kind::Field { field, id: this } if *this == id => Some(&**field),
            _ => None,
        })
    }

    /// The pager called [id].
    pub fn paged(&mut self, id: u64) -> Option<(u64, &mut super::lists::Paged)> {
        Some((id, self.lasting.get_mut(&id)?.1.downcast_mut()?))
    }

    /// The screen [route] is gone, and what it remembered with it.
    pub fn forget(&mut self, route: u64) {
        self.lasting.retain(|_, (of, _)| *of != route);
    }

    /// Drops what the last frame had no use for.
    pub fn tidy(&mut self) {
        let frame = self.frame;
        self.moving.retain(|_, m| m.used + 1 >= frame);
        self.watched.retain(|_, w| w.used + 1 >= frame);
        self.texts.tidy(frame);
        // Pictures not on screen stay while they are few: 24 MB, the longest unseen going first.
        const MOST: f32 = 24.0 * 1024.0 * 1024.0;
        let mut total: f32 = self.pictures.values().map(|p| p.cost).sum();
        while total > MOST {
            let oldest = self.pictures.iter().filter(|(_, p)| p.used < frame && p.cost > 0.0).min_by_key(|(_, p)| p.used);
            let Some((&key, _)) = oldest else { break };
            if let Some(gone) = self.pictures.remove(&key) {
                total -= gone.cost;
                self.orders.push(Order::Drop(gone.id));
            }
        }
        self.frame += 1;
    }

    /// Another frame at [time], if none comes sooner.
    pub fn wake_at(&mut self, time: Time) {
        self.wake = Some(self.wake.map_or(time, |w| w.min(time)));
    }

    pub fn px(&self, dp: f32) -> f32 {
        self.env.px(dp)
    }
}

/// A piece's corner in the window, as it is drawn.
pub(super) fn corner(nodes: &[Node], ix: u32) -> (f32, f32) {
    let (mut x, mut y, mut at) = (0.0, 0.0, ix);
    while at != NONE {
        let n = &nodes[at as usize];
        let m = n.s.moved.unwrap_or_default();
        (x, y) = (x + n.x + m.x, y + n.y + m.y);
        at = n.parent;
    }
    (x, y)
}
