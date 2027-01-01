//! New and coming episodes of the library's series: Stremio's calendar (the addon catalogs that
//! take `calendarVideosIds`) and Stremio's notifications (those that take `lastVideosIds`),
//! planned, asked and stored the way stremio-core does it, so that both agree with the user's
//! other Stremio apps.

use std::collections::{HashMap, HashSet};
use std::sync::Arc;

use chrono::{DateTime, Duration as Days, Utc};
use stremio_core::constants::{CALENDAR_IDS_EXTRA_PROP, CALENDAR_ITEMS_COUNT};
use stremio_core::types::addon::ExtraType;
use stremio_core::types::resource::Video as CoreVideo;

use super::*;

/// What the addons answered last (sealed, like the home rows).
const CALENDAR_KEY: &str = "calendar_episodes";
/// `calendar(false)` does not ask again before this.
const CALENDAR_FRESH_SECS: i64 = 3 * 3600;
const CALENDAR_PAST_DAYS: i64 = 31;
const CALENDAR_AHEAD_DAYS: i64 = 365;

#[derive(Default, serde::Serialize, serde::Deserialize)]
pub(super) struct SavedCalendar {
    /// The account it was loaded for.
    uid: Option<String>,
    /// When (Unix seconds).
    at: i64,
    /// The titles it was asked for: another title in the library makes it out of date.
    asked: Vec<String>,
    /// Each title with its episodes, without the texts that are not shown.
    titles: Vec<MetaItem>,
}

/// The library's titles that have episodes, as stremio-core asks for them: (id, type), the one
/// changed last first (an addon may take only the first hundred).
pub(super) fn calendar_titles(library: &LibraryBucket) -> Vec<(String, String)> {
    let mut items: Vec<&CoreLibraryItem> =
        library.items.values().filter(|i| !i.removed && !i.temp && !i.is_live() && i.r#type != "movie" && i.r#type != "other").collect();
    items.sort_by(|a, b| b.mtime.cmp(&a.mtime).then_with(|| a.id.cmp(&b.id)));
    items.into_iter().map(|i| (i.id.clone(), i.r#type.clone())).collect()
}

/// The episodes the addons have of `titles`. Err only when every addon that was asked failed.
/// Each title comes from the first addon, in addon order, that knows episodes of it.
pub(super) async fn ask_calendar(addons: &[Descriptor], titles: Vec<(String, String)>) -> Result<Vec<MetaItem>, String> {
    let wanted: HashSet<String> = titles.iter().map(|(id, _)| id.clone()).collect();
    let plan = AggrRequest::CatalogsFiltered(vec![ExtraType::Ids {
        extra_name: CALENDAR_IDS_EXTRA_PROP.name.to_owned(),
        id_types: titles,
        limit: Some(CALENDAR_ITEMS_COUNT),
    }]);
    let asks = plan.plan(addons).into_iter().map(|(_, r)| async move { resource(&r.base, &r.path, CATALOG_TIMEOUT).await });
    let answers = answered_within(asks, CATALOG_TIMEOUT).await;
    let mut found: Vec<MetaItem> = Vec::new();
    let (mut answered, mut reason) = (answers.is_empty(), None);
    for answer in answers {
        let metas = match answer {
            Some(Ok(ResourceResponse::MetasDetailed { metas_detailed })) => metas_detailed,
            Some(Ok(_)) => Vec::new(),
            Some(Err(why)) => {
                reason = Some(why);
                continue;
            }
            None => continue,
        };
        answered = true;
        for mut meta in metas {
            if meta.videos.is_empty() || !wanted.contains(&meta.preview.id) || found.iter().any(|f| f.preview.id == meta.preview.id) {
                continue;
            }
            for video in &mut meta.videos {
                video.overview = None;
                video.streams = Vec::new();
                video.trailer_streams = Vec::new();
            }
            found.push(meta);
        }
    }
    match answered {
        true => Ok(found),
        false => Err(reason.unwrap_or_else(|| "the addons did not answer in time".to_owned())),
    }
}

/// Computes watched flags for calendar videos using the same authoritative `meta.videos` list
/// that `DetailScreen` and `mark_watched` use (avoiding bitfield index shifts when the
/// `calendarVideosIds` addon orders or includes different specials/episodes). Falls back to
/// `(season, episode)` when cross-addon video IDs differ, and to `calendar_videos` only when no
/// authoritative meta is available.
fn watched_flags(item: &CoreLibraryItem, calendar_videos: &[CoreVideo], auth_videos: Option<&[CoreVideo]>) -> (HashMap<String, bool>, HashMap<(u32, u32), bool>) {
    let Some(videos) = auth_videos.filter(|v| !v.is_empty()) else {
        let bf = item.state.watched_bitfield(calendar_videos);
        let by_id = calendar_videos.iter().map(|v| (v.id.clone(), bf.get_video(&v.id))).collect();
        return (by_id, HashMap::new());
    };
    let bf = item.state.watched_bitfield(videos);
    let mut by_id = HashMap::with_capacity(videos.len());
    let mut by_se = HashMap::with_capacity(videos.len());
    for v in videos {
        let is_watched = bf.get_video(&v.id);
        by_id.insert(v.id.clone(), is_watched);
        if let Some(info) = &v.series_info {
            by_se.entry((info.season, info.episode)).and_modify(|w: &mut bool| *w |= is_watched).or_insert(is_watched);
        }
    }
    (by_id, by_se)
}

/// The episodes of `titles` around `now`, oldest first; only of titles that are (still) in the
/// library, with the library's own name, picture and watched marks (decoded against `authoritative`
/// meta video lists when present so New Episodes always agrees with the title page).
pub(super) fn calendar_episodes(
    titles: &[MetaItem],
    library: &LibraryBucket,
    authoritative: &HashMap<String, Arc<MetaItem>>,
    now: DateTime<Utc>,
) -> Vec<CalendarEpisode> {
    let (from, to) = (now - Days::days(CALENDAR_PAST_DAYS), now + Days::days(CALENDAR_AHEAD_DAYS));
    let mut out: Vec<(DateTime<Utc>, CalendarEpisode)> = Vec::new();
    for meta in titles {
        let Some(item) = library.items.get(&meta.preview.id).filter(|i| !i.removed && !i.temp) else { continue };
        let auth_videos = authoritative.get(&item.id).map(|m| m.videos.as_slice());
        let (by_id, by_se) = watched_flags(item, &meta.videos, auth_videos);
        let shown = |v: &&CoreVideo| v.released.is_some_and(|at| at >= from && at <= to);
        out.extend(meta.videos.iter().filter(shown).filter_map(|v| {
            let released = v.released?;
            let is_watched = by_id
                .get(&v.id)
                .copied()
                .or_else(|| v.series_info.as_ref().and_then(|s| by_se.get(&(s.season, s.episode)).copied()))
                .unwrap_or(false);
            Some((released, CalendarEpisode {
                meta_id: item.id.clone(),
                kind: item.r#type.clone(),
                name: map::unescape(&item.name),
                poster: item.poster.as_ref().or(meta.preview.poster.as_ref()).map(|u| u.to_string()),
                poster_shape: map::poster_shape(&item.poster_shape),
                video_id: v.id.clone(),
                title: map::unescape(&v.title),
                season: v.series_info.as_ref().map(|s| s.season as i32),
                episode: v.series_info.as_ref().map(|s| s.episode as i32),
                released: map::iso(&released),
                thumbnail: v.thumbnail.clone(),
                watched: is_watched,
            }))
        }));
    }
    out.sort_by(|(a, x), (b, y)| {
        a.cmp(b).then_with(|| x.name.cmp(&y.name)).then_with(|| (x.season, x.episode, &x.video_id).cmp(&(y.season, y.episode, &y.video_id)))
    });
    out.into_iter().map(|(_, e)| e).collect()
}

/// How many episodes of a library title came out since it was watched or looked at last, by
/// stremio-core's notifications (their own rule is applied again: a title may have been watched
/// since they were pulled).
pub(super) fn new_episodes(model: &CoreCtx, item: &CoreLibraryItem) -> i32 {
    let Some(news) = model.notifications.items.get(&item.id).filter(|_| item.should_pull_notifications()) else { return 0 };
    let since = item.state.last_watched;
    news.values().filter(|n| since.is_none_or(|at| at < n.video_released)).count() as i32
}

/// When the newest of a title's new episodes came out: its place in continue watching.
pub(super) fn newest_episode_at(model: &CoreCtx, item: &CoreLibraryItem) -> Option<DateTime<Utc>> {
    if new_episodes(model, item) == 0 {
        return None;
    }
    model.notifications.items.get(&item.id)?.values().map(|n| n.video_released).max()
}

/// `map::library_item` plus what only the whole model (and any cached `meta`) knows.
/// For series with known `meta.videos`, `times_watched > 0` ("Watched" in Library → All titles)
/// is only true once every released regular episode is actually watched — so partially-watched or
/// stale-flag shows like Friends never falsely appear under "Watched".
pub(super) fn library_item(model: &CoreCtx, item: &CoreLibraryItem, meta: Option<&MetaItem>, now: DateTime<Utc>) -> LibraryItem {
    let mut mapped = map::library_item(item);
    mapped.new_episodes = new_episodes(model, item);
    if item.r#type == "series" {
        if let Some(meta) = meta.filter(|m| !m.videos.is_empty()) {
            let bf = item.state.watched_bitfield(&meta.videos);
            let (mut released, mut watched) = (0usize, 0usize);
            for v in &meta.videos {
                if v.series_info.as_ref().is_some_and(|s| s.season == 0) {
                    continue;
                }
                if v.released.is_some_and(|at| at <= now) {
                    released += 1;
                    if bf.get_video(&v.id) {
                        watched += 1;
                    }
                }
            }
            mapped.times_watched = if released > 0 && watched == released {
                (item.state.times_watched.max(1)) as i32
            } else {
                0
            };
        }
    }
    mapped
}

async fn saved_file() -> Option<SavedCalendar> {
    AppEnv::get_storage::<SavedCalendar>(CALENDAR_KEY).await.unwrap_or_else(|e| {
        log::warn!("stremio storage: cannot read {CALENDAR_KEY}: {}", e.message());
        None
    })
}

/// The account was logged out: its series are nobody else's business.
pub(super) async fn forget() {
    if let Err(e) = AppEnv::set_storage::<SavedCalendar>(CALENDAR_KEY, None).await {
        log::warn!("stremio storage: the saved calendar was not removed: {}", e.message());
    }
}

/// Maximum missing watched series whose authoritative `meta` we fetch on a calendar refresh.
const MAX_AUTH_FETCHES: usize = 12;

impl Stremio {
    async fn authoritative_metas(&self, titles: &[MetaItem], fetch_missing: bool) -> HashMap<String, Arc<MetaItem>> {
        let uid = self.uid();
        let installed: HashSet<Url> = self.installed().into_iter().map(|a| a.transport_url).collect();
        let mut out: HashMap<String, Arc<MetaItem>> = HashMap::new();
        let mut check_disk: Vec<(String, String)> = Vec::new();
        let mut need_fetch: Vec<(String, String)> = Vec::new();
        let now = AppEnv::now();
        let (from, to) = (now - Days::days(CALENDAR_PAST_DAYS), now + Days::days(CALENDAR_AHEAD_DAYS));
        {
            let model = self.core.model();
            for meta in titles {
                let Some(item) = model.library.items.get(&meta.preview.id).filter(|i| !i.removed && !i.temp) else { continue };
                if let Some(kept) = self.metas.asked(&item.id) {
                    out.insert(item.id.clone(), kept);
                } else {
                    check_disk.push((item.r#type.clone(), item.id.clone()));
                }
            }
        }
        if !check_disk.is_empty() {
            let (ctx, disk_uid) = (self.ctx.clone(), uid.clone());
            let disk_found = runtime()
                .spawn_blocking(move || {
                    check_disk
                        .into_iter()
                        .filter_map(|(kind, id)| saved_titles::read(&ctx, disk_uid.clone(), &kind, &id).map(|s| (id, s)))
                        .collect::<Vec<_>>()
                })
                .await
                .unwrap_or_default();
            for (id, saved) in disk_found {
                if installed.contains(&saved.addon) {
                    let kept = self.metas.keep_saved(&id, saved.meta, saved.addon);
                    out.insert(id, kept);
                }
            }
        }
        if fetch_missing && self.ctx.is_online() {
            let model = self.core.model();
            for meta in titles {
                let Some(item) = model.library.items.get(&meta.preview.id).filter(|i| !i.removed && !i.temp) else { continue };
                if out.contains_key(&item.id) || item.state.watched.is_none() {
                    continue;
                }
                let in_window = meta.videos.iter().any(|v| v.released.is_some_and(|at| at >= from && at <= to));
                if in_window {
                    need_fetch.push((item.r#type.clone(), item.id.clone()));
                    if need_fetch.len() >= MAX_AUTH_FETCHES {
                        break;
                    }
                }
            }
        }
        if !need_fetch.is_empty() {
            let addons = self.askable();
            let asks = need_fetch.into_iter().map(|(kind, id)| {
                let addons = &addons;
                async move {
                    let res = fetch_meta(addons, &kind, &id).await.ok();
                    (kind, id, res)
                }
            });
            for (kind, id, res) in answered_within(asks, CATALOG_TIMEOUT).await.into_iter().flatten() {
                if let Some((meta, addon)) = res {
                    if !self.ctx.is_incognito() {
                        let (ctx, save_uid, save_id, save_meta, save_addon) = (self.ctx.clone(), uid.clone(), id.clone(), meta.clone(), addon.clone());
                        runtime().spawn_blocking(move || saved_titles::save(&ctx, save_uid, kind, save_id, save_addon, save_meta));
                    }
                    let kept = self.metas.keep(&id, meta, addon);
                    out.insert(id, kept);
                }
            }
        }
        out
    }

    async fn episodes_of(&self, titles: &[MetaItem], fetch_missing: bool) -> Vec<CalendarEpisode> {
        let authoritative = self.authoritative_metas(titles, fetch_missing).await;
        calendar_episodes(titles, &self.core.model().library, &authoritative, AppEnv::now())
    }

    /// The calendar as it was loaded last, for this account. No network.
    pub async fn saved_calendar(&self) -> Vec<CalendarEpisode> {
        match saved_file().await.filter(|s| s.uid == self.uid()) {
            Some(saved) => self.episodes_of(&saved.titles, false).await,
            None => Vec::new(),
        }
    }

    /// The episodes of the library's series from a month ago to a year ahead, oldest first. The
    /// addons are asked when the last answer is older than three hours, when the library has
    /// other titles now, or with `refresh`. When they cannot be asked: what they said last.
    pub async fn calendar(&self, refresh: bool) -> CoreResult<Vec<CalendarEpisode>> {
        let uid = self.uid();
        let titles = calendar_titles(&self.core.model().library);
        if titles.is_empty() {
            return Ok(Vec::new());
        }
        let mut asked: Vec<String> = titles.iter().map(|(id, _)| id.clone()).collect();
        asked.sort();
        let at = crate::offline::db::now_secs();
        let saved = saved_file().await.filter(|s| s.uid == uid);
        if let Some(saved) = saved.as_ref().filter(|s| !refresh && s.asked == asked && (0..CALENDAR_FRESH_SECS).contains(&(at - s.at))) {
            return Ok(self.episodes_of(&saved.titles, false).await);
        }
        match ask_calendar(&self.askable(), titles).await {
            Ok(titles) => {
                let episodes = self.episodes_of(&titles, true).await;
                // Not for another account (a login meanwhile).
                if self.uid() == uid {
                    if let Err(e) = AppEnv::set_storage(CALENDAR_KEY, Some(&SavedCalendar { uid, at, asked, titles })).await {
                        log::warn!("stremio storage: the calendar was not saved: {}", e.message());
                    }
                }
                Ok(episodes)
            }
            Err(reason) => match saved {
                Some(saved) => Ok(self.episodes_of(&saved.titles, false).await),
                None => Err(CoreError::network(format!("Cannot load the new episodes: {reason}"))),
            },
        }
    }

    /// Looks for new episodes of the library's series (stremio-core asks the addons at most
    /// every six hours). LibraryChanged is sent when there are other ones than before.
    pub(super) fn look_for_new_episodes(&self) {
        if self.ctx.is_online() && !self.ctx.is_incognito() {
            self.core.action(ActionCtx::PullNotifications);
        }
    }

    /// The title's page was opened, or it is being watched: its new episodes are not new any
    /// more, here and (through the library item, synced) on the user's other devices. Emits
    /// LibraryChanged if it had any.
    pub fn seen_new_episodes(&self, meta_id: &str) {
        let has = {
            let model = self.core.model();
            model.library.items.get(meta_id).is_some_and(|item| new_episodes(&model, item) > 0)
        };
        if has {
            self.core.action(ActionCtx::DismissNotificationItem(meta_id.to_owned()));
            self.ctx.emit(CoreEvent::LibraryChanged);
        }
    }
}
