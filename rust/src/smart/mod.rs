//! Reads texts: codes, money, bills, parcels, services. Everything here works on digit-normalised text unless it says
//! `body`, takes only what a text states, and leaves out what could mean something else.

pub mod balances;
pub mod classifier;
pub mod code_purpose;
pub mod codes;
pub mod coming_up;
pub mod day;
pub mod fees;
pub mod ledger;
pub mod links;
pub mod merchants;
pub mod money;
pub mod notices;
pub mod paid_services;
pub mod person_money;
pub mod questions;
pub mod receipts;
pub mod senders;
