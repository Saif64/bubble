//! What the inbox shows, as `InboxWire.kt` writes it.

use crate::wire::Args;

#[derive(Clone, Default, Debug)]
pub struct Item {
    pub thread: i64,
    pub title: String,
    pub snippet: String,
    pub time: String,
    pub unread: bool,
    pub photo: Option<String>,
    pub muted: bool,
    /// Typed here and not sent yet.
    pub draft: Option<String>,
    /// The newest text didn't go out.
    pub failed: bool,
}

/// A chat, with the latest payment of a service.
#[derive(Clone, Default, Debug)]
pub struct Row {
    pub item: Item,
    pub amount: String,
    pub incoming: bool,
}

/// A big card: an unread chat, how many texts wait in it, and what kind it is when not a person.
#[derive(Clone, Default, Debug)]
pub struct Card {
    pub item: Item,
    pub count: i64,
    pub kind: Option<String>,
    /// A rider's number, in a delivery's text.
    pub call: Option<String>,
}

#[derive(Clone, Default, Debug)]
pub struct Group {
    pub title: String,
    pub rows: Vec<Row>,
    pub count: i64,
    pub see_all: String,
    pub unread: Vec<i64>,
}

#[derive(Clone, Default, Debug)]
pub struct Month {
    pub label: String,
    pub money_in: String,
    pub money_out: String,
}

#[derive(Clone, Default, Debug)]
pub struct Home {
    pub date: String,
    pub stack: Vec<Card>,
    pub pinned: Vec<Row>,
    /// Each tab's cards of rows; For you's place is empty.
    pub groups: Vec<Vec<Group>>,
    pub unread: Vec<i64>,
    pub month: Option<Month>,
    pub delivery: Option<Row>,
    pub bill: Option<Row>,
    pub scheduled: i64,
    pub offers: i64,
    pub spam: i64,
}

/// The newest code under five minutes old.
#[derive(Clone, Default, Debug)]
pub struct Ticket {
    pub id: i64,
    pub thread: i64,
    pub sender: String,
    pub code: String,
    pub left_ms: i64,
    pub copied: bool,
    pub purpose: Option<String>,
}

#[derive(Clone, Default, Debug)]
pub struct Balance {
    pub thread: i64,
    pub sender: String,
    pub detail: String,
    pub amount: String,
}

#[derive(Clone, Default, Debug)]
pub struct Question {
    pub thread: i64,
    pub name: String,
    pub photo: Option<String>,
    pub question: String,
    pub time: String,
    pub date: i64,
}

/// A day a text names.
#[derive(Clone, Default, Debug)]
pub struct Ahead {
    /// The text it is read from.
    pub id: i64,
    pub thread: i64,
    pub sender: String,
    pub weekday: String,
    pub date: String,
    pub days: i64,
    /// "Due in 4 days · ৳2,340 · Reminder Wed 9:00 AM".
    pub detail: String,
    /// It can still be reminded of, or already is.
    pub bell: bool,
    pub reminds: bool,
    /// A bill, and how much it is: the bill widget then leaves it out.
    pub due: Option<String>,
}

#[derive(Clone, Default, Debug)]
pub struct Entry {
    pub key: String,
    pub label: String,
    pub count: i64,
}

#[derive(Clone, Default, Debug)]
pub struct Parcel {
    pub lines: Vec<String>,
    pub code: Option<String>,
}

#[derive(Clone, Default, Debug)]
pub struct Inbox {
    pub loading: bool,
    pub selecting: bool,
    /// The chosen filter's key, and its name as a title.
    pub filter: String,
    pub title: String,
    pub filter_open: bool,
    pub filters: Vec<Entry>,
    /// Pin, Read, Mute, Delete, Off.
    pub swipe_right: i64,
    pub swipe_left: i64,
    pub selected: Vec<i64>,
    pub deleting: i64,
    pub moving: bool,
    pub undo: bool,
    pub cleaned: i64,
    pub old_offers: i64,
    pub old_codes: i64,
    pub cleaning: bool,
    pub hidden: Option<i64>,
    pub menu: Option<(Item, bool)>,
    pub ticket: Option<Ticket>,
    pub parcel: Option<Parcel>,
    /// The unread bill's line: its amount and day, or its text.
    pub bill: Option<(String, Option<String>)>,
    pub balances: Vec<Balance>,
    pub questions: Vec<Question>,
    pub ahead: Vec<Ahead>,
    pub chats: Vec<Item>,
    pub home: Option<Home>,
    /// Hiding was asked for on a phone without a lock.
    pub asking: bool,
}

/// A value that may be missing: a flag, and the value after it.
fn maybe<T>(a: &mut Args, read: impl FnOnce(&mut Args) -> Option<T>) -> Option<Option<T>> {
    if a.flag()? { read(a).map(Some) } else { Some(None) }
}

fn item(a: &mut Args) -> Option<Item> {
    Some(Item {
        thread: a.long()?,
        title: a.text()?,
        snippet: a.text()?,
        time: a.text()?,
        unread: a.flag()?,
        photo: a.text(),
        muted: a.flag()?,
        draft: a.text(),
        failed: a.flag()?,
    })
}

fn row(a: &mut Args) -> Option<Row> {
    Some(Row { item: item(a)?, amount: a.text()?, incoming: a.flag()? })
}

fn group(a: &mut Args) -> Option<Group> {
    Some(Group { title: a.text()?, rows: a.list(row)?, count: a.long()?, see_all: a.text()?, unread: a.list(Args::long)? })
}

fn home(a: &mut Args) -> Option<Home> {
    Some(Home {
        date: a.text()?,
        stack: a.list(|a| Some(Card { item: item(a)?, count: a.long()?, kind: a.text(), call: a.text() }))?,
        pinned: a.list(row)?,
        groups: a.list(|a| a.list(group))?,
        unread: a.list(Args::long)?,
        month: maybe(a, |a| Some(Month { label: a.text()?, money_in: a.text()?, money_out: a.text()? }))?,
        delivery: maybe(a, row)?,
        bill: maybe(a, row)?,
        scheduled: a.long()?,
        offers: a.long()?,
        spam: a.long()?,
    })
}

impl Inbox {
    pub fn read(a: &mut Args) -> Option<Inbox> {
        Some(Inbox {
            loading: a.flag()?,
            selecting: a.flag()?,
            filter: a.text()?,
            title: a.text()?,
            filter_open: a.flag()?,
            filters: a.list(|a| Some(Entry { key: a.text()?, label: a.text()?, count: a.long()? }))?,
            swipe_right: a.long()?,
            swipe_left: a.long()?,
            selected: a.list(Args::long)?,
            deleting: a.long()?,
            moving: a.flag()?,
            undo: a.flag()?,
            cleaned: a.long()?,
            old_offers: a.long()?,
            old_codes: a.long()?,
            cleaning: a.flag()?,
            hidden: a.long(),
            menu: maybe(a, |a| Some((item(a)?, a.flag()?)))?,
            ticket: maybe(a, |a| {
                Some(Ticket {
                    id: a.long()?,
                    thread: a.long()?,
                    sender: a.text()?,
                    code: a.text()?,
                    left_ms: a.long()?,
                    copied: a.flag()?,
                    purpose: a.text(),
                })
            })?,
            parcel: maybe(a, |a| Some(Parcel { lines: a.list(Args::text)?, code: a.text() }))?,
            bill: maybe(a, |a| Some((a.text()?, a.text())))?,
            balances: a.list(|a| Some(Balance { thread: a.long()?, sender: a.text()?, detail: a.text()?, amount: a.text()? }))?,
            questions: a.list(|a| {
                Some(Question {
                    thread: a.long()?,
                    name: a.text()?,
                    photo: a.text(),
                    question: a.text()?,
                    time: a.text()?,
                    date: a.long()?,
                })
            })?,
            ahead: a.list(|a| {
                Some(Ahead {
                    id: a.long()?,
                    thread: a.long()?,
                    sender: a.text()?,
                    weekday: a.text()?,
                    date: a.text()?,
                    days: a.long()?,
                    detail: a.text()?,
                    bell: a.flag()?,
                    reminds: a.flag()?,
                    due: a.text(),
                })
            })?,
            chats: a.list(item)?,
            home: maybe(a, home)?,
            asking: a.flag()?,
        })
    }

    /// The sorted tabs, rather than a list of chats to filter or select from.
    pub fn tabbed(&self) -> bool {
        !self.selecting && self.filter == ALL && (self.loading || self.home.is_some())
    }
}

pub const ALL: &str = "All";
