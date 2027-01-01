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

    /// What a screen reader or a keyboard asks for.
    pub fn wish(&mut self, which: i32, wish: Wish) -> bool {
        let Screens { app, ui } = self;
        ui.answer(app, which, wish)
    }
}

#[cfg(test)]
mod tests {
    use crate::samples::{Inbox, PHONE, PHONE_SMALL, Paper, Phone, open, tap};
    use crate::screens::Screens;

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
    fn a_screen_reader_can_tell_every_piece_apart() {
        for page in [Inbox::default(), Inbox { selecting: true, ..Inbox::default() }, Inbox { menu: true, ..Inbox::default() }] {
            assert!(inbox(PHONE, &page).ui.numbers_are_unique());
        }
    }
}
