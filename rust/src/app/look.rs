//! Bubble's colours: the three themes, and what the user chose on top.

use crate::ui::color::{Color, mix, rgb};
use crate::wire::Args;

pub const GREEN: Color = rgb(0x30D158);
pub const RED: Color = rgb(0xFF453A);
pub const BLUE: Color = rgb(0x0A84FF);
pub const INDIGO: Color = rgb(0x5E5CE6);
pub const ORANGE: Color = rgb(0xFF9F0A);
pub const TEAL: Color = rgb(0x64D2FF);
pub const PURPLE: Color = rgb(0x8B5CF6);

#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Look {
    pub background: Color,
    pub surface: Color,
    pub surface2: Color,
    pub surface3: Color,
    pub sheet: Color,
    pub muted: Color,
    pub chip: Color,
    pub border: Color,
    pub separator: Color,
    pub text: Color,
    pub bright: Color,
    pub soft: Color,
    pub icon_soft: Color,
    pub second: Color,
    pub third: Color,
    pub incoming: Color,
    pub toggle_off: Color,
    pub accent: Color,
    pub on_accent: Color,
    /// Lime: codes and amounts.
    pub lime: Color,
    pub on_lime: Color,
    /// Money that came in.
    pub money_in: Color,
    /// The solid button: New, and the code ticket's Copy.
    pub ink: Color,
    pub on_ink: Color,
    pub light: bool,
    pub high_contrast: bool,
    /// A see-through tint for tiles over the two soft lights, and its edge.
    pub glass: Color,
    pub glass_edge: Color,
    pub glow1: Color,
    pub glow2: Color,
}

pub const BLACK: Look = Look {
    background: rgb(0x000000),
    surface: rgb(0x161618),
    surface2: rgb(0x232326),
    surface3: rgb(0x303036),
    sheet: rgb(0x0C0C0D),
    muted: rgb(0x48484A),
    chip: rgb(0x1A2547),
    border: rgb(0x26262A),
    separator: rgb(0x26262A),
    text: rgb(0xF3F3EE),
    bright: rgb(0xE5E5EA),
    soft: rgb(0xC7C7CC),
    icon_soft: rgb(0xAEAEB2),
    second: rgb(0xA6A6AD),
    third: rgb(0x8E8E95),
    incoming: rgb(0x1F1F22),
    toggle_off: rgb(0x39393D),
    accent: rgb(0x8FA3FF),
    on_accent: rgb(0x111113),
    lime: rgb(0xD4F54A),
    on_lime: rgb(0x111113),
    money_in: rgb(0x4BE07A),
    ink: rgb(0xF3F3EE),
    on_ink: rgb(0x111113),
    light: false,
    high_contrast: false,
    glass: Color(0x12FF_FFFF),
    glass_edge: Color(0x1FFF_FFFF),
    glow1: Color::CLEAR,
    glow2: Color::CLEAR,
};

/// The navy of bubblePhone's dark theme; flat, lifted tiles instead of a blur.
pub const DARK: Look = Look {
    background: rgb(0x060912),
    surface: rgb(0x141826),
    surface2: rgb(0x1D2233),
    surface3: rgb(0x2A3044),
    sheet: rgb(0x0E1220),
    border: rgb(0x232838),
    separator: rgb(0x232838),
    incoming: rgb(0x1D2233),
    accent: rgb(0x7F9CFF),
    on_accent: rgb(0x071A3A),
    glow1: Color(0x6B1F_6FFF),
    glow2: Color(0x5217_B3A3),
    ..BLACK
};

/// bubblePhone's cool light theme, white tiles on a blue-grey page.
pub const LIGHT: Look = Look {
    background: rgb(0xEEF1F5),
    surface: rgb(0xFFFFFF),
    surface2: rgb(0xE6EAF0),
    surface3: rgb(0xD9DEE6),
    sheet: rgb(0xF7F9FB),
    muted: rgb(0xC3C8D0),
    chip: rgb(0xDDE3FF),
    border: rgb(0xE2E6EC),
    separator: rgb(0xE6E9EE),
    text: rgb(0x111113),
    bright: rgb(0x1C1C1F),
    soft: rgb(0x3A3A40),
    icon_soft: rgb(0x55555C),
    second: rgb(0x5A5F68),
    third: rgb(0x686D76),
    incoming: rgb(0xFFFFFF),
    toggle_off: rgb(0xD6D6CF),
    accent: rgb(0x1D3CFF),
    on_accent: rgb(0xFFFFFF),
    lime: rgb(0xD4F54A),
    on_lime: rgb(0x111113),
    money_in: rgb(0x0F7A3A),
    ink: rgb(0x111113),
    on_ink: rgb(0xFFFFFF),
    light: true,
    high_contrast: false,
    glass: Color(0xA8FF_FFFF),
    glass_edge: Color(0xE6FF_FFFF),
    glow1: Color(0x737F_B2FF),
    glow2: Color(0x737F_E3D3),
};

/// The colours of the other person's bubbles to choose from; the first is the theme's own.
pub const THEIRS: [[Color; 4]; 2] =
    [[rgb(0x1F1F22), rgb(0x3A3A3C), rgb(0x1C2A3A), rgb(0x17302E)], [rgb(0xE9E9EB), rgb(0xD6D6DB), rgb(0xDBEAF9), rgb(0xD8F0EC)]];

/// The theme's own accent, before the user's choice.
pub fn theme_accent(light: bool) -> Color {
    if light { LIGHT.accent } else { BLACK.accent }
}

/// What the user chose under Appearance.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Choices {
    /// Light, dark, black, or 3: as the phone.
    pub theme: i64,
    pub accent: Option<Color>,
    pub theirs: usize,
    pub high_contrast: bool,
    pub text_scale: f32,
}

impl Default for Choices {
    fn default() -> Self {
        Choices { theme: 3, accent: None, theirs: 0, high_contrast: false, text_scale: 1.0 }
    }
}

impl Choices {
    /// Theme, accent, their bubbles, high contrast, and the text size in thousandths.
    pub fn read(a: &mut Args) -> Option<Choices> {
        Some(Choices {
            theme: a.long()?,
            accent: a.long().map(|c| Color(c as u32)),
            theirs: usize::try_from(a.long()?).unwrap_or(0),
            high_contrast: a.flag()?,
            text_scale: a.long()? as f32 / 1000.0,
        })
    }

    pub fn look(&self, night: bool) -> Look {
        let base = match self.theme {
            0 => LIGHT,
            1 => DARK,
            2 => BLACK,
            _ if night => DARK,
            _ => LIGHT,
        };
        let theirs = THEIRS[usize::from(base.light)];
        Look {
            accent: self.accent.unwrap_or(base.accent),
            on_accent: match self.accent {
                None => base.on_accent,
                Some(accent) if accent.luminance() > 0.3 => Color::BLACK,
                Some(_) => Color::WHITE,
            },
            chip: self.accent.map_or(base.chip, |accent| mix(base.background, accent, 0.25)),
            incoming: if (1..theirs.len()).contains(&self.theirs) { theirs[self.theirs] } else { base.incoming },
            high_contrast: self.high_contrast,
            ..base
        }
    }
}

/// Darkened just enough for white text to reach 4.5:1 (the High-contrast bubbles switch).
pub fn readable_under_white(color: Color) -> Color {
    let mut color = color;
    while color.contrast_with_white() < 4.5 {
        color = mix(color, Color::BLACK, 0.05);
    }
    color
}

/// Words on your own bubble: white on the approved green, otherwise white only while it can be read.
pub fn words_on_bubble(fill: Color) -> Color {
    if fill == GREEN || fill.contrast_with_white() >= 4.5 { Color::WHITE } else { Color::BLACK }
}

/// White while it stands out by 3:1, what an icon needs; otherwise near black.
pub fn glyph_on(fill: Color) -> Color {
    if fill.contrast_with_white() >= 3.0 { Color::WHITE } else { rgb(0x111113) }
}

const FACES: [Color; 8] =
    [rgb(0x3A7BD5), rgb(0xC9762A), rgb(0x17A398), rgb(0x5E5CE6), rgb(0xE08A00), rgb(0x0A84FF), rgb(0x7A5CFF), rgb(0x30A46C)];

/// The same colour for the same person, always.
pub fn face_color(name: &str) -> Color {
    if initial(name) == "#" {
        return rgb(0x48484A);
    }
    // Java's String.hashCode, so nobody's colour changed with the move to Rust.
    let hash = name.encode_utf16().fold(0i32, |h, unit| h.wrapping_mul(31).wrapping_add(i32::from(unit)));
    FACES[hash.rem_euclid(FACES.len() as i32) as usize]
}

/// First letter for a face, "#" for numbers and short codes.
pub fn initial(name: &str) -> String {
    match name.trim_start().chars().next() {
        Some(c) if c.is_alphabetic() => c.to_uppercase().collect(),
        _ => "#".to_owned(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn no_colour_is_pink() {
        let pink = |c: Color| {
            let [h, s, v] = c.to_hsv();
            (290.0..350.0).contains(&h) && s > 0.15 && v > 0.4
        };
        for l in [LIGHT, DARK, BLACK] {
            for c in [l.accent, l.chip, l.glow1, l.glow2, l.lime, l.money_in, l.incoming, l.surface, l.background] {
                assert!(!pink(c), "{c:?}");
            }
        }
        for c in FACES.iter().chain(THEIRS.iter().flatten()).chain(&[GREEN, RED, BLUE, INDIGO, ORANGE, TEAL, PURPLE]) {
            assert!(!pink(*c), "{c:?}");
        }
    }

    #[test]
    fn a_light_accent_gets_black_words() {
        let look = |accent| Choices { accent: Some(accent), ..Choices::default() }.look(false);
        assert_eq!(look(rgb(0xFFD60A)).on_accent, Color::BLACK);
        assert_eq!(look(rgb(0x1D3CFF)).on_accent, Color::WHITE);
    }

    #[test]
    fn a_bubbles_words_stay_white_on_the_approved_green_and_turn_black_when_unreadable() {
        assert_eq!([GREEN, rgb(0x0A60D0), rgb(0xFFD60A)].map(words_on_bubble), [Color::WHITE, Color::WHITE, Color::BLACK]);
    }

    #[test]
    fn high_contrast_reaches_four_and_a_half_to_one_under_white() {
        for color in [GREEN, rgb(0xFFFF00), Color::WHITE] {
            assert!(readable_under_white(color).contrast_with_white() >= 4.5);
        }
    }

    #[test]
    fn faces_keep_the_colours_they_had_in_kotlin() {
        // "Rafi".hashCode() is 2539346, and 2539346 mod 8 is 2.
        assert_eq!(face_color("Rafi"), FACES[2]);
        assert_eq!(face_color("01712345678"), rgb(0x48484A));
        assert_eq!(initial(" আম্মু"), "আ");
        assert_eq!(initial("nusrat"), "N");
    }
}
