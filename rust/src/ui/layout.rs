//! Sizes and places. A box is offered some room, offers what is left to what's inside, and takes the size that comes of
//! it, as in Compose: one pass down, one up. Sizes are whole pixels.

use super::build::{Axis, Kind, NONE, Node, Ui};
use super::lists::Scrolled;
use super::style::{Cross, Len, Main, Shape, Style};
use super::text::Laid;

/// A field at the end of a wrapping row is at least this wide.
const LEAST: f32 = 60.0;

/// The least and the most a box may take.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Room {
    pub min_w: f32,
    pub max_w: f32,
    pub min_h: f32,
    pub max_h: f32,
}

impl Room {
    pub fn up_to(w: f32, h: f32) -> Room {
        Room { min_w: 0.0, max_w: w, min_h: 0.0, max_h: h }
    }

    fn less(self, w: f32, h: f32) -> Room {
        Room {
            min_w: (self.min_w - w).max(0.0),
            max_w: (self.max_w - w).max(0.0),
            min_h: (self.min_h - h).max(0.0),
            max_h: (self.max_h - h).max(0.0),
        }
    }
}

/// Edges in pixels.
#[derive(Clone, Copy, Default)]
struct Sides {
    l: f32,
    t: f32,
    r: f32,
    b: f32,
}

fn clamp(v: f32, low: f32, high: f32) -> f32 {
    v.min(high).max(low)
}

impl Ui {
    fn sides(&self, e: super::style::Edges) -> Sides {
        let px = |v| self.env.px(v);
        Sides { l: px(e.l), t: px(e.t), r: px(e.r), b: px(e.b) }
    }

    fn n(&self, ix: u32) -> &Node {
        &self.nodes[ix as usize]
    }

    fn pieces(&self, ix: u32) -> Vec<u32> {
        let mut all = Vec::new();
        let mut at = self.n(ix).first;
        while at != NONE {
            all.push(at);
            at = self.n(at).next;
        }
        all
    }

    /// One side's limits, from the room there is and what the style asks for.
    fn limits(&self, len: Len, least: f32, most: f32, (min, max): (f32, f32)) -> (f32, f32) {
        let fixed = |v: f32| (clamp(v, min, max), clamp(v, min, max));
        match len {
            Len::Dp(dp) => fixed(self.env.px(dp)),
            Len::Px(px) => fixed(px),
            Len::Share(share) if max.is_finite() => {
                let most = if most.is_finite() { self.env.px(most) } else { max };
                fixed((max * share).round().min(most))
            }
            Len::Share(_) | Len::Wrap => {
                let high = if most.is_finite() { self.env.px(most).min(max).max(min) } else { max };
                (self.env.px(least).max(min).min(high), high)
            }
        }
    }

    /// Lays [ix] out in [room] and answers with the size it takes, its margins included.
    pub fn measure(&mut self, ix: u32, room: Room) -> (f32, f32) {
        let s = &self.n(ix).s;
        let margin = self.sides(s.margin);
        let (across, down) = (margin.l + margin.r, margin.t + margin.b);
        let room = if s.afloat { Room::up_to(f32::INFINITY, f32::INFINITY) } else { room.less(across, down) };
        let (min_w, max_w) = self.limits(s.w, s.min_w, s.max_w, (room.min_w, room.max_w));
        let (min_h, max_h) = self.limits(s.h, s.min_h, s.max_h, (room.min_h, room.max_h));
        let own = Room { min_w, max_w, min_h, max_h };
        let pad = self.sides(s.pad);
        let inner = own.less(pad.l + pad.r, pad.t + pad.b);
        let afloat = s.afloat;
        let (w, h) = match &self.n(ix).kind {
            Kind::Text { .. } => self.measure_text(ix, inner),
            Kind::Row => match s.wraps {
                Some(apart) => self.flow(ix, inner, self.env.px(apart), pad),
                None => self.line(ix, inner, Axis::X, pad),
            },
            Kind::Column => self.line(ix, inner, Axis::Y, pad),
            Kind::Stack => self.pile(ix, inner, pad),
            Kind::Scroll { axis } => self.long(ix, inner, *axis, pad),
            Kind::Field { .. } => self.measure_field(ix, inner),
            Kind::Placed | Kind::Draw(_) | Kind::Icon(..) | Kind::Picture { .. } => {
                let fill = |min: f32, max: f32| if max.is_finite() && matches!(self.n(ix).kind, Kind::Placed) { max } else { min };
                (fill(inner.min_w, inner.max_w), fill(inner.min_h, inner.max_h))
            }
        };
        let node = &mut self.nodes[ix as usize];
        node.w = clamp(w + pad.l + pad.r, min_w, max_w);
        node.h = clamp(h + pad.t + pad.b, min_h, max_h);
        if let Kind::Text { laid, .. } = &node.kind {
            node.base = pad.t + laid.baseline;
        }
        let (shown, whole) = ((node.h * node.s.unfold).round(), node.h);
        node.h = shown;
        let size = (node.w + across, node.h + down);
        if shown != whole {
            for p in self.pieces(ix) {
                self.nodes[p as usize].y -= whole - shown;
            }
        }
        if matches!(self.n(ix).kind, Kind::Placed) {
            self.placed_in(ix);
        }
        if afloat { (0.0, 0.0) } else { size }
    }

    fn measure_text(&mut self, ix: u32, inner: Room) -> (f32, f32) {
        let (env, frame) = (self.env, self.frame);
        let Kind::Text { words, look, laid } = &mut self.nodes[ix as usize].kind else { return (0.0, 0.0) };
        let host = &mut self.host;
        *laid = self.texts.lay(words, *look, inner.max_w, &env, frame, &mut |ask| host.lay(ask));
        let Laid { w, h, .. } = *laid;
        (w, h)
    }

    fn measure_field(&mut self, ix: u32, inner: Room) -> (f32, f32) {
        let env = self.env;
        let Kind::Field { field, id } = &self.nodes[ix as usize].kind else { return (0.0, 0.0) };
        let size = env.sp(field.look.size);
        let h = self.host.field(field, *id, size, size * field.look.line / field.look.size, inner.max_w);
        (inner.max_w, h)
    }

    /// Where a piece starts across its parent, [free] pixels being left over.
    fn lean(cross: Cross, free: f32) -> f32 {
        match cross {
            Cross::Center => (free / 2.0).round(),
            Cross::End => free,
            _ => 0.0,
        }
    }

    /// A row or a column: the pieces with a size of their own, then the ones that share what's left.
    fn line(&mut self, ix: u32, inner: Room, axis: Axis, pad: Sides) -> (f32, f32) {
        let s = &self.n(ix).s;
        let (main, cross, gap) = (s.main, s.cross, self.env.px(s.gap));
        let pieces = self.pieces(ix);
        let x = axis == Axis::X;
        let (min_main, max_main, min_cross, max_cross) =
            if x { (inner.min_w, inner.max_w, inner.min_h, inner.max_h) } else { (inner.min_h, inner.max_h, inner.min_w, inner.max_w) };
        let room = |min_main: f32, max_main: f32, min_cross: f32, max_cross: f32| {
            if x {
                Room { min_w: min_main, max_w: max_main, min_h: min_cross, max_h: max_cross }
            } else {
                Room { min_w: min_cross, max_w: max_cross, min_h: min_main, max_h: max_main }
            }
        };
        let turn = |(w, h): (f32, f32)| if x { (w, h) } else { (h, w) };
        let counted = pieces.iter().filter(|&&p| !self.n(p).s.over && !self.n(p).s.afloat).count();
        let gaps = gap * counted.saturating_sub(1) as f32;
        let mut sizes: Vec<(f32, f32)> = vec![(0.0, 0.0); pieces.len()];
        let (mut used, mut widest, mut weights, mut passed) = (0.0f32, 0.0f32, 0.0f32, 0.0f32);
        for (i, &p) in pieces.iter().enumerate() {
            let s: &Style = &self.n(p).s;
            if s.over {
                continue;
            }
            if s.weight > 0.0 && max_main.is_finite() {
                weights += s.weight;
                continue;
            }
            let floating = s.afloat;
            let size = turn(self.measure(p, room(0.0, (max_main - used - passed).max(0.0), 0.0, max_cross)));
            sizes[i] = size;
            used += size.0;
            widest = widest.max(size.1);
            if !floating {
                passed += gap;
            }
        }
        if weights > 0.0 {
            let left = (max_main - used - gaps).max(0.0);
            for (i, &p) in pieces.iter().enumerate() {
                let s = &self.n(p).s;
                if s.over || s.weight == 0.0 {
                    continue;
                }
                let share = (left * s.weight / weights).round();
                let least = if s.loose { 0.0 } else { share };
                let size = turn(self.measure(p, room(least, share, 0.0, max_cross)));
                sizes[i] = size;
                used += size.0;
                widest = widest.max(size.1);
            }
        }
        // Texts on one line may need more room than the tallest of them.
        let mut line = 0.0f32;
        if cross == Cross::Baseline {
            let (mut above, mut below) = (0.0f32, 0.0f32);
            for (i, &p) in pieces.iter().enumerate() {
                let base = self.base_of(p).unwrap_or(sizes[i].1);
                above = above.max(base);
                below = below.max(sizes[i].1 - base);
            }
            line = above;
            widest = widest.max(above + below);
        }
        let across = clamp(widest, min_cross, max_cross);
        if cross == Cross::Stretch {
            for (i, &p) in pieces.iter().enumerate() {
                if !self.n(p).s.over && sizes[i].1 < across {
                    self.measure(p, room(sizes[i].0, sizes[i].0, across, across));
                    sizes[i].1 = across;
                }
            }
        }
        let length = clamp(used + gaps, min_main, max_main);
        let free = length - used - gaps;
        let (mut at, between) = match main {
            Main::Start => (0.0, gap),
            Main::Center => ((free / 2.0).round(), gap),
            Main::End => (free, gap),
            Main::Between => (0.0, if counted > 1 { (free + gaps) / (counted - 1) as f32 } else { 0.0 }),
            Main::Around => {
                let each = (free + gaps) / counted.max(1) as f32;
                ((each / 2.0).round(), each)
            }
        };
        for (i, &p) in pieces.iter().enumerate() {
            let s = &self.n(p).s;
            if s.over {
                let (w, h) = if x { (length, across) } else { (across, length) };
                self.measure(p, Room::up_to(w, h));
                self.set(p, pad.l, pad.t);
                continue;
            }
            let lean = match s.own.unwrap_or(cross) {
                Cross::Baseline => line - self.base_of(p).unwrap_or(sizes[i].1),
                own => Self::lean(own, across - sizes[i].1),
            };
            let floating = s.afloat;
            let (px, py) = if x { (at.round(), lean) } else { (lean, at.round()) };
            self.set(p, pad.l + px, pad.t + py);
            if !floating {
                at += sizes[i].0 + between;
            }
        }
        self.borrow_base(ix, &pieces);
        if x { (length, across) } else { (across, length) }
    }

    /// A row that goes on below when it is full. A piece with a weight takes what is left of its line, and a line of its
    /// own when that is less than [LEAST]. Pieces are in the middle of their line.
    fn flow(&mut self, ix: u32, inner: Room, apart: f32, pad: Sides) -> (f32, f32) {
        let gap = self.env.px(self.n(ix).s.gap);
        let pieces = self.pieces(ix);
        let (most, least) = (inner.max_w, self.env.px(LEAST).min(inner.max_w));
        // The lines: their pieces with where each starts, and how high each line is.
        type Line = (Vec<(u32, f32, f32)>, f32);
        let mut lines: Vec<Line> = vec![(Vec::new(), 0.0)];
        let mut at = 0.0f32;
        for p in pieces {
            let fills = self.n(p).s.weight > 0.0;
            let mut size = if fills { (least, 0.0) } else { self.measure(p, Room::up_to(most, f32::INFINITY)) };
            if at > 0.0 && at + gap + size.0 > most {
                lines.push((Vec::new(), 0.0));
                at = 0.0;
            }
            let x = if at > 0.0 { at + gap } else { 0.0 };
            if fills {
                let left = most - x;
                size = self.measure(p, Room { min_w: left, max_w: left, min_h: 0.0, max_h: f32::INFINITY });
            }
            at = x + size.0;
            if let Some((line, high)) = lines.last_mut() {
                line.push((p, x, size.1));
                *high = high.max(size.1);
            }
        }
        let mut y = 0.0;
        for (i, (line, high)) in lines.iter().enumerate() {
            y += if i > 0 { apart } else { 0.0 };
            for &(p, x, h) in line {
                self.set(p, pad.l + x, pad.t + y + Self::lean(Cross::Center, high - h));
            }
            y += high;
        }
        (most, clamp(y, inner.min_h, inner.max_h))
    }

    /// Things on top of each other: as big as the biggest.
    fn pile(&mut self, ix: u32, inner: Room, pad: Sides) -> (f32, f32) {
        let (sx, sy) = {
            let s = &self.n(ix).s;
            let y = match s.main {
                Main::Center => Cross::Center,
                Main::End => Cross::End,
                _ => Cross::Start,
            };
            (s.cross, y)
        };
        let pieces = self.pieces(ix);
        let mut sizes = vec![(0.0f32, 0.0f32); pieces.len()];
        let (mut w, mut h) = (inner.min_w, inner.min_h);
        for (i, &p) in pieces.iter().enumerate() {
            if !self.n(p).s.over {
                sizes[i] = self.measure(p, Room::up_to(inner.max_w, inner.max_h));
                w = w.max(sizes[i].0);
                h = h.max(sizes[i].1);
            }
        }
        for (i, &p) in pieces.iter().enumerate() {
            if self.n(p).s.over {
                sizes[i] = self.measure(p, Room::up_to(w, h));
            } else if sx == Cross::Stretch && sizes[i].1 < h {
                sizes[i] = self.measure(p, Room { min_w: sizes[i].0, max_w: sizes[i].0, min_h: h, max_h: h });
            }
            let s = &self.n(p).s;
            let x = Self::lean(s.own.unwrap_or(sx), w - sizes[i].0);
            let y = Self::lean(s.own_y.unwrap_or(sy), h - sizes[i].1);
            self.set(p, pad.l + x, pad.t + y);
        }
        self.borrow_base(ix, &pieces);
        (w, h)
    }

    /// Something longer than the room it has, moved by as much as it was scrolled.
    fn long(&mut self, ix: u32, inner: Room, axis: Axis, pad: Sides) -> (f32, f32) {
        let content = self.n(ix).first;
        let (w, h) = if axis == Axis::X {
            self.measure(content, Room { min_w: inner.min_w, max_w: f32::INFINITY, min_h: 0.0, max_h: inner.max_h })
        } else {
            self.measure(content, Room { min_w: 0.0, max_w: inner.max_w, min_h: 0.0, max_h: f32::INFINITY })
        };
        let size = (clamp(w, inner.min_w, inner.max_w), clamp(h, inner.min_h, inner.max_h));
        let id = self.n(ix).id;
        let state = self.lasting::<Scrolled>(id);
        let (long, seen) = if axis == Axis::X { (w, size.0) } else { (h, size.1) };
        state.most = (long - seen).max(0.0);
        state.seen = seen;
        state.at = state.at.clamp(0.0, state.most);
        let by = -state.at.round();
        // Nothing to cut off when it all fits, unless it has round corners.
        let fits = axis == Axis::Y && state.most == 0.0;
        let style = &mut self.nodes[ix as usize].s;
        style.clip = !fits || style.shape != Shape::Rect;
        let (x, y) = if axis == Axis::X { (by, 0.0) } else { (0.0, by) };
        self.set(content, pad.l + x, pad.t + y);
        size
    }

    /// Puts a measured piece at a place in its parent, inside its margins.
    pub(super) fn set(&mut self, ix: u32, x: f32, y: f32) {
        let margin = self.sides(self.n(ix).s.margin);
        let node = &mut self.nodes[ix as usize];
        (node.x, node.y) = (x + margin.l, y + margin.t);
    }

    /// From the top of a piece's margin to its first baseline.
    fn base_of(&self, ix: u32) -> Option<f32> {
        let node = self.n(ix);
        (!node.base.is_nan()).then(|| node.base + self.env.px(node.s.margin.t))
    }

    fn borrow_base(&mut self, ix: u32, pieces: &[u32]) {
        let base = pieces.iter().find_map(|&p| {
            let node = self.n(p);
            (!node.base.is_nan() && !node.s.over).then_some(node.y + node.base)
        });
        self.nodes[ix as usize].base = base.unwrap_or(f32::NAN);
    }
}
