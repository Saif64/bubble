//! The other screens as the picture tests show them.

use super::{To, all};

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
