//! The cards on the tabs: balances, pinned faces, the code ticket, questions, days ahead, parcels and the money pages.

use super::data::{Ahead, Balance, Home, Month, Parcel, Question, Row, Ticket};
use super::rows::{TILE, dot};
use super::{Said, act, menu, open, tabs};
use crate::app::kit::{self, face_key, glass, name_key, sp};
use crate::app::{Val, words};
use crate::ui::Act;
use crate::ui::anim::Spec;
use crate::ui::build::{Axis, Mark, Ui};
use crate::ui::color::{Color, mix, rgb};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Cross, Main, Moved, Role, Scallop, Shape, Style, pt, st};
use crate::ui::text::{Cut, ty};

/// Deep enough for white text on it to pass 4.5:1.
const DELETE_RED: Color = rgb(0xC42B22);

/// How long a code counts as fresh, and its ticket stays.
const FRESH_MS: f32 = 5.0 * 60_000.0;

/// A frosted card under a small title.
#[track_caller]
pub fn titled(ui: &mut Ui, title: &str, inside: impl FnOnce(&mut Ui)) {
    let c = ui.look;
    let s = glass(ui, st().wide().m(pt(16.0), pt(6.0), pt(16.0), pt(6.0)), pt(28.0)).px2(0.0, pt(10.0));
    ui.col(s, |ui| {
        ui.text(title, ty(sp(12.5), c.second).semi(), st().m(pt(16.0), pt(6.0), pt(16.0), pt(6.0)));
        inside(ui);
    });
}

/// One of a titled card's rows.
fn line(ui: &mut Ui, pad: (f32, f32, f32), to: Act, inside: impl FnOnce(&mut Ui)) {
    let (start, end, y) = pad;
    let s = st().wide().press(to).p(pt(start), pt(y), pt(end), pt(y)).mid().gap(pt(12.0));
    ui.row(s, inside);
}

fn face(ui: &mut Ui, name: &str, photo: Option<&str>, size: f32, shape: Shape, s: Style) {
    kit::face(ui, name, photo, pt(size), s.shape(shape));
}

/// A 36pt circle in a 52pt target: the tick, and the bell.
fn small_button(ui: &mut Ui, icon: Icon, label: &str, on: bool, to: Act) {
    let c = ui.look;
    let (fill, ink) = if on { (c.accent, c.on_accent) } else { (c.chip, c.text) };
    ui.stack(st().size(pt(52.0)).circle().press(to).label(label).center(), |ui| {
        ui.stack(st().size(pt(36.0)).circle().bg(fill).center(), |ui| ui.icon(icon, pt(17.0), ink, st()));
    });
}

/// Each bank account's and wallet's last balance. A tap opens that chat; the last line opens Money for the rest.
pub fn balances(ui: &mut Ui, lines: &[Balance], total: usize, more: bool) {
    let c = ui.look;
    titled(ui, words::BALANCES_TITLE, |ui| {
        for b in lines {
            let to = open(ui, b.thread);
            line(ui, (16.0, 16.0, 8.0), to, |ui| {
                face(ui, &b.sender, None, 36.0, Scallop::for_key(b.thread), st());
                ui.col(st().grow(), |ui| {
                    ui.text(b.sender.as_str(), ty(sp(15.0), c.text).semi().one(), st());
                    ui.text(b.detail.as_str(), ty(sp(12.0), c.third).one(), st());
                });
                ui.text(b.amount.as_str(), ty(sp(17.0), c.text).bold().figures().one(), st());
            });
        }
        if more && total > lines.len() {
            let s = st().mx(pt(8.0)).round(pt(12.0)).press(tabs::to_money(ui)).pad(pt(8.0));
            ui.stack(s, |ui| {
                ui.text(words::balances_more(total), ty(sp(13.0), c.accent).semi(), st());
            });
        }
    });
}

/// Pinned chats as faces in the M3 Expressive shapes; a tap opens the chat, a long press its menu.
pub fn pinned(ui: &mut Ui, pinned: &[Row]) {
    let c = ui.look;
    let s = glass(ui, st().wide().m(pt(16.0), pt(6.0), pt(16.0), pt(6.0)), pt(28.0)).pad(pt(16.0));
    ui.col(s, |ui| {
        ui.row(st().mid().gap(pt(6.0)), |ui| {
            ui.icon(Icon::Pin, pt(14.0), c.second, st());
            ui.text(words::INBOX_PINNED, ty(sp(12.5), c.second), st().heading());
        });
        ui.scroll(Axis::X, st().wide().mt(pt(12.0)), |ui| {
            for (i, row) in pinned.iter().enumerate() {
                let item = &row.item;
                let (to, hold) = (open(ui, item.thread), menu(ui, item.thread));
                let s = st().w(pt(64.0)).ml(if i == 0 { 0.0 } else { pt(14.0) }).mid().gap(pt(6.0));
                ui.key(item.thread as u64);
                ui.col(s.click(to).role(Role::Button).long_click(words::INBOX_MORE, hold), |ui| {
                    ui.stack(st(), |ui| {
                        face(ui, &item.title, item.photo.as_deref(), 56.0, Scallop::for_key(item.thread), st());
                        if item.unread {
                            let s = st().size(pt(14.0)).circle().bg(c.background).pad(pt(2.0));
                            ui.stack(s.at(Cross::End, Cross::Start), |ui| {
                                ui.bit(st().full().circle().bg(c.accent));
                            });
                        }
                    });
                    ui.text(item.title.as_str(), ty(sp(12.5), c.text).semi().one(), st());
                });
            }
        });
    });
}

/// The ticket's place in the list: it pops in with a new code and folds away when the code ages out or is deleted.
pub fn ticket_slot(ui: &mut Ui, ticket: Option<&Ticket>, top: f32) {
    let key = hash::name("inbox.ticket");
    if let Some(ticket) = ticket {
        *ui.lasting::<Option<Ticket>>(key) = Some(ticket.clone());
    }
    let inside = ui.inside();
    let on = if ticket.is_some() { 1.0 } else { 0.0 };
    let open = ui.to(hash::add(inside, 1), on, Spec::DEFAULT);
    let shown = ui.to(hash::add(inside, 2), on, Spec::FADE);
    if on == 0.0 && open <= 0.001 && shown <= 0.001 {
        return;
    }
    // Keeps the last ticket on screen while it goes.
    let Some(ticket) = ui.lasting::<Option<Ticket>>(key).clone() else { return };
    let scale = 0.85 + 0.15 * open;
    let moved = Moved { scale, scale_y: scale, alpha: shown.clamp(0.0, 1.0), ..Moved::default() };
    let mut s = st().wide().mt(top);
    if open != 1.0 {
        s = s.unfold(open.max(0.0)).clip();
    }
    ui.stack(s, |ui| {
        let mut s = st().wide().p(pt(16.0), pt(8.0), pt(16.0), pt(8.0));
        if open != 1.0 || shown != 1.0 {
            s = s.moved(moved);
        }
        ui.stack(s, |ui| code_ticket(ui, &ticket));
    });
}

/// "482 913": a code in two halves.
fn spaced(code: &str) -> String {
    let half = match code.chars().count() {
        6 => 3,
        8 => 4,
        _ => return code.to_owned(),
    };
    let at = code.char_indices().nth(half).map_or(code.len(), |(at, _)| at);
    format!("{} {}", &code[..at], &code[at..])
}

/// The lime ticket: the code, how long it stays, and Copy, which becomes Delete once copied.
fn code_ticket(ui: &mut Ui, ticket: &Ticket) {
    let c = ui.look;
    let ink = c.on_lime;
    let to = open(ui, ticket.thread);
    let s = st().wide().shape(Shape::Ticket(pt(24.0), pt(10.0))).bg(c.lime).press(to).click_label(words::CODE_OPEN);
    ui.row(s.px2(pt(20.0), pt(18.0)).gap(pt(16.0)).mid(), |ui| {
        ui.col(st().grow(), |ui| {
            let from = words::code_from(&ticket.sender).to_uppercase();
            ui.text(from, ty(sp(12.0), ink.fade(0.8)).bold().spacing(sp(1.0)).one(), st());
            ui.text(spaced(&ticket.code), ty(sp(44.0), ink).display().figures().shrink(sp(22.0)), st().mt(pt(6.0)));
            if let Some(purpose) = &ticket.purpose {
                ui.text(purpose.as_str(), ty(sp(14.0), ink).semi().figures().one(), st().mt(pt(2.0)));
            }
            // Not animated between ticks: five minutes of that would keep the phone drawing every frame.
            let left = (ticket.left_ms as f32 / FRESH_MS).clamp(0.0, 1.0);
            ui.stack(st().wide().h(pt(4.0)).mt(pt(10.0)).circle().clip().bg(ink.fade(0.15)), |ui| {
                ui.bit(st().share_w(left).tall().circle().bg(ink));
            });
            let minutes = (ticket.left_ms + 59_999) / 60_000;
            let stays =
                if ticket.left_ms < 60_000 { words::CODE_UNDER_MINUTE.to_owned() } else { words::code_minutes_left(minutes, minutes) };
            ui.text(stays, ty(sp(12.0), ink.fade(0.8)).semi(), st().mt(pt(6.0)));
        });
        let (w, h) = (ui.env.raw(pt(2.0)), ui.env.raw(pt(96.0)));
        let tear = Mark::Line { from: (w / 2.0, 0.0), to: (w / 2.0, h), width: w, color: ink.fade(0.3), dash: (w * 3.0, w * 3.0) };
        ui.draw(st().px(w, h), vec![tear]);
        copy_or_delete(ui, ticket);
    });
}

fn copy_or_delete(ui: &mut Ui, ticket: &Ticket) {
    let c = ui.look;
    let key = hash::add(ui.inside(), 31);
    let on = if ticket.copied { 1.0 } else { 0.0 };
    let (place, share) = (ui.to(key, on, Spec::FAST), ui.to(key + 1, on, Spec::FADE));
    let (label, to) = if ticket.copied {
        (words::CODE_DELETE, act(ui, Said::DeleteCode, vec![Val::N(ticket.id)]))
    } else {
        (words::CODE_COPY, act(ui, Said::CopyCode, vec![Val::N(ticket.id), Val::T(ticket.code.clone())]))
    };
    let s = st().size(pt(76.0)).circle().bg(mix(c.ink, DELETE_RED, share)).press(to).label(label);
    ui.stack(s.center(), |ui| {
        let sides = [
            (Icon::Copy, words::CODE_COPY, c.on_ink, 1.0 - place, 1.0 - share),
            (Icon::Trash, words::CODE_DELETE, Color::WHITE, place, share),
        ];
        for (icon, label, ink, grown, seen) in sides {
            if seen <= 0.0 {
                continue;
            }
            let scale = 0.4 + 0.6 * grown;
            let mut s = st().mid().gap(pt(3.0)).silent();
            if seen < 1.0 || scale != 1.0 {
                s = s.moved(Moved { scale, scale_y: scale, alpha: seen, ..Moved::default() });
            }
            ui.col(s, |ui| {
                ui.icon(icon, pt(20.0), ink, st());
                ui.text(label, ty(sp(12.0), ink).bold(), st());
            });
        }
    });
}

/// Questions read and not answered, newest first. A tap opens the chat; the tick takes one off.
pub fn questions(ui: &mut Ui, rows: &[Question]) {
    let c = ui.look;
    titled(ui, words::NEEDS_REPLY_TITLE, |ui| {
        for q in rows {
            let to = open(ui, q.thread);
            line(ui, (16.0, 10.0, 5.0), to, |ui| {
                kit::face(ui, &q.name, q.photo.as_deref(), pt(44.0), st());
                ui.col(st().grow(), |ui| {
                    ui.row(st().wide().mid().gap(pt(8.0)), |ui| {
                        ui.text(q.name.as_str(), ty(sp(15.0), c.text).semi().one(), st().grow());
                        ui.text(q.time.as_str(), ty(sp(12.0), c.third).one(), st());
                    });
                    ui.text(q.question.as_str(), ty(sp(13.0), c.second).one(), st());
                });
                let done = act(ui, Said::ReplyDone, vec![Val::N(q.thread), Val::N(q.date)]);
                small_button(ui, Icon::Check, words::NEEDS_REPLY_DONE, false, done);
            });
        }
    });
}

/// Bills, endings and journeys the texts name, soonest first. A tap opens the text's chat; the bell reminds.
pub fn ahead(ui: &mut Ui, rows: &[Ahead]) {
    let c = ui.look;
    titled(ui, words::COMING_UP_TITLE, |ui| {
        for a in rows {
            let to = open(ui, a.thread);
            line(ui, (16.0, 10.0, 5.0), to, |ui| {
                // The day as a calendar leaf; today and tomorrow stand out.
                let (fill, ink) = if a.days <= 1 { (c.accent, c.on_accent) } else { (c.chip, c.text) };
                ui.col(st().w(pt(44.0)).round(pt(14.0)).bg(fill).px2(0.0, pt(5.0)).mid(), |ui| {
                    ui.text(a.weekday.as_str(), ty(sp(11.0), ink).semi().one(), st());
                    ui.text(a.date.as_str(), ty(sp(17.0), ink).bold().one(), st());
                });
                ui.col(st().grow(), |ui| {
                    ui.text(a.sender.as_str(), ty(sp(15.0), c.text).semi().one(), st());
                    ui.text(a.detail.as_str(), ty(sp(12.0), c.third).lines(2), st());
                });
                if a.bell {
                    let label = if a.reminds { words::MENU_REMIND_CANCEL } else { words::MENU_REMIND };
                    let to = act(ui, Said::Reminder, vec![Val::N(a.id)]);
                    small_button(ui, Icon::Bell, label, a.reminds, to);
                }
            });
        }
    });
}

/// An amount with its arrow. A long one gets smaller: one that loses its end reads as another amount.
fn figure(ui: &mut Ui, text: &str, incoming: bool) {
    let color = if incoming { ui.look.money_in } else { ui.look.text };
    ui.row(st().mid().gap(pt(6.0)), |ui| {
        ui.icon(if incoming { Icon::MoneyIn } else { Icon::MoneyOut }, pt(16.0), color, st());
        ui.text(text, ty(sp(20.0), color).display().figures().shrink(sp(11.0)), st().give());
    });
}

/// This month's money in and out, read from the texts on the phone. Opens Money.
pub fn month(ui: &mut Ui, month: &Month) {
    let second = ui.look.second;
    let s = glass(ui, st().grow(), pt(28.0)).press(tabs::to_money(ui)).pad(pt(16.0));
    ui.col(s, |ui| {
        ui.text(month.label.as_str(), ty(sp(12.5), second), st().mb(pt(10.0)));
        figure(ui, &format!("+{}", month.money_in), true);
        ui.bit(st().h(pt(4.0)));
        figure(ui, &month.money_out, false);
    });
}

/// The newest parcel: its courier, the newest line of its texts, and the rider's code when one came.
pub fn delivery(ui: &mut Ui, row: &Row, parcel: Option<&Parcel>) {
    let c = ui.look;
    let item = &row.item;
    let s = glass(ui, st().grow(), pt(28.0)).press(open(ui, item.thread)).pad(pt(16.0));
    ui.col(s, |ui| {
        face(ui, &item.title, item.photo.as_deref(), 40.0, Shape::Scallop(Scallop::Sunny), st().mb(pt(10.0)));
        ui.text(format!("{} · {}", item.title, item.time), ty(sp(12.5), c.second).one(), st());
        let newest = parcel.and_then(|p| p.lines.first()).unwrap_or(&item.snippet);
        ui.text(newest.as_str(), ty(sp(14.0), c.text).semi().line(sp(18.0)).lines(3), st().mt(pt(2.0)));
        if let Some(code) = parcel.and_then(|p| p.code.as_ref()) {
            ui.stack(st().mt(pt(8.0)).circle().bg(c.lime).px2(pt(10.0), pt(4.0)), |ui| {
                ui.text(words::parcel_code_short(code), ty(sp(12.5), c.on_lime).bold(), st());
            });
        }
    });
}

/// The newest parcel, big: the newest line, the rider's code ready to copy, then its earlier texts as a timeline.
pub fn parcel(ui: &mut Ui, row: &Row, parcel: &Parcel) {
    let c = ui.look;
    let item = &row.item;
    let s = glass(ui, st().wide().m(pt(16.0), pt(10.0), pt(16.0), pt(10.0)), pt(30.0)).press(open(ui, item.thread)).pad(pt(18.0));
    ui.col(s, |ui| {
        ui.row(st().wide().mid().gap(pt(12.0)), |ui| {
            let hero = st().hero(face_key(item.thread));
            face(ui, &item.title, item.photo.as_deref(), 48.0, Shape::Scallop(Scallop::Sunny), hero);
            ui.col(st().grow(), |ui| {
                ui.text(item.title.as_str(), ty(sp(16.5), c.text).bold().one(), st().hero(name_key(item.thread)));
                ui.text(item.time.as_str(), ty(sp(12.5), c.second), st());
            });
            if item.unread {
                dot(ui, pt(9.0));
            }
        });
        let Some((newest, earlier)) = parcel.lines.split_first() else { return };
        let look = ty(sp(24.0), c.text).display().line(sp(28.0)).spacing(sp(-0.5));
        ui.text(newest.as_str(), look, st().mt(pt(14.0)));
        if let Some(code) = &parcel.code {
            let copy = act(ui, Said::CopyCode, vec![Val::N(-item.thread), Val::T(code.clone())]);
            let s = st().wide().mt(pt(14.0)).round(pt(22.0)).bg(c.lime).press(copy);
            ui.row(s.px2(pt(14.0), pt(12.0)).mid(), |ui| {
                ui.col(st().grow(), |ui| {
                    ui.text(words::PARCEL_CODE, ty(sp(11.5), c.on_lime).bold().spacing(0.8), st());
                    ui.text(code.as_str(), ty(sp(28.0), c.on_lime).display().spacing(2.0).figures(), st());
                });
                ui.icon(Icon::Copy, pt(18.0), c.on_lime, st().mr(pt(6.0)));
                ui.text(words::MENU_COPY, ty(sp(13.5), c.on_lime).bold(), st());
            });
        }
        for (i, line) in earlier.iter().enumerate() {
            ui.row(st().wide().mt(pt(if i == 0 { 14.0 } else { 10.0 })).gap(pt(12.0)), |ui| {
                ui.bit(st().size(pt(10.0)).mt(pt(5.0)).circle().bg(c.third.with_alpha(0.5)));
                ui.text(line.as_str(), ty(sp(14.0), c.second).lines(2), st().grow());
            });
        }
    });
}

/// A full-width widget: an icon, a caption and one line.
pub fn wide(ui: &mut Ui, icon: Icon, caption: &str, line: &str, to: Act) {
    let c = ui.look;
    let s = glass(ui, st().wide().m(pt(16.0), pt(5.0), pt(16.0), pt(5.0)), pt(28.0)).press(to).pad(pt(16.0));
    ui.row(s.mid().gap(pt(12.0)), |ui| {
        ui.stack(st().size(pt(44.0)).shape(Shape::Scallop(Scallop::Clover)).bg(c.chip).center(), |ui| {
            ui.icon(icon, pt(20.0), c.accent, st())
        });
        ui.col(st().grow(), |ui| {
            ui.text(caption, ty(sp(12.5), c.second).one().cut(Cut::Clip), st());
            ui.text(line, ty(sp(15.0), c.text).bold().lines(2), st());
        });
        ui.icon(Icon::Chevron, pt(16.0), c.third, st());
    });
}

/// Other's square tiles: an icon, a count and a name, opening that list.
pub fn tiles(ui: &mut Ui, home: &Home, hidden: Option<i64>) {
    let c = ui.look;
    ui.row(st().wide().m(pt(16.0), pt(10.0), pt(16.0), pt(10.0)).gap(pt(10.0)), |ui| {
        let tiles = [
            (Icon::Tag, words::GROUP_OFFERS, home.offers.to_string(), "Promos"),
            (Icon::Block, words::FILTER_BLOCKED, home.spam.to_string(), "Blocked"),
            (Icon::Lock, words::FILTER_HIDDEN, hidden.map_or(String::new(), |n| n.to_string()), "Hidden"),
        ];
        for (icon, label, count, filter) in tiles {
            let to = act(ui, Said::PickFilter, vec![Val::T(filter.to_owned())]);
            ui.col(glass(ui, st().grow().h(pt(96.0)), TILE).press(to).pad(pt(14.0)).main(Main::Between), |ui| {
                ui.row(st().wide().mid().main(Main::Between), |ui| {
                    ui.icon(icon, pt(20.0), c.text, st());
                    ui.text(count, ty(sp(20.0), c.text).display(), st());
                });
                ui.text(label, ty(sp(14.0), c.text).semi().one(), st());
            });
        }
    });
}

/// Money in or out this month, big.
pub fn stat(ui: &mut Ui, label: &str, value: &str, incoming: bool) {
    let second = ui.look.second;
    ui.col(glass(ui, st().grow(), TILE).pad(pt(16.0)), |ui| {
        ui.text(label, ty(sp(13.0), second), st().mb(pt(6.0)));
        figure(ui, value, incoming);
    });
}

/// The pages read out of the money texts. The rows are fixed: nothing is read until one is opened.
pub fn money_pages(ui: &mut Ui) {
    let c = ui.look;
    ui.bit(st().h(pt(10.0)));
    titled(ui, words::MONEY_PAGES_TITLE, |ui| {
        let pages = [
            (Icon::Bill, words::FEES_TITLE, words::FEES_DETAIL),
            (Icon::Updates, words::PAID_TITLE, words::PAID_DETAIL),
            (Icon::Backup, words::FILE_TITLE, words::FILE_DETAIL),
        ];
        for (i, (icon, name, detail)) in pages.into_iter().enumerate() {
            let to = act(ui, Said::OpenPage, vec![Val::N(i as i64)]);
            line(ui, (16.0, 16.0, 8.0), to, |ui| {
                let s = st().size(pt(36.0)).shape(Shape::Scallop(Scallop::Clover)).bg(c.chip).center();
                ui.stack(s, |ui| ui.icon(icon, pt(17.0), c.accent, st()));
                ui.col(st().grow(), |ui| {
                    ui.text(name, ty(sp(15.0), c.text).semi().one(), st());
                    ui.text(detail, ty(sp(12.0), c.third).one(), st());
                });
                ui.icon(Icon::Chevron, pt(16.0), c.third, st());
            });
        }
    });
}

#[cfg(test)]
mod tests {
    use super::spaced;

    #[test]
    fn a_code_is_read_in_halves() {
        assert_eq!(spaced("482913"), "482 913");
        assert_eq!(spaced("48291355"), "4829 1355");
        assert_eq!(spaced("4829"), "4829");
        assert_eq!(spaced("৪৮২৯১৩"), "৪৮২ ৯১৩");
    }
}
