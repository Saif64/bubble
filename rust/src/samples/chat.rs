//! Chats as the picture tests show them.

use super::{To, all, maybe};

/// A chat, and what may be on it besides the messages.
#[derive(Default)]
pub struct Chat {
    pub title: &'static str,
    pub rows: Vec<To>,
    pub callable: bool,
    pub sim: Option<&'static str>,
    pub parts: bool,
    pub can_send: bool,
    pub draft: &'static str,
    pub replies: Vec<&'static str>,
    pub menu: Option<To>,
    pub deleting: bool,
    pub paper: i64,
    pub money: Option<To>,
    pub later: Option<To>,
    pub remind: bool,
    pub attached: bool,
}

pub fn stamp(text: &str, first: bool) -> To {
    all![0, 1, text, first]
}

/// What may be on a bubble.
#[derive(Default, Clone)]
pub struct On {
    pub out: bool,
    pub tail: bool,
    pub gap: bool,
    pub status: i64,
    pub reaction: Option<&'static str>,
    pub amount: Option<(i64, i64, i64)>,
    pub link: Option<(i64, i64, &'static str)>,
    pub image: bool,
}

pub fn bubble(id: i64, text: &str, on: On) -> To {
    let files = if on.image { vec![all!["content://mms/part/1", 0]] } else { vec![] };
    all![
        1,
        id,
        text,
        on.out,
        on.tail,
        on.gap,
        on.status,
        on.reaction,
        files,
        false,
        maybe(on.amount.map(|(from, to, minor)| all![from, to, minor])),
        on.link.map(|(from, to, target)| all![from, to, target]).into_iter().collect::<Vec<To>>(),
        false,
    ]
}

pub fn given(tail: bool, gap: bool) -> On {
    On { tail, gap, ..On::default() }
}

fn own(tail: bool, gap: bool) -> On {
    On { out: true, ..given(tail, gap) }
}

pub fn rafi() -> Chat {
    Chat {
        title: "Rafi",
        callable: true,
        rows: vec![
            stamp("Today 8:47 PM", true),
            bubble(1, "Are we still on for tonight? 🍕", given(true, false)),
            bubble(2, "Yes! 8pm at the usual place", own(false, true)),
            bubble(3, "Bringing Nusrat too", On { reaction: Some("❤️"), ..own(true, false) }),
            all![2, 3, To::Null],
            bubble(4, "Perfect", given(false, true)),
            bubble(5, "Can you send the bKash for the tickets?", given(true, false)),
        ],
        ..Chat::default()
    }
}

/// A received amount to copy, and quick replies.
pub fn amounts() -> Chat {
    let mut chat = rafi();
    chat.rows.push(bubble(6, "৳1,200 for both", On { amount: Some((0, 6, 120_000)), ..given(true, true) }));
    chat.replies = vec!["On it", "How much each?", "Sent!"];
    chat
}

pub fn bangla() -> Chat {
    Chat {
        title: "আম্মু",
        callable: true,
        rows: vec![
            stamp("Today 9:40 PM", true),
            bubble(1, "বাসায় পৌঁছেছ? রাতের খাবার খেয়েছ?", given(true, false)),
            bubble(2, "হ্যাঁ আম্মু, পৌঁছে গেছি। চিন্তা করো না।", own(false, true)),
            bubble(3, "কাল সকালে ক্ষমা আর জ্ঞানের বইটা নিয়ে আসব ইনশাআল্লাহ", own(true, false)),
            all![2, 3, To::Null],
            bubble(4, "আচ্ছা। সাবধানে থেকো ❤️", given(true, true)),
        ],
        ..Chat::default()
    }
}

/// Delivered, not delivered, waiting for its time, and what there is to know about a message.
pub fn states() -> Chat {
    Chat {
        title: "Ammu",
        callable: true,
        rows: vec![
            stamp("Today 6:10 PM", false),
            bubble(1, "Reached home safely", own(true, false)),
            all![2, 1, 1],
            bubble(2, "Buying the medicine now", On { status: 2, ..own(true, true) }),
            all![3, 2],
            all![4, 3, "Happy birthday Ammu! 🎂", "tomorrow 8:00 AM", false],
            all![5, 1, true, vec![all![0, "6:10 PM"], all![2, "6:11 PM"], all![3, "SIM 1 · GP"], all![5, "1"]]],
        ],
        ..Chat::default()
    }
}

pub fn composing() -> Chat {
    Chat {
        sim: Some("SIM 1 · GP"),
        parts: true,
        can_send: true,
        draft: "আজ রাতে বাস ১০টায় ছাড়বে, তাই ৯:৩০-এর মধ্যে কাউন্টারে চলে এসো। টিকেটের টাকা bKash করে দিয়েছি।",
        ..rafi()
    }
}

/// The third message pressed long.
pub fn held(text: &str, code: bool) -> Chat {
    let reactions = ["❤️", "👍", "👎", "😂", "‼️", "❓"].map(To::from).into_iter().collect::<Vec<To>>();
    Chat {
        rows: vec![
            bubble(1, "Are we still on for tonight? 🍕", given(true, false)),
            bubble(2, "Yes! 8pm at the usual place", own(true, true)),
            bubble(3, "Can you send the bKash for the tickets?", given(true, true)),
        ],
        menu: Some(all![3, text, false, code, code, false, reactions]),
        ..rafi()
    }
}

struct Paid {
    id: i64,
    title: &'static str,
    time: &'static str,
    amount: &'static str,
    incoming: bool,
    balance: &'static str,
    minor: Option<i64>,
    name: &'static str,
    day: &'static str,
    clock: &'static str,
    account: &'static str,
}

impl Paid {
    fn to(&self, trx: &str, fee: &str) -> To {
        let p = self;
        let place = if p.name.is_empty() { p.title } else { p.name };
        let party = if p.name.starts_with('0') { p.name } else { "" };
        all![
            p.id,
            p.title,
            p.time,
            p.amount,
            p.incoming,
            fee,
            p.balance,
            trx,
            party,
            "Dial *247# to check your account.",
            p.minor,
            p.name,
            place,
            p.day,
            p.clock,
            p.account,
            "",
            "13 Dec 2026, 9:12 AM",
        ]
    }
}

/// bKash: a wallet whose texts name people by number.
pub fn bkash() -> Chat {
    let paid = |id, title, time, amount, incoming, balance, minor, name, day, clock| Paid {
        id,
        title,
        time,
        amount,
        incoming,
        balance,
        minor,
        name,
        day,
        clock,
        account: "",
    };
    let day = "8 December";
    let receipts = vec![
        paid(4, "Cash In", "Today 9:12 AM", "+৳2,500", true, "৳14,210.40", Some(250_000), "017••••512", "Today", "9:12 AM")
            .to("BLC4J9K2QX", "৳0"),
        paid(3, "Send Money", "Thu 7:48 PM", "−৳3,000", false, "৳11,710.40", Some(300_000), "015••••087", "Thursday", "7:48 PM").to("", ""),
        paid(2, "Recharge", "8 Dec 1:30 PM", "−৳500", false, "৳14,710.40", Some(50_000), "", day, "1:30 PM").to("", ""),
        paid(1, "", "2 Dec 6:05 PM", "", false, "", None, "", "2 December", "").to("", ""),
    ];
    let place = |name: &str, count: i64, total: i64| all![name, count, total, To::Null];
    let summary = all![
        1_421_040,
        vec![all![2, 1_471_040], all![3, 1_171_040], all![4, 1_421_040]],
        2,
        To::List(vec![]),
        100_000,
        true,
        350_000,
        250_000,
        1_850,
        To::Null,
        vec![place("Send Money", 1, 300_000), place("Recharge", 1, 50_000)],
        To::List(vec![]),
    ];
    Chat { title: "bKash", money: Some(all![receipts, maybe(Some(summary))]), ..Chat::default() }
}

/// A bank whose card texts name shops, with a balance under the low line. [gap] leaves one jump unexplained.
pub fn bank(gap: bool) -> Chat {
    let all: [(i64, &str, i64, i64, &str, &str, &str); 7] = [
        (8, "Foodpanda", 38_200, 106_720, "Yesterday", "11:15 PM", ""),
        (7, "Amana Funville", 30_000, 144_920, "Yesterday", "8:40 PM", ""),
        (6, "", 500_000, 174_920, "Yesterday", "12:17 PM", "Withdrawal"),
        (5, "Foodpanda", 104_400, 674_920, "Sunday", "11:02 PM", ""),
        (4, "Foodpanda", 66_850, 779_320, "Sunday", "7:31 PM", ""),
        (3, "", 85_000, 846_170, "Sunday", "10:19 AM", "Transfer"),
        (2, "Foodpanda", 33_400, 931_170, "Saturday", "10:05 PM", ""),
    ];
    let taka = crate::app::kit::taka;
    let receipts: Vec<To> = all
        .iter()
        .map(|&(id, name, minor, balance, day, clock, title)| {
            let account = if title == "Withdrawal" { "" } else { "••4412" };
            let place = if name.is_empty() { title } else { name };
            let (time, amount) = (format!("{day} {clock}"), format!("−{}", taka(minor)));
            all![
                id,
                title,
                time,
                amount,
                false,
                "",
                taka(balance),
                "",
                name,
                "",
                minor,
                name,
                place,
                day,
                clock,
                account,
                "",
                "13 Dec 2026, 11:15 PM",
            ]
        })
        .collect();
    let place = |name: &str, count: i64, total: i64, before: i64| all![name, count, total, before];
    let gaps = if gap { vec![all![5, "Sunday", 846_170, 674_920, 66_850]] } else { vec![] };
    let summary = all![
        106_720,
        all.iter().rev().map(|r| all![r.0, r.3]).collect::<Vec<To>>(),
        6,
        gaps,
        200_000,
        true,
        2_457_000,
        0,
        0,
        2_247_000,
        vec![
            place("Withdrawal", 3, 1_200_000, 900_000),
            place("Foodpanda", 9, 642_000, 518_000),
            place("Transfer", 4, 485_000, 700_000),
            place("Amana Funville", 1, 30_000, 0),
        ],
        (0..3).map(|_| all![0, "1 Jan", "1 Jan"]).collect::<Vec<To>>(),
    ];
    Chat { title: "BRAC BANK", money: Some(all![receipts, maybe(Some(summary))]), ..Chat::default() }
}

impl Chat {
    /// Its parts, as Kotlin sends them.
    pub fn states(self) -> Vec<To> {
        let head = all![
            0,
            7,
            self.title,
            To::Null,
            self.callable,
            false,
            maybe(self.sim.map(|label| all![1, label])),
            self.can_send,
            maybe(self.parts.then(|| all![96, 134, 2])),
            maybe(self.attached.then(|| all!["content://picked/1", true])),
            self.replies.into_iter().map(To::from).collect::<Vec<To>>(),
            To::Null,
            self.paper,
            300,
            To::Null,
            self.draft,
            1,
        ];
        let times = || vec![all![1, "Today 8:00 PM"], all![2, "Tomorrow 8:00 AM"], all![3, "Tomorrow 6:00 PM"]];
        let over = all![3, maybe(self.menu), self.deleting, false, To::Null, maybe(self.remind.then(|| all![times()])), maybe(self.later),];
        vec![head, all![1, self.rows], all![2, maybe(self.money)], over]
    }
}
