//! Outlines: the icons, the scalloped shapes of faces and the code ticket, as moves, lines and curves.

use super::icons::{Icon, LINES};
use super::style::Scallop;
use std::f32::consts::{PI, TAU};

/// One step of an outline, as it is written for the host: its number, then its points.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Step {
    Move(f32, f32),
    Line(f32, f32),
    Curve([f32; 6]),
    Close,
}

/// An outline the host makes once and keeps, by number.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Outline {
    /// In a box of 24 by 24.
    Icon(Icon),
    /// In a box of 1 by 1.
    Scallop(Scallop),
}

impl Outline {
    pub fn number(self) -> i32 {
        match self {
            Outline::Scallop(s) => s as i32,
            Outline::Icon(icon) => 8 + icon as i32,
        }
    }

    pub fn steps(self) -> Vec<Step> {
        match self {
            // Each line of an icon is a path of its own.
            Outline::Icon(icon) => LINES[icon as usize].split('|').flat_map(parse).collect(),
            Outline::Scallop(s) => scalloped(s),
        }
    }
}

/// A circle whose radius waves as it goes round, touching all four sides of its box.
fn scalloped(shape: Scallop) -> Vec<Step> {
    const POINTS: usize = 96;
    let (lobes, depth) = shape.waves();
    let raw: Vec<(f32, f32)> = (0..POINTS)
        .map(|i| {
            let a = TAU * i as f32 / POINTS as f32;
            let r = 1.0 + depth * (lobes * a).cos();
            (r * a.cos(), r * a.sin())
        })
        .collect();
    let reach = raw.iter().fold(0.0f32, |most, (x, y)| most.max(x.abs()).max(y.abs()));
    let mut steps: Vec<Step> = raw.iter().map(|(x, y)| Step::Line(0.5 + x / reach / 2.0, 0.5 + y / reach / 2.0)).collect();
    if let Step::Line(x, y) = steps[0] {
        steps[0] = Step::Move(x, y);
    }
    steps.push(Step::Close);
    steps
}

/// A [w] by [h] card with round corners and half a circle cut out of the middle of either side.
pub fn ticket(w: f32, h: f32, corner: f32, notch: f32) -> Vec<Step> {
    let (c, n, y) = (corner.min(h / 2.0), notch, h / 2.0);
    let mut out = vec![Step::Move(c, 0.0), Step::Line(w - c, 0.0)];
    arc(&mut out, (w - c, c), c, -PI / 2.0, PI / 2.0);
    out.push(Step::Line(w, y - n));
    arc(&mut out, (w, y), n, -PI / 2.0, -PI);
    out.push(Step::Line(w, h - c));
    arc(&mut out, (w - c, h - c), c, 0.0, PI / 2.0);
    out.push(Step::Line(c, h));
    arc(&mut out, (c, h - c), c, PI / 2.0, PI / 2.0);
    out.push(Step::Line(0.0, y + n));
    arc(&mut out, (0.0, y), n, PI / 2.0, -PI);
    out.push(Step::Line(0.0, c));
    arc(&mut out, (c, c), c, PI, PI / 2.0);
    out.push(Step::Close);
    out
}

/// The outline of a box with round corners in dashes [dash] long and as far apart.
pub fn dashed([x, y, w, h]: [f32; 4], [tl, tr, br, bl]: [f32; 4], dash: f32) -> Vec<Vec<Step>> {
    let mut line = vec![(x + tl, y)];
    let mut turn = |cx: f32, cy: f32, r: f32, from: f32| {
        for i in 0..=8 {
            let (sin, cos) = (from + PI / 16.0 * i as f32).sin_cos();
            line.push((cx + r * cos, cy + r * sin));
        }
    };
    turn(x + w - tr, y + tr, tr, -PI / 2.0);
    turn(x + w - br, y + h - br, br, 0.0);
    turn(x + bl, y + h - bl, bl, PI / 2.0);
    turn(x + tl, y + tl, tl, PI);
    let (mut out, mut now, mut on, mut left) = (Vec::new(), vec![Step::Move(line[0].0, line[0].1)], true, dash);
    for pair in line.windows(2) {
        let ((mut ax, mut ay), (bx, by)) = (pair[0], pair[1]);
        loop {
            let long = (bx - ax).hypot(by - ay);
            if long < left {
                left -= long;
                if on {
                    now.push(Step::Line(bx, by));
                }
                break;
            }
            let share = left / long;
            (ax, ay) = (ax + (bx - ax) * share, ay + (by - ay) * share);
            if on {
                now.push(Step::Line(ax, ay));
                out.push(std::mem::take(&mut now));
            } else {
                now = vec![Step::Move(ax, ay)];
            }
            (on, left) = (!on, dash);
        }
    }
    if on && now.len() > 1 {
        out.push(now);
    }
    out
}

/// A piece of a circle, as curves of a quarter turn at most.
fn arc(out: &mut Vec<Step>, (cx, cy): (f32, f32), r: f32, from: f32, turn: f32) {
    let pieces = (turn.abs() / (PI / 2.0) - 0.001).ceil().max(1.0);
    let step = turn / pieces;
    let k = 4.0 / 3.0 * (step / 4.0).tan();
    for i in 0..pieces as usize {
        let (s0, c0) = (from + step * i as f32).sin_cos();
        let (s1, c1) = (from + step * (i + 1) as f32).sin_cos();
        out.push(Step::Curve([
            cx + r * (c0 - k * s0),
            cy + r * (s0 + k * c0),
            cx + r * (c1 + k * s1),
            cy + r * (s1 - k * c1),
            cx + r * c1,
            cy + r * s1,
        ]));
    }
}

/// Reads the commands Lucide's icons use, out of SVG's.
fn parse(d: &str) -> Vec<Step> {
    let mut read = Numbers(d.as_bytes());
    let mut out = Vec::new();
    let (mut x, mut y, mut start) = (0.0f32, 0.0f32, (0.0f32, 0.0f32));
    // The last curve's second handle, for the ones that carry on from it.
    let mut handle = None;
    let mut command = b'M';
    while let Some(next) = read.command(command) {
        command = next;
        let relative = command.is_ascii_lowercase();
        let (ox, oy) = if relative { (x, y) } else { (0.0, 0.0) };
        let mut mirrored = None;
        match command.to_ascii_uppercase() {
            b'M' => {
                (x, y) = (ox + read.number(), oy + read.number());
                start = (x, y);
                out.push(Step::Move(x, y));
                // More pairs after a move are lines.
                command = if relative { b'l' } else { b'L' };
            }
            b'L' => {
                (x, y) = (ox + read.number(), oy + read.number());
                out.push(Step::Line(x, y));
            }
            b'H' => {
                x = ox + read.number();
                out.push(Step::Line(x, y));
            }
            b'V' => {
                y = oy + read.number();
                out.push(Step::Line(x, y));
            }
            b'C' | b'S' => {
                let (x1, y1) = if command.eq_ignore_ascii_case(&b'C') {
                    (ox + read.number(), oy + read.number())
                } else {
                    handle.map_or((x, y), |(hx, hy): (f32, f32)| (2.0 * x - hx, 2.0 * y - hy))
                };
                let (x2, y2) = (ox + read.number(), oy + read.number());
                (x, y) = (ox + read.number(), oy + read.number());
                mirrored = Some((x2, y2));
                out.push(Step::Curve([x1, y1, x2, y2, x, y]));
            }
            b'A' => {
                let (rx, ry, turned) = (read.number(), read.number(), read.number());
                debug_assert!(turned == 0.0 || rx == ry);
                let (large, sweep) = (read.flag(), read.flag());
                let to = (ox + read.number(), oy + read.number());
                elliptic(&mut out, (x, y), to, rx, ry, large, sweep);
                (x, y) = to;
            }
            _ => {
                (x, y) = start;
                out.push(Step::Close);
            }
        }
        handle = mirrored;
    }
    out
}

/// SVG's arc between two points: finds its centre, then goes round it.
fn elliptic(out: &mut Vec<Step>, from: (f32, f32), to: (f32, f32), rx: f32, ry: f32, large: bool, sweep: bool) {
    if from == to {
        return;
    }
    let (hx, hy) = ((from.0 - to.0) / 2.0 / rx, (from.1 - to.1) / 2.0 / ry);
    let half = hx.hypot(hy);
    let grow = half.max(1.0);
    let (hx, hy) = (hx / grow, hy / grow);
    let away = ((1.0 - hx * hx - hy * hy).max(0.0) / (hx * hx + hy * hy)).sqrt() * if large == sweep { -1.0 } else { 1.0 };
    let (ux, uy) = (away * hy, -away * hx);
    let (rx, ry) = (rx * grow, ry * grow);
    let center = ((from.0 + to.0) / 2.0 + ux * rx, (from.1 + to.1) / 2.0 + uy * ry);
    let begin = (hy - uy).atan2(hx - ux);
    let mut turn = (-hy - uy).atan2(-hx - ux) - begin;
    if sweep && turn < 0.0 {
        turn += TAU;
    } else if !sweep && turn > 0.0 {
        turn -= TAU;
    }
    let at = out.len();
    arc(out, (0.0, 0.0), 1.0, begin, turn);
    for step in &mut out[at..] {
        if let Step::Curve(p) = step {
            for i in 0..3 {
                p[2 * i] = center.0 + p[2 * i] * rx;
                p[2 * i + 1] = center.1 + p[2 * i + 1] * ry;
            }
        }
    }
}

struct Numbers<'a>(&'a [u8]);

impl Numbers<'_> {
    fn skip(&mut self) {
        while let [b' ' | b',', rest @ ..] = self.0 {
            self.0 = rest;
        }
    }

    /// The next command, or [last] again when numbers follow without one.
    fn command(&mut self, last: u8) -> Option<u8> {
        self.skip();
        let &first = self.0.first()?;
        if first.is_ascii_alphabetic() {
            self.0 = &self.0[1..];
            return Some(first);
        }
        Some(last)
    }

    fn flag(&mut self) -> bool {
        self.skip();
        let on = self.0.first() == Some(&b'1');
        self.0 = self.0.get(1..).unwrap_or_default();
        on
    }

    fn number(&mut self) -> f32 {
        self.skip();
        let mut end = 0;
        let mut dot = false;
        for (i, &b) in self.0.iter().enumerate() {
            match b {
                b'0'..=b'9' => {}
                b'-' if i == 0 => {}
                b'.' if !dot => dot = true,
                _ => break,
            }
            end = i + 1;
        }
        let (number, rest) = self.0.split_at(end);
        self.0 = rest;
        std::str::from_utf8(number).ok().and_then(|n| n.parse().ok()).unwrap_or(0.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn points(steps: &[Step]) -> Vec<(f32, f32)> {
        steps
            .iter()
            .flat_map(|s| match s {
                Step::Move(x, y) | Step::Line(x, y) => vec![(*x, *y)],
                Step::Curve(p) => vec![(p[4], p[5])],
                Step::Close => vec![],
            })
            .collect()
    }

    #[test]
    fn every_icon_stays_in_its_box() {
        for lines in LINES {
            let steps: Vec<Step> = lines.split('|').flat_map(parse).collect();
            assert!(matches!(steps[0], Step::Move(..)), "{lines}");
            for (x, y) in points(&steps) {
                assert!((0.9..=23.1).contains(&x) && (0.9..=23.1).contains(&y), "{lines}: {x} {y}");
            }
        }
    }

    #[test]
    fn arcs_end_where_they_say() {
        let steps = parse("M10 10a3 3 0 1 0 4 0A2 2 0 0 1 10 10Z");
        let p = points(&steps);
        assert!(p.iter().any(|(x, y)| (x - 14.0).abs() < 0.01 && (y - 10.0).abs() < 0.01));
        let (x, y) = p[p.len() - 1];
        assert!((x - 10.0).abs() < 0.01 && (y - 10.0).abs() < 0.01);
    }

    #[test]
    fn a_face_touches_every_side_of_its_box() {
        for s in [Scallop::Cookie, Scallop::Clover, Scallop::Sunny, Scallop::Burst] {
            let p = points(&scalloped(s));
            let most = p.iter().fold(0.0f32, |m, (x, y)| m.max(*x).max(*y));
            assert!((most - 1.0).abs() < 0.001 && p.iter().all(|(x, y)| *x >= -0.001 && *y >= -0.001));
        }
    }

    #[test]
    fn a_ticket_is_bitten_on_both_sides() {
        let p = points(&ticket(300.0, 120.0, 20.0, 10.0));
        assert!(p.iter().any(|(x, y)| (x - 290.0).abs() < 0.01 && (y - 60.0).abs() < 0.01), "{p:?}");
        assert!(p.iter().any(|(x, y)| (x - 10.0).abs() < 0.01 && (y - 60.0).abs() < 0.01), "{p:?}");
    }
}
