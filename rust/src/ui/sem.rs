//! What a screen reader, a keyboard and the tests see: the pieces that say or do something, with the words inside them
//! put together, as Compose merged them.

use super::build::{Axis, Kind, NONE, Ui};
use super::hash::Keys;
use super::style::Role;
use super::{App, hash};
use crate::wire::Answer;

/// One thing a screen reader can stop at.
#[derive(Clone, Default, Debug)]
pub struct Said {
    pub id: u64,
    /// The thing it is in, by its place in the list.
    pub parent: Option<usize>,
    /// The part of it that shows, in the window.
    pub place: [f32; 4],
    pub text: String,
    pub label: Option<String>,
    pub role: Role,
    pub heading: bool,
    pub clicks: bool,
    pub holds: bool,
    pub selected: Option<bool>,
    pub checked: Option<bool>,
    pub disabled: bool,
    pub live: bool,
    pub click: Option<String>,
    pub long_click: Option<String>,
    pub actions: Vec<String>,
    pub range: Option<(f32, f32, f32)>,
    /// Scrolls across or down, and whether it can go back and on.
    pub scrolls: Option<(Axis, bool, bool)>,
    pub field: Option<i32>,
}

impl Said {
    /// Android keeps a thing's focus by a number; the same piece always has the same one.
    pub fn number(&self) -> i32 {
        number(self.id)
    }
}

pub fn number(id: u64) -> i32 {
    ((id ^ id >> 32) & 0x7FFF_FFFF) as i32
}

#[derive(Clone, Copy)]
struct Spot {
    x: f32,
    y: f32,
    scale: f32,
    /// What can be seen: left, top, right, bottom.
    seen: [f32; 4],
}

impl Ui {
    /// Everything on screen that says or does something, in reading order.
    pub fn said(&self) -> Vec<Said> {
        let mut out = Vec::new();
        if !self.nodes.is_empty() {
            let spot = Spot { x: 0.0, y: 0.0, scale: 1.0, seen: [0.0, 0.0, self.env.w, self.env.h] };
            self.say(0, spot, None, None, &mut out);
        }
        out
    }

    fn say(&self, ix: u32, spot: Spot, parent: Option<usize>, into: Option<usize>, out: &mut Vec<Said>) {
        let n = &self.nodes[ix as usize];
        let means = n.s.means.as_deref();
        let moved = n.s.moved.unwrap_or_default();
        if means.is_some_and(|m| m.hidden) || moved.alpha <= 0.0 {
            return;
        }
        let mut spot = spot;
        spot.x += (n.x + moved.x + moved.pivot.0 * n.w * (1.0 - moved.scale)) * spot.scale;
        spot.y += (n.y + moved.y + moved.pivot.1 * n.h * (1.0 - moved.scale_y)) * spot.scale;
        spot.scale *= moved.scale;
        let whole = [spot.x, spot.y, spot.x + n.w * spot.scale, spot.y + n.h * spot.scale];
        let seen = [whole[0].max(spot.seen[0]), whole[1].max(spot.seen[1]), whole[2].min(spot.seen[2]), whole[3].min(spot.seen[3])];
        if n.s.clip {
            if seen[2] <= seen[0] || seen[3] <= seen[1] {
                return;
            }
            spot.seen = seen;
        }
        let shows = seen[2] > seen[0] && seen[3] > seen[1];
        let touch = n.s.touch.as_deref();
        let (clicks, holds) = touch.map_or((false, false), |t| (t.click.is_some(), t.long_click.is_some()));
        let scrolls = match &n.kind {
            Kind::Scroll { axis } => Some((*axis, self.can_scroll(n.id, *axis, -1.0), self.can_scroll(n.id, *axis, 1.0))),
            Kind::Placed => {
                let axis = if self.known::<super::lists::Paged>(n.id).is_some() { Axis::X } else { Axis::Y };
                Some((axis, self.can_scroll(n.id, axis, -1.0), self.can_scroll(n.id, axis, 1.0)))
            }
            _ => None,
        };
        let field = if let Kind::Field { id, .. } = &n.kind { Some(*id) } else { None };
        let words = if let Kind::Text { words, .. } = &n.kind { Some(words.text.as_str()) } else { None };
        let named = means.is_some_and(|m| m.label.is_some() || m.role != Role::None || !m.actions.is_empty() || m.range.is_some());
        // A piece that does something gathers the words inside it; words on their own stand alone.
        let own = shows && (clicks || holds || scrolls.is_some() || field.is_some() || named || (words.is_some() && into.is_none()));
        let (mut parent, mut into) = (parent, into);
        if own {
            let m = means.cloned().unwrap_or_default();
            out.push(Said {
                id: n.id,
                parent,
                place: [seen[0], seen[1], seen[2] - seen[0], seen[3] - seen[1]],
                text: words.unwrap_or_default().to_owned(),
                label: m.label,
                role: m.role,
                heading: m.heading,
                clicks: clicks && !m.disabled,
                holds,
                selected: m.selected,
                checked: m.checked,
                disabled: m.disabled,
                live: m.live,
                click: m.click,
                long_click: m.long_click,
                actions: m.actions.into_iter().map(|(name, _)| name).collect(),
                range: m.range.map(|(at, from, to, _)| (at, from, to)),
                scrolls,
                field,
            });
            let me = out.len() - 1;
            if scrolls.is_some() {
                (parent, into) = (Some(me), None);
            } else {
                into = Some(me);
            }
        } else if let Some(into) = into {
            let said = &mut out[into];
            if let Some(words) = words.filter(|w| !w.is_empty() && shows) {
                if !said.text.is_empty() {
                    said.text.push_str(", ");
                }
                said.text.push_str(words);
            }
            if let Some(m) = means {
                said.heading |= m.heading;
                said.live |= m.live;
                said.selected = said.selected.or(m.selected);
            }
        }
        // Behind a sheet, nothing is there for a screen reader.
        let mut piece = n.first;
        let mut from = piece;
        while piece != NONE {
            if self.nodes[piece as usize].s.covers {
                from = piece;
            }
            piece = self.nodes[piece as usize].next;
        }
        let mut piece = from;
        while piece != NONE {
            self.say(piece, spot, parent, into, out);
            piece = self.nodes[piece as usize].next;
        }
    }

    /// [Self::said] as the host reads it.
    pub fn tell(&self) -> Vec<u8> {
        let said = self.said();
        let optional = |b: Option<bool>| b.map(i64::from);
        let places = |place: &[f32; 4]| place.map(|v| v.round() as i64);
        Answer::default()
            .list(&said, |out, s| {
                let [x, y, w, h] = places(&s.place);
                let out = out.long(i64::from(s.number())).long(s.parent.map(|p| i64::from(said[p].number())));
                let out = out.long(x).long(y).long(w).long(h).text(Some(&s.text)).text(s.label.as_deref()).long(s.role as i64);
                let out = out.flag(s.heading).flag(s.clicks).flag(s.holds).long(optional(s.selected)).long(optional(s.checked));
                let out = out.flag(s.disabled).flag(s.live).text(s.click.as_deref()).text(s.long_click.as_deref());
                let out = out.list(&s.actions, |out, a| out.text(Some(a)));
                let thousandths = |v: f32| (v * 1000.0) as i64;
                let out = out.list(&s.range.map_or(vec![], |(a, b, c)| vec![a, b, c]), |out, v| out.long(thousandths(*v)));
                let scrolls = s.scrolls.map(|(axis, back, on)| i64::from(axis == Axis::X) << 2 | i64::from(back) << 1 | i64::from(on));
                out.long(scrolls).long(s.field.map(i64::from))
            })
            .0
    }

    fn find_number(&self, which: i32) -> Option<u64> {
        self.nodes.iter().map(|n| n.id).find(|&id| number(id) == which)
    }

    /// What a screen reader asks for.
    pub fn answer(&mut self, app: &mut App, which: i32, wish: Wish) -> bool {
        let Some(id) = self.find_number(which) else { return false };
        match wish {
            Wish::Click => self.tap(app, id, false),
            Wish::LongClick => self.tap(app, id, true),
            Wish::Action(i) => {
                let act = self.nodes.iter().find(|n| n.id == id).and_then(|n| n.s.means.as_ref()?.actions.get(i).cloned());
                let Some((_, act)) = act else { return false };
                (act.0)(app, self);
                self.busy = true;
                true
            }
            Wish::Scroll(on) => {
                let Some(n) = self.nodes.iter().find(|n| n.id == id) else { return false };
                let (w, h) = (n.w, n.h);
                let axis = match &n.kind {
                    Kind::Scroll { axis } => *axis,
                    _ if self.known::<super::lists::Paged>(id).is_some() => Axis::X,
                    _ => Axis::Y,
                };
                let sign = if on { 1.0 } else { -1.0 };
                if !self.can_scroll(id, axis, sign) {
                    return false;
                }
                let now = self.now;
                if let Some((_, paged)) = self.paged(id) {
                    let to = (paged.at(now).round() + sign).clamp(0.0, paged.count as f32 - 1.0);
                    paged.go(to as usize, now);
                } else {
                    let up = self.known::<super::lists::Listed>(id).is_some_and(|l| l.up);
                    let by = if axis == Axis::X { w } else { h } * 0.8 * sign;
                    self.scroll_by(id, if up { -by } else { by }, up);
                }
                self.busy = true;
                true
            }
            Wish::Set(value) => {
                let set = self.nodes.iter().find(|n| n.id == id).and_then(|n| n.s.means.as_ref()?.range.as_ref().map(|r| r.3.clone()));
                let Some(set) = set else { return false };
                set(app, self, value);
                self.busy = true;
                true
            }
        }
    }

    /// Two pieces with the same number would share a screen reader's focus.
    pub fn numbers_are_unique(&self) -> bool {
        let mut seen = Keys::default();
        self.said().iter().all(|s| seen.insert(hash::add(0, s.number() as u64)))
    }
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Wish {
    Click,
    LongClick,
    Action(usize),
    /// On, or back.
    Scroll(bool),
    Set(f32),
}
