//! Made-up texts on made-up screens, to try the screens without a phone. Names, numbers and amounts are invented.

use crate::app::Tell;
use crate::screens::{Screens, Touched};
use crate::ui::build::{Field, Host};
use crate::ui::text::{Ask, Laid};
use crate::wire::Answer;

pub mod chat;
pub mod more;
pub mod pages;

/// What crosses from Kotlin, in the order it is written.
pub enum To {
    Null,
    N(i64),
    T(String),
    All(Vec<To>),
    /// Its count, then each.
    List(Vec<To>),
}

impl From<i64> for To {
    fn from(n: i64) -> To {
        To::N(n)
    }
}

impl From<bool> for To {
    fn from(on: bool) -> To {
        To::N(i64::from(on))
    }
}

impl From<&str> for To {
    fn from(text: &str) -> To {
        To::T(text.to_owned())
    }
}

impl<T: Into<To>> From<Option<T>> for To {
    fn from(value: Option<T>) -> To {
        value.map_or(To::Null, Into::into)
    }
}

impl From<String> for To {
    fn from(text: String) -> To {
        To::T(text)
    }
}

impl From<Vec<To>> for To {
    fn from(list: Vec<To>) -> To {
        To::List(list)
    }
}

/// Values one after another, as `Rust.kt` puts them.
macro_rules! all {
    ($($v:expr),* $(,)?) => { $crate::samples::To::All(vec![$($v.into()),*]) };
}
pub(crate) use all;

/// A flag, and what follows it when it is set.
pub fn maybe(value: Option<To>) -> To {
    value.map_or(To::N(0), |v| To::All(vec![To::N(1), v]))
}

impl To {
    fn write(&self, out: Answer) -> Answer {
        match self {
            To::Null => out.long(None),
            To::N(n) => out.long(*n),
            To::T(text) => {
                let units: Vec<u8> = text.encode_utf16().flat_map(u16::to_be_bytes).collect();
                out.bytes(Some(&units))
            }
            To::All(all) => all.iter().fold(out, |out, v| v.write(out)),
            To::List(list) => list.iter().fold(out.long(list.len() as i64), |out, v| v.write(out)),
        }
    }

    pub fn bytes(&self) -> Vec<u8> {
        self.write(Answer::default()).0
    }
}

/// A phone to show them on.
#[derive(Clone, Copy)]
pub struct Phone {
    pub w: f32,
    pub h: f32,
    pub density: f32,
    pub font_scale: f32,
    pub night: bool,
    pub pace: f32,
}

pub const PHONE: Phone = Phone { w: 412.0, h: 915.0, density: 3.0, font_scale: 1.0, night: true, pace: 0.0 };
pub const PHONE_SMALL: Phone = Phone { w: 360.0, h: 800.0, density: 2.0, font_scale: 1.3, night: true, pace: 0.0 };

/// The screens on [phone], with one page on them, told each of [states].
pub fn open(host: Box<dyn Host>, phone: Phone, kind: i64, states: Vec<To>) -> Screens {
    let mut screens = Screens::new(host);
    start(&mut screens, phone, kind, states);
    screens
}

/// Tells new screens of the phone they are on, and of their page.
pub fn start(screens: &mut Screens, phone: Phone, kind: i64, states: Vec<To>) {
    let t = |v: f32| To::N((v * 1000.0) as i64);
    let scale = (phone.w.min(phone.h) / 300.0).clamp(1.0, 1.3);
    let (w, h) = (phone.w * phone.density, phone.h * phone.density);
    let none = || t(0.0);
    let window =
        To::All(vec![t(w), t(h), t(phone.density), t(scale), t(phone.font_scale), none(), none(), none(), none(), none(), t(phone.pace)]);
    assert!(screens.tell(Tell::Window as i32, &window.bytes()));
    assert!(screens.tell(Tell::Choices as i32, &all![phone.night, 3, Option::<i64>::None, 0, false, 1000].bytes()));
    assert!(screens.tell(Tell::Stack as i32, &To::List(vec![all!["page", kind]]).bytes()));
    for state in states {
        assert!(screens.tell(Tell::State as i32, &all!["page", state].bytes()), "the page can't be read");
    }
}

fn item(thread: i64, title: &str, snippet: &str, time: &str, unread: bool) -> To {
    all![thread, title, snippet, time, unread, To::Null, false, To::Null, false]
}

fn row(item: To, amount: &str, incoming: bool) -> To {
    all![item, amount, incoming]
}

fn group(title: &str, rows: Vec<To>, count: i64, see_all: &str, unread: Vec<i64>) -> To {
    all![title, rows, count, see_all, unread.into_iter().map(To::N).collect::<Vec<To>>()]
}

/// The inbox, and what may be on it besides the chats.
#[derive(Default)]
pub struct Inbox {
    pub asking: bool,
    pub bangla: bool,
    pub stacked: bool,
    pub quiet: bool,
    pub ticket: bool,
    pub copied: bool,
    pub balances: bool,
    pub ahead: bool,
    pub questions: bool,
    pub menu: bool,
    pub filters: bool,
    pub selecting: bool,
    pub deleting: i64,
    pub moving: bool,
    pub undo: bool,
    pub cleaning: bool,
    pub empty: bool,
    /// Unknown numbers in their tab.
    pub unknown: i64,
}

impl Inbox {
    pub fn state(&self) -> To {
        let rafi = || item(2, "Rafi", "Can you send the bKash for the tickets? ৳1,200 for both", "8:47", true);
        let bkash = || item(10, "bKash", "Cash In Tk 2,500.00 successful. Balance Tk 14,210.40.", "9:12", true);
        let ammu = || item(1, "Ammu", "Did you eat breakfast? Call me when you are free", "7:58", false);
        let nusrat = || item(3, "Nusrat", "Sent you the photos from Cox's Bazar", "Yesterday", false);
        let amex = || item(12, "CITY_AMEX", "Card 4412 charged BDT 1,820.00 at Shwapno", "Yesterday", false);
        let redx = || item(13, "REDX", "Your parcel is out for delivery", "8:30", false);
        let card = |item: To, count: i64, kind: Option<&str>, call: Option<&str>| all![item, count, kind, call];
        let mut stack = vec![card(rafi(), 2, None, None)];
        if self.bangla {
            let text = "বাসায় পৌঁছে গেছি, চিন্তা করো না। রাতে কথা হবে ইনশাআল্লাহ।";
            stack = vec![card(item(20, "আম্মু", text, "9:40", true), 1, None, None)];
        }
        if self.stacked {
            let rider = item(30, "REDX", "Your parcel arrives today. Rider: 01712345678", "8:30", true);
            stack.push(card(rider, 1, Some("Deliveries"), Some("01712345678")));
            stack.push(card(item(31, "DESCO", "Your bill is BDT 2,340, due 20 Dec", "8:02", true), 1, Some("Bills"), None));
        }
        if self.quiet {
            stack.clear();
        }
        let plain = |i: To| row(i, "", false);
        let people = vec![
            group(
                "New",
                vec![plain(rafi()), plain(item(4, "Tanvir", "I will be at the station by 7", "Mon", true))],
                2,
                "People",
                vec![2, 4],
            ),
            group("Earlier", vec![plain(ammu()), plain(nusrat())], 9, "People", vec![]),
        ];
        let money =
            vec![group("Bank and wallet", vec![row(bkash(), "+৳2,500", true), row(amex(), "−৳1,820", false)], 2, "Money", vec![10])];
        let texts = [
            "Bhai, ami apnar parcel niye niche achi",
            "প্রিয় গ্রাহক, আজ আপনার জন্য বিশেষ সেবা",
            "Eid style starts here! Enjoy 10 percent less this week",
        ];
        let numbers: Vec<To> = (0..self.unknown)
            .map(|i| {
                plain(item(
                    100 + i,
                    &format!("+88017000000{}", 10 + i),
                    texts[(i % 3) as usize],
                    if i == 0 { "10:20" } else { "29 Nov" },
                    i == 0,
                ))
            })
            .collect();
        let unknown = if numbers.is_empty() { vec![] } else { vec![group("Earlier", numbers, self.unknown, "Unknown", vec![100])] };
        let other = vec![group(
            "Offers",
            vec![plain(item(14, "Shwapno", "Win a gift voucher! Offer till 15 Dec", "Fri", false))],
            12,
            "Promos",
            vec![],
        )];
        let groups: Vec<To> = [vec![], people, money, vec![group("Parcels", vec![plain(redx())], 1, "Deliveries", vec![])], unknown, other]
            .into_iter()
            .map(To::List)
            .collect();
        let pinned = vec![plain(ammu()), row(bkash(), "+৳2,500", true), plain(nusrat())];
        let home = all![
            "Sunday 13 December",
            stack,
            pinned,
            groups,
            [0, 2, 1, 0, 0, 0].map(To::N).into_iter().collect::<Vec<To>>(),
            maybe(Some(all!["December so far", "৳7,500", "৳6,320"])),
            maybe(Some(plain(redx()))),
            maybe(None),
            2,
            12,
            0,
        ];
        let ticket =
            all![11, 11, "16216", "482913", 4 * 60_000 + 1, self.copied, if self.copied { Some("৳25,000 to Daraz") } else { None }];
        let balance = |thread: i64, sender: &str, detail: &str, amount: &str| all![thread, sender, detail, amount];
        let balances = vec![
            balance(2, "bKash", "8:47", "৳12,450.50"),
            balance(5, "DBBL", "••7890 · 8:12", "৳1,05,000"),
            balance(6, "BRAC BANK", "••1234 · Yesterday", "৳48,320"),
            balance(7, "Nagad", "Mon", "৳860"),
        ];
        let question = |thread: i64, name: &str, text: &str, time: &str| all![thread, name, To::Null, text, time, thread];
        let questions = vec![
            question(51, "Rafi", "Are we still on for tonight? 🍕", "8:47"),
            question(52, "Mohammad Abdullah Al Mamun Chowdhury", "Can you send the bKash for the tickets? ৳1,200 for both", "Yest."),
            question(53, "মোহাম্মদ আব্দুল্লাহ আল মামুন চৌধুরী", "কাল বিকেলে অফিসের পরে আসতে পারবে কি না জানাও, আমরা অপেক্ষা করব", "Sun"),
        ];
        let day = |id: i64, sender: &str, weekday: &str, date: &str, days: i64, detail: &str, reminds: bool| {
            all![id, id, sender, weekday, date, days, detail, true, reminds, To::Null]
        };
        let ahead = vec![
            day(41, "Shohoz", "Wed", "23", 1, "Trip tomorrow", false),
            day(42, "GP", "Fri", "25", 3, "Ends in 3 days", false),
            day(43, "Dhaka Electric Supply Company Limited", "Mon", "28", 6, "Due in 6 days · ৳1,02,340 · Reminder today 9:00 AM", true),
            day(44, "তিতাস গ্যাস ট্রান্সমিশন অ্যান্ড ডিস্ট্রিবিউশন", "Wed", "30", 8, "Due in 8 days · ৳1,080", false),
        ];
        let filters = [("All", 48), ("People", 21), ("Codes", 6), ("Money", 9), ("Promos", 12), ("Unknown", 4), ("Blocked", 3)];
        let chats = vec![
            item(10, "bKash", "Cash In Tk 2,500.00 successful.", "9:12", false),
            item(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", true),
            item(11, "16216", "Your verification code is 482913.", "8:30", false),
            item(3, "Nusrat", "Sent you the photos", "Yest.", false),
        ];
        let when = |on: bool, list: Vec<To>| if on { list } else { vec![] };
        let lists = self.selecting || self.empty;
        all![
            false,
            self.selecting,
            "All",
            "Messages",
            self.filters,
            filters.map(|(key, n)| all![key, if key == "Blocked" { "Spam" } else { key }, n]).into_iter().collect::<Vec<To>>(),
            0,
            3,
            if self.selecting { vec![To::N(10), To::N(11)] } else { vec![] },
            self.deleting,
            self.moving,
            self.undo,
            0,
            if self.cleaning { 1212 } else { 0 },
            if self.cleaning { 108 } else { 0 },
            self.cleaning,
            Some(3),
            maybe(self.menu.then(|| all![rafi(), false])),
            maybe(self.ticket.then_some(ticket)),
            maybe(Some(all![vec![To::from("Your parcel is out for delivery"), To::from("Your parcel reached Dhaka")], "4417"])),
            maybe(None),
            when(self.balances, balances),
            when(self.questions, questions),
            when(self.ahead, ahead),
            when(!self.empty, chats),
            maybe((!lists).then_some(home)),
            self.asking,
        ]
    }
}

/// Lays words out as if every letter were equally wide.
pub struct Paper;

impl Host for Paper {
    fn lay(&mut self, ask: Ask) -> Laid {
        let wide = ask.size * 0.55;
        let high = if ask.line > 0.0 { ask.line } else { ask.size * 1.21 };
        let most = if ask.width < 0.0 { f32::INFINITY } else { ask.width };
        let whole = ask.words.text.chars().count() as f32 * wide;
        let per_line = (most / wide).floor().max(1.0);
        let needed = (whole / wide / per_line).ceil().max(1.0);
        let lines = if ask.look.lines == 0 { needed } else { needed.min(f32::from(ask.look.lines)) };
        let w = if needed > 1.0 { most } else { whole };
        Laid { id: ask.id, w: w.ceil(), h: (lines * high).round(), baseline: high * 0.8, lines: lines as u16, cut: needed > lines }
    }

    fn letter_at(&mut self, _: i32, _: &str, _: f32, _: f32) -> Option<usize> {
        None
    }

    fn load(&mut self, _: i32, _: &str, _: i32) -> Option<(f32, f32)> {
        None
    }

    fn field(&mut self, _: &Field, _: i32, size: f32, line: f32, _: f32) -> f32 {
        if line > 0.0 { line } else { size * 1.21 }
    }
}

/// Puts a finger down and up at a place.
pub fn tap(screens: &mut Screens, now: f64, x: f32, y: f32) {
    screens.touch(now, Touched::Down, x, y);
    screens.touch(now, Touched::Up(0.0, 0.0), x, y);
}

/// Every screen with something on it: its name, its kind and what it is told.
pub fn every() -> Vec<(&'static str, i64, Vec<To>)> {
    let inbox = |page: Inbox| (1, vec![page.state()]);
    let chat = |page: chat::Chat| (5, page.states());
    let person = |p: more::Person| (8, more::profile(&p));
    let set = |page: i64| (10, pages::settings(&pages::Set { page, ..Default::default() }));
    let replies = vec!["On my way", "Call you later"];
    let all = [
        ("the inbox", inbox(Inbox::default())),
        ("the inbox in Bangla", inbox(Inbox { bangla: true, ..Default::default() })),
        ("cards on the inbox", inbox(Inbox { stacked: true, ticket: true, balances: true, ..Default::default() })),
        ("a quiet inbox", inbox(Inbox { quiet: true, questions: true, ahead: true, ..Default::default() })),
        ("an empty inbox", inbox(Inbox { empty: true, ..Default::default() })),
        ("the filters", inbox(Inbox { filters: true, ..Default::default() })),
        ("a chat's menu", inbox(Inbox { menu: true, ..Default::default() })),
        ("selecting", inbox(Inbox { selecting: true, deleting: 2, ..Default::default() })),
        ("moving", inbox(Inbox { selecting: true, moving: true, ..Default::default() })),
        ("cleaning up", inbox(Inbox { cleaning: true, ..Default::default() })),
        ("cleaned up", inbox(Inbox { undo: true, unknown: 3, ..Default::default() })),
        ("no lock to hide with", inbox(Inbox { asking: true, copied: true, ..Default::default() })),
        ("a chat", chat(chat::rafi())),
        ("a chat in Bangla", chat(chat::bangla())),
        ("a chat's states", chat(chat::states())),
        ("a message being written", chat(chat::Chat { attached: true, replies, ..chat::composing() })),
        ("a message held", chat(chat::held("Your code is 482913", true))),
        ("an amount", chat(chat::Chat { paper: 3, ..chat::amounts() })),
        ("a wallet", chat(chat::bkash())),
        ("a bank", chat(chat::bank(true))),
        ("a new message", (6, more::new_message())),
        ("a new message in Bangla", (6, more::new_message_bangla())),
        ("search", (7, more::search())),
        ("search in Banglish", (7, more::search_banglish())),
        ("search for nothing", (7, more::search_empty())),
        ("a profile", person(more::Person::default())),
        ("money between you", person(more::Person { money: true, title: Some("Mitu"), ..Default::default() })),
        ("blocking", person(more::Person { blocking: true, ..Default::default() })),
        ("deleting", person(more::Person { deleting: true, ..Default::default() })),
        ("photos and links", (9, more::media())),
        ("codes", (11, pages::codes())),
        ("no codes", (11, pages::no_codes())),
        ("money", (12, pages::money())),
        ("fees", (15, pages::fees())),
        ("no fees", (15, pages::no_fees())),
        ("paid services", (16, pages::services())),
        ("no paid services", (16, pages::no_services())),
        ("the money file", (17, pages::file(true))),
        ("an empty money file", (17, pages::file(false))),
        ("scheduled", (13, pages::scheduled(true))),
        ("nothing scheduled", (13, pages::none_scheduled())),
        ("send later", (13, pages::later(true))),
        ("hidden", (14, pages::hidden(true))),
        ("nothing hidden", (14, pages::hidden(false))),
        ("locked", (2, pages::flag(true))),
        ("the welcome", (3, pages::flag(true))),
        ("no longer the SMS app", (4, Vec::new())),
        ("settings", set(0)),
        ("appearance", set(1)),
        ("notifications", set(2)),
        ("swipes", set(3)),
        ("reactions", set(4)),
        ("send from", set(5)),
        ("the smart inbox", set(6)),
        ("the wallpaper", set(7)),
        ("the icon", set(8)),
        ("quick replies", set(9)),
    ];
    all.into_iter().map(|(name, (kind, states))| (name, kind, states)).collect()
}
