//! Words on the screen. Android shapes and draws them (Bangla, emoji and all); this side says which words, how they
//! look and how wide they may be, and keeps every answer so nothing is laid out twice.

use super::color::Color;
use super::{Env, hash};
use std::ops::Range;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Family {
    Inter,
    Display,
    Mono,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Align {
    Start,
    Center,
    End,
}

/// Which part of words that don't fit is left out.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Cut {
    #[default]
    End,
    Middle,
    Start,
    /// Nothing is marked as missing.
    Clip,
}

/// How words look. Sizes are in sp of the mockups.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Type {
    pub size: f32,
    pub weight: u16,
    pub family: Family,
    pub color: Color,
    pub align: Align,
    /// Height of a line; 0 is the font's own.
    pub line: f32,
    pub spacing: f32,
    pub lines: u16,
    pub cut: Cut,
    /// Figures all equally wide.
    pub figures: bool,
    /// May shrink to this size to fit on one line; 0 never does.
    pub least: f32,
}

pub fn ty(size: f32, color: Color) -> Type {
    Type {
        size,
        weight: 400,
        family: Family::Inter,
        color,
        align: Align::Start,
        line: 0.0,
        spacing: 0.0,
        lines: 0,
        cut: Cut::End,
        figures: false,
        least: 0.0,
    }
}

impl Type {
    pub fn w(mut self, weight: u16) -> Self {
        self.weight = weight;
        self
    }

    pub fn medium(self) -> Self {
        self.w(500)
    }

    pub fn semi(self) -> Self {
        self.w(600)
    }

    pub fn bold(self) -> Self {
        self.w(700)
    }

    pub fn extra(self) -> Self {
        self.w(800)
    }

    /// Bricolage Grotesque, for headings, codes and big amounts.
    pub fn display(mut self) -> Self {
        self.family = Family::Display;
        self.extra()
    }

    pub fn mono(mut self) -> Self {
        self.family = Family::Mono;
        self
    }

    pub fn color(mut self, color: Color) -> Self {
        self.color = color;
        self
    }

    pub fn center(mut self) -> Self {
        self.align = Align::Center;
        self
    }

    pub fn end(mut self) -> Self {
        self.align = Align::End;
        self
    }

    pub fn line(mut self, sp: f32) -> Self {
        self.line = sp;
        self
    }

    pub fn spacing(mut self, sp: f32) -> Self {
        self.spacing = sp;
        self
    }

    pub fn lines(mut self, lines: u16) -> Self {
        self.lines = lines;
        self
    }

    pub fn one(self) -> Self {
        self.lines(1)
    }

    pub fn cut(mut self, cut: Cut) -> Self {
        self.cut = cut;
        self
    }

    pub fn figures(mut self) -> Self {
        self.figures = true;
        self
    }

    /// One line that gets smaller, down to [least] sp, before it loses anything.
    pub fn shrink(mut self, least: f32) -> Self {
        self.least = least;
        self.lines(1).cut(Cut::Clip)
    }
}

/// A piece of the words that looks different.
#[derive(Clone, PartialEq, Debug)]
pub struct Span {
    /// In bytes of the text.
    pub at: Range<usize>,
    pub color: Color,
    pub bg: Color,
    pub weight: u16,
    pub underline: bool,
}

impl Span {
    pub fn colored(at: Range<usize>, color: Color) -> Span {
        Span { at, color, bg: Color::CLEAR, weight: 0, underline: false }
    }

    pub fn weight(mut self, weight: u16) -> Span {
        self.weight = weight;
        self
    }

    pub fn underlined(at: Range<usize>) -> Span {
        Span { underline: true, ..Span::colored(at, Color::CLEAR) }
    }
}

#[derive(Clone, Default, Debug)]
pub struct Words {
    pub text: String,
    pub spans: Vec<Span>,
}

impl From<&str> for Words {
    fn from(text: &str) -> Words {
        Words { text: text.to_owned(), spans: Vec::new() }
    }
}

impl From<&String> for Words {
    fn from(text: &String) -> Words {
        text.as_str().into()
    }
}

impl From<String> for Words {
    fn from(text: String) -> Words {
        Words { text, spans: Vec::new() }
    }
}

/// Exactly what Android is asked to lay out, in pixels.
pub struct Ask<'a> {
    pub id: i32,
    pub words: &'a Words,
    pub look: Type,
    pub size: f32,
    pub line: f32,
    pub spacing: f32,
    /// Negative when there is no limit.
    pub width: f32,
}

/// What came back, in pixels.
#[derive(Clone, Copy, PartialEq, Debug, Default)]
pub struct Laid {
    pub id: i32,
    pub w: f32,
    pub h: f32,
    /// From the top to the first line's baseline.
    pub baseline: f32,
    pub lines: u16,
    /// Some of the words didn't fit.
    pub cut: bool,
}

struct Kept {
    laid: Laid,
    used: u64,
}

#[derive(Default)]
pub struct Texts {
    kept: hash::Map<Kept>,
    next: i32,
    /// Laid out once and not shown any more: the host may forget them.
    pub gone: Vec<i32>,
}

/// How many frames a text stays after it was last shown, and how many may be kept before any goes.
const STAYS: u64 = 240;
const ENOUGH: usize = 300;

impl Texts {
    /// [words] in [look], no wider than [width] pixels.
    pub fn lay(&mut self, words: &Words, look: Type, width: f32, env: &Env, frame: u64, ask: &mut dyn FnMut(Ask) -> Laid) -> Laid {
        if look.least > 0.0 {
            return self.shrunk(words, look, width, env, frame, ask);
        }
        let limit = if width.is_finite() { width.floor() } else { -1.0 };
        let key = {
            let mut h = hash::start();
            h = hash::text(h, &words.text);
            for s in &words.spans {
                h = hash::add(h, (s.at.start as u64) << 32 | s.at.end as u64);
                h = hash::add(h, u64::from(s.color.0) << 32 | u64::from(s.bg.0));
                h = hash::add(h, u64::from(s.weight) << 1 | u64::from(s.underline));
            }
            let shape = u64::from(look.weight) << 32
                | u64::from(look.lines) << 16
                | (look.family as u64) << 8
                | (look.align as u64) << 5
                | (look.cut as u64) << 2
                | u64::from(look.figures);
            h = hash::add(h, shape);
            h = hash::add(h, u64::from(env.sp(look.size).to_bits()) << 32 | u64::from(look.line.to_bits()));
            hash::add(h, u64::from(look.spacing.to_bits()) << 32 | u64::from(limit.to_bits()))
        };
        if let Some(kept) = self.kept.get_mut(&key) {
            kept.used = frame;
            return kept.laid;
        }
        self.next += 1;
        let laid = ask(Ask {
            id: self.next,
            words,
            look,
            size: env.sp(look.size),
            // In proportion to the letters, which grow less when they are big already.
            line: if look.line > 0.0 { env.sp(look.size) * look.line / look.size } else { 0.0 },
            spacing: if look.spacing < 0.0 { -env.sp(-look.spacing) } else { env.sp(look.spacing) },
            width: limit,
        });
        self.kept.insert(key, Kept { laid, used: frame });
        laid
    }

    /// The biggest size that fits on one line, in steps of a quarter sp.
    fn shrunk(&mut self, words: &Words, look: Type, width: f32, env: &Env, frame: u64, ask: &mut dyn FnMut(Ask) -> Laid) -> Laid {
        const STEP: f32 = 0.25;
        let mut at = |size: f32| self.lay(words, Type { size, least: 0.0, ..look }, f32::INFINITY, env, frame, ask);
        let whole = at(look.size);
        if whole.w <= width {
            return whole;
        }
        // Its width goes with its size, so the first guess is all but right.
        let mut size = (look.size * width / whole.w).max(look.least);
        size = look.least + ((size - look.least) / STEP).floor() * STEP;
        loop {
            let laid = at(size);
            if laid.w <= width || size - STEP < look.least {
                return laid;
            }
            size -= STEP;
        }
    }

    pub fn tidy(&mut self, frame: u64) {
        if self.kept.len() <= ENOUGH || frame % 60 != 0 {
            return;
        }
        let gone = &mut self.gone;
        self.kept.retain(|_, kept| {
            let stays = frame - kept.used < STAYS;
            if !stays {
                gone.push(kept.laid.id);
            }
            stays
        });
    }

    /// The fonts or the density changed: everything is laid out again.
    pub fn clear(&mut self) {
        self.gone.extend(self.kept.drain().map(|(_, kept)| kept.laid.id));
    }
}

/// Android's own table for big text (14 and later): what is big already grows less. Sizes in sp, then in dp at each
/// scale; between two scales, and two sizes, it is in proportion.
const SIZES: [f32; 9] = [8.0, 10.0, 12.0, 14.0, 18.0, 20.0, 24.0, 30.0, 100.0];
const BIGGER: [(f32, [f32; 9]); 6] = [
    (1.0, SIZES),
    (1.15, [9.2, 11.5, 13.8, 16.4, 19.8, 21.8, 25.2, 30.0, 100.0]),
    (1.3, [10.4, 13.0, 15.6, 18.8, 21.6, 23.6, 26.4, 30.0, 100.0]),
    (1.5, [12.0, 15.0, 18.0, 22.0, 24.0, 26.0, 28.0, 30.0, 100.0]),
    (1.8, [14.4, 18.0, 21.6, 24.4, 27.6, 30.8, 32.8, 34.8, 100.0]),
    (2.0, [16.0, 20.0, 24.0, 26.0, 30.0, 34.0, 36.0, 38.0, 100.0]),
];

/// [sp] in dp for the text size the user chose.
pub fn scaled(sp: f32, scale: f32) -> f32 {
    if scale < 1.03 || sp <= 0.0 {
        return sp * scale;
    }
    let Some(above) = BIGGER.iter().position(|(s, _)| *s >= scale) else { return sp * scale };
    let at = |row: &[f32; 9]| match SIZES.iter().position(|&s| s >= sp) {
        None => sp * row[8] / SIZES[8],
        Some(0) => sp * row[0] / SIZES[0],
        Some(i) => row[i - 1] + (row[i] - row[i - 1]) * (sp - SIZES[i - 1]) / (SIZES[i] - SIZES[i - 1]),
    };
    let (high, row) = &BIGGER[above];
    if *high == scale {
        return at(row);
    }
    let (low, before) = &BIGGER[above - 1];
    let share = (scale - low) / (high - low);
    at(before) + (at(row) - at(before)) * share
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn big_text_grows_less_when_it_is_big_already() {
        assert_eq!(scaled(14.0, 1.0), 14.0);
        assert_eq!(scaled(14.0, 1.3), 18.8);
        assert_eq!(scaled(30.0, 1.3), 30.0);
        assert_eq!(scaled(4.0, 2.0), 8.0);
        assert_eq!(scaled(13.0, 1.3), 17.2);
        assert_eq!(scaled(14.0, 0.85), 14.0 * 0.85);
        let between = scaled(14.0, 1.4);
        assert!(between > 18.8 && between < 22.0);
    }
}
