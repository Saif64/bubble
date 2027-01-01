//! What Kotlin may ask for. The numbers are `Rust.kt`'s `Call` in its order; each arm reads its arguments in the order
//! Kotlin wrote them, and answers in the order Kotlin reads.

use crate::mms::{self, Part, compose, parse::Pdu};
use crate::search;
use crate::smart::balances::{self, BalanceText};
use crate::smart::ledger::{self, Entry};
use crate::smart::money::{self, Direction};
use crate::smart::person_money::{self, MoneyText};
use crate::smart::{
    classifier, code_purpose, codes, coming_up, fees, links, merchants, notices, paid_services, questions, receipts, senders,
};
use crate::text::{normalize_digits, utf16};
use crate::wire::{Answer, Args};

/// `None` for an unknown call or malformed arguments. An answer of nothing at all reads as null in Kotlin.
pub fn answer(call: i32, input: &[u8]) -> Option<Vec<u8>> {
    let a = &mut Args(input);
    let out = Answer::default();
    match call {
        0 => {
            let text = a.whole_text()?;
            let plain = normalize_digits(&text);
            out.text((plain != text).then_some(&plain))
        }
        1 => sender(out, &a.text()?),
        2 => out.text(codes::extract(&a.text()?, &a.text()?).as_deref()),
        3 => out.text(codes::meter_token(&a.text()?).as_deref()),
        4 => out.flag(codes::holds_code(&a.text()?, &a.text()?)),
        5 => {
            let money = money::parse(&a.text()?);
            out.long(money.amount).long(number(money.direction))
        }
        6 => {
            let text = a.text()?;
            let (at, minor) = money::main_amount(&text)?;
            out.long(utf16(&text, at.start)).long(utf16(&text, at.end)).long(minor)
        }
        7 => {
            let smart = classifier::classify(&a.text()?, &a.text()?, a.flag()?, a.flag()?);
            out.long(smart.category as i64).text(smart.code.as_deref()).long(smart.amount).long(number(smart.direction))
        }
        8 => out.flag(classifier::is_clutter(a.flag()?, &a.text()?, &a.text()?)),
        9 => {
            let r = receipts::parse(&a.text()?);
            let out = out.long(r.amount).long(number(r.direction)).long(r.fee).long(r.balance);
            out.text(r.trx_id.as_deref()).text(r.party.as_deref())
        }
        10 => out.text(Some(&receipts::mask_party(&a.text()?))),
        11 => out.text(Some(&merchants::tidy(&a.text()?))),
        12 => {
            let purpose = code_purpose::read(&a.text()?, &a.text()?)?;
            out.long(purpose.amount).text(purpose.party.as_deref())
        }
        13 => out.list(&fees::read(&a.text()?), |out, &(kind, minor)| out.long(kind).long(minor)),
        14 => {
            let texts = a.list(|a| Some(BalanceText { address: a.text()?, body: a.text()?, date: a.long()?, thread: a.long()? }))?;
            out.list(&balances::read(texts), |out, b| {
                out.text(Some(&b.sender)).text(b.account.as_deref()).long(b.amount).long(b.date).long(b.thread)
            })
        }
        15 => out.text(balances::account_of(&a.text()?).as_deref()),
        16 => {
            let up = coming_up::read(&a.text()?, &a.text()?, a.long()?, a.long()?)?;
            out.long(up.kind as i64).long(up.day).long(up.amount)
        }
        17 => {
            let texts = a.list(|a| Some((a.text()?, a.text()?, a.long()?)))?;
            let parcel = notices::parcel(&texts, a.long()?)?;
            out.list(&parcel.lines, |out, (text, date)| out.text(Some(text)).long(*date)).text(parcel.code.as_deref())
        }
        18 => out.text(Some(&notices::first_sentence(&a.text()?))),
        19 => {
            let (amount, due) = notices::bill(&a.text()?, a.long()?);
            out.long(amount).long(due)
        }
        20 => out.flag(questions::asks(&a.text()?)),
        21 => {
            let (reaction, quoted) = questions::reaction_of(&a.text()?)?;
            out.text(Some(&reaction)).text(Some(&quoted))
        }
        22 => {
            let text = normalize_digits(&a.text()?);
            out.list(&links::links_in(&text), |out, l| {
                out.long(utf16(&text, l.at.start)).long(utf16(&text, l.at.end)).long(l.kind as i64).text(Some(&l.target))
            })
        }
        23 => out.text(links::mobile_in(&a.text()?).as_deref()),
        24 => {
            let entries = a.list(|a| {
                Some(Entry { amount: a.long(), direction: direction(a.long()), fee: a.long(), balance: a.long(), account: a.text() })
            })?;
            let reading = ledger::read(&entries);
            out.list(&reading.directions, |out, d| out.long(number(*d)))
                .list(&reading.gaps, |out, g| out.long(g.index as i64).long(g.from).long(g.to).long(g.missing))
                .list(&reading.verified, |out, v| out.flag(*v))
        }
        25 => out.long(number(ledger::direction(a.long()?, a.long()?, a.long(), a.long()?))),
        26 => {
            let texts = |a: &mut Args| Some(MoneyText { body: a.text()?, date: a.long()?, thread: a.long()? });
            let lines = person_money::read(&a.text()?, &a.list(texts)?, &a.list(texts)?);
            out.list(&lines, |out, l| out.long(l.amount).long(number(l.direction)).long(l.date).long(l.thread).long(l.paid_on))
        }
        27 => out.text(person_money::key(&a.text()?).as_deref()),
        28 => {
            let service = paid_services::read(&a.text()?, &a.text()?)?;
            let (command, to) = service.stop.unzip();
            let out = out.text(service.name.as_deref()).long(service.cost).long(service.period);
            out.text(command.as_deref()).text(to.as_deref()).flag(service.stopped)
        }
        29 => out.text(Some(&search::sounds_in(&a.text()?))),
        30 => out.text(search::sound_phrase(&a.text()?).as_deref()),
        31 => {
            let text = a.text()?;
            let at = search::find_by_sound(&text, &a.text()?)?;
            out.long(utf16(&text, at.start)).long(utf16(&text, at.end))
        }
        32 => pdu(out, mms::parse::parse(a.bytes()?)?),
        33 => {
            let (transaction, to) = (a.text()?, a.list(Args::text)?);
            let parts = a.list(part)?;
            out.bytes(Some(&compose::compose(&transaction, &to, parts, a.text().as_deref())?))
        }
        34 => out.text(Some(&mms::decode(a.long()?, a.bytes()?))),
        _ => return None,
    }
    .done()
}

fn number(direction: Option<Direction>) -> Option<i64> {
    direction.map(|d| d as i64)
}

fn direction(number: Option<i64>) -> Option<Direction> {
    number.map(|n| if n == Direction::In as i64 { Direction::In } else { Direction::Out })
}

fn sender(out: Answer, sender: &str) -> Answer {
    out.text(Some(&senders::key(sender)))
        .flag(senders::is_money(sender))
        .flag(senders::is_otp_service(sender))
        .flag(senders::is_courier(sender))
        .flag(senders::is_alphanumeric(sender))
        .flag(senders::is_short_code(sender))
        .flag(senders::is_nameless(sender))
}

fn part(a: &mut Args) -> Option<Part> {
    Some(Part {
        content_type: a.text()?,
        data: a.bytes()?.to_vec(),
        charset: a.long()?,
        name: a.text(),
        content_id: a.text(),
        content_location: a.text(),
    })
}

/// Begins with the location of a waiting MMS, or null for a downloaded one.
fn pdu(out: Answer, pdu: Pdu) -> Answer {
    match pdu {
        Pdu::Notification { transaction, location, from, subject, size } => {
            out.text(Some(&location)).text(Some(&transaction)).text(from.as_deref()).text(subject.as_deref()).long(size)
        }
        Pdu::Retrieved { transaction, message, from, to, cc, subject, date, content_type, parts } => out
            .text(None)
            .text(transaction.as_deref())
            .text(message.as_deref())
            .text(from.as_deref())
            .list(&to, |out, t| out.text(Some(t)))
            .list(&cc, |out, c| out.text(Some(c)))
            .text(subject.as_deref())
            .long(date)
            .text(Some(&content_type))
            .list(&parts, |out, p| {
                out.text(Some(&p.content_type))
                    .bytes(Some(&p.data))
                    .long(p.charset)
                    .text(p.name.as_deref())
                    .text(p.content_id.as_deref())
                    .text(p.content_location.as_deref())
            }),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// The Kotlin side's arguments: texts as UTF-16, and numbers.
    fn sent(texts: &[&str], numbers: &[i64]) -> Vec<u8> {
        let texts = texts.iter().fold(Answer::default(), |out, text| {
            let units: Vec<u8> = text.encode_utf16().flat_map(u16::to_be_bytes).collect();
            out.bytes(Some(&units))
        });
        numbers.iter().fold(texts, |out, &n| out.long(n)).done().unwrap()
    }

    /// 255 parts is the longest SMS there is, and anyone can send one to the receiver. An MMS can hold far more.
    #[test]
    fn a_very_long_text_holds_nothing_up() {
        let codes = "code 1234 ".repeat(30_000);
        let dates = "due ".repeat(4_900) + "x " + &"1/1/27 ".repeat(2_700);
        let blank = " \n".repeat(150_000);
        let started = std::time::Instant::now();
        answer(7, &sent(&["BRAC BANK", &codes], &[0, 0]));
        answer(19, &sent(&[&dates], &[20_817]));
        for call in [8, 13, 22, 28] {
            let texts = if matches!(call, 13 | 22) { &[blank.as_str()][..] } else { &["GP", &blank] };
            let args = sent(texts, &[]);
            answer(call, &if call == 8 { [sent(&[], &[0]), args].concat() } else { args });
        }
        answer(22, &sent(&[&"ahttp://".repeat(30_000)], &[]));
        // Each took 4 seconds or more on a fast computer, and minutes at an MMS's length.
        assert!(started.elapsed().as_secs() < 6, "{:?}", started.elapsed());
    }

    /// Kotlin goes on with what comes back instead of the text.
    #[test]
    fn digits_keep_a_long_text_whole() {
        let digits = answer(0, &sent(&[&"১".repeat(50_000)], &[])).unwrap();
        assert!(digits.ends_with(&[b'1'; 50_000]));
    }
}
