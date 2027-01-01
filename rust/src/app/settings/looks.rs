//! Appearance, and the wallpaper and the app icon it leads to.

use super::{Said, Set, Settings, Which, act, open, page, set, switch};
use crate::app::chat::data::Paper;
use crate::app::chat::thread::{self, Spoken};
use crate::app::chat::{PAPERS, wallpaper};
use crate::app::kit::{self, Line};
use crate::app::look::{BLUE, GREEN, ORANGE, PURPLE, TEAL, THEIRS, theme_accent};
use crate::app::{App, sheets, words};
use crate::ui::Act;
use crate::ui::build::Ui;
use crate::ui::color::Color;
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Fill, Gradient, GradientKind, Main, Role, st};
use crate::ui::text::ty;
use std::rc::Rc;

/// The accents after "Default", which is the theme's own.
const ACCENTS: [(Color, &str); 4] =
    [(GREEN, words::COLOUR_GREEN), (PURPLE, words::COLOUR_PURPLE), (ORANGE, words::COLOUR_ORANGE), (TEAL, words::COLOUR_TEAL)];

const THEMES: [&str; 4] = [words::THEME_LIGHT, words::THEME_DARK, words::THEME_BLACK, words::THEME_AUTO];

/// The wallpaper that is a photo; the ones before it are none and the gradients.
const PHOTO: usize = 5;

/// The home screen's icons (`AppIcon.kt`, in its order): what is behind the bubble, and its colour.
const ICONS: [(&str, [Color; 2], Color); 6] = [
    (words::COLOUR_GREEN, [GREEN, GREEN], Color::WHITE),
    (words::ICON_MIDNIGHT, [Color::BLACK, Color::BLACK], GREEN),
    (words::COLOUR_BLUE, [BLUE, BLUE], Color::WHITE),
    (words::COLOUR_PURPLE, [PURPLE, PURPLE], Color::WHITE),
    (words::ICON_OCEAN, [GREEN, BLUE], Color::WHITE),
    (words::THEME_LIGHT, [Color::WHITE, Color::WHITE], GREEN),
];

/// From one corner to the other.
fn across([from, to]: [Color; 2]) -> Fill {
    let kind = GradientKind::Linear { from: (0.0, 0.0), to: (1.0, 1.0) };
    Fill::Gradient(Gradient { kind, stops: vec![(0.0, from), (1.0, to)] })
}

fn paper_name(choice: usize) -> String {
    match choice {
        0 => words::WALLPAPER_NONE.to_owned(),
        PHOTO => words::WALLPAPER_PHOTO.to_owned(),
        n => words::wallpaper_gradient(n),
    }
}

/// A slider that is saved once it is let go, so the whole app isn't set out again for every step of it.
fn slide(ui: &mut Ui, label: &str, saved: f32, ends: (f32, f32), what: Set) {
    let (route, key) = (ui.route, ui.own(hash::text(hash::name("slide"), label)));
    let held = ui.lasting::<Option<(f32, f32)>>(key);
    // Once the new value is saved, it counts.
    if held.is_some_and(|(before, _)| before != saved) {
        *held = None;
    }
    let value = held.map_or(saved, |(_, value)| value);
    let turn = Rc::new(move |_: &mut App, ui: &mut Ui, to: f32| {
        ui.route = route;
        *ui.lasting::<Option<(f32, f32)>>(key) = Some((saved, to));
        ui.route = 0;
    });
    let done = move |app: &mut App, ui: &mut Ui| {
        let to = ui.known::<Option<(f32, f32)>>(key).and_then(|held| held.map(|(_, value)| value));
        if let Some(to) = to {
            app.say(route, Said::Set as i64, vec![super::Val::N(what as i64), super::Val::N((to * 1000.0).round() as i64)]);
        }
    };
    kit::slider(ui, value, ends, label, turn, done.into());
}

/// Circles of colour; the chosen one has a ring. [custom] adds the rainbow at the end.
fn swatches(ui: &mut Ui, all: &[(Color, String)], chosen: Option<usize>, pick: impl Fn(&Ui, usize) -> Act, custom: Option<Act>) {
    ui.row(st().wide().m(0.0, 4.0, 0.0, 10.0).gap(8.0), |ui| {
        let swatch = |ui: &mut Ui, fill: Fill, name: &str, on: bool, act: Act| {
            let mut s = st().size(26.0).circle().click(act).role(Role::Radio).selected(on).label(name);
            if on {
                s = s.border(2.0, ui.look.text).pad(4.0);
            }
            ui.stack(s, |ui| ui.bit(st().full().circle().bg(fill)));
        };
        for (i, (color, name)) in all.iter().enumerate() {
            let act = pick(ui, i);
            swatch(ui, (*color).into(), name, chosen == Some(i), act);
        }
        if let Some(act) = custom {
            let rainbow = Gradient { kind: GradientKind::Sweep, stops: kit::rainbow() };
            swatch(ui, Fill::Gradient(rainbow), words::COLOUR_CUSTOM, chosen.is_none(), act);
        }
    });
}

/// Two bubbles: how chats will look.
fn preview(ui: &mut Ui, reply: &str) {
    // The card's own room.
    let room = ui.env.w - ui.env.px(52.0);
    ui.stack(st().own(Cross::Start), |ui| {
        thread::bubble(ui, Spoken { text: words::PREVIEW_IN, room, ..Spoken::default() }, vec![], st());
    });
    ui.stack(st().own(Cross::End), |ui| {
        thread::bubble(ui, Spoken { text: reply, out: true, room, ..Spoken::default() }, vec![], st());
    });
}

impl Settings {
    /// The chosen accent's place among the swatches; None for a colour of one's own.
    fn accent_at(&self) -> Option<usize> {
        let Some(accent) = self.accent else { return Some(0) };
        ACCENTS.iter().position(|(color, _)| *color == accent).map(|at| at + 1)
    }

    /// "Black · Green", in the row that leads here.
    pub(super) fn look_name(&self) -> String {
        let accent = match self.accent_at() {
            Some(0) => words::COLOUR_THEME_DEFAULT,
            Some(at) => ACCENTS[at - 1].1,
            None => words::COLOUR_CUSTOM,
        };
        format!("{} · {accent}", THEMES.get(self.theme).copied().unwrap_or(words::THEME_AUTO))
    }

    pub(super) fn appearance(&self, ui: &mut Ui) {
        let c = ui.look;
        page(ui, words::SETTINGS_APPEARANCE, false, |ui| {
            ui.col(st().wide().m(12.0, 14.0, 12.0, 12.0).round(18.0).border(0.5, c.separator).px2(14.0, 12.0).gap(4.0), |ui| {
                preview(ui, words::PREVIEW_OUT);
            });
            kit::group(ui, 12.0, |ui| {
                ui.col(st().wide().p(12.0, 8.0, 12.0, 2.0), |ui| {
                    kit::control_label(ui, words::APPEARANCE_THEME, st());
                    kit::segmented(ui, &THEMES, self.theme, st().my(8.0), |ui, i| set(ui, Set::Theme, i as i64));
                    kit::control_label(ui, words::APPEARANCE_ACCENT, st());
                    let default = [(theme_accent(c.light), words::COLOUR_THEME_DEFAULT)];
                    let all: Vec<_> = default.iter().chain(&ACCENTS).map(|(color, name)| (*color, (*name).to_owned())).collect();
                    let pick = |ui: &Ui, i: usize| match i {
                        // Nothing after what is set: the theme's own.
                        0 => act(ui, Said::Set, vec![super::Val::N(Set::Accent as i64)]),
                        i => set(ui, Set::Accent, i64::from(ACCENTS[i - 1].0.0 as i32)),
                    };
                    let own = sheets::open_colour(ui, c.accent);
                    swatches(ui, &all, self.accent_at(), pick, Some(own));
                    kit::control_label(ui, words::APPEARANCE_THEIRS, st());
                    let theirs = THEIRS[usize::from(c.light)].iter().enumerate();
                    let all: Vec<_> = theirs.map(|(i, color)| (*color, format!("{} {}", words::APPEARANCE_THEIRS, i + 1))).collect();
                    swatches(ui, &all, Some(self.theirs), |ui, i| set(ui, Set::Theirs, i as i64), None);
                    kit::control_label(ui, words::APPEARANCE_TEXT_SIZE, st());
                    slide(ui, words::APPEARANCE_TEXT_SIZE, self.text_size, (0.85, 1.3), Set::TextSize);
                });
            });
            kit::group(ui, 12.0, |ui| {
                let contrast = switch(ui, Set::HighContrast, self.high_contrast);
                kit::line(ui, Line { title: words::APPEARANCE_HIGH_CONTRAST, switch: contrast, ..Line::default() });
                let (paper, go) = (paper_name(self.wallpaper), open(ui, Which::Wallpaper));
                let title = words::APPEARANCE_WALLPAPER;
                kit::line(ui, Line { title, value: Some(&paper), act: Some(go), chevron: true, ..Line::default() });
                let (icon, go) = (ICONS.get(self.icon).unwrap_or(&ICONS[0]).0, open(ui, Which::Icon));
                let title = words::APPEARANCE_ICON;
                kit::line(ui, Line { title, value: Some(icon), act: Some(go), chevron: true, last: true, ..Line::default() });
            });
        });
        sheets::colour(ui, words::COLOUR_TITLE_MINE, 0, false);
    }

    /// None, four gradients or a photo, and how much to darken it.
    pub(super) fn papers(&self, ui: &mut Ui) {
        page(ui, words::APPEARANCE_WALLPAPER, false, |ui| {
            let c = ui.look;
            ui.stack(st().wide().m(12.0, 14.0, 12.0, 12.0).round(18.0).clip(), |ui| {
                wallpaper(ui, &Paper { choice: self.wallpaper as i64, dim: self.dim, photo: self.photo.clone() });
                ui.col(st().wide().pad(14.0).gap(4.0), |ui| preview(ui, words::PREVIEW_OUT_SHORT));
            });
            // Three to a row, each a little taller than wide.
            let high = (ui.env.dp(ui.env.w) - 24.0 - 16.0) / 3.0 / 0.7;
            for row in [[0, 1, 2], [3, 4, PHOTO]] {
                ui.row(st().wide().m(12.0, 0.0, 12.0, 8.0).gap(8.0), |ui| {
                    for choice in row {
                        let pick = if choice == PHOTO { act(ui, Said::Photo, vec![]) } else { set(ui, Set::Wallpaper, choice as i64) };
                        let (on, name) = (self.wallpaper == choice, paper_name(choice));
                        let mut s = st().grow().h(high).round(12.0).click(pick).role(Role::Radio).selected(on).label(name.as_str());
                        if on {
                            s = s.border(2.0, c.accent).pad(4.0);
                        }
                        ui.stack(s, |ui| {
                            let s = st().full().round(12.0).clip().main(Main::Center).mid().gap(4.0);
                            let s = match choice {
                                0 => s.bg(c.background).border(1.0, c.surface3),
                                PHOTO => s.bg(c.surface),
                                n => s.bg(across(PAPERS[n - 1].into())),
                            };
                            ui.col(s, |ui| {
                                if choice == PHOTO {
                                    ui.icon(Icon::Image, 18.0, c.accent, st());
                                }
                                if choice == 0 || choice == PHOTO {
                                    ui.text(name, ty(11.0, if choice == 0 { c.second } else { c.accent }), st());
                                }
                            });
                        });
                    }
                });
            }
            ui.col(st().wide().p(24.0, 4.0, 24.0, 0.0), |ui| {
                kit::control_label(ui, words::WALLPAPER_DIM, st());
                slide(ui, words::WALLPAPER_DIM, self.dim, (0.0, 0.8), Set::Dim);
            });
        });
    }

    pub(super) fn icons(&self, ui: &mut Ui) {
        page(ui, words::APPEARANCE_ICON, false, |ui| {
            let c = ui.look;
            ui.col(st().wide().px2(12.0, 26.0).gap(18.0), |ui| {
                for (r, row) in ICONS.chunks(3).enumerate() {
                    ui.row(st().wide(), |ui| {
                        for (i, (name, fill, glyph)) in row.iter().enumerate() {
                            let at = 3 * r + i;
                            let (on, pick) = (at == self.icon, set(ui, Set::Icon, at as i64));
                            ui.col(st().grow().gap(2.0).mid().click(pick).role(Role::Radio).selected(on), |ui| {
                                let mut s = st().size(72.0).round(22.0).pad(4.0);
                                if on {
                                    s = s.border(2.0, c.accent);
                                }
                                ui.stack(s, |ui| {
                                    let mut s = st().full().round(18.0).bg(across(*fill)).center();
                                    if fill[0] == Color::BLACK {
                                        s = s.border(1.0, c.surface3);
                                    }
                                    ui.stack(s, |ui| ui.icon(Icon::Chat, 32.0, *glyph, st()));
                                });
                                ui.text(*name, ty(12.0, c.soft), st());
                            });
                        }
                    });
                }
            });
            kit::note(ui, words::ICON_NOTE, st());
        });
    }
}
