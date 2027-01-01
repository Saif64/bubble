//! Codes and money, what waits or is hidden, and the settings, as the picture tests show them.

use super::{To, all, maybe};

fn paid(id: i64, title: &str, amount: &str, incoming: bool, sender: &str, detail: &str) -> To {
    all![id, id, title, amount, incoming, sender, detail]
}

pub fn codes() -> Vec<To> {
    let cards = vec![
        all![1, 1, "482 913", "16216 · Login code · 8:30 AM", false],
        all![2, 2, "739 204", "bKash · Verification · 7:58 AM", false],
        all![3, 3, "5521", "Daraz · Yesterday", true],
    ];
    vec![all![cards, 24]]
}

pub fn no_codes() -> Vec<To> {
    vec![all![To::List(vec![]), 0]]
}

pub fn money() -> Vec<To> {
    let rows = vec![
        paid(1, "Cash In", "+৳2,500", true, "bKash", "bKash · Today 9:12"),
        paid(2, "Send Money", "−৳1,000", false, "Nagad", "Nagad · Yesterday"),
        paid(3, "Card purchase", "−৳1,820", false, "Bank", "Bank · 4 Dec"),
    ];
    vec![all!["December so far", "৳12,500", "৳4,320", 740, rows]]
}

pub fn fees() -> Vec<To> {
    let kinds = ["৳575", "৳460", "৳1,00,150", "৳1,150", "৳63.50"].iter().zip(0..).map(|(sum, kind)| all![kind, *sum]).collect::<Vec<To>>();
    let fee = |id, sender, amount, date| paid(id, sender, amount, false, sender, date);
    let rows = vec![
        fee(1, "bKash", "৳18.50", "9:12"),
        fee(2, "Dhaka Mercantile Cooperative Bank Limited", "৳1,00,150", "Sat"),
        fee(3, "সোনালী দিন সমবায় ব্যাংক লিমিটেড", "৳575", "4 Dec"),
        fee(4, "DBBL", "৳230", "30 Jun"),
    ];
    vec![maybe(Some(all!["2026", "৳1,02,398.50", kinds, rows]))]
}

pub fn no_fees() -> Vec<To> {
    vec![maybe(Some(all!["2026", "৳0", To::List(vec![]), To::List(vec![])]))]
}

pub fn services() -> Vec<To> {
    let service = |id: i64, sender: &str, name: &str, cost: Option<&str>, period: Option<i64>, stops: bool| {
        all![id, id, sender, name, cost, period, "12 Dec", stops]
    };
    let all = vec![
        service(1, "21213", "News Alert", Some("৳2.78"), Some(0), true),
        service(2, "Banglar Khobor", "Premier League Live Score and Commentary", Some("৳1,02,340.50"), Some(2), true),
        service(3, "ডাক্তার", "প্রতিদিনের স্বাস্থ্য পরামর্শ ও জরুরি সেবা", Some("৳15"), Some(1), true),
        service(4, "GP Info", "Welcome Tune", Some("৳30"), Some(2), false),
        service(5, "1234", "1234", None, None, true),
    ];
    vec![maybe(Some(To::List(all)))]
}

pub fn no_services() -> Vec<To> {
    vec![maybe(Some(To::List(vec![])))]
}

pub fn file(some: bool) -> Vec<To> {
    vec![if some { all![0, "1 Dec 2026", "22 Dec 2026", 184] } else { all![To::Null, "28 Sep 2026", "30 Sep 2026", 0] }]
}

pub fn scheduled(failed: bool) -> Vec<To> {
    let mut all = vec![
        all![1, "Ammu", "Tomorrow 8:00 AM", "Happy birthday Ammu! 🎂", false],
        all![2, "Office group", "Mon 9:30 AM", "Running late today, start without me", false],
        all![3, "Rafi", "Every Fri 6 PM", "Football tonight?", false],
    ];
    if failed {
        all.push(all![4, "আম্মু", "Not sent", "ওষুধ খেয়েছ?", true]);
    }
    vec![all![maybe(Some(To::List(all))), maybe(None), false]]
}

pub fn none_scheduled() -> Vec<To> {
    vec![all![maybe(Some(To::List(vec![]))), maybe(None), false]]
}

/// The Send later sheet: for a new text, or for one that waits.
pub fn later(editing: bool) -> Vec<To> {
    let times =
        ["Tonight 8:00 PM", "Tomorrow 8:00 AM", "Tomorrow 6:00 PM"].iter().zip(1..).map(|(t, at)| all![at, *t]).collect::<Vec<To>>();
    vec![all![maybe(None), maybe(Some(all![times, 1, To::Null, if editing { 2 } else { 0 }, editing])), false]]
}

pub fn hidden(any: bool) -> Vec<To> {
    let (chats, messages) = if any {
        let chats = vec![all!["c1", "Rafi", To::Null, "Call me when you land", "9:12 AM"]];
        let text = "The blue box is under the stairs, behind the old radio. Don't tell Tanvir yet.";
        (chats, vec![all!["m1", "Nadia", To::Null, text, "Mon"], all!["m2", "আম্মু", To::Null, "পৌঁছে গেছি, ধন্যবাদ!", "4 Dec"]])
    } else {
        (vec![], vec![])
    };
    vec![maybe(Some(all![chats, messages]))]
}

pub fn flag(on: bool) -> Vec<To> {
    vec![all![on]]
}

/// What may be different about the settings.
#[derive(Default)]
pub struct Set {
    pub page: i64,
    pub theme: Option<i64>,
    pub accent: Option<i64>,
    pub theirs: i64,
    pub contrast: bool,
    pub paper: i64,
    /// A week for codes, no promos, and something deleted.
    pub tidy: bool,
}

pub fn settings(s: &Set) -> Vec<To> {
    let replies = ["On my way 🚗", "Call you back in 5 minutes", "Can't talk now, text me", "পৌঁছে গেছি, ধন্যবাদ!"];
    let replies: Vec<To> = replies.map(To::from).into();
    let log: Vec<To> = if s.tidy { vec!["6 Dec · 6 codes".into()] } else { vec![] };
    let people = vec![all!["thread-1", "Ammu"]];
    let look = all![s.page, s.theme.unwrap_or(3), s.accent, s.theirs, 1000, s.contrast, s.paper, 300, To::Null, 0];
    let chats = all![0, 3, true, -1, true];
    let smart = all![true, true, !s.tidy, true, if s.tidy { 168 } else { 0 }, true, 0, log];
    vec![all![look, chats, smart, true, true, false, replies, To::List(vec![]), people]]
}
