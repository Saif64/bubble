//! A calendar day as the number of days since 1970-01-01, the way `LocalDate.toEpochDay` counts it.

/// The day, or `None` when the calendar has no such date.
pub fn of(year: i64, month: i64, day: i64) -> Option<i64> {
    if !(1..=12).contains(&month) || !(1..=length(year, month)).contains(&day) {
        return None;
    }
    // Years that begin in March put the leap day last.
    let y = if month <= 2 { year - 1 } else { year };
    let day_of_year = (153 * ((month + 9) % 12) + 2) / 5 + day - 1;
    Some(y * 365 + y.div_euclid(4) - y.div_euclid(100) + y.div_euclid(400) + day_of_year - 719_468)
}

pub fn year_month_day(day: i64) -> (i64, i64, i64) {
    let d = day + 719_468;
    let era = d.div_euclid(146_097);
    let in_era = d.rem_euclid(146_097);
    let year_in_era = (in_era - in_era / 1_460 + in_era / 36_524 - in_era / 146_096) / 365;
    let in_year = in_era - (365 * year_in_era + year_in_era / 4 - year_in_era / 100);
    let shifted = (5 * in_year + 2) / 153;
    let month = if shifted < 10 { shifted + 3 } else { shifted - 9 };
    (year_in_era + era * 400 + i64::from(month <= 2), month, in_year - (153 * shifted + 2) / 5 + 1)
}

/// [day] some months later or earlier; the 31st becomes a shorter month's last day.
pub fn plus_months(day: i64, months: i64) -> i64 {
    let (y, m, d) = year_month_day(day);
    let count = y * 12 + m - 1 + months;
    let (year, month) = (count.div_euclid(12), count.rem_euclid(12) + 1);
    of(year, month, d.min(length(year, month))).unwrap_or(day)
}

fn length(year: i64, month: i64) -> i64 {
    match month {
        2 if year % 4 == 0 && (year % 100 != 0 || year % 400 == 0) => 29,
        2 => 28,
        4 | 6 | 9 | 11 => 30,
        _ => 31,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn counts_days_as_java_does() {
        assert_eq!(of(1970, 1, 1), Some(0));
        assert_eq!(of(2026, 12, 30), Some(20_817));
        assert_eq!(of(2000, 2, 29), Some(11_016));
        assert_eq!(of(2026, 2, 29), None);
        assert_eq!(of(2026, 4, 31), None);
        assert_eq!(of(2026, 13, 1), None);
    }

    #[test]
    fn goes_there_and_back() {
        for day in (-200_000..200_000).step_by(17) {
            let (y, m, d) = year_month_day(day);
            assert_eq!(of(y, m, d), Some(day));
        }
    }

    #[test]
    fn months_keep_to_the_calendar() {
        assert_eq!(plus_months(of(2027, 3, 31).unwrap(), -1), of(2027, 2, 28).unwrap());
        assert_eq!(plus_months(of(2027, 1, 15).unwrap(), -1), of(2026, 12, 15).unwrap());
        assert_eq!(plus_months(of(2028, 2, 29).unwrap(), 12), of(2029, 2, 28).unwrap());
    }
}
