//! Motion: springs solved exactly for any moment, so a late frame lands where it should, and Android's own fling curve.

use std::f32::consts::E;

/// Seconds since the app started.
pub type Time = f64;

/// How something gets from one value to another.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Spec {
    Spring {
        damping: f32,
        stiffness: f32,
    },
    /// The same speed all the way, in seconds.
    Linear(f32),
    /// Quick first, easing in to the end, in seconds.
    EaseOut(f32),
}

const fn spring(damping: f32, stiffness: f32) -> Spec {
    Spec::Spring { damping, stiffness }
}

impl Spec {
    // Material 3 Expressive's springs (ADR-009): with bounce for places and sizes, without for colour and opacity.
    pub const FAST: Spec = spring(0.6, 800.0);
    pub const DEFAULT: Spec = spring(0.8, 380.0);
    pub const SLOW: Spec = spring(0.8, 200.0);
    pub const FAST_FADE: Spec = spring(1.0, 3800.0);
    pub const FADE: Spec = spring(1.0, 1600.0);
    /// Screens and what flies between them (ADR-007): no bounce.
    pub const SCREEN: Spec = spring(1.0, 300.0);
    /// A sheet, a menu or a viewer appearing: quick, with a little give.
    pub const ENTRANCE: Spec = spring(0.82, 420.0);
    /// Falling back to where it was.
    pub const RETURN: Spec = spring(1.0, 1500.0);
    pub const PAGE: Spec = spring(1.0, 400.0);
    pub const LOW_BOUNCE: Spec = spring(0.75, 1500.0);
}

/// One number on its way to another. It can be caught and sent elsewhere at any moment without a jump in speed.
#[derive(Clone, Copy, Debug)]
pub struct Motion {
    from: f32,
    speed: f32,
    pub target: f32,
    since: Time,
    spec: Spec,
    /// What counts as having arrived: a hundredth for shares of one, half a pixel for places.
    near: f32,
    done: bool,
}

impl Motion {
    pub fn at(value: f32) -> Motion {
        Motion { from: value, speed: 0.0, target: value, since: 0.0, spec: Spec::DEFAULT, near: 0.001, done: true }
    }

    pub fn pixels(value: f32) -> Motion {
        Motion { near: 0.25, ..Motion::at(value) }
    }

    pub fn snap(&mut self, value: f32) {
        *self = Motion { near: self.near, ..Motion::at(value) };
    }

    pub fn go(&mut self, target: f32, spec: Spec, now: Time) {
        let speed = self.speed_at(now);
        self.throw(target, speed, spec, now);
    }

    /// [go], starting at a finger's speed.
    pub fn throw(&mut self, target: f32, speed: f32, spec: Spec, now: Time) {
        let from = self.value(now);
        *self = Motion { from, speed, target, since: now, spec, near: self.near, done: from == target && speed == 0.0 };
    }

    pub fn moving(&self) -> bool {
        !self.done
    }

    pub fn value(&self, now: Time) -> f32 {
        if self.done { self.target } else { self.solve(now).0 }
    }

    pub fn speed_at(&self, now: Time) -> f32 {
        if self.done { 0.0 } else { self.solve(now).1 }
    }

    /// Settles it once it has all but arrived. True while it still moves.
    pub fn tick(&mut self, now: Time) -> bool {
        if !self.done {
            let (value, speed) = self.solve(now);
            let arrived = match self.spec {
                Spec::Linear(length) | Spec::EaseOut(length) => now - self.since >= f64::from(length),
                Spec::Spring { .. } => (value - self.target).abs() < self.near && speed.abs() < self.near * 60.0,
            };
            if arrived {
                self.snap(self.target);
            }
        }
        !self.done
    }

    fn solve(&self, now: Time) -> (f32, f32) {
        let t = (now - self.since).max(0.0) as f32;
        let gap = self.from - self.target;
        match self.spec {
            Spec::Linear(length) => {
                let share = (t / length).min(1.0);
                (self.from - gap * share, -gap / length)
            }
            Spec::EaseOut(length) => {
                let left = 1.0 - (t / length).min(1.0);
                (self.target + gap * left.powi(3), -3.0 * gap * left.powi(2) / length)
            }
            Spec::Spring { damping, stiffness } => {
                let pace = stiffness.sqrt();
                let decay = E.powf(-damping * pace * t);
                if damping >= 1.0 {
                    let b = self.speed + pace * gap;
                    let value = (gap + b * t) * decay;
                    (self.target + value, b * decay - pace * value)
                } else {
                    let swing = pace * (1.0 - damping * damping).sqrt();
                    let b = (self.speed + damping * pace * gap) / swing;
                    let (sin, cos) = (swing * t).sin_cos();
                    let value = decay * (gap * cos + b * sin);
                    (self.target + value, decay * swing * (b * cos - gap * sin) - damping * pace * value)
                }
            }
        }
    }
}

/// Where a list let go of at some speed comes to rest, and how it gets there: the curve of Android's `OverScroller`.
#[derive(Clone, Copy, Debug)]
pub struct Fling {
    since: Time,
    pub distance: f32,
    length: f32,
}

const FRICTION: f32 = 0.015;
const INFLEXION: f32 = 0.35;
const RATE: f32 = 2.358_201_8; // ln 0.78 / ln 0.9

impl Fling {
    /// [speed] in pixels a second, on a screen of [density] pixels to a dp.
    pub fn new(speed: f32, density: f32, now: Time) -> Option<Fling> {
        if speed.abs() < 1.0 {
            return None;
        }
        // Gravity, inches in a metre, and how much a finger's glass rubs.
        let drag = FRICTION * 9.806_65 * 39.37 * density * 160.0 * 0.84;
        let l = f64::from(INFLEXION * speed.abs() / drag).ln();
        let less_one = f64::from(RATE) - 1.0;
        let distance = f64::from(drag) * (f64::from(RATE) / less_one * l).exp();
        Some(Fling { since: now, distance: distance as f32 * speed.signum(), length: (l / less_one).exp() as f32 })
    }

    /// How far it has come, how fast it still goes, and whether it has come to rest.
    pub fn at(&self, now: Time) -> (f32, f32, bool) {
        let t = ((now - self.since) as f32 / self.length).clamp(0.0, 1.0);
        let (share, slope) = curve(t);
        (self.distance * share, self.distance * slope / self.length, t >= 1.0)
    }
}

/// `OverScroller`'s spline: how much of the way is done after [t] of the time, and the speed there.
fn curve(t: f32) -> (f32, f32) {
    const TENSION: (f32, f32) = (0.5 * INFLEXION, 1.0 - (1.0 - INFLEXION));
    let (p1, p2) = TENSION;
    // Solve the time curve for its parameter, then read the distance there.
    let (mut low, mut high) = (0.0f32, 1.0f32);
    for _ in 0..18 {
        let x = (low + high) / 2.0;
        let at = 3.0 * x * (1.0 - x) * ((1.0 - x) * p1 + x * p2) + x * x * x;
        if at > t { high = x } else { low = x }
    }
    let x = (low + high) / 2.0;
    let y = 3.0 * x * (1.0 - x) * ((1.0 - x) * START + x * END) + x * x * x;
    let dy = 3.0 * (1.0 - x).powi(2) * START + 6.0 * x * (1.0 - x) * (END - START) + 3.0 * x * x * (1.0 - END);
    let dx = 3.0 * (1.0 - x).powi(2) * p1 + 6.0 * x * (1.0 - x) * (p2 - p1) + 3.0 * x * x * (1.0 - p2);
    (y, if dx > 0.0 { dy / dx } else { 0.0 })
}

const START: f32 = 0.5;
const END: f32 = 1.0;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_spring_arrives_and_then_rests() {
        for spec in [Spec::FAST, Spec::DEFAULT, Spec::SLOW, Spec::SCREEN, Spec::FADE, Spec::Linear(0.4), Spec::EaseOut(0.2)] {
            let mut m = Motion::at(0.0);
            m.go(1.0, spec, 0.0);
            let mut t = 0.0;
            while m.tick(t) {
                t += 1.0 / 60.0;
                assert!(t < 2.0, "{spec:?} never settles");
            }
            assert_eq!(m.value(t), 1.0);
        }
    }

    #[test]
    fn a_screen_never_overshoots_and_a_button_does() {
        let highest = |spec| {
            let mut m = Motion::at(0.0);
            m.go(1.0, spec, 0.0);
            (0..120).map(|i| m.value(f64::from(i) / 120.0)).fold(0.0, f32::max)
        };
        assert!(highest(Spec::SCREEN) <= 1.0);
        assert!(highest(Spec::FAST) > 1.02);
    }

    #[test]
    fn catching_it_half_way_keeps_its_place_and_speed() {
        for spec in [Spec::FAST, Spec::SCREEN] {
            let mut m = Motion::at(0.0);
            m.go(100.0, spec, 0.0);
            let (place, speed) = (m.value(0.05), m.speed_at(0.05));
            m.go(0.0, spec, 0.05);
            assert!((m.value(0.05) - place).abs() < 0.01);
            assert!((m.speed_at(0.05) - speed).abs() < 0.5);
        }
    }

    #[test]
    fn speed_is_the_slope_of_the_place() {
        for spec in [Spec::FAST, Spec::SCREEN] {
            let mut m = Motion::at(0.0);
            m.throw(50.0, 300.0, spec, 0.0);
            let slope = (m.value(0.0305) - m.value(0.0295)) / 0.001;
            assert!((slope - m.speed_at(0.03)).abs() < 2.0, "{spec:?}");
        }
    }

    #[test]
    fn a_fling_starts_at_the_fingers_speed_and_stops_where_it_said() {
        let f = Fling::new(4000.0, 2.625, 0.0).unwrap();
        let (place, _, resting) = f.at(0.01);
        assert!((place / 0.01 / 4000.0 - 1.0).abs() < 0.15, "{place}");
        assert!(!resting);
        let (place, speed, resting) = f.at(10.0);
        assert!(resting && (place - f.distance).abs() < 1.0 && speed.abs() < 200.0);
        assert!(Fling::new(-4000.0, 2.625, 0.0).unwrap().distance < 0.0);
        assert!(Fling::new(0.0, 2.625, 0.0).is_none());
    }
}
