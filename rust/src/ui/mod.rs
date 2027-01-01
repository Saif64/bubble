//! Bubble's own small UI toolkit (ADR-018). Every frame the screens say what they look like as a tree of boxes and
//! words; this lays it out, answers touches, moves what moves and writes down what to draw. Android does the drawing,
//! shapes the text and holds the text fields, so Bangla, emoji, keyboards and TalkBack work as in any Android app.
//!
//! Nothing runs while nothing changes: a frame is only made for a touch, new data or something in motion.

pub mod anim;
pub mod build;
pub mod color;
pub mod icons;
pub mod input;
pub mod layout;
pub mod lists;
pub mod paint;
pub mod path;
pub mod sem;
pub mod style;
pub mod text;

pub use crate::app::App;
pub use build::Ui;
use std::rc::Rc;

/// What the words of a text field do.
pub type OnText = Rc<dyn Fn(&mut App, &mut Ui, &str)>;

/// What a text field does when it gets the cursor or loses it.
pub type OnFocus = Rc<dyn Fn(&mut App, &mut Ui, bool)>;

/// What a touch does.
#[derive(Clone)]
pub struct Act(pub Rc<Doing>);

type Doing = dyn Fn(&mut App, &mut Ui);

impl<F: Fn(&mut App, &mut Ui) + 'static> From<F> for Act {
    fn from(act: F) -> Act {
        Act(Rc::new(act))
    }
}

/// The phone, the window and the user's choices.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Env {
    /// The window, in pixels.
    pub w: f32,
    pub h: f32,
    /// The phone's pixels to a dp.
    pub density: f32,
    /// The mockups' dp to the phone's: 1.3, less on a narrow phone.
    pub scale: f32,
    pub font_scale: f32,
    /// What the system draws over, in pixels: status bar, navigation bar, sides, keyboard.
    pub top: f32,
    pub bottom: f32,
    pub left: f32,
    pub right: f32,
    pub keyboard: f32,
    /// How long animations take, 0 when the user turned them off.
    pub pace: f32,
}

impl Env {
    /// Mockup dp to pixels, whole ones.
    pub fn px(&self, dp: f32) -> f32 {
        (dp * self.density * self.scale).round()
    }

    /// The same, not rounded.
    pub fn raw(&self, dp: f32) -> f32 {
        dp * self.density * self.scale
    }

    pub fn dp(&self, px: f32) -> f32 {
        px / (self.density * self.scale)
    }

    /// Mockup sp to pixels.
    pub fn sp(&self, sp: f32) -> f32 {
        text::scaled(sp, self.font_scale) * self.density * self.scale
    }

    /// The space under the last thing on a page: the navigation bar, or the keyboard when that is up.
    pub fn floor(&self) -> f32 {
        self.bottom.max(self.keyboard)
    }
}

impl Default for Env {
    fn default() -> Self {
        Env {
            w: 1080.0,
            h: 2400.0,
            density: 2.625,
            scale: 1.3,
            font_scale: 1.0,
            top: 0.0,
            bottom: 0.0,
            left: 0.0,
            right: 0.0,
            keyboard: 0.0,
            pace: 1.0,
        }
    }
}

/// A small, fast hash (FxHash's step), for keys made on every frame.
pub mod hash {
    use std::collections::{HashMap, HashSet};
    use std::hash::{BuildHasherDefault, Hasher};

    /// For keys that are hashes already.
    #[derive(Default)]
    pub struct Ready(u64);

    impl Hasher for Ready {
        fn finish(&self) -> u64 {
            self.0
        }

        fn write(&mut self, bytes: &[u8]) {
            for &b in bytes {
                self.0 = add(self.0, u64::from(b));
            }
        }

        fn write_u64(&mut self, key: u64) {
            self.0 = key ^ key >> 32;
        }
    }

    pub type Map<V> = HashMap<u64, V, BuildHasherDefault<Ready>>;
    pub type Keys = HashSet<u64, BuildHasherDefault<Ready>>;

    const SEED: u64 = 0x51_7c_c1_b7_27_22_0a_95;

    pub const fn start() -> u64 {
        0xcbf2_9ce4_8422_2325
    }

    pub const fn add(h: u64, word: u64) -> u64 {
        (h.rotate_left(5) ^ word).wrapping_mul(SEED)
    }

    pub fn text(h: u64, text: &str) -> u64 {
        let (words, rest) = text.as_bytes().as_chunks::<8>();
        let h = words.iter().fold(h, |h, w| add(h, u64::from_le_bytes(*w)));
        let mut last = [0; 8];
        last[..rest.len()].copy_from_slice(rest);
        add(add(h, u64::from_le_bytes(last)), text.len() as u64)
    }

    /// The key of something named in the code.
    pub const fn name(name: &str) -> u64 {
        let bytes = name.as_bytes();
        let (mut h, mut i) = (start(), 0);
        while i < bytes.len() {
            h = add(h, bytes[i] as u64);
            i += 1;
        }
        h
    }
}
