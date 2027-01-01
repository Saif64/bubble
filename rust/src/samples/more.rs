//! The other screens as the picture tests show them.

use super::{To, all, maybe};

/// New message: to one person, "Ra" typed for a second.
pub fn new_message() -> Vec<To> {
    let head = all![
        0,
        vec![all!["Nusrat", "01911000002"]],
        "SIM 1 · GP",
        false,
        true,
        false,
        To::List(vec![]),
        To::Null,
        false,
        "Ra",
        1,
        "Running 10 min late 🙏",
        1,
    ];
    let contact = |name: &str, number: &str, detail: &str| all![name, number, detail, To::Null];
    let found = vec![
        contact("Rafi", "01711000000", "Mobile · GP"),
        contact("Rahat Bhai", "01811000001", "Mobile · Robi"),
        contact("Tanvir Rahman", "01911000003", "Work · Banglalink"),
    ];
    vec![head, all![1, found]]
}

pub fn new_message_bangla() -> Vec<To> {
    let head = all![0, To::List(vec![]), To::Null, false, false, false, To::List(vec![]), To::Null, false, "", 1, "", 1];
    let contact = |name: &str, number: &str, detail: &str| all![name, number, detail, To::Null];
    vec![head, all![1, vec![contact("আম্মু", "01711000004", "Mobile · GP"), contact("রাফি ভাই", "01811000005", "Mobile · Robi")]]]
}

fn hit(thread: i64, key: &str, title: &str, time: &str, text: &str, found: (i64, i64)) -> To {
    all![thread, key, title, time, text, true, found.0, found.1, To::Null]
}

pub fn search() -> Vec<To> {
    let found = vec![
        hit(1, "m1", "Rafi", "8:47", "Can you send the bKash for the tickets?", (31, 38)),
        hit(2, "m2", "Cox's Bazar Trip", "Mon", "Bus tickets are booked for Friday", (4, 11)),
        hit(3, "m3", "Shohoz", "Mon", "Your tickets PNR 8XK2 confirmed", (5, 12)),
    ];
    vec![all!["tickets", To::List(vec![]), found, "tickets", 1]]
}

/// "taka" finds "টাকা" too, behind long names and deep in a text.
pub fn search_banglish() -> Vec<To> {
    let found = vec![
        hit(1, "m0", "bKash", "9:12", "আপনার বিকাশ অ্যাকাউন্টে ৫০০ টাকা জমা হয়েছে", (28, 32)),
        hit(2, "m1", "Dhaka Electric Supply Company Limited", "Yesterday", "Your bill of 2,340 taka is due on 28 Dec", (19, 23)),
        hit(3, "m2", "তিতাস গ্যাস ট্রান্সমিশন অ্যান্ড ডিস্ট্রিবিউশন কোম্পানি", "Mon", "ডিসেম্বর মাসের বিল ১,০৮০ টাকার মধ্যে পরিশোধ করুন", (25, 30)),
    ];
    vec![all!["taka", To::List(vec![]), found, "taka", 1]]
}

pub fn search_empty() -> Vec<To> {
    vec![all!["pizza", To::List(vec![]), To::List(vec![]), "pizza", 1]]
}

/// What may be different about a profile.
#[derive(Default)]
pub struct Person {
    pub title: Option<&'static str>,
    pub money: bool,
    pub blocking: bool,
    pub deleting: bool,
}

pub fn profile(p: &Person) -> Vec<To> {
    let paid = |thread: i64, out: Option<bool>, amount: &str, date: &str, paid: Option<&str>| all![thread, out, amount, date, paid];
    let lines = vec![
        paid(2, None, "৳1,02,340", "20 Dec", None),
        paid(1, Some(true), "৳1,200", "14 Dec", None),
        paid(2, None, "৳1,200", "12 Dec", Some("14 Dec")),
        paid(1, Some(false), "৳1,02,340", "28 Nov", None),
        paid(1, Some(true), "৳12,44,100.50", "3 Nov", None),
    ];
    let money = p.money.then(|| all!["৳12,45,300.50", "৳1,02,340", lines]);
    let number = "+880 1••• ••• 456";
    let (title, block) = (p.title.unwrap_or("Rafi"), if p.blocking { "+880 1" } else { "" });
    vec![all![
        1,
        title,
        To::Null,
        "Mobile · GP",
        number,
        true,
        true,
        true,
        false,
        false,
        false,
        0xFF0A_84FF_i64,
        "Pop",
        maybe(money),
        p.blocking,
        p.deleting,
        false,
        block,
        1,
    ]]
}

pub fn media() -> Vec<To> {
    let photos = (0..5).map(|i| format!("content://mms/part/{i}").into()).collect::<Vec<To>>();
    let links = ["shohoz.com/bus/booking/8XK2", "maps.app.goo.gl/coxs-bazar"].map(To::from).into_iter().collect::<Vec<To>>();
    vec![all!["Rafi", photos, links]]
}
