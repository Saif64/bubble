//! The pieces every screen is made of: buttons, faces, sheets, grouped rows.

use super::App;
use super::look::{RED, face_color, glyph_on, initial, words_on_bubble};
use crate::app::words;
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Action, Axis, Field, FieldKind, Fit, Ui};
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::input::{Drag, Phase};
use crate::ui::lists::Lay;
use crate::ui::style::{Cross, Main, Moved, OnSeek, Role, Shape, Style, pt, round, st};
use crate::ui::text::{Cut, Type, ty};
use crate::wire::Args;
use std::ops::Range;
use std::rc::Rc;

/// A size of type on the v2 canvas.
pub const fn sp(size: f32) -> f32 {
    size / 1.3
}

/// The raised surface every floating control sits on.
pub fn floating(ui: &Ui, s: Style) -> Style {
    let c = ui.look;
    // On white the black theme's shadow reads as a smudge, so the light theme uses a soft one.
    let mut s = s.shadow(18.0, 6.0, if c.light { 0.14 } else { 0.75 }).bg(c.surface).border(0.0, c.border);
    s.shine = 0.06;
    s
}

/// A frosted tile: a see-through tint with its light edge.
pub fn glass(ui: &Ui, s: Style, radius: f32) -> Style {
    s.round(radius).bg(ui.look.glass).border(0.0, ui.look.glass_edge)
}

/// A round floating button [size] big, in the middle of a 48dp one.
pub fn round_button(ui: &mut Ui, icon: Icon, label: &str, size: f32, icon_size: f32, s: Style, act: impl Into<Act>) {
    round_button_in(ui, ui.look.accent, (icon, icon_size), label, size, s, act);
}

/// [icon] comes with its size.
pub fn round_button_in(ui: &mut Ui, color: Color, icon: (Icon, f32), label: &str, size: f32, s: Style, act: impl Into<Act>) {
    let around = ((48.0 - size) / 2.0).max(0.0);
    small_button(ui, color, icon, label, size, s.m(around, around, around, around), act);
}

/// The button alone: a finger beside it still finds it.
pub fn small_button(ui: &mut Ui, color: Color, (icon, big): (Icon, f32), label: &str, size: f32, s: Style, act: impl Into<Act>) {
    let s = floating(ui, s.size(size).circle()).click(act).role(Role::Button).label(label).click_label(label).center();
    ui.stack(s, |ui| ui.icon(icon, big, color, st()));
}

/// The floating pill with words on it, 38dp high.
pub fn pill(ui: &mut Ui, words: &str, look: Type, s: Style, act: impl Into<Act>) {
    let s = floating(ui, s.h(38.0).round(19.0).px2(14.0, 0.0).mid()).click(act).role(Role::Button);
    ui.row(s, |ui| {
        ui.text(words, look, st());
    });
}

/// A contact's photo when there is one, otherwise a coloured shape with the first letter.
pub fn face(ui: &mut Ui, name: &str, photo: Option<&str>, size: f32, s: Style) {
    let s = if s.shape == Shape::Rect { s.circle() } else { s };
    let s = s.size(size);
    // Decoded about this wide at most: a full-size photo costs memory for nothing.
    match photo.and_then(|from| ui.picture(from, 384.0)) {
        Some(picture) => ui.show(picture, Fit::Crop, s),
        None => {
            let look = ty(size * 0.45, Color::WHITE).bold();
            ui.stack(s.bg(face_color(name)).center(), |ui| {
                ui.text(initial(name), look, st().silent());
            });
        }
    }
}

/// The picture and the name that fly between a list and its chat.
pub fn face_key(thread: i64) -> u64 {
    hash::add(hash::name("face"), thread as u64)
}

pub fn name_key(thread: i64) -> u64 {
    hash::add(hash::name("name"), thread as u64)
}

/// The full-width pill for a screen's single main action.
pub fn primary(ui: &mut Ui, words: &str, color: Color, ink: Color, enabled: bool, s: Style, act: impl Into<Act>) {
    let mut s =
        s.wide().min_h(52.0).round(26.0).bg(color).px2(16.0, 12.0).center().alpha(if enabled { 1.0 } else { 0.4 }).role(Role::Button);
    if enabled {
        s = s.click(act);
    } else {
        s.means().disabled = true;
    }
    ui.stack(s, |ui| {
        ui.text(words, ty(15.0, ink).extra().center(), st());
    });
}

// Sheets.

/// The dimmed layer behind a sheet; a tap on it does what Back does.
pub fn shade(ui: &mut Ui, alpha: f32, shown: f32, dismiss: Act) {
    let come = ui.entrance(hash::add(ui.inside(), 21), Spec::ENTRANCE).clamp(0.0, 1.0);
    let color = Color::BLACK.with_alpha(alpha);
    let mut s = st().full().over().covers().bg(color).moved(Moved { alpha: come * shown, flat: true, ..Moved::default() });
    s.touch().click = Some(dismiss);
    ui.bit(s.plain().solid().silent());
}

/// Slides up, follows a finger down, and goes when it is let go past a quarter of its height or flicked.
fn slid(ui: &mut Ui, s: Style, key: u64, dismiss: &Act) -> (Style, f32) {
    let come = ui.entrance(key, Spec::ENTRANCE);
    let pulled = ui.moved_by(key);
    // Said once: it is still here until the answer comes.
    let gone = pulled >= 1.0 && !ui.motion(key).moving();
    if gone != std::mem::replace(ui.lasting::<bool>(hash::add(key, 1)), gone) && gone {
        ui.later.push(dismiss.clone());
    }
    let drag = Drag::new(Some(Axis::Y), move |_: &mut App, ui: &mut Ui, p| {
        let now = ui.now;
        let flick = ui.env.raw(600.0);
        let motion = ui.motion(key);
        match p.phase {
            Phase::Start => {}
            Phase::Move => {
                let at = motion.value(now);
                motion.snap((at + p.dy / p.h).max(0.0));
            }
            Phase::End | Phase::Cancel => {
                let at = motion.value(now);
                let away = at > 0.0 && (p.vy > flick || p.vy > -flick && at > 0.25) && p.phase == Phase::End;
                if away {
                    motion.throw(1.0, p.vy / p.h, Spec::RETURN, now);
                } else {
                    motion.throw(0.0, p.vy / p.h, Spec::LOW_BOUNCE, now);
                }
            }
        }
    });
    let moved = Moved { sink: (1.0 - come) + pulled.min(1.0), ..Moved::default() };
    (s.moved(moved).drag(drag).solid().plain().kept(), (1.0 - pulled).clamp(0.0, 1.0))
}

/// A bottom sheet: a grab handle, round top corners and an optional title. Back, a tap outside or a drag down closes it.
#[track_caller]
pub fn sheet(ui: &mut Ui, title: Option<&str>, bottom: f32, dismiss: impl Into<Act>, inside: impl FnOnce(&mut Ui)) {
    let dismiss = dismiss.into();
    ui.backs.push(dismiss.clone());
    let c = ui.look;
    ui.stack(st().full().over().covers(), |ui| {
        let key = hash::add(ui.inside(), 22);
        let floor = ui.env.dp(ui.env.floor());
        let s = st().wide().shape(Shape::Round([24.0, 24.0, 0.0, 0.0])).bg(c.surface).p(0.0, 8.0, 0.0, bottom + floor);
        let (s, shown) = slid(ui, s.at(Cross::Start, Cross::End), key, &dismiss);
        shade(ui, 0.55, shown, dismiss);
        ui.col(s, |ui| {
            ui.bit(st().w(36.0).h(5.0).mb(10.0).round(3.0).bg(c.muted).own(Cross::Center));
            if let Some(title) = title {
                ui.text(title, ty(16.0, c.text).bold(), st().own(Cross::Center).mb(6.0).heading());
            }
            // With the phone on its side it may not all fit.
            ui.scroll(Axis::Y, st().wide(), inside);
        });
    });
}

/// The one sheet every delete uses: what goes, the red button, and Cancel as a card of its own.
#[track_caller]
pub fn confirm(ui: &mut Ui, message: &str, action: &str, cancel: &str, yes: impl Into<Act>, no: impl Into<Act>) {
    let (yes, no) = (yes.into(), no.into());
    ui.backs.push(no.clone());
    let c = ui.look;
    ui.stack(st().full().over().covers(), |ui| {
        let key = hash::add(ui.inside(), 23);
        let floor = ui.env.dp(ui.env.floor());
        let (s, shown) = slid(ui, st().wide().gap(8.0).p(10.0, 0.0, 10.0, 20.0 + floor).at(Cross::Start, Cross::End), key, &no);
        shade(ui, 0.55, shown, no.clone());
        ui.col(s, |ui| {
            let button = |ui: &mut Ui, words: &str, color: Color, s: Style, act: Act| {
                let s = s.wide().click(act).role(Role::Button).pad(14.0).center();
                ui.stack(s, |ui| {
                    ui.text(words, ty(16.0, color).bold().center(), st());
                });
            };
            ui.col(st().wide().round(16.0).bg(c.surface2).clip(), |ui| {
                ui.text(message, ty(13.0, c.second).center(), st().wide().p(16.0, 14.0, 16.0, 12.0));
                ui.rule(0.0, c.surface3, st());
                button(ui, action, RED, st(), yes);
            });
            button(ui, cancel, c.accent, st().round(16.0).bg(c.surface2), no);
        });
    });
}

/// "Code deleted · Undo": a solid pill that rises while a delete can still be taken back.
pub fn undo_bar(ui: &mut Ui, visible: bool, message: &str, bottom: f32, undo: impl Into<Act>) {
    let key = hash::name("undo");
    let c = ui.look;
    let come = ui.to(hash::add(ui.inside(), key), if visible { 1.0 } else { 0.0 }, Spec::DEFAULT);
    if visible {
        *ui.lasting::<String>(key) = message.to_owned();
    }
    if come <= 0.001 {
        return;
    }
    // Keeps its words while it slides away.
    let message = ui.lasting::<String>(key).clone();
    let s = st().h(pt(48.0)).circle().bg(c.ink).p(pt(20.0), 0.0, pt(8.0), 0.0).gap(pt(8.0)).mid().live().solid().plain();
    let moved = Moved { sink: 1.0 - come, alpha: come.clamp(0.0, 1.0), ..Moved::default() };
    ui.row(s.mb(bottom).at(Cross::Center, Cross::End).moved(moved), |ui| {
        ui.text(message, ty(sp(15.0), c.on_ink), st());
        ui.stack(st().circle().bg(c.on_ink.fade(0.14)).press(undo).px2(pt(14.0), pt(9.0)), |ui| {
            ui.text(words::ACTION_UNDO, ty(sp(15.0), c.on_ink).bold(), st());
        });
    });
}

/// Without a phone lock, Hidden couldn't be locked either: says so, and offers to set one.
#[track_caller]
pub fn guard(ui: &mut Ui, dismiss: Act, lock: Act) {
    let (ink, color, on) = (ui.look.second, ui.look.accent, ui.look.on_accent);
    sheet(ui, Some(words::HIDDEN_SET_LOCK_TITLE), 24.0, dismiss, |ui| {
        ui.text(words::HIDDEN_NEEDS_LOCK, ty(14.0, ink).center(), st().own(Cross::Center).px2(24.0, 8.0));
        primary(ui, words::HIDDEN_SET_LOCK, color, on, true, st().m(16.0, 8.0, 16.0, 8.0), lock);
    });
}

// Grouped rows, as on the settings pages.

/// 14dp corners on the surface colour, 12dp in from the sides and 12dp below.
#[track_caller]
pub fn group(ui: &mut Ui, side: f32, inside: impl FnOnce(&mut Ui)) {
    group_in(ui, side, ui.look.surface, inside);
}

/// A group in a colour of its own: on a sheet, which has the surface colour itself.
#[track_caller]
pub fn group_in(ui: &mut Ui, side: f32, color: Color, inside: impl FnOnce(&mut Ui)) {
    ui.col(st().wide().m(side, 0.0, side, 12.0).round(14.0).clip().bg(color), inside);
}

pub type OnSwitch = Rc<dyn Fn(&mut App, &mut Ui, bool)>;

/// What a row of a group starts with.
#[derive(Clone, Copy, Default)]
pub enum Lead {
    #[default]
    None,
    Icon(Icon, Color),
    /// The same, 16dp.
    Small(Icon, Color),
    /// A white glyph on a coloured square.
    Badge(Icon, Color),
}

/// One row of a group.
#[derive(Default)]
pub struct Line<'a> {
    pub title: &'a str,
    pub detail: Option<&'a str>,
    pub value: Option<&'a str>,
    /// Which part of a value too long for the row is left out.
    pub cut: Cut,
    pub color: Option<Color>,
    pub lead: Lead,
    pub chevron: bool,
    pub last: bool,
    pub act: Option<Act>,
    /// A switch: whether it is on, and what turning it does.
    pub switch: Option<(bool, OnSwitch)>,
    pub check: bool,
    pub end: End<'a>,
}

/// What a row of a group ends with, before its chevron.
#[derive(Clone, Copy, Default)]
pub enum End<'a> {
    #[default]
    None,
    /// What a tap does, and its name.
    Icon(Icon, &'a str),
    Dot(Color),
}

#[track_caller]
pub fn line(ui: &mut Ui, l: Line) {
    let c = ui.look;
    let mut s = st().wide();
    if let Some(act) = l.act {
        s = s.click(act).role(Role::Button);
    }
    ui.col(s, |ui| {
        ui.row(st().wide().min_h(42.0).px2(12.0, 0.0).gap(10.0).mid(), |ui| {
            match l.lead {
                Lead::None => {}
                Lead::Icon(icon, color) => ui.icon(icon, 18.0, color, st()),
                Lead::Small(icon, color) => ui.icon(icon, 16.0, color, st()),
                Lead::Badge(icon, color) => badge(ui, icon, color),
            }
            // With a value, the title is measured first, so big text shortens the value and never the title.
            let s = if l.value.is_none() { st().grow() } else { st() };
            ui.col(s.px2(0.0, 8.0), |ui| {
                ui.text(l.title, ty(14.0, l.color.unwrap_or(c.text)).lines(2), st());
                if let Some(detail) = l.detail {
                    ui.text(detail, ty(12.0, c.second).one(), st());
                }
            });
            if let Some(value) = l.value {
                ui.text(value, ty(13.0, c.second).one().end().cut(l.cut), st().grow());
            }
            if let Some((on, turn)) = l.switch {
                toggle(ui, on, l.title, turn);
            }
            match l.end {
                End::None => {}
                End::Icon(icon, label) => ui.icon(icon, 16.0, c.accent, st().ml(8.0).role(Role::Image).label(label)),
                End::Dot(color) => ui.bit(st().size(16.0).circle().bg(color)),
            }
            if l.check {
                ui.icon(Icon::Check, 18.0, c.accent, st());
            }
            if l.chevron {
                ui.icon(Icon::Chevron, 16.0, c.muted, st());
            }
        });
        if !l.last {
            ui.rule(0.0, c.separator, st());
        }
    });
}

/// A settings icon: a white glyph on a coloured square, or a dark one where white can't be made out.
pub fn badge(ui: &mut Ui, icon: Icon, color: Color) {
    ui.stack(st().size(28.0).round(8.0).bg(color).center(), |ui| ui.icon(icon, 16.0, glyph_on(color), st()));
}

/// A 42 by 26 switch.
pub fn toggle(ui: &mut Ui, on: bool, label: &str, turn: OnSwitch) {
    let c = ui.look;
    let key = hash::add(ui.inside(), hash::name("toggle"));
    let share = ui.to(key, if on { 1.0 } else { 0.0 }, Spec::FADE);
    let track = crate::ui::color::mix(c.toggle_off, c.accent, share);
    let s = st().w(42.0).h(26.0).shape(round(13.0)).bg(track).pad(2.0).role(Role::Switch).checked(on).label(label);
    let slide = share * ui.env.raw(16.0);
    ui.stack(s.click(move |a: &mut App, ui: &mut Ui| turn(a, ui, !on)), |ui| {
        ui.bit(st().size(22.0).circle().bg(Color::WHITE).moved(Moved { x: slide, ..Moved::default() }));
    });
}

/// A slider: a 4dp track, accent up to a 22dp white knob. [turn] is told its place as it moves, and [done] once it is let go.
pub fn slider(ui: &mut Ui, value: f32, ends: (f32, f32), label: &str, turn: OnSeek, done: Act) {
    let c = ui.look;
    let (from, to) = ends;
    let share = ((value - from) / (to - from)).clamp(0.0, 1.0);
    let at = move |x: f32, w: f32| from + (x / w).clamp(0.0, 1.0) * (to - from);
    let id = ui.own(hash::text(hash::start(), label));
    let w = ui.size_of_piece(id).0;
    let (pull, set, tap, tapped) = (turn.clone(), turn.clone(), turn, done.clone());
    let (let_go, seeked) = (done.clone(), done);
    let drag = Drag::new(Some(Axis::X), move |app, ui, p| match p.phase {
        Phase::Start | Phase::Move => pull(app, ui, at(p.x, p.w)),
        Phase::End | Phase::Cancel => (let_go.0)(app, ui),
    });
    let mut s = st().wide().h(40.0).drag(drag).plain().role(Role::Slider).label(label);
    s.touch().click_at = Some(Rc::new(move |app, ui, x, _| {
        tap(app, ui, at(x, w));
        (tapped.0)(app, ui);
        true
    }));
    s.means().range = Some((
        value,
        from,
        to,
        Rc::new(move |app, ui, value| {
            set(app, ui, value.clamp(from, to));
            (seeked.0)(app, ui);
        }),
    ));
    ui.named(id);
    ui.stack(s.cross(Cross::Start).main(Main::Center), |ui| {
        ui.bit(st().wide().h(4.0).circle().bg(c.surface3));
        ui.bit(st().share_w(share).h(4.0).circle().bg(c.accent));
        // White on the light theme's white card needs a shadow to be seen.
        let moved = Moved { x: (share * (w - ui.env.raw(22.0)).max(0.0)).round(), ..Moved::default() };
        ui.bit(st().size(22.0).circle().shadow(4.0, 1.0, 0.35).bg(Color::WHITE).moved(moved));
    });
}

/// A small grey label above a control.
pub fn control_label(ui: &mut Ui, words: &str, s: Style) {
    let color = ui.look.soft;
    ui.text(words, ty(13.0, color), s);
}

/// The rainbow that a wheel of hues and the custom swatch show.
pub fn rainbow() -> Vec<(f32, Color)> {
    [0xFF0000, 0xFFFF00, 0x00FF00, 0x00FFFF, 0x0000FF, 0xFF00FF, 0xFF0000]
        .into_iter()
        .enumerate()
        .map(|(i, c)| (i as f32 / 6.0, crate::ui::color::rgb(c)))
        .collect()
}

/// A grouped list's header.
pub fn section(ui: &mut Ui, words: &str, top: f32) {
    let look = ty(12.0, ui.look.second).semi().spacing(0.4);
    ui.text(words.to_uppercase(), look, st().m(18.0, top, 18.0, 6.0).heading());
}

/// A segmented control: the chosen one is a solid pill, in the colour of the New button.
pub fn segmented(ui: &mut Ui, options: &[&str], selected: usize, s: Style, pick: impl Fn(&Ui, usize) -> Act) {
    let c = ui.look;
    ui.row(s.wide().round(10.0).bg(c.surface2).pad(2.0), |ui| {
        for (i, option) in options.iter().enumerate() {
            let on = i == selected;
            let look = ty(12.0, if on { c.on_ink } else { c.soft }).w(if on { 600 } else { 400 }).center().shrink(9.0).line(15.0);
            let s = st().grow().round(8.0).bg(if on { c.ink } else { Color::CLEAR }).click(pick(ui, i));
            ui.stack(s.role(Role::Tab).selected(on).px2(6.0, 6.0).center(), |ui| {
                ui.text(*option, look, st());
            });
        }
    });
}

/// What is typed into a field: the field's own words, until Kotlin puts others there.
#[derive(Clone, Default, Debug)]
pub struct Typed {
    pub text: String,
    /// Goes up when Kotlin changed the words.
    pub version: i64,
}

impl Typed {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        let (text, version) = (a.whole_text()?, a.long()?);
        if version != self.version {
            *self = Typed { text, version };
        }
        Some(())
    }
}

/// What a one-line field is, besides its words.
pub struct Box1<'a> {
    pub name: u64,
    pub look: Type,
    pub hint: &'a str,
    pub kind: FieldKind,
    pub action: Action,
    /// The keyboard opens with it.
    pub focus: bool,
    pub on_text: crate::ui::OnText,
    /// The key at the bottom right of the keyboard.
    pub on_action: Option<Act>,
}

/// A field of one line, its cursor in the accent colour.
#[track_caller]
pub fn one_line(ui: &mut Ui, typed: &Typed, b: Box1, s: Style) {
    let (hint_color, cursor) = (ui.look.second, ui.look.accent);
    let field = Field {
        name: b.name,
        text: typed.text.clone(),
        version: typed.version as u32,
        look: b.look,
        hint: b.hint.to_owned(),
        hint_color,
        cursor,
        kind: b.kind,
        max_lines: 1,
        focus: b.focus,
        action: b.action,
        fixed: false,
        on_text: b.on_text,
        on_action: b.on_action,
        on_focus: None,
    };
    ui.field(field, s);
}

/// Where [part] is in [text], capitals or not.
pub fn find(text: &str, part: &str) -> Option<Range<usize>> {
    let part: Vec<char> = part.trim().chars().flat_map(char::to_lowercase).collect();
    if part.is_empty() {
        return None;
    }
    text.char_indices().find_map(|(from, _)| {
        let mut left = part.iter();
        for (at, c) in text[from..].char_indices() {
            if left.as_slice().is_empty() {
                return Some(from..from + at);
            }
            if !c.to_lowercase().all(|c| left.next() == Some(&c)) {
                return None;
            }
        }
        left.as_slice().is_empty().then_some(from..text.len())
    })
}

/// Small grey help under a group.
pub fn note(ui: &mut Ui, words: &str, s: Style) {
    let color = ui.look.second;
    ui.text(words, ty(12.0, color).line(16.8), s.mx(26.0).mb(12.0));
}

/// A page on its own: Back, its title, and what it holds, as long as that is. [large] gives it the big title.
#[track_caller]
pub fn page(ui: &mut Ui, title: &str, large: bool, back: Act, inside: impl FnOnce(&mut Ui)) {
    let c = ui.look;
    let (top, bottom) = (ui.env.dp(ui.env.top), ui.env.dp(ui.env.floor()));
    let (left, right) = (ui.env.dp(ui.env.left), ui.env.dp(ui.env.right));
    ui.stack(st().full().bg(c.background).p(left, top, right, 0.0), |ui| {
        let id = ui.own(hash::name("page"));
        ui.named(id);
        ui.scroll(Axis::Y, st().full(), |ui| {
            page_bar(ui, (!large).then_some(title), back);
            if large {
                ui.text(title, ty(30.0, c.text).extra().spacing(-0.5), st().m(16.0, 4.0, 0.0, 8.0).heading());
            }
            inside(ui);
            ui.bit(st().h(24.0 + bottom));
        });
    });
}

/// The same page for a list that can be long: only the rows on screen are made.
pub fn long_page<'a>(ui: &mut Ui, title: &str, back: Act, list: Rows<'a>) {
    let (env, c) = (ui.env, ui.look);
    let s = st().full().bg(c.background).p(env.dp(env.left), env.dp(env.top), env.dp(env.right), 0.0);
    ui.stack(s, |ui| {
        let Rows { name, count, key, row } = list;
        let lay = Lay { count: count + 1, after: env.px(24.0) + env.floor(), ..Lay::default() };
        let key = |i: usize| if i == 0 { hash::name("bar") } else { key(i - 1) };
        ui.list(name, st().full(), lay, key, |ui, i| if i == 0 { page_bar(ui, Some(title), back.clone()) } else { row(ui, i - 1) });
    });
}

/// The rows of a long page.
pub struct Rows<'a> {
    pub name: u64,
    pub count: usize,
    /// Names a row for good.
    pub key: &'a dyn Fn(usize) -> u64,
    pub row: &'a dyn Fn(&mut Ui, usize),
}

/// 10dp down and 39dp tall: Back, and the title in the middle.
pub fn page_bar(ui: &mut Ui, title: Option<&str>, back: Act) {
    let c = ui.look;
    ui.stack(st().wide().m(9.0, 10.0, 14.0, 0.0).h(39.0).center(), |ui| {
        if let Some(title) = title {
            // Clear of the button, so a long name is cut short instead of running under it.
            ui.text(title, ty(16.0, c.text).bold().one(), st().mx(48.0).heading());
        }
        let s = st().ml(5.0).at(Cross::Start, Cross::Center).first();
        small_button(ui, c.accent, (Icon::Back, 20.0), words::CHAT_BACK, 38.0, s, back);
    });
}

/// Taka as people write it: "৳2,500", "৳1,00,000", "৳12.50". Poisha only when there are any.
pub fn taka(minor: i64) -> String {
    let (whole, poisha) = ((minor.unsigned_abs() / 100).to_string(), minor.unsigned_abs() % 100);
    let mut grouped = String::new();
    let long = whole.len();
    for (i, digit) in whole.chars().enumerate() {
        let left = long - i;
        // The last three together, and every two before them.
        if i > 0 && (left == 3 || left > 3 && left % 2 == 1) {
            grouped.push(',');
        }
        grouped.push(digit);
    }
    let sign = if minor < 0 { "-" } else { "" };
    let rest = if poisha > 0 { format!(".{poisha:02}") } else { String::new() };
    format!("{sign}৳{grouped}{rest}")
}

/// A signed amount for a total: "+৳2,500", "−৳1,539".
pub fn signed(minor: i64) -> String {
    let sign = match minor.signum() {
        1 => "+",
        -1 => "−",
        _ => "",
    };
    sign.to_owned() + &taka(minor.abs())
}

/// An amount's colour: green when it came in.
pub fn taka_color(ui: &Ui, incoming: bool) -> Color {
    if incoming { ui.look.money_in } else { ui.look.text }
}

/// The empty page: a floating icon, what's missing, and how to fill it.
pub fn empty(ui: &mut Ui, icon: Icon, title: &str, body: &str) {
    let c = ui.look;
    ui.col(st().wide().p(24.0, 110.0, 24.0, 0.0).mid(), |ui| {
        let s = floating(ui, st().size(84.0).circle().center());
        ui.stack(s, |ui| ui.icon(icon, 38.0, c.accent, st()));
        ui.text(title, ty(18.0, c.text).bold(), st().mt(16.0));
        ui.text(body, ty(13.0, c.second).center(), st().mt(4.0));
    });
}

/// The colour your own bubbles have here.
pub fn own_bubble(ui: &Ui, own: Option<Color>) -> (Color, Color) {
    let fill = own.unwrap_or(ui.look.accent);
    let fill = if ui.look.high_contrast { super::look::readable_under_white(fill) } else { fill };
    (fill, words_on_bubble(fill))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_match_is_found_whatever_its_capitals() {
        assert_eq!(find("Nusrat Jahan", "JAH"), Some(7..10));
        assert_eq!(find("নুসরাত জাহান", " জাহান "), Some("নুসরাত ".len().."নুসরাত জাহান".len()));
        assert_eq!((find("Rafi", " "), find("Rafi", "rafia")), (None, None));
    }

    #[test]
    fn taka_is_grouped_in_lakhs() {
        let all = [(0, "৳0"), (250_000, "৳2,500"), (10_000_000, "৳1,00,000"), (1_250, "৳12.50"), (123_456_789_005, "৳1,23,45,67,890.05")];
        for (minor, shown) in all {
            assert_eq!(taka(minor), shown);
        }
        assert_eq!(taka(-5), "-৳0.05");
        assert_eq!((signed(250_000), signed(-153_900), signed(0)), ("+৳2,500".into(), "−৳1,539".into(), "৳0".into()));
    }
}
