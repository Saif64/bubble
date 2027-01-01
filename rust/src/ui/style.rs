//! What a piece of the screen looks like and how it takes its place. Sizes are in the mockups' dp: the screens' own
//! scale ([`super::Env`]) turns them into pixels.

use super::color::Color;
use super::input::Drag;
use super::{Act, App, Ui};
use std::rc::Rc;

/// A size as drawn on the v2 canvas, which is 390pt wide.
pub const fn pt(size: f32) -> f32 {
    size / 1.3
}

pub const FULL: f32 = f32::INFINITY;

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Len {
    /// As big as what's inside.
    Wrap,
    Dp(f32),
    /// Exactly this many pixels.
    Px(f32),
    /// This share of the room there is.
    Share(f32),
}

/// Along a row or column.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Main {
    Start,
    Center,
    End,
    Between,
    Around,
}

/// Across a row or column.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Cross {
    Start,
    Center,
    End,
    /// Every child as tall (or wide) as the biggest.
    Stretch,
    /// Texts of a row on one line.
    Baseline,
}

/// Left, top, right, bottom.
#[derive(Clone, Copy, PartialEq, Debug, Default)]
pub struct Edges {
    pub l: f32,
    pub t: f32,
    pub r: f32,
    pub b: f32,
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Shape {
    Rect,
    /// Top left, top right, bottom right, bottom left, in dp.
    Round([f32; 4]),
    /// As round as it gets: a circle, or a pill.
    Circle,
    /// A scalloped Material 3 Expressive shape, for faces.
    Scallop(Scallop),
    /// Round corners of the first size, and half a circle of the second cut out of either side.
    Ticket(f32, f32),
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Scallop {
    Cookie,
    Clover,
    Sunny,
    Burst,
}

impl Scallop {
    /// The same shape for the same chat, so a face keeps its outline between visits.
    pub fn for_key(key: i64) -> Shape {
        Shape::Scallop([Scallop::Cookie, Scallop::Clover, Scallop::Sunny, Scallop::Burst][key.rem_euclid(4) as usize])
    }

    /// How many waves go round it, and how deep they are.
    pub fn waves(self) -> (f32, f32) {
        match self {
            Scallop::Cookie => (9.0, 0.07),
            Scallop::Clover => (4.0, 0.16),
            Scallop::Sunny => (8.0, 0.045),
            Scallop::Burst => (12.0, 0.05),
        }
    }
}

pub const fn round(radius: f32) -> Shape {
    Shape::Round([radius; 4])
}

#[derive(Clone, PartialEq, Debug)]
pub enum Fill {
    None,
    Solid(Color),
    Gradient(Gradient),
}

/// Colours with their places, 0 to 1.
#[derive(Clone, PartialEq, Debug)]
pub struct Gradient {
    pub kind: GradientKind,
    pub stops: Vec<(f32, Color)>,
}

/// Places are shares of the box they fill.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum GradientKind {
    Linear {
        from: (f32, f32),
        to: (f32, f32),
    },
    /// The radius is a share of the width.
    Radial {
        center: (f32, f32),
        radius: f32,
    },
    Sweep,
}

impl From<Color> for Fill {
    fn from(color: Color) -> Fill {
        if color.0 >> 24 == 0 { Fill::None } else { Fill::Solid(color) }
    }
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Shadow {
    pub blur: f32,
    pub down: f32,
    pub color: Color,
}

/// Moved, scaled or faded as it is drawn: nothing around it takes notice. Distances are in pixels.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Moved {
    pub x: f32,
    pub y: f32,
    pub scale: f32,
    pub scale_y: f32,
    pub alpha: f32,
    /// Further down by this share of its own height.
    pub sink: f32,
    /// The point that stays where it is, as shares of the box.
    pub pivot: (f32, f32),
    /// Nothing inside overlaps, so it can be faded piece by piece, without a layer of its own.
    pub flat: bool,
    /// Out of focus, by this many dp.
    pub blur: f32,
}

impl Default for Moved {
    fn default() -> Self {
        Moved { x: 0.0, y: 0.0, scale: 1.0, scale_y: 1.0, alpha: 1.0, sink: 0.0, pivot: (0.5, 0.5), flat: false, blur: 0.0 }
    }
}

#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Role {
    #[default]
    None,
    Button,
    Tab,
    Switch,
    Radio,
    Checkbox,
    Image,
    Slider,
}

pub type OnSeek = Rc<dyn Fn(&mut App, &mut Ui, f32)>;

/// Told a place in it, in pixels; true when the tap was meant for something there.
pub type OnPoint = Rc<dyn Fn(&mut App, &mut Ui, f32, f32) -> bool>;

/// What a screen reader is told about it.
#[derive(Clone, Default)]
pub struct Meaning {
    /// Said instead of the words inside.
    pub label: Option<String>,
    pub role: Role,
    pub heading: bool,
    pub selected: Option<bool>,
    pub checked: Option<bool>,
    pub disabled: bool,
    /// Said by itself when it changes.
    pub live: bool,
    /// Left out, with all that's inside.
    pub hidden: bool,
    /// Said before the things it is drawn over.
    pub first: bool,
    /// What a tap does, in a word.
    pub click: Option<String>,
    pub long_click: Option<String>,
    pub actions: Vec<(String, Act)>,
    /// A slider's place, its ends, and what setting it does.
    pub range: Option<(f32, f32, f32, OnSeek)>,
}

/// What it does when touched.
#[derive(Clone, Default)]
pub struct Touch {
    pub click: Option<Act>,
    pub long_click: Option<Act>,
    /// Gets a tap before [click] does.
    pub click_at: Option<OnPoint>,
    pub drags: Vec<Drag>,
    /// Takes every touch on it, so none reaches what's behind.
    pub solid: bool,
    /// Squashes a little under the finger.
    pub squash: bool,
    /// Shows no ripple.
    pub plain: bool,
}

#[derive(Clone)]
pub struct Style {
    pub w: Len,
    pub h: Len,
    pub min_w: f32,
    pub min_h: f32,
    pub max_w: f32,
    pub max_h: f32,
    /// Its share of a row's or column's free room, and whether it has to fill it.
    pub weight: f32,
    pub loose: bool,
    /// Takes the size its parent ends up with, and no part in deciding it.
    pub over: bool,
    /// Takes no room at all.
    pub afloat: bool,
    /// A sheet or a menu: what it lies on is not there for a screen reader.
    pub covers: bool,
    pub margin: Edges,
    pub pad: Edges,
    pub gap: f32,
    pub main: Main,
    pub cross: Cross,
    /// Its own place across its parent, or in a box: across, and down.
    pub own: Option<Cross>,
    pub own_y: Option<Cross>,
    pub bg: Fill,
    pub shape: Shape,
    /// Width in dp (0 is one pixel) and colour, drawn inside its edge.
    pub border: Option<(f32, Color)>,
    /// Dashes as long, and as far apart, as this many border widths.
    pub dashed: bool,
    pub shadow: Option<Shadow>,
    /// A light line under the top edge.
    pub shine: f32,
    pub clip: bool,
    /// Drawn over everything inside.
    pub tint: Color,
    /// Its top edge fades out: how deep, in dp, and how much, 0 to 1.
    pub melt: (f32, f32),
    pub moved: Option<Moved>,
    /// Opens downwards: it takes this share of its height, its bottom part showing first.
    pub unfold: f32,
    /// Drawn once and kept, so moving it costs nothing.
    pub kept: bool,
    pub hero: Option<u64>,
    pub grown: bool,
    /// A row that goes on below when it is full, this far apart.
    pub wraps: Option<f32>,
    pub touch: Option<Box<Touch>>,
    pub means: Option<Box<Meaning>>,
}

pub fn st() -> Style {
    Style {
        w: Len::Wrap,
        h: Len::Wrap,
        min_w: 0.0,
        min_h: 0.0,
        max_w: FULL,
        max_h: FULL,
        weight: 0.0,
        loose: false,
        over: false,
        afloat: false,
        covers: false,
        margin: Edges::default(),
        pad: Edges::default(),
        gap: 0.0,
        main: Main::Start,
        cross: Cross::Start,
        own: None,
        own_y: None,
        bg: Fill::None,
        shape: Shape::Rect,
        border: None,
        dashed: false,
        shadow: None,
        shine: 0.0,
        clip: false,
        tint: Color::CLEAR,
        melt: (0.0, 0.0),
        moved: None,
        unfold: 1.0,
        kept: false,
        hero: None,
        grown: false,
        wraps: None,
        touch: None,
        means: None,
    }
}

impl Style {
    pub fn wide(mut self) -> Self {
        self.w = Len::Share(1.0);
        self
    }

    pub fn tall(mut self) -> Self {
        self.h = Len::Share(1.0);
        self
    }

    pub fn full(self) -> Self {
        self.wide().tall()
    }

    pub fn w(mut self, dp: f32) -> Self {
        self.w = Len::Dp(dp);
        self
    }

    pub fn h(mut self, dp: f32) -> Self {
        self.h = Len::Dp(dp);
        self
    }

    pub fn size(self, dp: f32) -> Self {
        self.w(dp).h(dp)
    }

    pub fn share_w(mut self, share: f32) -> Self {
        self.w = Len::Share(share);
        self
    }

    pub fn px(mut self, w: f32, h: f32) -> Self {
        self.w = Len::Px(w);
        self.h = Len::Px(h);
        self
    }

    pub fn px_w(mut self, w: f32) -> Self {
        self.w = Len::Px(w);
        self
    }

    pub fn px_h(mut self, h: f32) -> Self {
        self.h = Len::Px(h);
        self
    }

    pub fn min_w(mut self, dp: f32) -> Self {
        self.min_w = dp;
        self
    }

    pub fn min_h(mut self, dp: f32) -> Self {
        self.min_h = dp;
        self
    }

    pub fn max_w(mut self, dp: f32) -> Self {
        self.max_w = dp;
        self
    }

    pub fn max_h(mut self, dp: f32) -> Self {
        self.max_h = dp;
        self
    }

    /// Fills its share of the room left in a row or column.
    pub fn grow(mut self) -> Self {
        self.weight = 1.0;
        self
    }

    /// At most the room left in a row, and no more than it needs.
    pub fn give(mut self) -> Self {
        self.weight = 1.0;
        self.loose = true;
        self
    }

    pub fn over(mut self) -> Self {
        self.over = true;
        self
    }

    pub fn afloat(mut self) -> Self {
        self.afloat = true;
        self
    }

    pub fn covers(mut self) -> Self {
        self.covers = true;
        self
    }

    pub fn m(mut self, l: f32, t: f32, r: f32, b: f32) -> Self {
        self.margin = Edges { l, t, r, b };
        self
    }

    pub fn mx(mut self, x: f32) -> Self {
        (self.margin.l, self.margin.r) = (x, x);
        self
    }

    pub fn my(mut self, y: f32) -> Self {
        (self.margin.t, self.margin.b) = (y, y);
        self
    }

    pub fn mt(mut self, t: f32) -> Self {
        self.margin.t = t;
        self
    }

    pub fn mb(mut self, b: f32) -> Self {
        self.margin.b = b;
        self
    }

    pub fn ml(mut self, l: f32) -> Self {
        self.margin.l = l;
        self
    }

    pub fn mr(mut self, r: f32) -> Self {
        self.margin.r = r;
        self
    }

    pub fn p(mut self, l: f32, t: f32, r: f32, b: f32) -> Self {
        self.pad = Edges { l, t, r, b };
        self
    }

    pub fn pad(self, all: f32) -> Self {
        self.p(all, all, all, all)
    }

    pub fn px2(mut self, x: f32, y: f32) -> Self {
        self.pad = Edges { l: x, t: y, r: x, b: y };
        self
    }

    pub fn pt(mut self, t: f32) -> Self {
        self.pad.t = t;
        self
    }

    pub fn pb(mut self, b: f32) -> Self {
        self.pad.b = b;
        self
    }

    pub fn gap(mut self, dp: f32) -> Self {
        self.gap = dp;
        self
    }

    pub fn main(mut self, main: Main) -> Self {
        self.main = main;
        self
    }

    pub fn cross(mut self, cross: Cross) -> Self {
        self.cross = cross;
        self
    }

    /// Centred across: the middle of a row, or of a column.
    pub fn mid(self) -> Self {
        self.cross(Cross::Center)
    }

    /// Centred both ways.
    pub fn center(self) -> Self {
        self.cross(Cross::Center).main(Main::Center)
    }

    pub fn own(mut self, cross: Cross) -> Self {
        self.own = Some(cross);
        self
    }

    /// Its place in a box, across and down.
    pub fn at(mut self, x: Cross, y: Cross) -> Self {
        (self.own, self.own_y) = (Some(x), Some(y));
        self
    }

    pub fn bg(mut self, fill: impl Into<Fill>) -> Self {
        self.bg = fill.into();
        self
    }

    pub fn shape(mut self, shape: Shape) -> Self {
        self.shape = shape;
        self
    }

    pub fn round(self, radius: f32) -> Self {
        self.shape(round(radius))
    }

    pub fn circle(self) -> Self {
        self.shape(Shape::Circle)
    }

    pub fn border(mut self, width: f32, color: Color) -> Self {
        self.border = Some((width, color));
        self
    }

    pub fn dashed(mut self) -> Self {
        self.dashed = true;
        self
    }

    pub fn shadow(mut self, blur: f32, down: f32, alpha: f32) -> Self {
        self.shadow = Some(Shadow { blur, down, color: Color::BLACK.with_alpha(alpha) });
        self
    }

    pub fn clip(mut self) -> Self {
        self.clip = true;
        self
    }

    pub fn tint(mut self, color: Color) -> Self {
        self.tint = color;
        self
    }

    pub fn melt(mut self, depth: f32, share: f32) -> Self {
        self.melt = (depth, share);
        self
    }

    pub fn moved(mut self, moved: Moved) -> Self {
        self.moved = Some(moved);
        self
    }

    pub fn alpha(self, alpha: f32) -> Self {
        if alpha >= 1.0 && self.moved.is_none() {
            return self;
        }
        let moved = self.moved.unwrap_or_default();
        self.moved(Moved { alpha: alpha.clamp(0.0, 1.0), ..moved })
    }

    pub fn unfold(mut self, share: f32) -> Self {
        self.unfold = share;
        self
    }

    pub fn kept(mut self) -> Self {
        self.kept = true;
        self
    }

    /// Flies to the thing with the same key on the next screen.
    /// A row that goes on below when it is full, [apart] under the line before.
    pub fn wraps(mut self, apart: f32) -> Self {
        self.wraps = Some(apart);
        self
    }

    /// A button that grows into the screen it opens, and that screen.
    pub fn grows(mut self, key: u64) -> Self {
        self.grown = true;
        self.hero(key)
    }

    pub fn hero(mut self, key: u64) -> Self {
        self.hero = Some(key);
        self
    }

    pub fn touch(&mut self) -> &mut Touch {
        self.touch.get_or_insert_default()
    }

    pub fn means(&mut self) -> &mut Meaning {
        self.means.get_or_insert_default()
    }

    pub fn click(mut self, act: impl Into<Act>) -> Self {
        self.touch().click = Some(act.into());
        self
    }

    pub fn long_click(mut self, label: &str, act: impl Into<Act>) -> Self {
        self.touch().long_click = Some(act.into());
        self.means().long_click = Some(label.to_owned());
        self
    }

    /// A button: says so, and squashes under the finger.
    pub fn press(self, act: impl Into<Act>) -> Self {
        self.click(act).role(Role::Button).squash()
    }

    pub fn squash(mut self) -> Self {
        self.touch().squash = true;
        self
    }

    /// Touches on it do nothing, and go nowhere else.
    pub fn solid(mut self) -> Self {
        self.touch().solid = true;
        self
    }

    /// No ripple under the finger.
    pub fn plain(mut self) -> Self {
        self.touch().plain = true;
        self
    }

    pub fn drag(mut self, drag: Drag) -> Self {
        self.touch().drags.push(drag);
        self
    }

    pub fn role(mut self, role: Role) -> Self {
        self.means().role = role;
        self
    }

    pub fn label(mut self, label: impl Into<String>) -> Self {
        self.means().label = Some(label.into());
        self
    }

    pub fn click_label(mut self, label: impl Into<String>) -> Self {
        self.means().click = Some(label.into());
        self
    }

    /// Said before the things it is drawn over, as a header is.
    pub fn first(mut self) -> Self {
        self.means().first = true;
        self
    }

    pub fn heading(mut self) -> Self {
        self.means().heading = true;
        self
    }

    pub fn selected(mut self, on: bool) -> Self {
        self.means().selected = Some(on);
        self
    }

    pub fn checked(mut self, on: bool) -> Self {
        self.means().checked = Some(on);
        self
    }

    /// Hidden from a screen reader.
    pub fn silent(mut self) -> Self {
        self.means().hidden = true;
        self
    }

    pub fn live(mut self) -> Self {
        self.means().live = true;
        self
    }

    pub fn action(mut self, label: &str, act: impl Into<Act>) -> Self {
        self.means().actions.push((label.to_owned(), act.into()));
        self
    }
}
