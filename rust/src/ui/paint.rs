//! Writing down what to draw. What is moved as one (a row, a page, a button under the finger) is a layer: its drawing
//! is sent once, and moving it sends only where it is now. A frame in which nothing but a list's place changed is a
//! few numbers.

use super::anim::Time;
use super::build::{Axis, Fit, Kind, Mark, NONE, Order, Ui};
use super::color::Color;
use super::hash::{Keys, Map};
use super::lists::{Listed, Scrolled};
use super::path::{Outline, Step, ticket};
use super::style::{Edges, Fill, Gradient, GradientKind, Moved, Shape};
use super::text::{Align, Laid};

/// The host's drawing orders (`Canvas.kt`, in the same order). Each is its number and then its values.
#[derive(Clone, Copy)]
enum Op {
    /// x y w h, four corner radii, colour, line width (0 fills)
    Round,
    /// outline, x y, width and height to scale it to, colour, line width
    Outline,
    /// colour, line width, count, steps
    Steps,
    /// text, x y, colour
    Text,
    /// x y w h, radius, blur, colour
    Shadow,
    /// layer
    Layer,
    Save,
    Restore,
    /// x y w h
    ClipRect,
    /// x y w h, four corner radii
    ClipRound,
    /// outline, x y w h
    ClipOutline,
    /// count, steps
    ClipSteps,
    /// kind, its four numbers, x y w h, radius, count, places and colours
    Gradient,
    /// picture, x y w h, its own size, four corner radii, crop
    Picture,
    /// picture, outline, x y w h, its own size
    PictureIn,
    /// from, to, width, colour, dash and the room after it
    Line,
    /// field, x y
    Field,
    /// by how much across and down, round which point
    Scale,
    /// x y w h: what follows, up to the next Melted, is faded as one
    Melt,
    /// height, share left at the top
    Melted,
}

/// Where a layer is, and how it is drawn: x y w h, moved by x y, scaled by x y, round x y, opacity, and 1 when nothing
/// inside overlaps, and blurred by so many pixels.
type Place = [f32; 13];

#[derive(Default)]
struct Layer {
    number: i32,
    ops: Vec<u32>,
    place: Place,
    inside: Vec<u64>,
    used: u64,
    drawn: bool,
    redraw: bool,
    replace: bool,
}

/// A piece on its way from one screen to the next: from, to, and how it looks on the way.
#[derive(Clone, Copy, Debug)]
pub struct Flight {
    /// Its layers on the two screens; the second may be missing.
    pub layers: [Option<(u64, [f32; 4])>; 2],
    pub way: Way,
}

/// How a piece fills the place it flies through.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Way {
    /// The same picture on both screens: all of the place.
    #[default]
    Picture,
    /// Words keep their proportions and are as high as the place; the two fade into each other.
    Words,
    /// A button that grows into its screen: as wide as the place, in the middle of it; the two fade into each other.
    Grown,
}

#[derive(Default)]
pub struct Painter {
    layers: Map<Layer>,
    free: Vec<i32>,
    made: i32,
    gone: Vec<i32>,
    spare: Vec<Vec<u32>>,
    told: Keys,
    outlines: Vec<Outline>,
    /// Heroes in the air, by key.
    pub flights: Map<Flight>,
    /// How far they have come, 0 to 1.
    pub progress: f32,
    /// The colour of a finger's mark.
    pub ink: Color,
    /// Text fields on screen and their places.
    pub fields: Vec<(i32, [f32; 4])>,
    pub out: Vec<u32>,
}

const ROOT: u64 = 1;

impl Painter {
    pub fn flying(&self, hero: u64) -> bool {
        self.flights.contains_key(&hero)
    }

    /// The number of the layer a piece is drawn in, once it was.
    pub fn layer_of(&self, id: u64) -> Option<i32> {
        self.layers.get(&id).map(|l| l.number)
    }

    fn number(&mut self, id: u64) -> i32 {
        if let Some(layer) = self.layers.get(&id) {
            return layer.number;
        }
        let number = self.free.pop().unwrap_or_else(|| {
            self.made += 1;
            self.made
        });
        self.layers.insert(id, Layer { number, ..Layer::default() });
        number
    }

    /// Keeps a layer's drawing, noting whether it is any different.
    fn keep(&mut self, id: u64, ops: Vec<u32>, place: Place, inside: Vec<u64>, frame: u64) {
        self.number(id);
        let layer = self.layers.get_mut(&id).expect("numbered");
        if !layer.drawn || layer.ops != ops {
            layer.redraw = true;
            self.spare.push(std::mem::replace(&mut layer.ops, ops));
        } else {
            self.spare.push(ops);
        }
        if !layer.drawn || layer.place != place {
            layer.replace = true;
            layer.place = place;
        }
        layer.drawn = true;
        layer.inside = inside;
        layer.used = frame;
    }

    /// Marks a layer that was not drawn again, and all it holds, as still in use.
    fn hold(&mut self, id: u64, frame: u64) {
        let Some(layer) = self.layers.get_mut(&id) else { return };
        if layer.used == frame {
            return;
        }
        layer.used = frame;
        for inner in layer.inside.clone() {
            self.hold(inner, frame);
        }
    }

    fn outline(&mut self, outline: Outline) -> u32 {
        let number = outline.number();
        if self.told.insert(number as u64) {
            self.outlines.push(outline);
        }
        number as u32
    }

    fn buffer(&mut self) -> Vec<u32> {
        let mut ops = self.spare.pop().unwrap_or_default();
        ops.clear();
        ops
    }
}

fn put(ops: &mut Vec<u32>, op: Op) {
    ops.push(op as u32);
}

fn floats(ops: &mut Vec<u32>, values: &[f32]) {
    ops.extend(values.iter().map(|v| v.to_bits()));
}

fn steps(ops: &mut Vec<u32>, steps: &[Step]) {
    ops.push(steps.len() as u32);
    for step in steps {
        match step {
            Step::Move(x, y) => {
                ops.push(0);
                floats(ops, &[*x, *y]);
            }
            Step::Line(x, y) => {
                ops.push(1);
                floats(ops, &[*x, *y]);
            }
            Step::Curve(p) => {
                ops.push(2);
                floats(ops, p);
            }
            Step::Close => ops.push(3),
        }
    }
}

/// A box being drawn on: the orders, the layers they use, and the box itself.
struct Sheet {
    ops: Vec<u32>,
    inside: Vec<u64>,
}

#[derive(Clone, Copy)]
struct Frame {
    x: f32,
    y: f32,
    w: f32,
    h: f32,
}

impl Frame {
    fn all(self) -> [f32; 4] {
        [self.x, self.y, self.w, self.h]
    }

    fn shrink(self, by: f32) -> Frame {
        Frame { x: self.x + by, y: self.y + by, w: self.w - 2.0 * by, h: self.h - 2.0 * by }
    }
}

impl Ui {
    /// Corner radii in pixels, or None for a shape that isn't a rounded box.
    fn radii(&self, shape: Shape, f: Frame) -> Option<[f32; 4]> {
        let most = f.w.min(f.h) / 2.0;
        match shape {
            Shape::Rect => Some([0.0; 4]),
            Shape::Round(dp) => Some(dp.map(|r| self.env.raw(r).min(most))),
            Shape::Circle => Some([most; 4]),
            Shape::Scallop(_) | Shape::Ticket(..) => None,
        }
    }

    fn fill_shape(&mut self, ops: &mut Vec<u32>, shape: Shape, f: Frame, color: Color, width: f32) {
        if let Some(r) = self.radii(shape, f) {
            // A line is drawn inside the edge, like a CSS border.
            let (f, r) = if width > 0.0 { (f.shrink(width / 2.0), r.map(|r| (r - width / 2.0).max(0.0))) } else { (f, r) };
            put(ops, Op::Round);
            floats(ops, &f.all());
            floats(ops, &r);
            ops.push(color.0);
            floats(ops, &[width]);
            return;
        }
        match shape {
            Shape::Scallop(s) => {
                let number = self.painter.outline(Outline::Scallop(s));
                put(ops, Op::Outline);
                ops.push(number);
                floats(ops, &f.all());
                ops.push(color.0);
                floats(ops, &[width]);
            }
            Shape::Ticket(corner, notch) => {
                put(ops, Op::Steps);
                ops.push(color.0);
                floats(ops, &[width]);
                steps(ops, &self.ticket_at(f, corner, notch));
            }
            _ => {}
        }
    }

    fn ticket_at(&self, f: Frame, corner: f32, notch: f32) -> Vec<Step> {
        let mut all = ticket(f.w, f.h, self.env.raw(corner), self.env.raw(notch));
        for step in &mut all {
            match step {
                Step::Move(x, y) | Step::Line(x, y) => (*x, *y) = (*x + f.x, *y + f.y),
                Step::Curve(p) => (0..3).for_each(|i| (p[2 * i], p[2 * i + 1]) = (p[2 * i] + f.x, p[2 * i + 1] + f.y)),
                Step::Close => {}
            }
        }
        all
    }

    fn clip_shape(&mut self, ops: &mut Vec<u32>, shape: Shape, f: Frame) {
        match (shape, self.radii(shape, f)) {
            (_, Some(r)) if r == [0.0; 4] => {
                put(ops, Op::ClipRect);
                floats(ops, &f.all());
            }
            (_, Some(r)) => {
                put(ops, Op::ClipRound);
                floats(ops, &f.all());
                floats(ops, &r);
            }
            (Shape::Scallop(s), _) => {
                let number = self.painter.outline(Outline::Scallop(s));
                put(ops, Op::ClipOutline);
                ops.push(number);
                floats(ops, &f.all());
            }
            (Shape::Ticket(corner, notch), _) => {
                put(ops, Op::ClipSteps);
                steps(ops, &self.ticket_at(f, corner, notch));
            }
            _ => {}
        }
    }

    fn gradient(&self, ops: &mut Vec<u32>, g: &Gradient, f: Frame, radius: f32) {
        put(ops, Op::Gradient);
        let (kind, numbers) = match g.kind {
            GradientKind::Linear { from, to } => (0, [f.x + from.0 * f.w, f.y + from.1 * f.h, f.x + to.0 * f.w, f.y + to.1 * f.h]),
            GradientKind::Radial { center, radius } => (1, [f.x + center.0 * f.w, f.y + center.1 * f.h, radius * f.w, 0.0]),
            GradientKind::Sweep => (2, [f.x + f.w / 2.0, f.y + f.h / 2.0, 0.0, 0.0]),
        };
        ops.push(kind);
        floats(ops, &numbers);
        floats(ops, &f.all());
        floats(ops, &[radius]);
        ops.push(g.stops.len() as u32);
        for (at, color) in &g.stops {
            ops.push(at.to_bits());
            ops.push(color.0);
        }
    }

    /// Draws the whole tree and writes down what changed since the last time.
    pub fn paint(&mut self) {
        self.painter.fields.clear();
        let mut sheet = Sheet { ops: self.painter.buffer(), inside: Vec::new() };
        self.body(0, Frame { x: 0.0, y: 0.0, w: self.env.w, h: self.env.h }, &mut sheet, (0.0, 0.0));
        self.land(&mut sheet);
        let place = [0.0, 0.0, self.env.w, self.env.h, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0, 1.0, 1.0, 0.0];
        let frame = self.frame;
        self.painter.keep(ROOT, sheet.ops, place, sheet.inside, frame);
    }

    /// Draws piece [ix] on [sheet], whose corner is at [at] in the window; the parent's own corner is at [x], [y] of it.
    fn piece(&mut self, ix: u32, x: f32, y: f32, sheet: &mut Sheet, at: (f32, f32)) {
        let n = &self.nodes[ix as usize];
        let moved = n.s.moved;
        if moved.is_some_and(|m| m.alpha <= 0.0) || n.w <= 0.0 && n.h <= 0.0 && n.first == NONE {
            return;
        }
        let f = Frame { x: x + n.x, y: y + n.y, w: n.w, h: n.h };
        let hero = n.s.hero;
        if !n.s.kept && moved.is_none() && hero.is_none() {
            self.body(ix, f, sheet, at);
            return;
        }
        let id = n.id;
        // Where it is in the window, its own movement included: fields need it.
        let m = moved.unwrap_or_default();
        let corner = (at.0 + f.x + m.x, at.1 + f.y + m.y);
        let mut own = Sheet { ops: self.painter.buffer(), inside: Vec::new() };
        self.body(ix, Frame { x: 0.0, y: 0.0, ..f }, &mut own, corner);
        let Moved { x, y, scale, scale_y, alpha, pivot, flat, blur, .. } = m;
        let (flat, blur) = (f32::from(u8::from(flat)), self.env.raw(blur));
        let place = [f.x, f.y, f.w, f.h, x, y, scale, scale_y, pivot.0 * f.w, pivot.1 * f.h, alpha, flat, blur];
        let frame = self.frame;
        self.painter.keep(id, own.ops, place, own.inside, frame);
        if let Some(hero) = hero
            && let Some(flight) = self.painter.flights.get_mut(&hero)
        {
            // In the air: drawn on top of both screens instead.
            for layer in flight.layers.iter().flatten() {
                if layer.0 == id {
                    return;
                }
            }
        }
        self.use_layer(id, sheet);
    }

    fn use_layer(&mut self, id: u64, sheet: &mut Sheet) {
        let number = self.painter.number(id);
        put(&mut sheet.ops, Op::Layer);
        sheet.ops.push(number as u32);
        sheet.inside.push(id);
    }

    fn pieces_on(&mut self, ix: u32, f: Frame, sheet: &mut Sheet, at: (f32, f32)) {
        let mut piece = self.nodes[ix as usize].first;
        while piece != NONE {
            let next = self.nodes[piece as usize].next;
            self.piece(piece, f.x, f.y, sheet, at);
            piece = next;
        }
    }

    /// Everything of a piece: its shadow, its ground, what's inside and its edge.
    fn body(&mut self, ix: u32, f: Frame, sheet: &mut Sheet, at: (f32, f32)) {
        let s = self.nodes[ix as usize].s.clone();
        if let Some(shadow) = s.shadow {
            let radius = self.radii(s.shape, f).map_or(f.h / 2.0, |r| r[0]);
            put(&mut sheet.ops, Op::Shadow);
            floats(&mut sheet.ops, &[f.x, f.y + self.env.raw(shadow.down), f.w, f.h, radius, self.env.raw(shadow.blur)]);
            sheet.ops.push(Color::BLACK.with_alpha(shadow.alpha).0);
        }
        match &s.bg {
            Fill::None => {}
            Fill::Solid(color) => self.fill_shape(&mut sheet.ops, s.shape, f, *color, 0.0),
            Fill::Gradient(g) => {
                let radius = self.radii(s.shape, f).map_or(0.0, |r| r[0]);
                self.gradient(&mut sheet.ops, g, f, radius);
            }
        }
        if s.shine > 0.0 {
            self.shine(&mut sheet.ops, s.shape, f, s.shine);
        }
        if s.clip {
            put(&mut sheet.ops, Op::Save);
            self.clip_shape(&mut sheet.ops, s.shape, f);
        }
        self.content(ix, f, s.pad, s.shape, sheet);
        let stretched = self.stretch(ix, f, &mut sheet.ops);
        let (depth, share) = s.melt;
        if share > 0.0 {
            // Below the strip as it is, and the strip once more, faded.
            let strip = self.env.raw(depth);
            put(&mut sheet.ops, Op::Save);
            put(&mut sheet.ops, Op::ClipRect);
            floats(&mut sheet.ops, &[f.x, f.y + strip, f.w, f.h - strip]);
            let from = sheet.ops.len();
            self.pieces_on(ix, f, sheet, at);
            let again = sheet.ops[from..].to_vec();
            put(&mut sheet.ops, Op::Restore);
            put(&mut sheet.ops, Op::Melt);
            floats(&mut sheet.ops, &[f.x, f.y, f.w, strip]);
            sheet.ops.extend(again);
            put(&mut sheet.ops, Op::Melted);
            floats(&mut sheet.ops, &[f.x, f.y, f.w, strip, 1.0 - share]);
        } else {
            self.pieces_on(ix, f, sheet, at);
        }
        if let Kind::Field { id, .. } = &self.nodes[ix as usize].kind {
            let (id, pad) = (*id, self.pads(s.pad));
            put(&mut sheet.ops, Op::Field);
            sheet.ops.push(id as u32);
            floats(&mut sheet.ops, &[f.x + pad[0], f.y + pad[1]]);
            let place = [at.0 + f.x + pad[0], at.1 + f.y + pad[1], f.w - pad[0] - pad[2], f.h - pad[1] - pad[3]];
            self.painter.fields.push((id, place));
        }
        if let Some(ghosts) = self.ghosts(ix) {
            for id in ghosts {
                self.use_layer(id, sheet);
            }
        }
        if stretched {
            put(&mut sheet.ops, Op::Restore);
        }
        if s.clip {
            put(&mut sheet.ops, Op::Restore);
        }
        if s.tint.0 >> 24 != 0 {
            self.fill_shape(&mut sheet.ops, s.shape, f, s.tint, 0.0);
        }
        if let Some((width, color)) = s.border
            && color.0 >> 24 != 0
        {
            let width = if width == 0.0 { 1.0 } else { self.env.raw(width) };
            if s.dashed {
                self.dashes(&mut sheet.ops, s.shape, f, width, color);
            } else {
                self.fill_shape(&mut sheet.ops, s.shape, f, color, width);
            }
        }
        self.ripple(ix, s.shape, f, &mut sheet.ops);
    }

    fn pads(&self, e: Edges) -> [f32; 4] {
        [e.l, e.t, e.r, e.b].map(|v| self.env.px(v))
    }

    /// What a piece shows itself.
    fn content(&mut self, ix: u32, f: Frame, pad: Edges, shape: Shape, sheet: &mut Sheet) {
        let [l, t, r, b] = self.pads(pad);
        let inner = Frame { x: f.x + l, y: f.y + t, w: f.w - l - r, h: f.h - t - b };
        match &self.nodes[ix as usize].kind {
            Kind::Text { look, laid, words } => {
                let (look, laid) = (*look, *laid);
                if words.text.is_empty() {
                    return;
                }
                let Laid { id, w, .. } = laid;
                let x = match look.align {
                    Align::Start => 0.0,
                    Align::Center => ((inner.w - w) / 2.0).round(),
                    Align::End => inner.w - w,
                };
                // A box made taller than its words keeps them at the top, as Compose does.
                put(&mut sheet.ops, Op::Text);
                sheet.ops.push(id as u32);
                floats(&mut sheet.ops, &[inner.x + x, inner.y]);
                sheet.ops.push(look.color.0);
            }
            Kind::Icon(icon, color) => {
                let color = *color;
                let number = self.painter.outline(Outline::Icon(*icon));
                put(&mut sheet.ops, Op::Outline);
                sheet.ops.push(number);
                floats(&mut sheet.ops, &[inner.x, inner.y, inner.w / 24.0, inner.h / 24.0]);
                sheet.ops.push(color.0);
                floats(&mut sheet.ops, &[2.0]);
            }
            Kind::Picture { id, size, fit } => {
                let (id, size, fit) = (*id, *size, *fit);
                if let Shape::Scallop(s) = shape {
                    let number = self.painter.outline(Outline::Scallop(s));
                    put(&mut sheet.ops, Op::PictureIn);
                    sheet.ops.push(id as u32);
                    sheet.ops.push(number);
                    floats(&mut sheet.ops, &inner.all());
                    floats(&mut sheet.ops, &[size.0, size.1]);
                } else {
                    let radii = self.radii(shape, inner).unwrap_or_default();
                    put(&mut sheet.ops, Op::Picture);
                    sheet.ops.push(id as u32);
                    floats(&mut sheet.ops, &inner.all());
                    floats(&mut sheet.ops, &[size.0, size.1]);
                    floats(&mut sheet.ops, &radii);
                    sheet.ops.push(u32::from(fit == Fit::Crop));
                }
            }
            Kind::Draw(marks) => {
                for mark in marks.clone() {
                    self.mark(&mark, inner, &mut sheet.ops);
                }
            }
            _ => {}
        }
    }

    fn mark(&mut self, mark: &Mark, f: Frame, ops: &mut Vec<u32>) {
        match mark {
            Mark::Line { from, to, width, color, dash } => {
                put(ops, Op::Line);
                floats(ops, &[f.x + from.0, f.y + from.1, f.x + to.0, f.y + to.1, *width]);
                ops.push(color.0);
                floats(ops, &[dash.0, dash.1]);
            }
            Mark::Round { x, y, w, h, radius, color, width } => {
                put(ops, Op::Round);
                floats(ops, &[f.x + x, f.y + y, *w, *h, *radius, *radius, *radius, *radius]);
                ops.push(color.0);
                floats(ops, &[*width]);
            }
            Mark::Curve { steps: all, color, width } => {
                let moved: Vec<Step> = all
                    .iter()
                    .map(|step| match step {
                        Step::Move(x, y) => Step::Move(x + f.x, y + f.y),
                        Step::Line(x, y) => Step::Line(x + f.x, y + f.y),
                        Step::Curve(p) => Step::Curve([p[0] + f.x, p[1] + f.y, p[2] + f.x, p[3] + f.y, p[4] + f.x, p[5] + f.y]),
                        Step::Close => Step::Close,
                    })
                    .collect();
                put(ops, Op::Steps);
                ops.push(color.0);
                floats(ops, &[*width]);
                steps(ops, &moved);
            }
            Mark::Gradient { x, y, w, h, radius, fill } => {
                self.gradient(ops, fill, Frame { x: f.x + x, y: f.y + y, w: *w, h: *h }, *radius);
            }
        }
    }

    /// A light line along the top, one pixel or [dp] deep, inside the shape.
    fn shine(&mut self, ops: &mut Vec<u32>, shape: Shape, f: Frame, alpha: f32) {
        put(ops, Op::Save);
        self.clip_shape(ops, shape, f);
        let deep = self.env.raw(1.0);
        // The shape itself minus the shape moved down: what an inner shadow without blur comes to.
        let Some(r) = self.radii(shape, f) else {
            put(ops, Op::Restore);
            return;
        };
        put(ops, Op::Round);
        floats(ops, &[f.x - deep, f.y - deep / 2.0 + deep, f.w + 2.0 * deep, f.h + 2.0 * deep]);
        floats(ops, &r.map(|r| r + deep / 2.0));
        ops.push(Color::WHITE.with_alpha(alpha).0);
        floats(ops, &[deep]);
        put(ops, Op::Restore);
    }

    fn dashes(&mut self, ops: &mut Vec<u32>, shape: Shape, f: Frame, width: f32, color: Color) {
        let Some(r) = self.radii(shape, f) else { return };
        let inner = f.shrink(width / 2.0);
        let r = r.map(|r| (r - width / 2.0).max(0.0));
        for step in super::path::dashed(inner.all(), r, width * 2.0) {
            put(ops, Op::Steps);
            ops.push(color.0);
            floats(ops, &[width]);
            steps(ops, &step);
        }
    }

    /// The mark of a finger: a circle that grows from it, then fades.
    fn ripple(&mut self, ix: u32, shape: Shape, f: Frame, ops: &mut Vec<u32>) {
        let n = &self.nodes[ix as usize];
        if n.s.touch.is_none() {
            return;
        }
        let now = self.now;
        let marks: Vec<(f32, f32, Time, Option<Time>)> =
            self.fingers.ripples.iter().filter(|r| r.id == n.id).map(|r| (r.x, r.y, r.since, r.up)).collect();
        if marks.is_empty() {
            return;
        }
        put(ops, Op::Save);
        self.clip_shape(ops, shape, f);
        for (x, y, since, up) in marks {
            let grown = ((now - since) as f32 / 0.3).min(1.0);
            let grown = 1.0 - (1.0 - grown) * (1.0 - grown);
            let gone = up.map_or(0.0, |up| ((now - up) / super::input::FADES) as f32).clamp(0.0, 1.0);
            let far = x.max(f.w - x).hypot(y.max(f.h - y));
            let radius = far * (0.3 + 0.7 * grown);
            put(ops, Op::Round);
            floats(ops, &[f.x + x - radius, f.y + y - radius, 2.0 * radius, 2.0 * radius]);
            floats(ops, &[radius; 4]);
            ops.push(self.painter.ink.with_alpha(0.1 * (1.0 - gone)).0);
            floats(ops, &[0.0]);
        }
        put(ops, Op::Restore);
    }

    /// Past its end, what scrolls is drawn a little longer.
    fn stretch(&mut self, ix: u32, f: Frame, ops: &mut Vec<u32>) -> bool {
        let n = &self.nodes[ix as usize];
        let now = self.now;
        let (grows, end, across) = match &n.kind {
            Kind::Scroll { axis } => match self.known::<Scrolled>(n.id) {
                Some(s) => (s.stretch.grows(now), s.stretch.end, *axis == Axis::X),
                None => return false,
            },
            Kind::Placed => match self.known::<Listed>(n.id) {
                Some(l) => (l.stretch.grows(now), l.stretch.end != l.up, false),
                None => return false,
            },
            _ => return false,
        };
        if grows <= 0.0001 {
            return false;
        }
        put(ops, Op::Save);
        put(ops, Op::Scale);
        let (sx, sy) = if across { (1.0 + grows, 1.0) } else { (1.0, 1.0 + grows) };
        floats(ops, &[sx, sy, if end { f.x + f.w } else { f.x }, if end { f.y + f.h } else { f.y }]);
        true
    }

    fn ghosts(&mut self, ix: u32) -> Option<Vec<u64>> {
        let n = &self.nodes[ix as usize];
        if !matches!(n.kind, Kind::Placed) {
            return None;
        }
        let (now, frame, w) = (self.now, self.frame, n.w);
        let ghosts: Vec<(u64, f32, f32, f32)> =
            self.known::<Listed>(n.id)?.ghosts().iter().map(|g| (g.id, g.y, g.h, g.fade.value(now))).collect();
        let mut ids = Vec::new();
        for (id, y, h, alpha) in ghosts {
            self.painter.hold(id, frame);
            if let Some(layer) = self.painter.layers.get_mut(&id) {
                let place = [0.0, y, w, h, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0, alpha.clamp(0.0, 1.0), 0.0, 0.0];
                if layer.place != place {
                    (layer.place, layer.replace) = (place, true);
                }
                ids.push(id);
            }
        }
        Some(ids)
    }

    /// Draws what flies between two screens on top of both.
    fn land(&mut self, sheet: &mut Sheet) {
        let flights: Vec<Flight> = self.painter.flights.values().copied().collect();
        for flight in flights {
            for (id, place, alpha) in flight.now(self.painter.progress) {
                let Some(layer) = self.painter.layers.get_mut(&id) else { continue };
                let [_, _, w, h, ..] = layer.place;
                if w <= 0.0 || h <= 0.0 {
                    continue;
                }
                let (across, down) = (place[2] / w, place[3] / h);
                let (sx, sy) = match flight.way {
                    Way::Picture => (across, down),
                    Way::Words => (down, down),
                    Way::Grown => (across, across),
                };
                let y = if flight.way == Way::Grown { place[1] + (place[3] - h * sy) / 2.0 } else { place[1] };
                let place = [place[0], y, w, h, 0.0, 0.0, sx, sy, 0.0, 0.0, alpha, 0.0, 0.0];
                if layer.place != place {
                    (layer.place, layer.replace) = (place, true);
                }
                self.use_layer(id, sheet);
            }
        }
    }

    /// The frame as the host reads it: when the next one is due, new outlines, what is gone, what changed.
    pub fn encode(&mut self, wants_back: bool) {
        let frame = self.frame;
        // 0: a frame at once; otherwise in so many milliseconds, or -1 for none until something happens.
        let next = match self.wake {
            _ if self.busy || self.again => 0,
            Some(at) => ((at - self.now) * 1000.0).ceil().max(1.0) as i32,
            None => -1,
        };
        let gone_texts = std::mem::take(&mut self.texts.gone);
        let orders = std::mem::take(&mut self.orders);
        let p = &mut self.painter;
        let out = &mut p.out;
        out.clear();
        out.push(next as u32);
        out.push(u32::from(wants_back));
        out.push(p.outlines.len() as u32);
        for outline in p.outlines.drain(..) {
            out.push(outline.number() as u32);
            let at = out.len();
            out.push(0);
            steps(out, &outline.steps());
            out[at] = (out.len() - at - 1) as u32;
        }
        let gone = &mut p.gone;
        let free = &mut p.free;
        p.layers.retain(|_, layer| {
            let stays = layer.used == frame;
            if !stays {
                gone.push(layer.number);
                free.push(layer.number);
            }
            stays
        });
        out.push(gone_texts.len() as u32);
        out.extend(gone_texts.iter().map(|&id| id as u32));
        out.push(gone.len() as u32);
        out.extend(gone.drain(..).map(|n| n as u32));
        let at = out.len();
        out.push(0);
        for layer in p.layers.values_mut().filter(|l| l.redraw) {
            out[at] += 1;
            out.push(layer.number as u32);
            out.push(layer.ops.len() as u32);
            out.extend_from_slice(&layer.ops);
            layer.redraw = false;
        }
        let at = out.len();
        out.push(0);
        for layer in p.layers.values_mut().filter(|l| l.replace) {
            out[at] += 1;
            out.push(layer.number as u32);
            floats(out, &layer.place);
            layer.replace = false;
        }
        out.push(p.layers.get(&ROOT).map_or(0, |l| l.number as u32));
        out.push(p.fields.len() as u32);
        for (id, place) in &p.fields {
            out.push(*id as u32);
            floats(out, place);
        }
        out.push(orders.len() as u32);
        for order in orders {
            let (kind, value) = match order {
                Order::Buzz(which) => (0, which as u32),
                Order::Focus(id) => (1, id as u32),
                Order::HideKeyboard => (2, 0),
                Order::Drop(id) => (3, id as u32),
                Order::Picture(layer) => (4, layer as u32),
            };
            out.extend([kind, value]);
        }
    }
}

impl Flight {
    /// Each of its looks: the layer, where it is now and how solid.
    fn now(&self, t: f32) -> Vec<(u64, [f32; 4], f32)> {
        match self.layers {
            [Some((from, a)), Some((to, b))] => {
                let at = [0, 1, 2, 3].map(|i| a[i] + (b[i] - a[i]) * t);
                if from == to || self.way == Way::Picture {
                    // The same picture: the one it becomes is enough.
                    vec![(to, at, 1.0)]
                } else {
                    vec![(from, at, 1.0 - t), (to, at, t)]
                }
            }
            _ => Vec::new(),
        }
    }
}
