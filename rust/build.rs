//! Turns Android's `strings.xml` into Rust: a constant for a plain string, a function for one with values or a plural.
//! The words live in one place, whichever language uses them.

use std::fmt::Write;
use std::{env, fs, path::Path};

const STRINGS: &str = "../app/src/main/res/values/strings.xml";

fn main() {
    println!("cargo:rerun-if-changed=build.rs");
    println!("cargo:rerun-if-changed={STRINGS}");
    let xml = fs::read_to_string(STRINGS).expect("strings.xml");
    let mut out = String::new();
    let mut rest = xml.as_str();
    while let Some(at) = rest.find('<') {
        rest = &rest[at..];
        if let Some(comment) = rest.strip_prefix("<!--") {
            rest = &comment[comment.find("-->").expect("an open comment")..];
        } else if rest.starts_with("<string ") {
            let (name, value, after) = element(rest, "string");
            single(&mut out, name, &plain(value));
            rest = after;
        } else if rest.starts_with("<plurals ") {
            let (name, value, after) = element(rest, "plurals");
            let form = |which: &str| {
                let at = value.find(&format!("quantity=\"{which}\"")).unwrap_or_else(|| panic!("{name}: no {which}"));
                let text = &value[at..];
                let text = &text[text.find('>').expect("an item") + 1..];
                plain(&text[..text.find("</item>").expect("an item")])
            };
            plural(&mut out, name, &form("one"), &form("other"));
            rest = after;
        } else {
            rest = &rest[1..];
        }
    }
    let to = Path::new(&env::var("OUT_DIR").expect("cargo sets it")).join("strings.rs");
    fs::write(to, out).expect("a place for strings.rs");
}

/// The name and the inside of the element [text] starts with, and what follows it.
fn element<'a>(text: &'a str, kind: &str) -> (&'a str, &'a str, &'a str) {
    let open = text.find('>').expect("an element");
    let name = text[..open].split("name=\"").nth(1).expect("a name");
    let close = text.find(&format!("</{kind}>")).expect("an end");
    (&name[..name.find('"').expect("a name")], &text[open + 1..close], &text[close..])
}

/// Undoes XML's and Android's escapes.
fn plain(value: &str) -> String {
    let value = value.trim().trim_matches('"');
    let value = value.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#160;", "\u{a0}").replace("&amp;", "&");
    let mut out = String::new();
    let mut chars = value.chars();
    while let Some(c) = chars.next() {
        match c {
            '\\' => match chars.next() {
                Some('n') => out.push('\n'),
                Some('u') => {
                    let code: String = chars.by_ref().take(4).collect();
                    out.push(u32::from_str_radix(&code, 16).ok().and_then(char::from_u32).expect("a character"));
                }
                Some(other) => out.push(other),
                None => {}
            },
            c => out.push(c),
        }
    }
    out
}

/// [text] as a Rust format string, and how many values it takes.
fn format_of(text: &str) -> (String, usize) {
    let text = text.replace('{', "{{").replace('}', "}}");
    let (mut out, mut most, mut next) = (String::new(), 0, 0);
    let mut rest = text.as_str();
    while let Some(at) = rest.find('%') {
        out.push_str(&rest[..at]);
        rest = &rest[at + 1..];
        if let Some(after) = rest.strip_prefix('%') {
            out.push('%');
            rest = after;
            continue;
        }
        let digits = rest.len() - rest.trim_start_matches(|c: char| c.is_ascii_digit()).len();
        let which = if digits > 0 && rest[digits..].starts_with('$') {
            let n: usize = rest[..digits].parse().expect("a number");
            rest = &rest[digits + 1..];
            n
        } else {
            next += 1;
            next
        };
        assert!(rest.starts_with(['s', 'd']), "only %s and %d: {text}");
        rest = &rest[1..];
        write!(out, "{{a{which}}}").expect("a string");
        most = most.max(which);
    }
    out.push_str(rest);
    (out, most)
}

fn values(count: usize) -> String {
    (1..=count).map(|i| format!("a{i}: impl std::fmt::Display")).collect::<Vec<_>>().join(", ")
}

fn single(out: &mut String, name: &str, text: &str) {
    let (format, count) = format_of(text);
    if count == 0 {
        let text = text.replace("%%", "%");
        writeln!(out, "pub const {}: &str = {text:?};", name.to_uppercase()).expect("a string");
    } else {
        writeln!(out, "pub fn {name}({}) -> String {{ format!({format:?}) }}", values(count)).expect("a string");
    }
}

fn plural(out: &mut String, name: &str, one: &str, other: &str) {
    let ((one, a), (other, b)) = (format_of(one), format_of(other));
    let count = a.max(b);
    // A form may leave a value out: "a minute".
    let used = (1..=count).map(|i| format!("let _ = &a{i};")).collect::<String>();
    let made = |form: &str, values: usize| if values == 0 { format!("{form:?}.to_owned()") } else { format!("format!({form:?})") };
    let (one, other) = (made(&one, a), made(&other, b));
    let body = if one == other { format!("let _ = count; {one}") } else { format!("if count == 1 {{ {one} }} else {{ {other} }}") };
    writeln!(out, "pub fn {name}(count: i64{}{}) -> String {{ {used} {body} }}", if count > 0 { ", " } else { "" }, values(count))
        .expect("a string");
}
