//! Things that scroll: a page longer than the screen, a list that only makes the rows you can see, and pages swiped
//! sideways.

use super::anim::{Fling, Motion, Spec, Time};
use super::build::{Axis, Kind, NONE, Ui};
use super::hash::{Keys, Map};
use super::layout::Room;
use super::style::Style;
use std::panic::Location;

/// A throw on its way, and how much of it has been used.
#[derive(Clone, Copy)]
struct Thrown {
    fling: Fling,
    done: f32,
}

/// The stretch at an end that is pulled past: how far the finger went on, as a share of the height.
#[derive(Clone, Copy)]
pub struct Stretch {
    pub pull: Motion,
    /// Pulled at the end rather than the start.
    pub end: bool,
}

impl Default for Stretch {
    fn default() -> Self {
        Stretch { pull: Motion::at(0.0), end: false }
    }
}

impl Stretch {
    fn pull(&mut self, by: f32, now: Time) {
        let at = self.pull.value(now);
        if at == 0.0 {
            self.end = by > 0.0;
        }
        self.pull.snap((at + by.abs()).min(1.0));
    }

    /// The finger comes back: the stretch gives way first. What is left of [by] moves the list.
    fn release(&mut self, by: f32, now: Time) -> f32 {
        let at = self.pull.value(now);
        if at == 0.0 || (by > 0.0) == self.end {
            return by;
        }
        let used = by.abs().min(at);
        self.pull.snap(at - used);
        by.signum() * (by.abs() - used)
    }

    fn let_go(&mut self, speed: f32, now: Time) {
        self.pull.throw(0.0, speed, Spec::STRETCH, now);
    }

    /// How much taller it is drawn: Android's own curve, 3% at most.
    pub fn grows(&self, now: Time) -> f32 {
        let d = self.pull.value(now).max(0.0);
        0.016 * d + 0.016 * (1.0 - (-d / 0.33).exp())
    }
}

/// Where a scrolled page is.
#[derive(Default)]
pub struct Scrolled {
    pub at: f32,
    pub most: f32,
    pub seen: f32,
    thrown: Option<Thrown>,
    glide: Option<Motion>,
    pub stretch: Stretch,
}

impl Scrolled {
    fn shift(&mut self, by: f32, now: Time) -> f32 {
        let seen = self.seen.max(1.0);
        let by = self.stretch.release(by / seen, now) * seen;
        let to = (self.at + by).clamp(0.0, self.most);
        let used = to - self.at;
        self.at = to;
        by - used
    }
}

/// Where a list is: which row is first, and how far it has gone past the top.
pub struct Listed {
    first: usize,
    key: u64,
    /// The first row's start, from where rows begin. Zero or less once scrolled.
    off: f32,
    /// Still to be scrolled, from fingers and throws.
    due: f32,
    thrown: Option<Thrown>,
    glide: Option<(Motion, f32)>,
    goal: Option<(u64, bool)>,
    /// The row it has just gone to, in this frame: what is over the list may not have had its size yet.
    there: Option<(u64, u64)>,
    /// How far its few rows lie from where rows begin.
    lift: f32,
    version: u64,
    w: f32,
    h: f32,
    pub at_start: bool,
    pub at_end: bool,
    pub stretch: Stretch,
    /// Which way it last went.
    pub down: bool,
    /// Its first row is at the bottom.
    pub up: bool,
    keys: Keys,
    rows: Map<Row>,
    ghosts: Vec<Ghost>,
    shown: bool,
    /// Where it was left before it was ever shown, and the frame that first shows it there.
    left: Option<(u64, f32, Option<u64>)>,
}

impl Default for Listed {
    fn default() -> Self {
        Listed {
            first: 0,
            key: 0,
            off: 0.0,
            due: 0.0,
            thrown: None,
            glide: None,
            goal: None,
            there: None,
            lift: 0.0,
            version: 0,
            w: 0.0,
            h: 0.0,
            at_start: true,
            at_end: false,
            stretch: Stretch::default(),
            down: false,
            up: false,
            keys: Keys::default(),
            rows: Map::default(),
            ghosts: Vec::new(),
            shown: false,
            left: None,
        }
    }
}

/// A row as it was last drawn.
struct Row {
    id: u64,
    y: f32,
    h: f32,
    /// On its way from where it was to where it belongs.
    off: Motion,
    fade: Motion,
}

/// A row that is no longer there, fading where it was.
pub struct Ghost {
    pub id: u64,
    pub y: f32,
    pub h: f32,
    pub fade: Motion,
}

impl Listed {
    /// How far it has scrolled, in pixels, as long as its first row is in view.
    pub fn scrolled(&self) -> f32 {
        if self.first > 0 { f32::INFINITY } else { -self.off }
    }

    /// Goes to the row with this key; smoothly when it is near.
    pub fn go_to(&mut self, key: u64, smoothly: bool) {
        self.goal = Some((key, smoothly));
        self.thrown = None;
        self.glide = None;
    }

    pub fn first_row(&self) -> usize {
        self.first
    }

    pub fn ghosts(&self) -> &[Ghost] {
        &self.ghosts
    }

    fn stop(&mut self) {
        self.thrown = None;
        self.glide = None;
    }
}

impl Ui {
    /// The list called [id] on screen [route], also before it was ever shown.
    pub fn listed_or_new(&mut self, id: u64, route: u64) -> &mut Listed {
        self.lasting_on(id, route)
    }

    /// The pager called [id] on screen [route], also before it was ever shown.
    pub fn paged_or_new(&mut self, id: u64, route: u64) -> &mut Paged {
        self.lasting_on(id, route)
    }
}

/// Where something that scrolls was left.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Left {
    /// The first row in view, by its key, and how far it had gone.
    List {
        key: u64,
        off: f32,
    },
    Page(f32),
    Tab(usize),
}

impl Ui {
    /// Whatever isn't at its start, with the screen it is on.
    pub fn left(&self) -> Vec<(u64, u64, Left)> {
        let left = |any: &dyn std::any::Any| {
            if let Some(l) = any.downcast_ref::<Listed>() {
                (l.first > 0 || l.off < 0.0).then_some(Left::List { key: l.key, off: l.off })
            } else if let Some(s) = any.downcast_ref::<Scrolled>() {
                (s.at > 0.0).then_some(Left::Page(s.at))
            } else {
                any.downcast_ref::<Paged>().filter(|p| p.settled > 0).map(|p| Left::Tab(p.settled))
            }
        };
        self.lasting.iter().filter_map(|(&id, (route, any))| Some((id, *route, left(&**any)?))).collect()
    }

    /// Opens what is called [id] on screen [route] where it was left.
    pub fn leave(&mut self, id: u64, route: u64, at: Left) {
        let any: Box<dyn std::any::Any> = match at {
            Left::List { key, off } => Box::new(Listed { left: Some((key, off, None)), ..Listed::default() }),
            Left::Page(at) => Box::new(Scrolled { at, ..Scrolled::default() }),
            Left::Tab(tab) => {
                let mut paged = Paged::default();
                paged.jump(tab);
                Box::new(paged)
            }
        };
        self.lasting.insert(id, (route, any));
    }
}

/// How a list is set out. Lengths are in pixels.
pub struct Lay {
    pub count: usize,
    /// Room before the first row and after the last, which rows scroll through.
    pub before: f32,
    pub after: f32,
    pub gap: f32,
    /// The first row is at the bottom, as in a chat.
    pub up: bool,
    /// Too few rows to fill it lie at the other end: the top, in a chat.
    pub far: bool,
    /// Rows slide to a new place, and fade in and out.
    pub lively: bool,
    /// Goes up when the rows are others; 0 when nobody counts.
    pub version: u64,
}

impl Default for Lay {
    fn default() -> Self {
        Lay { count: 0, before: 0.0, after: 0.0, gap: 0.0, up: false, far: false, lively: false, version: 0 }
    }
}

struct Made {
    ix: u32,
    at: usize,
    key: u64,
    y: f32,
    h: f32,
}

impl Ui {
    /// A list that only makes the rows in view. [key] names a row for good; [row] makes it.
    #[track_caller]
    pub fn list(&mut self, name: u64, s: Style, lay: Lay, key: impl Fn(usize) -> u64, mut row: impl FnMut(&mut Ui, usize)) -> u64 {
        let id = super::hash::add(self.route, name);
        self.named(id);
        let ix = self.put(Location::caller(), s.clip(), Kind::Placed);
        let (env, now) = (self.env, self.now);
        let busy = self.move_list(id);
        self.busy |= busy;
        let mut state = std::mem::take(self.lasting::<Listed>(id));
        // The first time, its size is not known yet: as big as the window, and made again if that was wrong.
        if state.w == 0.0 {
            (state.w, state.h) = (env.w, env.h);
        }
        let (w, h) = (state.w, state.h);
        let mut made: Vec<Made> = Vec::with_capacity(24);
        let mut order = Vec::new();
        let mut moved = 0.0;
        if lay.count > 0 {
            // Every time that frame is made: what is over the list may not have had its size yet.
            if let Some((key, off, frame)) = state.left.take()
                && frame.is_none_or(|f| f == self.frame)
            {
                // Not the very first row, which would stay first whatever its key is.
                (state.first, state.key, state.off) = (1, key, off);
                state.left = Some((key, off, Some(self.frame)));
            }
            // The same row stays first when others come and go above it, except at the very start.
            let at_top = state.first == 0 && state.off >= 0.0;
            if state.first >= lay.count || key(state.first) != state.key {
                let found = if at_top { None } else { (0..lay.count).find(|&i| key(i) == state.key) };
                state.first = found.unwrap_or(state.first.min(lay.count - 1));
                if at_top {
                    state.first = 0;
                }
            }
            let mut make = |ui: &mut Ui, i: usize| {
                let k = key(i);
                let row_ix = ui.make_row(ix, k, |ui| row(ui, i));
                let (_, h) = ui.measure(row_ix, Room { min_w: w, max_w: w, min_h: 0.0, max_h: f32::INFINITY });
                Made { ix: row_ix, at: i, key: k, y: 0.0, h }
            };
            let there = state.there.take().filter(|(_, frame)| *frame == self.frame).map(|(key, _)| (key, false));
            if let Some((goal, smoothly)) = state.goal.take().or(there)
                && let Some(i) = (0..lay.count).find(|&i| key(i) == goal)
            {
                if smoothly && i.abs_diff(state.first) < 60 {
                    // Measure what lies between, and glide over it.
                    let (from, to) = (i.min(state.first), i.max(state.first));
                    let way: f32 = (from..to).map(|i| make(self, i).h + lay.gap).sum();
                    self.unmake(ix);
                    let by = if i > state.first { way + state.off } else { -way + state.off };
                    let mut glide = Motion::pixels(0.0);
                    glide.go(by, Spec::DEFAULT, now);
                    state.glide = Some((glide, 0.0));
                    self.busy = true;
                } else {
                    // At the top, where a reader looks for it.
                    let off = if lay.up { h - lay.before - lay.after - make(self, i).h } else { 0.0 };
                    self.unmake(ix);
                    (state.first, state.off, state.due) = (i, off.max(0.0), 0.0);
                    state.there = Some((goal, self.frame));
                }
            }
            let due = std::mem::take(&mut state.due);
            let start = state.off - due;
            // From the first row up, then down, in the direction rows go.
            made.push(make(self, state.first));
            let mut top = start;
            while lay.before + top > 0.0 && made[0].at > 0 {
                let one = make(self, made[0].at - 1);
                top -= one.h + lay.gap;
                made.insert(0, one);
            }
            if made[0].at == 0 && top > 0.0 {
                top = 0.0;
            }
            let length = |made: &[Made]| made.iter().map(|m| m.h).sum::<f32>() + lay.gap * (made.len() - 1) as f32;
            let mut end = top + length(&made);
            while lay.before + end < h {
                let next = made[made.len() - 1].at + 1;
                if next >= lay.count {
                    break;
                }
                let one = make(self, next);
                end += one.h + lay.gap;
                made.push(one);
            }
            // Past the last row: pull the rest back down.
            let last = made[made.len() - 1].at + 1 == lay.count;
            let short = h - lay.after - (lay.before + end);
            if last && short > 0.0 {
                top += short;
                while lay.before + top > 0.0 && made[0].at > 0 {
                    let one = make(self, made[0].at - 1);
                    top -= one.h + lay.gap;
                    made.insert(0, one);
                }
                if made[0].at == 0 && top > 0.0 {
                    top = 0.0;
                }
            }
            let mut y = top;
            for one in &mut made {
                one.y = y;
                y += one.h + lay.gap;
            }
            let end = y - lay.gap;
            state.at_start = made[0].at == 0 && top >= -0.5;
            state.at_end = last && lay.before + end <= h - lay.after + 0.5;
            state.lift = if lay.far && state.at_start && state.at_end { (h - lay.after - lay.before - end).max(0.0) } else { 0.0 };
            // How far the rows really went, for the ones that only look moved.
            if let Some(before) = made.iter().find_map(|m| state.rows.get(&m.key).map(|r| m.y - r.y)) {
                moved = if made.iter().any(|m| m.key == state.key) { top_of(&made, state.key) - state.off } else { before };
            }
            let unused = due + moved;
            if due != 0.0 {
                if moved.abs() > 0.5 {
                    state.down = due > 0.0;
                }
                if unused.abs() > 0.5 && (state.at_start || state.at_end) {
                    self.hit_end(&mut state, unused);
                }
            }
            let first = made.iter().find(|m| lay.before + m.y + m.h > 0.0 || m.at + 1 == lay.count).unwrap_or(&made[0]);
            (state.first, state.key, state.off) = (first.at, first.key, first.y);
            order = made.iter().map(|m| (m.at, m.ix)).collect();
        } else {
            (state.first, state.off, state.at_start, state.at_end) = (0, 0.0, true, true);
        }
        self.reorder(ix, order, lay.up);
        self.enliven(&mut state, &lay, &made, moved, &key);
        for one in &made {
            let node = &mut self.nodes[one.ix as usize];
            let y = lay.before + one.y + state.lift;
            node.x = 0.0;
            node.y = if lay.up { h - y - one.h } else { y }.round();
            if let Some(row) = state.rows.get(&one.key) {
                let off = row.off.value(now);
                let fade = row.fade.value(now).clamp(0.0, 1.0);
                if off != 0.0 || fade != 1.0 {
                    let mut shifted = node.s.moved.unwrap_or_default();
                    shifted.y += if lay.up { -off } else { off };
                    shifted.alpha *= fade;
                    node.s.moved = Some(shifted);
                }
            }
        }
        for ghost in &mut state.ghosts {
            self.busy |= ghost.fade.tick(now);
        }
        state.shown = true;
        state.up = lay.up;
        *self.lasting::<Listed>(id) = state;
        id
    }

    /// One row, drawn once and then only moved.
    fn make_row(&mut self, list: u32, key: u64, inside: impl FnOnce(&mut Ui)) -> u32 {
        let mut row = NONE;
        self.fill(list, |ui| {
            ui.key(key);
            row = ui.put(Location::caller(), super::style::st().wide().kept(), Kind::Column);
            ui.fill(row, inside);
        });
        row
    }

    /// Throws away the rows made so far.
    fn unmake(&mut self, list: u32) {
        self.nodes.truncate(list as usize + 1);
        let node = &mut self.nodes[list as usize];
        (node.first, node.last) = (NONE, NONE);
    }

    /// Rows were made from the middle out; a screen reader wants them from the top down.
    fn reorder(&mut self, list: u32, mut order: Vec<(usize, u32)>, up: bool) {
        order.sort_unstable();
        if up {
            order.reverse();
        }
        for pair in order.windows(2) {
            self.nodes[pair[0].1 as usize].next = pair[1].1;
        }
        let ends = order.first().zip(order.last()).map_or((NONE, NONE), |(a, b)| (a.1, b.1));
        if ends.1 != NONE {
            self.nodes[ends.1 as usize].next = NONE;
        }
        let node = &mut self.nodes[list as usize];
        (node.first, node.last) = ends;
    }

    /// Rows that changed place slide there; new ones fade in, and gone ones fade out.
    fn enliven(&mut self, state: &mut Listed, lay: &Lay, made: &[Made], moved: f32, key: &impl Fn(usize) -> u64) {
        let now = self.now;
        let still = self.env.pace == 0.0 || !state.shown || !lay.lively;
        let mut rows = Map::default();
        let lift = state.lift;
        // In a chat that is at its newest, what comes rises from under it, and lifts the rest as it does.
        let risen = made.iter().find_map(|m| state.rows.get(&m.key).map(|r| r.y + moved - m.y - lift));
        let rises = |one: &Made| lay.up && state.first == 0 && one.at == 0;
        for one in made {
            let id = self.nodes[one.ix as usize].id;
            let before = state.rows.remove(&one.key);
            let new = !state.keys.contains(&one.key);
            let mut row = before.unwrap_or_else(|| {
                let mut fade = Motion::at(1.0);
                let mut y = one.y + lift - moved;
                if new && !still {
                    if rises(one) && risen.is_some_and(|by| by < -0.5) {
                        y += risen.unwrap_or(0.0);
                    } else {
                        fade.snap(0.0);
                        fade.go(1.0, Spec::FADE, now);
                    }
                }
                Row { id, y, h: one.h, off: Motion::pixels(0.0), fade }
            });
            let jump = row.y + moved - one.y - lift;
            if jump.abs() > 0.5 && !still {
                let at = row.off.value(now) + jump;
                let speed = row.off.speed_at(now);
                row.off.snap(at);
                row.off.throw(0.0, speed, if lay.up { Spec::SCREEN } else { Spec::DEFAULT }, now);
            }
            (row.y, row.h, row.id) = (one.y + lift, one.h, id);
            self.busy |= row.off.tick(now) | row.fade.tick(now);
            rows.insert(one.key, row);
        }
        if lay.lively && (lay.version == 0 || lay.version != state.version) {
            state.version = lay.version;
            let keys: Keys = (0..lay.count).map(key).collect();
            if !still {
                for (_, row) in state.rows.drain().filter(|(k, _)| !keys.contains(k)) {
                    let mut fade = Motion::at(row.fade.value(now));
                    fade.go(0.0, Spec::FADE, now);
                    let y = lay.before + row.y + moved;
                    state.ghosts.push(Ghost { id: row.id, y: if lay.up { state.h - y - row.h } else { y }, h: row.h, fade });
                }
            }
            state.keys = keys;
        }
        state.ghosts.retain(|g| g.fade.moving());
        state.rows = rows;
    }

    fn hit_end(&mut self, state: &mut Listed, unused: f32) {
        let now = self.now;
        if let Some(thrown) = state.thrown.take() {
            let speed = thrown.fling.at(now).1;
            state.stretch.end = unused > 0.0;
            state.stretch.let_go((speed.abs() / state.h.max(1.0)).min(8.0), now);
            self.busy = true;
        } else if self.fingers.holds_a_list() {
            state.stretch.pull(unused / state.h.max(1.0), now);
        }
        state.glide = None;
    }

    /// Carries a list on by its throw or its glide.
    fn move_list(&mut self, id: u64) -> bool {
        let now = self.now;
        let state = self.lasting::<Listed>(id);
        let mut busy = state.stretch.pull.tick(now);
        if let Some(thrown) = &mut state.thrown {
            let (at, _, resting) = thrown.fling.at(now);
            state.due += -(at - thrown.done);
            thrown.done = at;
            if resting {
                state.thrown = None;
            } else {
                busy = true;
            }
        }
        if let Some((glide, done)) = &mut state.glide {
            let moving = glide.tick(now);
            let at = glide.value(now);
            state.due += at - *done;
            *done = at;
            if moving {
                busy = true;
            } else {
                state.glide = None;
            }
        }
        busy
    }

    /// A placed box has its size: was it what the rows were made for?
    pub(super) fn placed_in(&mut self, ix: u32) {
        let node = &self.nodes[ix as usize];
        let (id, w, h) = (node.id, node.w, node.h);
        if let Some(state) = self.lasting.get_mut(&id).and_then(|(_, s)| s.downcast_mut::<Listed>()) {
            if (state.w, state.h) != (w, h) {
                (state.w, state.h) = (w, h);
                self.again = true;
            }
        } else if let Some(state) = self.lasting.get_mut(&id).and_then(|(_, s)| s.downcast_mut::<Paged>())
            && (state.w, state.h) != (w, h)
        {
            (state.w, state.h) = (w, h);
            self.again = true;
        }
    }

    /// Carries a scrolled page on. Called for each one while it is drawn.
    pub(super) fn move_scrolled(&mut self, id: u64) {
        let now = self.now;
        let state = self.lasting::<Scrolled>(id);
        let mut busy = state.stretch.pull.tick(now);
        if let Some(mut thrown) = state.thrown {
            let (at, speed, resting) = thrown.fling.at(now);
            let unused = state.shift(-(at - thrown.done), now);
            thrown.done = at;
            state.thrown = Some(thrown);
            if unused.abs() > 0.5 {
                state.stretch.end = unused > 0.0;
                state.stretch.let_go((speed.abs() / state.seen.max(1.0)).min(8.0), now);
                state.thrown = None;
                busy = true;
            } else if resting {
                state.thrown = None;
            } else {
                busy = true;
            }
        }
        if let Some(glide) = &mut state.glide {
            busy |= glide.tick(now);
            state.at = glide.value(now).clamp(0.0, state.most);
            if !glide.moving() {
                state.glide = None;
            }
        }
        self.busy |= busy;
    }
}

fn top_of(made: &[Made], key: u64) -> f32 {
    made.iter().find(|m| m.key == key).map_or(0.0, |m| m.y)
}

/// Which page is open, and where between two it is while it moves.
#[derive(Default)]
pub struct Paged {
    pub place: Option<Motion>,
    pub count: usize,
    pub settled: usize,
    w: f32,
    h: f32,
}

impl Paged {
    pub fn at(&self, now: Time) -> f32 {
        self.place.map_or(0.0, |p| p.value(now))
    }

    pub fn go(&mut self, page: usize, now: Time) {
        let place = self.place.get_or_insert(Motion::at(0.0));
        place.go(page as f32, Spec::PAGE, now);
    }

    pub fn jump(&mut self, page: usize) {
        self.place = Some(Motion::at(page as f32));
        self.settled = page;
    }
}

impl Ui {
    /// Pages side by side, one in view. [ahead] makes the ones next to it too, so a swipe finds them ready.
    #[track_caller]
    pub fn pages(&mut self, name: u64, s: Style, count: usize, ahead: bool, mut page: impl FnMut(&mut Ui, usize)) -> u64 {
        let id = super::hash::add(self.route, name);
        self.named(id);
        let ix = self.put(Location::caller(), s.clip(), Kind::Placed);
        let (env, now) = (self.env, self.now);
        let state = self.lasting::<Paged>(id);
        state.count = count;
        if state.w == 0.0 {
            (state.w, state.h) = (env.w, env.h);
        }
        let place = state.place.get_or_insert(Motion::at(0.0));
        let moving = place.tick(now);
        let at = place.value(now);
        if !moving && at.fract() == 0.0 {
            state.settled = at as usize;
        }
        let (w, h) = (state.w, state.h);
        self.busy |= moving;
        for i in 0..count {
            let away = (i as f32 - at).abs();
            if away < 1.0 || (ahead && away <= 1.0) {
                self.fill(ix, |ui| {
                    ui.key(i as u64);
                    let one = ui.put(Location::caller(), super::style::st().px(w, h).kept(), Kind::Stack);
                    ui.fill(one, |ui| page(ui, i));
                    ui.measure(one, Room { min_w: w, max_w: w, min_h: h, max_h: h });
                    ui.nodes[one as usize].x = ((i as f32 - at) * w).round();
                });
            }
        }
        id
    }
}

/// How a finger and a throw move whatever scrolls under them.
impl Ui {
    pub(super) fn can_scroll(&self, id: u64, axis: Axis, by: f32) -> bool {
        if let Some(s) = self.known::<Scrolled>(id) {
            return if by > 0.0 { s.at < s.most } else { s.at > 0.0 };
        }
        if let Some(l) = self.known::<Listed>(id) {
            return axis == Axis::Y && if by > 0.0 { !l.at_end } else { !l.at_start };
        }
        if let Some(p) = self.known::<Paged>(id) {
            let at = p.at(self.now);
            return axis == Axis::X && if by > 0.0 { at < p.count as f32 - 1.0 } else { at > 0.0 };
        }
        false
    }

    /// The finger went [by] pixels towards the end. [up] for a list whose first row is at the bottom.
    pub(super) fn scroll_by(&mut self, id: u64, by: f32, up: bool) {
        let now = self.now;
        if let Some((_, any)) = self.lasting.get_mut(&id) {
            if let Some(s) = any.downcast_mut::<Scrolled>() {
                let unused = s.shift(by, now);
                if unused.abs() > 0.1 && s.most > 0.0 {
                    s.stretch.pull(unused / s.seen.max(1.0), now);
                }
            } else if let Some(l) = any.downcast_mut::<Listed>() {
                let by = if up { -by } else { by };
                l.due += l.stretch.release(by / l.h.max(1.0), now) * l.h.max(1.0);
            } else if let Some(p) = any.downcast_mut::<Paged>() {
                let to = (p.at(now) + by / p.w.max(1.0)).clamp(0.0, p.count as f32 - 1.0);
                p.place = Some(Motion::at(to));
            }
        }
        self.busy = true;
    }

    /// A finger on something that moves stops it. True if it did move.
    pub(super) fn catch(&mut self, id: u64) -> bool {
        let Some((_, any)) = self.lasting.get_mut(&id) else { return false };
        if let Some(s) = any.downcast_mut::<Scrolled>() {
            let moved = s.thrown.take().is_some() | s.glide.take().is_some();
            return moved;
        }
        if let Some(l) = any.downcast_mut::<Listed>() {
            let moved = l.thrown.is_some() || l.glide.is_some();
            l.stop();
            return moved;
        }
        if let Some(p) = any.downcast_mut::<Paged>() {
            let now = self.now;
            if let Some(place) = &mut p.place
                && place.moving()
            {
                let at = place.value(now);
                place.snap(at);
                return true;
            }
        }
        false
    }

    /// Lets go at [speed] pixels a second, towards the start when positive, as Android counts it.
    pub(super) fn throw(&mut self, id: u64, from: f32, speed: f32, up: bool) {
        let (now, density, pace) = (self.now, self.env.density, self.env.pace);
        let slow = 50.0 * density;
        let page_flick = 400.0 * density;
        let Some((_, any)) = self.lasting.get_mut(&id) else { return };
        if let Some(s) = any.downcast_mut::<Scrolled>() {
            if s.stretch.pull.value(now) > 0.0 {
                s.stretch.let_go(0.0, now);
            } else if speed.abs() > slow {
                s.thrown = Fling::new(speed, density, now).map(|fling| Thrown { fling, done: 0.0 });
            }
        } else if let Some(l) = any.downcast_mut::<Listed>() {
            let speed = if up { -speed } else { speed };
            if l.stretch.pull.value(now) > 0.0 {
                l.stretch.let_go(0.0, now);
            } else if speed.abs() > slow {
                l.thrown = Fling::new(speed, density, now).map(|fling| Thrown { fling, done: 0.0 });
            }
        } else if let Some(p) = any.downcast_mut::<Paged>() {
            // One page at a time, whichever way it was flicked, or the nearest.
            let at = p.at(now);
            let target = if speed < -page_flick {
                at.floor() + 1.0
            } else if speed > page_flick {
                at.ceil() - 1.0
            } else {
                at.round()
            };
            let target = target.clamp((from - 1.0).max(0.0), (from + 1.0).min(p.count as f32 - 1.0));
            let mut place = Motion::at(at);
            if pace == 0.0 {
                place.snap(target);
            } else {
                place.throw(target, -speed / p.w.max(1.0), Spec::PAGE, now);
            }
            p.place = Some(place);
        }
        self.busy = true;
    }

    /// Where a pager is as a finger comes down on it.
    pub(super) fn page_under(&self, id: u64) -> f32 {
        self.known::<Paged>(id).map_or(0.0, |p| p.at(self.now).round())
    }
}
