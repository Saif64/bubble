//! Touches: which piece is under the finger, and whether it is tapped, held, dragged or scrolled.

use super::anim::Time;
use super::build::{Axis, Kind, NONE, Order, Ui, buzz, corner};
use super::style::Touch;
use super::{Act, App};
use std::rc::Rc;

/// A finger pulling something. Places are in pixels of the piece.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Pull {
    pub phase: Phase,
    /// Since the last time.
    pub dx: f32,
    pub dy: f32,
    /// The finger.
    pub x: f32,
    pub y: f32,
    /// The piece.
    pub w: f32,
    pub h: f32,
    /// Pixels a second, as it is let go.
    pub vx: f32,
    pub vy: f32,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Phase {
    Start,
    Move,
    End,
    /// Android took the finger away: nothing was meant.
    Cancel,
}

pub type OnPull = Rc<dyn Fn(&mut App, &mut Ui, Pull)>;
pub type Accepts = Rc<dyn Fn(&App, &mut Ui, f32) -> bool>;

/// What may be pulled, and how.
#[derive(Clone)]
pub struct Drag {
    /// None goes any way.
    pub axis: Option<Axis>,
    /// Whether a pull this way means anything here; otherwise what's around it gets the finger.
    pub accepts: Option<Accepts>,
    /// Only once the finger has rested on it.
    pub held: bool,
    pub on: OnPull,
}

impl Drag {
    pub fn new(axis: Option<Axis>, on: impl Fn(&mut App, &mut Ui, Pull) + 'static) -> Drag {
        Drag { axis, accepts: None, held: false, on: Rc::new(on) }
    }

    pub fn held(mut self) -> Drag {
        self.held = true;
        self
    }

    pub fn when(mut self, accepts: impl Fn(&App, &mut Ui, f32) -> bool + 'static) -> Drag {
        self.accepts = Some(Rc::new(accepts));
        self
    }
}

/// A piece under the finger.
#[derive(Clone)]
struct Under {
    id: u64,
    /// Its top left corner in the window, and how much bigger it is drawn than it is.
    x: f32,
    y: f32,
    scale: f32,
    w: f32,
    h: f32,
    touch: Option<Box<Touch>>,
    scrolls: Option<(Axis, bool)>,
    field: Option<i32>,
    disabled: bool,
}

enum Hold {
    /// Not clear yet what the finger means.
    Waiting,
    Dragging {
        at: usize,
        drag: Drag,
    },
    Scrolling {
        id: u64,
        axis: Axis,
        up: bool,
        from: f32,
    },
    /// Nothing more comes of it.
    Spent,
}

struct Press {
    under: Vec<Under>,
    start: (f32, f32),
    last: (f32, f32),
    since: Time,
    /// Which of [under] a tap goes to.
    target: Option<usize>,
    /// The mark under the finger waits a little inside something that scrolls.
    shows_at: Time,
    hold: Hold,
}

impl Press {
    /// What a finger that rests begins to pull, if anything under it waits for that.
    fn held(&self) -> Option<(usize, Drag)> {
        self.under.iter().enumerate().find_map(|(at, u)| {
            let drag = u.touch.iter().flat_map(|t| &t.drags).find(|d| d.held)?;
            Some((at, drag.clone()))
        })
    }
}

/// The mark a finger leaves on what it touches.
pub struct Ripple {
    pub id: u64,
    pub x: f32,
    pub y: f32,
    pub since: Time,
    pub up: Option<Time>,
}

#[derive(Default)]
pub struct Fingers {
    press: Option<Press>,
    pub ripples: Vec<Ripple>,
    now: Time,
}

const LONG: Time = 0.4;
const SHOWS_AFTER: Time = 0.1;
/// How long a ripple takes to fade.
pub const FADES: Time = 0.2;

impl Fingers {
    pub fn pressed(&self, id: u64) -> bool {
        self.press
            .as_ref()
            .is_some_and(|p| matches!(p.hold, Hold::Waiting) && self.now >= p.shows_at && p.target.is_some_and(|t| p.under[t].id == id))
    }

    pub fn holds_a_list(&self) -> bool {
        self.press.as_ref().is_some_and(|p| matches!(p.hold, Hold::Scrolling { .. }))
    }
}

/// Where a finger is in the window, and how wide the smallest thing is that it finds.
#[derive(Clone, Copy)]
struct Finger {
    at: (f32, f32),
    near: f32,
}

impl Ui {
    /// Everything that does something under a point, the innermost first.
    fn under(&self, ix: u32, x: f32, y: f32, scale: f32, finger: Finger, out: &mut Vec<Under>) -> bool {
        let Finger { at, near } = finger;
        let n = &self.nodes[ix as usize];
        if n.s.hero.is_some_and(|h| self.painter.flying(h)) {
            return false;
        }
        let (mut x, mut y, mut scale) = (x - n.x, y - n.y, scale);
        if let Some(m) = n.s.moved {
            if m.alpha <= 0.0 || m.scale <= 0.0 {
                return false;
            }
            let (px, py) = (m.pivot.0 * n.w, m.pivot.1 * n.h);
            x = (x - m.x - px) / m.scale + px;
            y = (y - m.y - py) / m.scale_y + py;
            scale *= m.scale;
        }
        let inside = x >= 0.0 && y >= 0.0 && x < n.w && y < n.h;
        if n.s.clip && !inside {
            return false;
        }
        let mut pieces = Vec::new();
        let mut piece = n.first;
        while piece != NONE {
            pieces.push(piece);
            piece = self.nodes[piece as usize].next;
        }
        let mut hit = pieces.iter().rev().any(|&p| self.under(p, x, y, scale, finger, out));
        let touch = n.s.touch.as_ref();
        let taps = touch.is_some_and(|t| t.click.is_some() || t.long_click.is_some() || t.click_at.is_some());
        // Small buttons can be tapped a little beside them.
        let (sx, sy) = ((near - n.w).max(0.0) / 2.0, (near - n.h).max(0.0) / 2.0);
        let close = taps && near > 0.0 && x >= -sx && y >= -sy && x < n.w + sx && y < n.h + sy;
        if !inside && !close {
            return hit;
        }
        let scrolls = match &n.kind {
            Kind::Scroll { axis } => Some((*axis, false)),
            Kind::Placed => Some(self.scrolls_of(n.id)),
            _ => None,
        };
        let field = if let Kind::Field { id, .. } = &n.kind { Some(*id) } else { None };
        let does = touch.is_some_and(|t| taps || t.solid || !t.drags.is_empty());
        if does || scrolls.is_some() || field.is_some() {
            out.push(Under {
                id: n.id,
                x: at.0 - x * scale,
                y: at.1 - y * scale,
                scale,
                w: n.w,
                h: n.h,
                touch: n.s.touch.clone(),
                scrolls,
                field,
                disabled: n.s.means.as_ref().is_some_and(|m| m.disabled),
            });
            hit = true;
        }
        hit
    }

    fn scrolls_of(&self, id: u64) -> (Axis, bool) {
        if self.known::<super::lists::Paged>(id).is_some() {
            (Axis::X, false)
        } else {
            (Axis::Y, self.known::<super::lists::Listed>(id).is_some_and(|l| l.up))
        }
    }

    fn find(&self, x: f32, y: f32) -> Vec<Under> {
        let taps = |under: &Vec<Under>| {
            under.iter().any(|u| u.field.is_some() || u.touch.as_ref().is_some_and(|t| t.click.is_some() || t.long_click.is_some()))
        };
        let mut exact = Vec::new();
        self.under(0, x, y, 1.0, Finger { at: (x, y), near: 0.0 }, &mut exact);
        if taps(&exact) {
            return exact;
        }
        let mut near = Vec::new();
        self.under(0, x, y, 1.0, Finger { at: (x, y), near: 48.0 * self.env.density }, &mut near);
        // Not through something that covers it.
        let covered =
            exact.first().is_some_and(|u| u.touch.as_ref().is_some_and(|t| t.solid) && near.first().is_some_and(|n| n.id != u.id))
                && !near.iter().any(|n| n.id == exact[0].id);
        if taps(&near) && !covered { near } else { exact }
    }

    /// A finger comes down. Answers with the text field under it, which then gets the finger itself.
    pub fn touch_down(&mut self, x: f32, y: f32) -> Option<i32> {
        let under = self.find(x, y);
        let now = self.now;
        self.fingers.now = now;
        if let Some(field) = under.first().and_then(|u| u.field) {
            self.fingers.press = None;
            return Some(field);
        }
        let mut caught = false;
        for u in under.iter().filter(|u| u.scrolls.is_some()) {
            caught |= self.catch(u.id);
        }
        let taps = |u: &Under| {
            !u.disabled && u.touch.as_ref().is_some_and(|t| t.click.is_some() || t.long_click.is_some() || t.click_at.is_some())
        };
        let target = if caught { None } else { under.iter().position(taps) };
        let scrolls = target.is_some_and(|t| under[t..].iter().any(|u| u.scrolls.is_some()));
        let shows_at = if scrolls { now + SHOWS_AFTER } else { now };
        if target.is_some() {
            self.wake_at(shows_at);
            self.wake_at(now + LONG);
        }
        self.fingers.press = Some(Press { under, start: (x, y), last: (x, y), since: now, target, shows_at, hold: Hold::Waiting });
        self.busy = true;
        None
    }

    /// The marks and the long press, which come with time alone.
    pub fn touch_tick(&mut self, app: &mut App) {
        let now = self.now;
        self.fingers.now = now;
        self.fingers.ripples.retain(|r| r.up.is_none_or(|up| now - up < FADES));
        self.busy |= !self.fingers.ripples.is_empty() && self.fingers.ripples.iter().any(|r| r.up.is_some() || now - r.since < 0.3);
        let Some(press) = &mut self.fingers.press else { return };
        if !matches!(press.hold, Hold::Waiting) {
            return;
        }
        let Some(target) = press.target else { return };
        let u = &press.under[target];
        let touch = u.touch.as_deref().cloned().unwrap_or_default();
        if now >= press.shows_at && !touch.plain && !self.fingers.ripples.iter().any(|r| r.id == u.id && r.up.is_none()) {
            let (x, y) = ((press.start.0 - u.x) / u.scale, (press.start.1 - u.y) / u.scale);
            self.fingers.ripples.push(Ripple { id: u.id, x, y, since: now, up: None });
            self.busy = true;
        }
        if now < press.shows_at {
            let at = press.shows_at;
            self.wake_at(at);
        }
        let due = self.fingers.press.as_ref().map_or(0.0, |p| p.since) + LONG;
        if now < due {
            self.wake_at(due);
        } else if let Some((at, drag)) = self.fingers.press.as_ref().and_then(Press::held) {
            let Some(press) = &mut self.fingers.press else { return };
            let (u, start, on) = (press.under[at].clone(), press.last, drag.on.clone());
            press.hold = Hold::Dragging { at, drag };
            self.lift_marks(now);
            self.orders.push(Order::Buzz(buzz::LONG_PRESS));
            on(app, self, pull(Phase::Start, &u, (0.0, 0.0), start, (0.0, 0.0)));
        } else if let Some(act) = touch.long_click {
            self.spend();
            self.orders.push(Order::Buzz(buzz::LONG_PRESS));
            (act.0)(app, self);
            self.busy = true;
        }
    }

    /// The finger's tap is used up: its mark fades.
    fn spend(&mut self) {
        let now = self.now;
        if let Some(press) = &mut self.fingers.press {
            press.hold = Hold::Spent;
        }
        self.lift_marks(now);
    }

    fn lift_marks(&mut self, now: Time) {
        for r in self.fingers.ripples.iter_mut().filter(|r| r.up.is_none()) {
            r.up = Some(now);
        }
        self.busy = true;
    }

    pub fn touch_move(&mut self, app: &mut App, x: f32, y: f32) {
        let Some(mut press) = self.fingers.press.take() else { return };
        let (dx, dy) = (x - press.last.0, y - press.last.1);
        press.last = (x, y);
        if matches!(press.hold, Hold::Waiting) {
            self.begin_pull(app, &mut press, x, y);
            self.fingers.press = Some(press);
            return;
        }
        match &press.hold {
            Hold::Dragging { at, drag } => {
                let (u, on) = (press.under[*at].clone(), drag.on.clone());
                self.fingers.press = Some(press);
                on(app, self, pull(Phase::Move, &u, (dx, dy), (x, y), (0.0, 0.0)));
                self.busy = true;
            }
            Hold::Scrolling { id, axis, up, .. } => {
                let (id, up, by) = (*id, *up, if *axis == Axis::X { -dx } else { -dy });
                self.fingers.press = Some(press);
                self.scroll_by(id, by, up);
            }
            _ => self.fingers.press = Some(press),
        }
    }

    /// Once the finger has gone far enough, it is clear what it pulls.
    fn begin_pull(&mut self, app: &mut App, press: &mut Press, x: f32, y: f32) {
        let slop = 8.0 * self.env.density;
        let (dx, dy) = (x - press.start.0, y - press.start.1);
        if dx.abs() <= slop && dy.abs() <= slop {
            return;
        }
        let far = |axis: Axis| if axis == Axis::X { dx } else { dy };
        let past = |v: f32| v - v.signum() * slop.min(v.abs());
        let mut last_scroller = None;
        for at in 0..press.under.len() {
            let u = press.under[at].clone();
            for drag in u.touch.iter().flat_map(|t| &t.drags).filter(|d| !d.held) {
                let by = drag.axis.map_or(dx.hypot(dy), far);
                if by.abs() <= slop || drag.accepts.as_ref().is_some_and(|ok| !ok(app, self, by.signum())) {
                    continue;
                }
                let on = drag.on.clone();
                press.hold = Hold::Dragging { at, drag: drag.clone() };
                self.lift_marks(self.now);
                on(app, self, pull(Phase::Start, &u, (0.0, 0.0), press.start, (0.0, 0.0)));
                let moved = match drag.axis {
                    Some(Axis::X) => (past(dx), 0.0),
                    Some(Axis::Y) => (0.0, past(dy)),
                    None => (dx, dy),
                };
                on(app, self, pull(Phase::Move, &u, moved, (x, y), (0.0, 0.0)));
                return;
            }
            if let Some((axis, up)) = u.scrolls
                && far(axis).abs() > slop
            {
                last_scroller = Some((u.id, axis, up));
                let by = if up { far(axis) } else { -far(axis) };
                if self.can_scroll(u.id, axis, by) {
                    break;
                }
            }
        }
        if let Some((id, axis, up)) = last_scroller {
            press.hold = Hold::Scrolling { id, axis, up, from: self.page_under(id) };
            self.lift_marks(self.now);
            self.scroll_by(id, -past(far(axis)), up);
        } else if dx.hypot(dy) > slop * 2.0 {
            // Too far for a tap, and nothing there to pull.
            press.hold = Hold::Spent;
            self.lift_marks(self.now);
        }
    }

    /// The finger leaves, at so many pixels a second.
    pub fn touch_up(&mut self, app: &mut App, x: f32, y: f32, vx: f32, vy: f32) {
        // A phone that is busy can skip everything between the finger's first place and its last.
        self.touch_move(app, x, y);
        let Some(press) = self.fingers.press.take() else { return };
        let now = self.now;
        match press.hold {
            Hold::Waiting => {
                if let Some(target) = press.target {
                    let u = &press.under[target];
                    let touch = u.touch.as_deref().cloned().unwrap_or_default();
                    // A quick tap still leaves its mark.
                    if !touch.plain && !self.fingers.ripples.iter().any(|r| r.id == u.id && r.up.is_none()) {
                        let (x, y) = ((x - u.x) / u.scale, (y - u.y) / u.scale);
                        self.fingers.ripples.push(Ripple { id: u.id, x, y, since: now, up: None });
                    }
                    self.lift_marks(now);
                    self.tapped = Some(u.id);
                    let taken = touch.click_at.is_some_and(|on| on(app, self, (x - u.x) / u.scale, (y - u.y) / u.scale));
                    if let Some(act) = touch.click.filter(|_| !taken) {
                        (act.0)(app, self);
                    }
                }
            }
            Hold::Dragging { at, drag } => (drag.on)(app, self, pull(Phase::End, &press.under[at], (0.0, 0.0), (x, y), (vx, vy))),
            Hold::Scrolling { id, axis, up, from } => self.throw(id, from, if axis == Axis::X { vx } else { vy }, up),
            Hold::Spent => {}
        }
        self.busy = true;
    }

    /// Android takes the finger back, for a system gesture say.
    pub fn touch_cancel(&mut self, app: &mut App) {
        let Some(press) = self.fingers.press.take() else { return };
        self.lift_marks(self.now);
        match press.hold {
            Hold::Dragging { at, drag } => (drag.on)(app, self, pull(Phase::Cancel, &press.under[at], (0.0, 0.0), press.last, (0.0, 0.0))),
            Hold::Scrolling { id, up, from, .. } => self.throw(id, from, 0.0, up),
            _ => {}
        }
    }

    /// The byte of the text called [name] under a point of the piece being tapped.
    pub fn letter_in(&mut self, name: u64, x: f32, y: f32) -> Option<usize> {
        let tapped = self.tapped?;
        let place = |id: u64| self.nodes.iter().position(|n| n.id == id).map(|ix| corner(&self.nodes, ix as u32));
        let (from, to) = (place(tapped)?, place(name)?);
        let Kind::Text { words, laid, .. } = &self.nodes.iter().find(|n| n.id == name)?.kind else { return None };
        self.host.letter_at(laid.id, &words.text, x + from.0 - to.0, y + from.1 - to.1)
    }

    /// Does what a tap on [id] does, for a screen reader or a keyboard. False when there is nothing like that.
    pub fn tap(&mut self, app: &mut App, id: u64, long: bool) -> bool {
        let act: Option<Act> = self.nodes.iter().find(|n| n.id == id).and_then(|n| {
            let touch = n.s.touch.as_ref()?;
            if long { touch.long_click.clone() } else { touch.click.clone() }
        });
        let Some(act) = act else { return false };
        (act.0)(app, self);
        self.busy = true;
        true
    }
}

fn pull(phase: Phase, u: &Under, (dx, dy): (f32, f32), (x, y): (f32, f32), (vx, vy): (f32, f32)) -> Pull {
    Pull { phase, dx, dy, x: (x - u.x) / u.scale, y: (y - u.y) / u.scale, w: u.w, h: u.h, vx, vy }
}
