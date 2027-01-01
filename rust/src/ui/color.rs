//! Colours as Android writes them, 0xAARRGGBB, and the few sums the screens do with them.

#[derive(Clone, Copy, PartialEq, Eq, Debug, Default, Hash)]
pub struct Color(pub u32);

pub const fn rgb(hex: u32) -> Color {
    Color(0xFF00_0000 | hex)
}

impl Color {
    pub const CLEAR: Color = Color(0);
    pub const BLACK: Color = rgb(0);
    pub const WHITE: Color = rgb(0xFF_FFFF);

    pub fn a(self) -> f32 {
        (self.0 >> 24) as f32 / 255.0
    }

    /// The same colour with this opacity instead of its own.
    pub fn with_alpha(self, alpha: f32) -> Color {
        Color((self.0 & 0xFF_FFFF) | ((alpha.clamp(0.0, 1.0) * 255.0).round() as u32) << 24)
    }

    /// This opacity on top of the colour's own.
    pub fn fade(self, by: f32) -> Color {
        self.with_alpha(self.a() * by)
    }

    fn channels(self) -> [f32; 3] {
        [16, 8, 0].map(|shift| (self.0 >> shift & 255) as f32 / 255.0)
    }

    /// Relative luminance, 0 to 1 (WCAG).
    pub fn luminance(self) -> f32 {
        let [r, g, b] = self.channels().map(linear);
        0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /// How far white text stands out from this colour, 1 to 21.
    pub fn contrast_with_white(self) -> f32 {
        1.05 / (self.luminance() + 0.05)
    }

    pub fn hsv(hue: f32, saturation: f32, value: f32) -> Color {
        let part = |n: f32| {
            let k = (n + hue / 60.0) % 6.0;
            value - value * saturation * k.min(4.0 - k).clamp(0.0, 1.0)
        };
        pack(1.0, [part(5.0), part(3.0), part(1.0)])
    }

    /// Hue 0 to 360, saturation and brightness 0 to 1.
    pub fn to_hsv(self) -> [f32; 3] {
        let [r, g, b] = self.channels();
        let max = r.max(g).max(b);
        let range = max - r.min(g).min(b);
        let hue = if range == 0.0 {
            0.0
        } else if max == r {
            60.0 * ((g - b) / range).rem_euclid(6.0)
        } else if max == g {
            60.0 * ((b - r) / range + 2.0)
        } else {
            60.0 * ((r - g) / range + 4.0)
        };
        [hue, if max == 0.0 { 0.0 } else { range / max }, max]
    }
}

fn pack(alpha: f32, channels: [f32; 3]) -> Color {
    let byte = |v: f32| (v.clamp(0.0, 1.0) * 255.0).round() as u32;
    Color(byte(alpha) << 24 | byte(channels[0]) << 16 | byte(channels[1]) << 8 | byte(channels[2]))
}

fn linear(c: f32) -> f32 {
    if c <= 0.04045 { c / 12.92 } else { ((c + 0.055) / 1.055).powf(2.4) }
}

fn gamma(c: f32) -> f32 {
    if c <= 0.003_130_8 { c * 12.92 } else { 1.055 * c.powf(1.0 / 2.4) - 0.055 }
}

fn oklab(c: Color) -> [f32; 3] {
    let [r, g, b] = c.channels().map(linear);
    let l = (0.412_221_47 * r + 0.536_332_54 * g + 0.051_445_995 * b).cbrt();
    let m = (0.211_903_5 * r + 0.680_699_5 * g + 0.107_396_96 * b).cbrt();
    let s = (0.088_302_46 * r + 0.281_718_84 * g + 0.629_978_7 * b).cbrt();
    [
        0.210_454_26 * l + 0.793_617_8 * m - 0.004_072_047 * s,
        1.977_998_5 * l - 2.428_592_2 * m + 0.450_593_7 * s,
        0.025_904_037 * l + 0.782_771_77 * m - 0.808_675_77 * s,
    ]
}

/// Between two colours the way the eye sees it (Oklab), as Compose mixed them.
pub fn mix(from: Color, to: Color, t: f32) -> Color {
    if t <= 0.0 || from == to {
        return from;
    }
    if t >= 1.0 {
        return to;
    }
    let (a, b) = (oklab(from), oklab(to));
    let [l, x, y] = [0, 1, 2].map(|i| a[i] + (b[i] - a[i]) * t);
    let long = (l + 0.396_337_78 * x + 0.215_803_76 * y).powi(3);
    let medium = (l - 0.105_561_346 * x - 0.063_854_17 * y).powi(3);
    let short = (l - 0.089_484_18 * x - 1.291_485_5 * y).powi(3);
    pack(
        from.a() + (to.a() - from.a()) * t,
        [
            gamma(4.076_741_7 * long - 3.307_711_6 * medium + 0.230_969_94 * short),
            gamma(-1.268_438 * long + 2.609_757_4 * medium - 0.341_319_4 * short),
            gamma(-0.004_196_086_3 * long - 0.703_418_6 * medium + 1.707_614_7 * short),
        ],
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mixing_ends_at_its_ends_and_keeps_greys_grey() {
        let (a, b) = (rgb(0x1D3CFF), rgb(0xD4F54A));
        assert_eq!(mix(a, b, 0.0), a);
        assert_eq!(mix(a, b, 1.0), b);
        let Color(grey) = mix(Color::BLACK, Color::WHITE, 0.5);
        let [r, g, b] = [16, 8, 0].map(|s| grey >> s & 255);
        assert!(r.abs_diff(g) <= 1 && g.abs_diff(b) <= 1);
    }

    #[test]
    fn a_colour_survives_hue_and_back() {
        for c in [0xFF3B30, 0x0A84FF, 0x30D158, 0x8B5CF6, 0x111113].map(rgb) {
            let [h, s, v] = c.to_hsv();
            let back = Color::hsv(h, s, v);
            for shift in [0, 8, 16] {
                assert!((c.0 >> shift & 255).abs_diff(back.0 >> shift & 255) <= 1, "{c:?} {back:?}");
            }
        }
    }

    #[test]
    fn white_on_black_is_the_most_contrast_there_is() {
        assert!((Color::BLACK.contrast_with_white() - 21.0).abs() < 0.01);
        assert!((Color::WHITE.contrast_with_white() - 1.0).abs() < 0.01);
    }
}
