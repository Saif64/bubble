//! A chat's photos and web links, newest first.

use super::kit::{self, Lead, Line, Rows};
use super::{App, Page, Val, sheets, tells, words};
use crate::ui::Act;
use crate::ui::build::{Fit, Ui};
use crate::ui::hash;
use crate::ui::icons::Icon;
use crate::ui::style::{Shape, st};
use crate::wire::Args;

/// What happened here (`MediaPage.kt`, in its order).
#[derive(Clone, Copy)]
enum Said {
    Back,
    Link,
}

/// Photos in a row.
const ACROSS: usize = 3;

#[derive(Default)]
pub struct Media {
    title: String,
    photos: Vec<String>,
    links: Vec<String>,
    tab: usize,
    viewing: Option<String>,
}

fn change(ui: &Ui, how: impl Fn(&mut Media) + 'static) -> Act {
    let route = ui.route;
    (move |app: &mut App, _: &mut Ui| {
        if let Some(Page::Media(page)) = app.page_mut(route) {
            how(page);
        }
    })
    .into()
}

enum Row<'a> {
    Tabs,
    Photos(&'a [String]),
    Head,
    Link(usize),
}

impl Media {
    pub fn read(&mut self, a: &mut Args) -> Option<()> {
        self.title = a.text()?;
        self.photos = a.list(Args::text)?;
        self.links = a.list(Args::text)?;
        Some(())
    }

    pub fn view(&self, ui: &mut Ui) {
        let mut rows = vec![Row::Tabs];
        if self.tab == 0 {
            rows.extend(self.photos.chunks(ACROSS).map(Row::Photos));
            // The links are listed under the photos too.
            if !self.links.is_empty() {
                rows.push(Row::Head);
            }
        }
        rows.extend((0..self.links.len()).map(Row::Link));
        let key = |i: usize| match &rows[i] {
            Row::Tabs => hash::name("tabs"),
            Row::Head => hash::name("links"),
            Row::Photos(row) => hash::text(hash::name("photos"), &row[0]),
            Row::Link(i) => hash::text(hash::name("link"), &self.links[*i]),
        };
        let row = |ui: &mut Ui, i: usize| match &rows[i] {
            Row::Tabs => {
                let count = |all: &[String]| i64::try_from(all.len()).unwrap_or_default();
                let (photos, links) = (words::media_photos(count(&self.photos)), words::media_links(count(&self.links)));
                let pick = |ui: &Ui, i: usize| change(ui, move |page| page.tab = i);
                kit::segmented(ui, &[&photos, &links], self.tab, st().m(12.0, 8.0, 12.0, 10.0), pick);
            }
            Row::Photos(row) => {
                let side = ((ui.env.dp(ui.env.w) - 24.0 - 3.0 * (ACROSS - 1) as f32) / ACROSS as f32).max(0.0);
                ui.row(st().wide().p(12.0, 0.0, 12.0, 3.0).gap(3.0), |ui| {
                    for from in *row {
                        let photo = from.clone();
                        let open = change(ui, move |page| page.viewing = Some(photo.clone()));
                        sheets::photo(ui, from, 300.0, Fit::Crop, st().size(side).round(6.0).clip().click(open));
                    }
                });
            }
            Row::Head => kit::section(ui, words::MEDIA_LINKS_HEADER, 14.0),
            Row::Link(i) => {
                // One group, drawn a row at a time: only its first and last rows have round corners.
                let (first, last) = (*i == 0, i + 1 == self.links.len());
                let (top, bottom) = (if first { 14.0 } else { 0.0 }, if last { 14.0 } else { 0.0 });
                let color = ui.look.surface;
                let s = st().wide().m(12.0, 0.0, 12.0, 0.0).shape(Shape::Round([top, top, bottom, bottom])).clip().bg(color);
                let link = &self.links[*i];
                let (open, lead) = (tells(ui, Said::Link as i64, vec![Val::T(link.clone())]), Lead::Badge(Icon::Link, ui.look.third));
                ui.stack(s, |ui| kit::line(ui, Line { title: link, act: Some(open), lead, last, ..Line::default() }));
            }
        };
        let back = tells(ui, Said::Back as i64, vec![]);
        let name = hash::name("media.list");
        kit::long_page(ui, &self.title, back, Rows { name, count: rows.len(), key: &key, row: &row });
        if let Some(photo) = &self.viewing {
            let close = change(ui, |page| page.viewing = None);
            sheets::viewer(ui, photo, close);
        }
    }
}
