//! Where finished downloads live under `downloads_dir`, and how names are made safe:
//!   Shows/<Show (Year)>/Season 01/S01E03 - <Episode title>.<ext>   (+ poster.jpg in the show folder)
//!   Movies/<Collection Name>/<Movie (Year)>.<ext>                   (when `meta.collection` is set)
//!   Movies/<Movie (Year)>/<Movie (Year)>.<ext>                      (+ poster.jpg)

use std::path::{Path, PathBuf};

use crate::types::MetaSnapshot;

/// Longest name part we create, in bytes (file systems allow 255; the extension, " (2)" and
/// `.part.meta` need room).
const MAX_NAME_BYTES: usize = 120;

/// Extension used when neither the downloaded file nor the stream names one.
const DEFAULT_EXT: &str = "mp4";

/// Makes `name` safe as a file or folder name on Android's external storage (FAT/sdcardfs
/// rules, which are also Windows' rules): no `<>:"/\|?*`, no control characters, no leading or
/// trailing dots/spaces, single spaces, at most `MAX_NAME_BYTES` bytes. Never empty.
pub fn sanitize(name: &str) -> String {
    let mut out = String::with_capacity(name.len());
    let mut last_space = true; // drops leading spaces
    for c in name.chars() {
        let c = match c {
            '<' | '>' | ':' | '"' | '/' | '\\' | '|' | '?' | '*' => ' ',
            c if c.is_control() => ' ',
            c if c.is_whitespace() => ' ',
            c => c,
        };
        if c == ' ' {
            if !last_space {
                out.push(' ');
            }
            last_space = true;
        } else {
            out.push(c);
            last_space = false;
        }
    }
    let mut s = out.trim_matches([' ', '.']).to_string();
    if s.len() > MAX_NAME_BYTES {
        let mut end = MAX_NAME_BYTES;
        while !s.is_char_boundary(end) {
            end -= 1;
        }
        s.truncate(end);
        s = s.trim_end_matches([' ', '.']).to_string();
    }
    if s.is_empty() {
        s = "Untitled".to_string();
    }
    s
}

/// An episode of a show (goes under `Shows/`), as opposed to a single video (`Movies/`).
pub fn is_episode(meta: &MetaSnapshot) -> bool {
    meta.kind == "series" || (meta.season.is_some() && meta.episode.is_some())
}

/// "Show (2019)", or "Show" when the year is unknown.
pub fn title_folder_name(name: &str, year: Option<i32>) -> String {
    match year.filter(|y| *y > 0) {
        Some(y) => format!("{} ({y})", sanitize(name)),
        None => sanitize(name),
    }
}

/// The title's folder:
/// - Episode: `Shows/<Show (Year)>`
/// - Movie in a collection: `Movies/<Collection Name>`
/// - Standalone movie: `Movies/<Movie (Year)>`
pub fn title_dir(downloads_dir: &Path, meta: &MetaSnapshot) -> PathBuf {
    if is_episode(meta) {
        downloads_dir.join("Shows").join(title_folder_name(&meta.name, meta.year))
    } else if let Some(col) = meta.collection.as_deref().map(str::trim).filter(|c| !c.is_empty()) {
        downloads_dir.join("Movies").join(sanitize(col))
    } else {
        downloads_dir.join("Movies").join(title_folder_name(&meta.name, meta.year))
    }
}

pub fn poster_path(downloads_dir: &Path, meta: &MetaSnapshot) -> PathBuf {
    title_dir(downloads_dir, meta).join("poster.jpg")
}

/// "S01E03" (season/episode default to 1 when the addon gave none).
pub fn episode_code(meta: &MetaSnapshot) -> String {
    format!("S{:02}E{:02}", meta.season.unwrap_or(1).max(0), meta.episode.unwrap_or(1).max(0))
}

/// "S01E03 - Episode title", or "S01E03" when the episode has no title.
pub fn episode_label(meta: &MetaSnapshot) -> String {
    let code = episode_code(meta);
    match meta.episode_title.as_deref().map(str::trim).filter(|t| !t.is_empty()) {
        Some(t) => format!("{code} - {t}"),
        None => code,
    }
}

/// Known file extensions so extensionless release names like `Movie.2024` or `Movie.x265` are not stripped.
fn is_known_extension(ext_lower: &str) -> bool {
    matches!(
        ext_lower,
        "mkv" | "mp4" | "m4v" | "avi" | "mov" | "webm" | "ts" | "m2ts" | "mpg" | "mpeg"
            | "wmv" | "divx" | "flv" | "ogv" | "3gp" | "vob" | "iso" | "part" | "bin"
            | "html" | "srt" | "vtt" | "ass" | "ssa" | "sub" | "mka" | "aac" | "ac3"
            | "dts" | "flac" | "mp3" | "m4a" | "opus" | "ogg" | "wav"
    )
}

/// The extension (lowercase, no dot) of a file name, if it looks like a real extension ("mkv", "mp4").
pub fn extension_of(file_name: &str) -> Option<String> {
    let (stem, ext) = file_name.rsplit_once('.')?;
    if stem.is_empty() || ext.is_empty() || ext.len() > 5 || !ext.chars().all(|c| c.is_ascii_alphanumeric()) {
        return None;
    }
    let lower = ext.to_ascii_lowercase();
    is_known_extension(&lower).then_some(lower)
}

/// The extension for the final file: the downloaded file's, else the stream's file name hint's,
/// else "mp4".
pub fn pick_extension(downloaded_name: &str, hint: Option<&str>) -> String {
    extension_of(downloaded_name)
        .filter(|e| e != "part" && e != "bin" && e != "html")
        .or_else(|| hint.and_then(extension_of))
        .or_else(|| extension_of(downloaded_name))
        .unwrap_or_else(|| DEFAULT_EXT.to_string())
}

/// The final file of a download (not created, not checked for collisions):
/// `Shows/<Show (Year)>/Season 01/S01E03 - <Episode title>.<ext>`,
/// `Movies/<Collection Name>/<Movie (Year)>.<ext>`, or
/// `Movies/<Movie (Year)>/<Movie (Year)>.<ext>`.
pub fn target_path(downloads_dir: &Path, meta: &MetaSnapshot, ext: &str) -> PathBuf {
    let dir = title_dir(downloads_dir, meta);
    let ext = if ext.is_empty() { DEFAULT_EXT } else { ext };
    if is_episode(meta) {
        let season = format!("Season {:02}", meta.season.unwrap_or(1).max(0));
        dir.join(season).join(format!("{}.{ext}", sanitize(&episode_label(meta))))
    } else {
        dir.join(format!("{}.{ext}", title_folder_name(&meta.name, meta.year)))
    }
}

/// Returns a sanitized source filename (`<stem>.<ext>`) if `hint` or `downloaded_name` carries
/// a meaningful filename, or `None` for generic/junk download names (`video`, `download`,
/// `stream`, hex hashes, short stems) so callers fall back to the generated title/episode name.
pub fn pick_source_filename(hint: Option<&str>, downloaded_name: &str, ext: &str) -> Option<String> {
    pick_source_filename_hints(&[hint], downloaded_name, ext)
}

/// Like `pick_source_filename`, trying multiple ordered hints (e.g. `filename`, then
/// `description`) before falling back to `downloaded_name`.
pub fn pick_source_filename_hints(hints: &[Option<&str>], downloaded_name: &str, ext: &str) -> Option<String> {
    let ext = if ext.is_empty() { DEFAULT_EXT } else { ext };
    for raw in hints.iter().copied().flatten().chain(std::iter::once(downloaded_name)) {
        let base = raw.rsplit(['/', '\\']).next().unwrap_or(raw).trim();
        if base.is_empty() {
            continue;
        }
        let stem = match base.rsplit_once('.') {
            Some((s, e)) if !s.is_empty() && e.len() <= 5 && e.chars().all(|c| c.is_ascii_alphanumeric()) && is_known_extension(&e.to_ascii_lowercase()) => s,
            _ => base,
        };
        let lower = stem.trim().to_ascii_lowercase();
        if lower.len() < 3 || is_generic_stem(&lower) || is_hex_hash(&lower) {
            continue;
        }
        return Some(format!("{}.{ext}", sanitize(stem)));
    }
    None
}

fn is_generic_stem(lower: &str) -> bool {
    if matches!(
        lower,
        "download" | "file" | "video" | "stream" | "index" | "play" | "playback" | "watch"
            | "media" | "output" | "master" | "playlist" | "unknown" | "untitled" | "movie"
            | "episode" | "720p" | "1080p" | "2160p" | "480p" | "4k" | "videoplayback"
            | "manifest"
    ) {
        return true;
    }
    for prefix in ["stream_", "file_", "video_"] {
        if let Some(rest) = lower.strip_prefix(prefix) {
            if !rest.is_empty() && rest.chars().all(|c| c.is_ascii_digit()) {
                return true;
            }
        }
    }
    false
}

fn is_hex_hash(lower: &str) -> bool {
    lower.len() >= 24 && lower.chars().all(|c| c.is_ascii_hexdigit())
}

/// If `pack_path` is a multi-segment relative path from a torrent pack (e.g.
/// `Show.S01.1080p/Show.S01E01.mkv`), sanitizes each segment while preserving the pack's own
/// folder structure and original source filename untouched.
pub fn pack_rel_target(pack_path: Option<&str>) -> Option<String> {
    let raw = pack_path?.trim();
    if !raw.contains('/') && !raw.contains('\\') {
        return None;
    }
    let parts: Vec<&str> = raw
        .split(['/', '\\'])
        .map(str::trim)
        .filter(|p| !p.is_empty())
        .collect();
    if parts.len() < 2 || parts.iter().any(|p| *p == "." || *p == "..") {
        return None;
    }
    let mut out = Vec::with_capacity(parts.len());
    for (idx, part) in parts.iter().enumerate() {
        if idx == parts.len() - 1 {
            let (stem, ext) = match part.rsplit_once('.') {
                Some((s, e)) if !s.is_empty() && is_known_extension(e) => {
                    (s, Some(e.to_ascii_lowercase()))
                }
                _ => (*part, None),
            };
            let clean_stem = sanitize(stem);
            out.push(match ext {
                Some(e) => format!("{clean_stem}.{e}"),
                None => clean_stem,
            });
        } else {
            out.push(sanitize(part));
        }
    }
    Some(out.join("/"))
}

/// `target_path` / `rel_target` variant that:
/// 1. Preserves pack folder structure and filenames untouched when `pack_path` has subdirectories.
/// 2. Otherwise places the file in `Shows/<Show (Year)>/Season XX/`, `Movies/<Collection>/`, or
///    `Movies/<Movie (Year)>/`, keeping the sanitized original source filename when usable.
pub fn rel_target_with_source(
    meta: &MetaSnapshot,
    ext: &str,
    pack_path: Option<&str>,
    source_hint: Option<&str>,
    downloaded_name: &str,
) -> String {
    rel_target_with_hints(meta, ext, pack_path, &[source_hint], downloaded_name)
}

pub fn rel_target_with_hints(
    meta: &MetaSnapshot,
    ext: &str,
    pack_path: Option<&str>,
    source_hints: &[Option<&str>],
    downloaded_name: &str,
) -> String {
    if let Some(pack) = pack_rel_target(pack_path) {
        return pack;
    }
    let ext = if ext.is_empty() { DEFAULT_EXT } else { ext };
    let Some(source_name) = pick_source_filename_hints(source_hints, downloaded_name, ext) else {
        return rel_target(meta, ext);
    };
    let dir = title_dir(Path::new(""), meta);
    let full_dir = if is_episode(meta) {
        dir.join(format!("Season {:02}", meta.season.unwrap_or(1).max(0)))
    } else {
        dir
    };
    slashes(&full_dir.join(source_name))
}

/// `target_path` and `title_dir` seen from the library folder, with `/` between the names.
pub fn rel_target(meta: &MetaSnapshot, ext: &str) -> String {
    slashes(&target_path(Path::new(""), meta, ext))
}

pub fn rel_title_dir(meta: &MetaSnapshot) -> String {
    slashes(&title_dir(Path::new(""), meta))
}

fn slashes(path: &Path) -> String {
    path.components().map(|c| c.as_os_str().to_string_lossy()).collect::<Vec<_>>().join("/")
}

/// `path`, or `<stem> (2).<ext>`, `(3)`... if something else already has that name.
pub fn free_path(path: PathBuf) -> PathBuf {
    if !path.exists() {
        return path;
    }
    let stem = path.file_stem().map(|s| s.to_string_lossy().into_owned()).unwrap_or_default();
    let ext = path.extension().map(|s| s.to_string_lossy().into_owned());
    for i in 2..1000 {
        let name = match &ext {
            Some(e) => format!("{stem} ({i}).{e}"),
            None => format!("{stem} ({i})"),
        };
        let candidate = path.with_file_name(name);
        if !candidate.exists() {
            return candidate;
        }
    }
    path
}

/// Where a download is kept while fastdl works on it (fastdl names the file itself).
pub fn staging_root(downloads_dir: &Path) -> PathBuf {
    downloads_dir.join(".staging")
}

pub fn staging_dir(downloads_dir: &Path, download_id: &str) -> PathBuf {
    staging_root(downloads_dir).join(download_id)
}

/// What the built-in torrent engine has of the torrents it fetches (`crate::torrents`).
pub fn torrents_root(downloads_dir: &Path) -> PathBuf {
    downloads_dir.join(".torrents")
}

/// Total size of the files under `dir` (0 if it does not exist).
pub fn dir_size(dir: &Path) -> u64 {
    let Ok(rd) = std::fs::read_dir(dir) else { return 0 };
    let mut total = 0;
    for e in rd.flatten() {
        match e.file_type() {
            Ok(t) if t.is_dir() => total += dir_size(&e.path()),
            // (The list of what is in a title's folder is not a download.)
            Ok(t) if t.is_file() && super::info::is_info(&e.file_name().to_string_lossy()) => {}
            Ok(t) if t.is_file() => total += e.metadata().map(|m| m.len()).unwrap_or(0),
            _ => {}
        }
    }
    total
}

/// Removes `dir` if it is empty (ignores every error).
pub fn remove_if_empty(dir: &Path) {
    let _ = std::fs::remove_dir(dir);
}

#[cfg(test)]
mod tests {
    use super::*;

    fn meta(kind: &str, name: &str, year: Option<i32>) -> MetaSnapshot {
        MetaSnapshot {
            meta_id: "tt1".into(),
            kind: kind.into(),
            name: name.into(),
            year,
            poster: None,
            background: None,
            description: None,
            video_id: "tt1:1:3".into(),
            season: None,
            episode: None,
            episode_title: None,
            episode_overview: None,
            episode_thumbnail: None,
            collection: None,
        }
    }

    fn rel(p: PathBuf) -> String {
        p.strip_prefix("/dl").unwrap().to_string_lossy().replace('\\', "/")
    }

    #[test]
    fn sanitizes_names() {
        assert_eq!(sanitize("Mission: Impossible"), "Mission Impossible");
        assert_eq!(sanitize("  What/If...?  "), "What If");
        assert_eq!(sanitize("a<b>c:d\"e/f\\g|h?i*j"), "a b c d e f g h i j");
        assert_eq!(sanitize("tab\there\nnewline"), "tab here newline");
        assert_eq!(sanitize("..."), "Untitled");
        assert_eq!(sanitize(""), "Untitled");
        assert_eq!(sanitize(".hidden"), "hidden");
        assert_eq!(sanitize("Amélie"), "Amélie");
        let long = "é".repeat(200);
        let s = sanitize(&long);
        assert!(s.len() <= MAX_NAME_BYTES && !s.is_empty());
        assert!(s.chars().all(|c| c == 'é'));
    }

    #[test]
    fn episode_layout() {
        let mut m = meta("series", "The Show: Reloaded", Some(2019));
        m.season = Some(1);
        m.episode = Some(3);
        m.episode_title = Some("Pilot / Part 1".into());
        assert_eq!(
            rel(target_path(Path::new("/dl"), &m, "mkv")),
            "Shows/The Show Reloaded (2019)/Season 01/S01E03 - Pilot Part 1.mkv"
        );
        assert_eq!(rel(poster_path(Path::new("/dl"), &m)), "Shows/The Show Reloaded (2019)/poster.jpg");
        assert_eq!(episode_label(&m), "S01E03 - Pilot / Part 1");

        m.season = Some(12);
        m.episode = Some(104);
        m.episode_title = None;
        m.year = None;
        assert_eq!(rel(target_path(Path::new("/dl"), &m, "mp4")), "Shows/The Show Reloaded/Season 12/S12E104.mp4");

        // Specials.
        m.season = Some(0);
        m.episode = Some(2);
        m.episode_title = Some("  ".into());
        assert_eq!(rel(target_path(Path::new("/dl"), &m, "mp4")), "Shows/The Show Reloaded/Season 00/S00E02.mp4");
    }

    #[test]
    fn movie_layout() {
        let m = meta("movie", "Big Buck Bunny", Some(2008));
        assert_eq!(
            rel(target_path(Path::new("/dl"), &m, "mp4")),
            "Movies/Big Buck Bunny (2008)/Big Buck Bunny (2008).mp4"
        );
        assert_eq!(rel(poster_path(Path::new("/dl"), &m)), "Movies/Big Buck Bunny (2008)/poster.jpg");
        let m = meta("movie", "What?", None);
        assert_eq!(rel(target_path(Path::new("/dl"), &m, "")), "Movies/What/What.mp4");
        // Another kind with one video (tv, channel...) is laid out like a movie.
        let m = meta("tv", "News 24/7", None);
        assert_eq!(rel(target_path(Path::new("/dl"), &m, "ts")), "Movies/News 24 7/News 24 7.ts");
        // An "other" kind with season + episode is laid out like a show.
        let mut m = meta("other", "Lectures", Some(2020));
        m.season = Some(2);
        m.episode = Some(1);
        assert!(is_episode(&m));
        assert_eq!(rel(target_path(Path::new("/dl"), &m, "mkv")), "Shows/Lectures (2020)/Season 02/S02E01.mkv");
    }

    #[test]
    fn collection_movie_layout() {
        let mut m1 = meta("movie", "Dune", Some(2021));
        m1.collection = Some("Dune Collection".into());
        let mut m2 = meta("movie", "Dune: Part Two", Some(2024));
        m2.collection = Some("Dune Collection".into());
        assert_eq!(rel(target_path(Path::new("/dl"), &m1, "mkv")), "Movies/Dune Collection/Dune (2021).mkv");
        assert_eq!(rel(target_path(Path::new("/dl"), &m2, "mkv")), "Movies/Dune Collection/Dune Part Two (2024).mkv");
        assert_eq!(rel(title_dir(Path::new("/dl"), &m1)), "Movies/Dune Collection");
        assert_eq!(rel(title_dir(Path::new("/dl"), &m2)), "Movies/Dune Collection");

        // Blank collection falls back to standalone movie folder.
        let mut blank = meta("movie", "Inception", Some(2010));
        blank.collection = Some("   ".into());
        assert_eq!(rel(target_path(Path::new("/dl"), &blank, "mp4")), "Movies/Inception (2010)/Inception (2010).mp4");
        // Episodes ignore collection if accidentally set.
        let mut ep = meta("series", "Andor", Some(2022));
        ep.season = Some(1);
        ep.episode = Some(2);
        ep.collection = Some("Star Wars Collection".into());
        assert_eq!(rel(target_path(Path::new("/dl"), &ep, "mkv")), "Shows/Andor (2022)/Season 01/S01E02.mkv");
    }

    #[test]
    fn keeps_source_filename_and_preserves_packs() {
        let mut m = meta("movie", "Dune: Part Two", Some(2024));
        m.collection = Some("Dune Collection".into());
        assert_eq!(
            rel_target_with_source(&m, "mkv", None, Some("Dune.Part.Two.2024.1080p.BluRay.x265-QxR.mkv"), "tmp.mkv"),
            "Movies/Dune Collection/Dune.Part.Two.2024.1080p.BluRay.x265-QxR.mkv"
        );
        // Junk source name falls back to generated title name.
        assert_eq!(
            rel_target_with_source(&m, "mp4", None, Some("download.mp4"), "video.mp4"),
            "Movies/Dune Collection/Dune Part Two (2024).mp4"
        );
        // Hex hash falls back too.
        assert_eq!(
            rel_target_with_source(&m, "mkv", None, Some("0123456789abcdef0123456789abcdef.mkv"), "stream.mkv"),
            "Movies/Dune Collection/Dune Part Two (2024).mkv"
        );
        // Single episode keeps source filename inside Show/Season folder.
        let mut ep = meta("series", "Andor", Some(2022));
        ep.season = Some(1);
        ep.episode = Some(2);
        assert_eq!(
            rel_target_with_source(&ep, "mkv", None, Some("Andor.S01E02.1080p.WEB.x265-EZTVx.mkv"), "Andor.S01E02.mkv"),
            "Shows/Andor (2022)/Season 01/Andor.S01E02.1080p.WEB.x265-EZTVx.mkv"
        );
        // Pack preserves its own folder structure and filename untouched.
        assert_eq!(
            rel_target_with_source(&ep, "mkv", Some("Andor.S01.1080p.WEB-DL/Andor.S01E02.1080p.mkv"), Some("Andor.S01E02.1080p.mkv"), "x.mkv"),
            "Andor.S01.1080p.WEB-DL/Andor.S01E02.1080p.mkv"
        );
        assert_eq!(
            pack_rel_target(Some(".. /bad/../x.mkv")),
            None
        );
    }

    #[test]
    fn extensions() {
        assert_eq!(extension_of("Show.S01E01.1080p.WEB.MKV"), Some("mkv".into()));
        assert_eq!(extension_of("no extension"), None);
        assert_eq!(extension_of("weird.this is not an ext"), None);
        assert_eq!(extension_of(".hidden"), None);
        assert_eq!(pick_extension("video.mkv", Some("x.mp4")), "mkv");
        assert_eq!(pick_extension("download", Some("Movie.2008.avi")), "avi");
        assert_eq!(pick_extension("download.bin", Some("Movie.2008.avi")), "avi");
        assert_eq!(pick_extension("download.bin", None), "bin");
        assert_eq!(pick_extension("download", None), "mp4");
    }

    #[test]
    fn free_path_avoids_existing_files() {
        let dir = tempfile::tempdir().unwrap();
        let p = dir.path().join("Movie (2008).mp4");
        assert_eq!(free_path(p.clone()), p);
        std::fs::write(&p, b"x").unwrap();
        let p2 = free_path(p.clone());
        assert_eq!(p2.file_name().unwrap().to_string_lossy(), "Movie (2008) (2).mp4");
        std::fs::write(&p2, b"x").unwrap();
        assert_eq!(free_path(p).file_name().unwrap().to_string_lossy(), "Movie (2008) (3).mp4");
        assert_eq!(dir_size(dir.path()), 2);
    }

    #[test]
    fn preserves_year_and_codec_stems_and_uses_description_hints() {
        let mut m = meta("movie", "Dune: Part Two", Some(2024));
        m.collection = Some("Dune Collection".into());
        assert_eq!(
            rel_target_with_source(&m, "mkv", None, Some("Dune.Part.Two.2024"), "tmp.mkv"),
            "Movies/Dune Collection/Dune.Part.Two.2024.mkv"
        );
        assert_eq!(
            rel_target_with_source(&m, "mkv", None, Some("Dune.Part.Two.x265"), "tmp.mkv"),
            "Movies/Dune Collection/Dune.Part.Two.x265.mkv"
        );
        // Description fallback when filename is None and CDN stem is generic.
        assert_eq!(
            rel_target_with_hints(&m, "mkv", None, &[None, Some("Dune.Part.Two.2024.1080p.WEB.x265.mkv")], "videoplayback.mkv"),
            "Movies/Dune Collection/Dune.Part.Two.2024.1080p.WEB.x265.mkv"
        );
        for generic in ["720p.mp4", "1080p.mkv", "videoplayback.mp4", "stream_1.mkv", "file_12.mp4", "manifest.mkv"] {
            assert_eq!(
                rel_target_with_source(&m, "mkv", None, Some(generic), generic),
                "Movies/Dune Collection/Dune Part Two (2024).mkv",
                "expected generic stem fallback for {generic}"
            );
        }
    }
}
