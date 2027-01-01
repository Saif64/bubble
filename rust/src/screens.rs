//! The screens, run: what Kotlin tells goes in, and a frame to draw comes out when one is due.

use crate::app::{App, Tell};
use crate::ui::Ui;
use crate::ui::build::Host;
use crate::ui::sem::Wish;
use crate::wire::Args;

pub struct Screens {
    pub app: App,
    pub ui: Ui,
}

/// What a touch is.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Touched {
    Down,
    Move,
    /// How fast the finger left, in pixels a second.
    Up(f32, f32),
    Cancel,
}

impl Screens {
    pub fn new(host: Box<dyn Host>) -> Screens {
        Screens { app: App::default(), ui: Ui::new(host) }
    }

    /// Takes in what Kotlin tells; false when it makes no sense.
    pub fn tell(&mut self, what: i32, args: &[u8]) -> bool {
        self.ui.busy = true;
        Tell::number(what).and_then(|what| self.app.tell(&mut self.ui, what, &mut Args(args))).is_some()
    }

    /// Makes the frame for [now], in seconds, ready to be read from the painter.
    pub fn frame(&mut self, now: f64) {
        let Screens { app, ui } = self;
        ui.now = now;
        ui.wake = None;
        ui.busy = false;
        ui.touch_tick(app);
        // Again when a list turns out to be another size than the last time, which is rare.
        for _ in 0..3 {
            ui.begin();
            app.view(ui);
            ui.settle();
            if !ui.again {
                break;
            }
        }
        app.launch(ui);
        ui.paint();
        ui.host.fields_left(&ui.painter.fields);
        for act in std::mem::take(&mut ui.later) {
            (act.0)(app, ui);
            ui.busy = true;
        }
        ui.encode(app.wants_back(ui));
        ui.tidy();
    }

    /// A finger at [x], [y]. Answers with the text field it came down on, which takes it from there.
    pub fn touch(&mut self, now: f64, what: Touched, x: f32, y: f32) -> Option<i32> {
        let Screens { app, ui } = self;
        ui.now = ui.now.max(now);
        match what {
            Touched::Down => return ui.touch_down(x, y),
            Touched::Move => ui.touch_move(app, x, y),
            Touched::Up(vx, vy) => ui.touch_up(app, x, y, vx, vy),
            Touched::Cancel => ui.touch_cancel(app),
        }
        None
    }

    /// Where everything was left, for [Tell::Kept].
    pub fn keep(&self) -> Vec<u8> {
        crate::app::kept::keep(&self.app, &self.ui)
    }

    /// What a screen reader or a keyboard asks for.
    pub fn wish(&mut self, which: i32, wish: Wish) -> bool {
        let Screens { app, ui } = self;
        ui.answer(app, which, wish)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::app::words;
    use crate::samples::{Inbox, PHONE, PHONE_SMALL, Paper, Phone, all, chat, every, open, start, tap};
    use crate::ui::sem::{Said, number};
    use std::collections::HashSet;

    fn said(screens: &Screens) -> String {
        screens.ui.said().iter().map(|s| format!("{}{}\n", s.label.as_deref().unwrap_or_default(), s.text)).collect()
    }

    fn inbox(phone: Phone, page: &Inbox) -> Screens {
        let mut screens = open(Box::new(Paper), phone, 1, vec![page.state()]);
        screens.frame(0.0);
        screens
    }

    #[test]
    fn the_inbox_says_everything_on_it() {
        let all = said(&inbox(PHONE, &Inbox { balances: true, ticket: true, ..Inbox::default() }));
        for words in ["For you", "Rafi", "482 913", "৳12,450.50", "Search messages"] {
            assert!(all.contains(words), "{words} is missing from\n{all}");
        }
    }

    #[test]
    fn a_tap_on_a_chat_opens_it() {
        let mut screens = inbox(PHONE, &Inbox::default());
        let card = screens.ui.said().into_iter().find(|s| s.text.contains("tickets?")).expect("the card");
        let [x, y, w, h] = card.place;
        tap(&mut screens, 0.0, x + w / 2.0, y + h / 2.0);
        assert_eq!(screens.app.said.len(), 2, "drawn, and opened");
    }

    #[test]
    fn nothing_moves_once_the_inbox_is_still() {
        let mut screens = inbox(PHONE_SMALL, &Inbox { stacked: true, ahead: true, questions: true, ..Inbox::default() });
        screens.frame(1.0);
        assert_eq!(screens.ui.painter.out[0] as i32, -1);
        let quiet = screens.ui.painter.out.len();
        assert!(quiet < 12, "{quiet} numbers for a frame that changed nothing");
    }

    #[test]
    fn every_screen_opens_says_something_and_lies_still() {
        let on_its_side = Phone { w: 915.0, h: 412.0, ..PHONE };
        let tablet = Phone { w: 800.0, h: 1280.0, density: 2.0, ..PHONE };
        for phone in [PHONE, PHONE_SMALL, Phone { night: false, ..PHONE }, on_its_side, tablet] {
            for (name, kind, states) in every() {
                let mut screens = open(Box::new(Paper), phone, kind, states);
                for second in 0..3 {
                    screens.frame(f64::from(second));
                }
                assert!(!screens.ui.said().is_empty(), "{name} says nothing");
                assert_eq!(screens.ui.painter.out[0] as i32, -1, "{name} wants another frame");
                // A screen reader keeps its place by these.
                let all = screens.ui.said();
                let numbers: HashSet<i32> = all.iter().map(Said::number).collect();
                assert_eq!(numbers.len(), all.len(), "two pieces of {name} have one number");
                let quiet = screens.ui.painter.out.len();
                assert!(quiet < 30, "{name} still changes: {quiet} numbers");
            }
        }
    }

    /// Numbers that look random and are the same every time.
    struct Dice(u64);

    impl Dice {
        fn roll(&mut self, sides: usize) -> usize {
            self.0 = self.0.wrapping_mul(6_364_136_223_846_793_005).wrapping_add(1_442_695_040_888_963_407);
            (self.0 >> 33) as usize % sides
        }

        fn to(&mut self, most: f32) -> f32 {
            self.roll(1001) as f32 / 1000.0 * most
        }
    }

    /// Does one thing a person, a keyboard or a screen reader could do, and answers with what it was.
    fn meddle(screens: &mut Screens, dice: &mut Dice, now: &mut f64) -> String {
        let (w, h) = (screens.ui.env.w, screens.ui.env.h);
        let mut step = |screens: &mut Screens, by: f64| {
            *now += by;
            screens.frame(*now);
            *now
        };
        let said = screens.ui.said();
        let some = (!said.is_empty()).then(|| said[dice.roll(said.len())].clone());
        let place = some.as_ref().map_or((w / 2.0, h / 2.0), |s| ((s.place[0] + s.place[2]) / 2.0, (s.place[1] + s.place[3]) / 2.0));
        let (x, y) = if dice.roll(4) == 0 { (dice.to(w), dice.to(h)) } else { place };
        let fields: Vec<i32> = said.iter().filter_map(|s| s.field).collect();
        let at = step(screens, 0.016);
        match dice.roll(9) {
            0 | 1 => {
                tap(screens, at, x, y);
                format!("tap {x} {y}")
            }
            2 => {
                screens.touch(at, Touched::Down, x, y);
                let at = step(screens, 0.6);
                screens.touch(at, Touched::Up(0.0, 0.0), x, y);
                format!("hold {x} {y}")
            }
            3 | 4 => {
                let (to_x, to_y) = if dice.roll(2) == 0 { (dice.to(w), y) } else { (x, dice.to(h)) };
                screens.touch(at, Touched::Down, x, y);
                for part in [0.3, 0.6, 1.0] {
                    let at = step(screens, 0.016);
                    screens.touch(at, Touched::Move, x + (to_x - x) * part, y + (to_y - y) * part);
                }
                let end = if dice.roll(6) == 0 { Touched::Cancel } else { Touched::Up((to_x - x) * 8.0, (to_y - y) * 8.0) };
                screens.touch(*now, end, to_x, to_y);
                format!("pull {x} {y} to {to_x} {to_y}, {end:?}")
            }
            5 | 6 => {
                let Some(some) = some else { return String::new() };
                let wish = match dice.roll(4) {
                    0 => Wish::Click,
                    1 => Wish::LongClick,
                    2 => Wish::Scroll(dice.roll(2) == 0),
                    _ if some.actions.is_empty() => Wish::Set(dice.to(1.0)),
                    _ => Wish::Action(dice.roll(some.actions.len())),
                };
                let told = format!("ask {wish:?} of {} {}", some.label.as_deref().unwrap_or_default(), some.text);
                screens.wish(some.number(), wish);
                told
            }
            7 => {
                let Some(&field) = fields.first() else { return String::new() };
                let what = ["", "আম্মু", "taka 500", "01712345678", "👩‍👩‍👧 line\nline"][dice.roll(5)];
                assert!(screens.tell(Tell::Focused as i32, &all![i64::from(field), true].bytes()));
                assert!(screens.tell(Tell::Typed as i32, &all![i64::from(field), what].bytes()));
                if dice.roll(3) == 0 {
                    assert!(screens.tell(Tell::Entered as i32, &all![i64::from(field)].bytes()));
                }
                format!("type {what}")
            }
            _ => {
                let last = 2 + dice.roll(2) as i64;
                for (phase, share) in [(0, 0), (1, dice.roll(1000) as i64), (last, 0)] {
                    assert!(screens.tell(Tell::Back as i32, &all![phase, share].bytes()));
                    step(screens, 0.016);
                }
                format!("back {last}")
            }
        }
    }

    /// Whatever fingers, a keyboard and a screen reader do, a screen goes on, and lies still again once they are done.
    #[test]
    fn nothing_done_to_a_screen_breaks_it_or_keeps_it_busy() {
        let moving = Phone { pace: 1.0, ..PHONE };
        for (seed, (name, kind, states)) in every().into_iter().enumerate() {
            let mut screens = open(Box::new(Paper), moving, kind, states);
            let (mut dice, mut now) = (Dice(seed as u64 + 1), 0.0);
            let mut done = Vec::new();
            for _ in 0..60 {
                done.push(meddle(&mut screens, &mut dice, &mut now));
                let said = screens.ui.said();
                let numbers: HashSet<i32> = said.iter().map(Said::number).collect();
                assert_eq!(numbers.len(), said.len(), "two pieces of {name} have one number after {done:#?}");
            }
            for _ in 0..600 {
                now += 0.016;
                screens.frame(now);
            }
            assert_eq!(screens.ui.painter.out[0] as i32, -1, "{name} still wants frames after {done:#?}");
        }
    }

    /// The pages either side wait until the first one has landed, so the app opens with less to do (v2.5.1).
    #[test]
    fn the_page_beside_is_made_once_the_first_one_has_landed() {
        let moving = Phone { pace: 1.0, ..PHONE };
        let mut screens = open(Box::new(Paper), moving, 1, vec![Inbox::default().state()]);
        let beside = |s: &Screens| s.ui.nodes.iter().filter(|n| n.x.abs() == s.ui.env.w).count();
        for frame in 0..3 {
            screens.frame(f64::from(frame) / 60.0);
        }
        assert_eq!(beside(&screens), 0);
        for frame in 3..180 {
            screens.frame(f64::from(frame) / 60.0);
        }
        assert_eq!(beside(&screens), 1);
    }

    #[test]
    fn a_receipt_and_the_place_in_a_list_are_there_again_after_android_closed_bubble() {
        let states = || chat::bank(false).states();
        let mut before = open(Box::new(Paper), PHONE, 5, states());
        before.frame(0.0);
        let opened = before.ui.said().into_iter().rfind(|s| s.click.as_deref() == Some(words::RECEIPT_OPEN)).expect("an older receipt");
        let Screens { app, ui } = &mut before;
        assert!(ui.tap(app, opened.id, false));
        before.frame(1.0);
        let list = before.ui.said().into_iter().find(|s| s.scrolls.is_some()).expect("the list").id;
        assert!(before.wish(number(list), Wish::Scroll(true)));
        before.frame(2.0);
        before.frame(3.0);

        let mut after = Screens::new(Box::new(Paper));
        assert!(after.tell(Tell::Kept as i32, &before.keep()));
        start(&mut after, PHONE, 5, states());
        after.frame(0.0);
        after.frame(1.0);
        assert_eq!(said(&after), said(&before));
    }

    #[test]
    fn what_makes_no_sense_is_not_brought_back() {
        let mut screens = Screens::new(Box::new(Paper));
        assert!(!screens.tell(Tell::Kept as i32, &[1, 2, 3]));
        start(&mut screens, PHONE, 5, chat::rafi().states());
        screens.frame(0.0);
    }

    /// Presses what says [words], and lets everything come to rest.
    fn press(screens: &mut Screens, at: f64, words: &str) {
        let id = screens.ui.said().into_iter().find(|s| s.text == words).expect(words).id;
        let Screens { app, ui } = screens;
        assert!(ui.tap(app, id, false));
        for more in 0..3 {
            screens.frame(at + f64::from(more));
        }
    }

    /// The newest receipt here is text 8 of 60: that one comes up, right under the header.
    #[test]
    fn a_receipt_leads_to_its_own_text() {
        for phone in [PHONE, Phone { pace: 1.0, ..PHONE }] {
            let mut bank = chat::bank(false);
            let text = |id: i64| chat::bubble(id, &format!("Text {id}."), chat::given(true, true));
            bank.rows = (2..=60).map(text).chain([text(1)]).collect();
            let mut screens = open(Box::new(Paper), phone, 5, bank.states());
            screens.frame(0.0);
            screens.frame(1.0);
            press(&mut screens, 2.0, words::RECEIPT_SEE_SMS);
            let place = |words: &str| screens.ui.said().into_iter().find(|s| s.text == words).expect(words).place;
            let (tabs, text) = (place(words::RECEIPTS_ORIGINAL), place("Text 8."));
            let below = text[1] - tabs[1] - tabs[3];
            assert!((0.0..130.0).contains(&below), "its own text is {below} under the header");
        }
    }

    #[test]
    fn the_header_is_read_before_what_is_under_it() {
        for (kind, states) in [(5, chat::rafi().states()), (5, chat::bank(false).states())] {
            let mut screens = open(Box::new(Paper), PHONE, kind, states);
            screens.frame(0.0);
            screens.frame(1.0);
            assert!(said(&screens).starts_with(words::CHAT_BACK));
        }
    }
}
