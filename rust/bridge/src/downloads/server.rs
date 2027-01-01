//! Loopback HTTP server (`http://127.0.0.1:<port>/staging/<id>/video.<ext>`) for playing
//! active or partially downloaded HTTP downloads (`Downloads::open_active`).
//!
//! Serves already-downloaded bytes directly from `.staging/<id>/` (reading `<name>.part.meta`
//! to know which byte ranges are safely on disk), proxies missing/unbuffered ranges from the
//! remote stream URL (refreshing expired 401/403/404/410 URLs via `Refetch`), and hands off
//! smoothly to the finished library file if `finalize_task` moves it out of `.staging/<id>/`
//! mid-playback.

use std::collections::HashMap;
use std::io::SeekFrom;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use reqwest::header::{self, HeaderMap, HeaderName, HeaderValue};
use serde::Deserialize;
use tokio::io::{AsyncReadExt, AsyncSeekExt, AsyncWriteExt};
use tokio::net::tcp::{ReadHalf, WriteHalf};
use tokio::net::{TcpListener, TcpStream};
use url::Url;

use super::{stored, Refetch};
use crate::ctx::{runtime, Ctx};
use crate::offline::{paths, place, Offline};
use crate::stremio::is_local;
use crate::types::{StreamItem, StreamSource};

const MAX_HEAD: usize = 16 * 1024;
const BUFFER: usize = 128 * 1024;
const MAX_CONNECTIONS: usize = 64;
const MAX_REDIRECTS: usize = 10;
const REFRESH_COOLDOWN: Duration = Duration::from_secs(5);
const REMOTE_TIMEOUT: Duration = Duration::from_secs(20);

#[derive(Deserialize)]
struct SavedMeta {
    size: u64,
    #[serde(default)]
    remaining: Vec<[u64; 2]>,
}

struct Session {
    stream: Mutex<StreamItem>,
    refreshed_at: tokio::sync::Mutex<Option<Instant>>,
}

pub(crate) struct StagingServer {
    port: u16,
    ctx: Arc<Ctx>,
    offline: Arc<Offline>,
    refetch: Arc<dyn Refetch>,
    plain: Option<reqwest::Client>,
    sessions: Mutex<HashMap<String, Arc<Session>>>,
}

impl StagingServer {
    pub(crate) async fn start(
        ctx: Arc<Ctx>,
        offline: Arc<Offline>,
        refetch: Arc<dyn Refetch>,
    ) -> std::io::Result<Arc<StagingServer>> {
        let listener = TcpListener::bind("127.0.0.1:0").await?;
        let port = listener.local_addr()?.port();
        let plain = fastdl::engine::build_plain_client().ok();
        let server = Arc::new(StagingServer {
            port,
            ctx,
            offline,
            refetch,
            plain,
            sessions: Mutex::new(HashMap::new()),
        });
        let weak = Arc::downgrade(&server);
        let places = Arc::new(tokio::sync::Semaphore::new(MAX_CONNECTIONS));
        runtime().spawn(async move {
            loop {
                let Ok((sock, _)) = listener.accept().await else {
                    tokio::time::sleep(Duration::from_millis(200)).await;
                    continue;
                };
                let Some(srv) = weak.upgrade() else { return };
                let Ok(place) = places.clone().try_acquire_owned() else { continue };
                runtime().spawn(async move {
                    let _place = place;
                    let _ = srv.answer(sock).await;
                });
            }
        });
        Ok(server)
    }

    pub(crate) fn register(&self, id: &str, stream: StreamItem, ext: &str) -> String {
        let ext = if ext.is_empty() { "mp4" } else { ext };
        let mut sessions = self.sessions.lock().unwrap_or_else(|e| e.into_inner());
        sessions.insert(
            id.to_owned(),
            Arc::new(Session {
                stream: Mutex::new(stream),
                refreshed_at: tokio::sync::Mutex::new(None),
            }),
        );
        format!("http://127.0.0.1:{}/staging/{id}/video.{ext}", self.port)
    }

    pub(crate) fn update_stream(&self, id: &str, stream: StreamItem) {
        if let Some(session) = self.sessions.lock().unwrap_or_else(|e| e.into_inner()).get(id).cloned() {
            *session.stream.lock().unwrap_or_else(|e| e.into_inner()) = stream;
        }
    }

    pub(crate) fn unregister(&self, id: &str) {
        self.sessions.lock().unwrap_or_else(|e| e.into_inner()).remove(id);
    }

    fn session(&self, id: &str) -> Option<Arc<Session>> {
        self.sessions.lock().unwrap_or_else(|e| e.into_inner()).get(id).cloned()
    }
}

/// True if `.staging/<id>/` already holds a `.part` or a finished video file.
pub(crate) fn has_local_bytes(staging: &Path) -> bool {
    let Ok(rd) = std::fs::read_dir(staging) else { return false };
    for e in rd.flatten() {
        let name = e.file_name().to_string_lossy().to_lowercase();
        if name.ends_with(".meta") || name.ends_with(".tmp") || name.ends_with(".packpath") || name.ends_with(".nopack") {
            continue;
        }
        if e.metadata().is_ok_and(|m| m.is_file() && m.len() > 0) {
            return true;
        }
    }
    false
}

enum LocalSource {
    /// Complete file on disk (finished in staging or already moved to a plain library path).
    Complete { path: PathBuf, len: u64 },
    /// Partial download in `.staging/<id>/` with optional `.part.meta` range tracking.
    Partial {
        path: PathBuf,
        file_len: u64,
        meta: Option<SavedMeta>,
    },
}

fn inspect_local(offline: &Offline, staging_dir: &Path, id: &str) -> Option<LocalSource> {
    if let Ok(rd) = std::fs::read_dir(staging_dir) {
        let mut finished: Option<(u64, PathBuf)> = None;
        let mut part: Option<(u64, PathBuf)> = None;
        for e in rd.flatten() {
            let name = e.file_name().to_string_lossy().to_string();
            let lower = name.to_ascii_lowercase();
            if lower.ends_with(".meta") || lower.ends_with(".tmp") || lower.ends_with(".packpath") || lower.ends_with(".nopack") {
                continue;
            }
            let Ok(md) = e.metadata() else { continue };
            if !md.is_file() {
                continue;
            }
            if lower.ends_with(".part") {
                if part.as_ref().is_none_or(|(l, _)| md.len() > *l) {
                    part = Some((md.len(), e.path()));
                }
            } else if finished.as_ref().is_none_or(|(l, _)| md.len() > *l) {
                finished = Some((md.len(), e.path()));
            }
        }
        if let Some((len, path)) = finished {
            return Some(LocalSource::Complete { path, len });
        }
        if let Some((file_len, path)) = part {
            let meta_path = PathBuf::from(format!("{}.meta", path.to_string_lossy()));
            let meta = std::fs::read(&meta_path)
                .ok()
                .and_then(|bytes| serde_json::from_slice::<SavedMeta>(&bytes).ok())
                .filter(|m| m.size > 0);
            return Some(LocalSource::Partial { path, file_len, meta });
        }
    }
    // Completion handoff: if finalized out of `.staging/<id>/` into a plain library path, read there!
    if let Ok(Some(row)) = offline.db().get(id) {
        if row.state == crate::offline::db::RowState::Completed {
            if let Some(file_path) = row.file_path.filter(|p| !place::is_picked(p)) {
                let path = PathBuf::from(file_path);
                if let Ok(md) = std::fs::metadata(&path) {
                    if md.is_file() {
                        return Some(LocalSource::Complete { path, len: md.len() });
                    }
                }
            }
        }
    }
    None
}

/// Given `from` and a `SavedMeta` (total `size` + inclusive `remaining` ranges not on disk),
/// returns the exclusive end `disk_end` of the contiguous prefix starting at `from` that IS on disk.
/// Returns `from` if byte `from` itself is still in `remaining`.
fn contiguous_disk_end(from: u64, end: u64, size: u64, remaining: &[[u64; 2]]) -> u64 {
    let limit = end.min(size);
    if from >= limit {
        return from;
    }
    let mut disk_end = limit;
    for &[rem_start, rem_end] in remaining {
        if rem_end < from {
            continue;
        }
        if rem_start <= from {
            return from;
        }
        disk_end = disk_end.min(rem_start);
    }
    disk_end
}

fn mime_of(path: &str) -> &'static str {
    match paths::extension_of(path).as_deref() {
        Some("mkv") => "video/x-matroska",
        Some("webm") => "video/webm",
        Some("mp4" | "m4v") => "video/mp4",
        Some("mov") => "video/quicktime",
        Some("avi" | "divx") => "video/x-msvideo",
        Some("ts" | "m2ts") => "video/mp2t",
        Some("mpg" | "mpeg" | "vob") => "video/mpeg",
        _ => "video/mp4",
    }
}

struct Request {
    head_only: bool,
    path: String,
    range: Option<String>,
}

async fn read_request(sock: &mut TcpStream) -> std::io::Result<Option<Request>> {
    let mut buf = Vec::new();
    while !buf.windows(4).any(|w| w == b"\r\n\r\n") {
        if buf.len() > MAX_HEAD || sock.read_buf(&mut buf).await? == 0 {
            return Ok(None);
        }
    }
    let text = String::from_utf8_lossy(&buf);
    let mut lines = text.split("\r\n");
    let mut first = lines.next().unwrap_or_default().split(' ');
    let (method, path) = (first.next().unwrap_or_default(), first.next().unwrap_or_default());
    if method != "GET" && method != "HEAD" {
        return Ok(None);
    }
    let range = lines
        .filter_map(|l| l.split_once(':'))
        .find(|(k, _)| k.eq_ignore_ascii_case("range"))
        .map(|(_, v)| v.trim().to_string());
    Ok(Some(Request {
        head_only: method == "HEAD",
        path: path.to_string(),
        range,
    }))
}

fn parse_staging_path(path: &str) -> Option<(&str, &str)> {
    let clean_path = path.split('?').next().unwrap_or(path);
    let rest = clean_path.strip_prefix("/staging/")?;
    let (id, file) = rest.split_once('/')?;
    if id.is_empty() || id.contains("..") || file.is_empty() || file.contains('/') {
        return None;
    }
    Some((id, file))
}

/// Parses `Range: bytes=...` against known total `len`.
/// Returns `Ok(None)` when no/unrecognized range; `Err(())` for 416.
fn parse_range(range: &str, len: u64) -> Result<Option<(u64, u64)>, ()> {
    let Some((from, to)) = range.strip_prefix("bytes=").and_then(|r| r.split_once('-')) else {
        return Ok(None);
    };
    let (from, to) = (from.trim(), to.trim());
    let range = match (from.parse::<u64>(), to.parse::<u64>()) {
        (Ok(a), Ok(b)) if a <= b => (a, b.saturating_add(1).min(len)),
        (Ok(a), Err(_)) if to.is_empty() => (a, len),
        (Err(_), Ok(last)) if from.is_empty() => (len.saturating_sub(last), len),
        _ => return Ok(None),
    };
    if range.0 < range.1 {
        Ok(Some(range))
    } else {
        Err(())
    }
}

async fn refuse(out: &mut WriteHalf<'_>, status: &str, more: &str) -> std::io::Result<()> {
    out.write_all(format!("HTTP/1.1 {status}\r\n{more}Content-Length: 0\r\nConnection: close\r\n\r\n").as_bytes())
        .await?;
    out.shutdown().await
}

async fn closed(input: &mut ReadHalf<'_>) {
    let mut rest = [0u8; 256];
    while matches!(input.read(&mut rest).await, Ok(n) if n > 0) {}
}

fn same_server(a: &Url, b: &Url) -> bool {
    a.scheme() == b.scheme() && a.host_str() == b.host_str() && a.port_or_known_default() == b.port_or_known_default()
}

fn build_headers(headers: &HashMap<String, String>) -> HeaderMap {
    let mut map = HeaderMap::new();
    for (k, v) in headers {
        if let (Ok(name), Ok(val)) = (HeaderName::from_bytes(k.trim().as_bytes()), HeaderValue::from_str(v.trim())) {
            map.append(name, val);
        }
    }
    map
}

impl StagingServer {
    async fn answer(self: Arc<Self>, mut sock: TcpStream) -> std::io::Result<()> {
        sock.set_nodelay(true)?;
        let Ok(request) = tokio::time::timeout(Duration::from_secs(10), read_request(&mut sock)).await else {
            return Ok(());
        };
        let request = request?;
        let (mut input, mut out) = sock.split();
        let Some(request) = request else {
            return refuse(&mut out, "400 Bad Request", "").await;
        };
        let Some((id, file)) = parse_staging_path(&request.path) else {
            return refuse(&mut out, "404 Not Found", "").await;
        };
        let mime = mime_of(file);
        let staging_dir = paths::staging_dir(&self.ctx.downloads_dir, id);
        let session = self.session(id);
        let local = inspect_local(&self.offline, &staging_dir, id);
        if session.is_none() && local.is_none() {
            return refuse(&mut out, "404 Not Found", "").await;
        }
        self.serve(id, mime, &staging_dir, session, local, &request, &mut input, &mut out)
            .await
    }

    #[allow(clippy::too_many_arguments)]
    async fn serve(
        &self,
        id: &str,
        mime: &'static str,
        staging_dir: &Path,
        session: Option<Arc<Session>>,
        local: Option<LocalSource>,
        request: &Request,
        input: &mut ReadHalf<'_>,
        out: &mut WriteHalf<'_>,
    ) -> std::io::Result<()> {
        // 1. Complete file on disk (either finished in staging or moved to plain library path).
        if let Some(LocalSource::Complete { path, len }) = local {
            return self.serve_file(&path, len, len, mime, request, input, out).await;
        }

        // 2. Partial file with `.part.meta` range map: serve covered prefix directly from disk!
        if let Some(LocalSource::Partial { path, file_len, meta: Some(meta) }) = &local {
            let range = match parse_range(request.range.as_deref().unwrap_or_default(), meta.size) {
                Ok(r) => r,
                Err(()) => {
                    return refuse(out, "416 Range Not Satisfiable", &format!("Content-Range: bytes */{}\r\n", meta.size)).await;
                }
            };
            let (from, end) = range.unwrap_or((0, meta.size));
            let disk_end = contiguous_disk_end(from, end, meta.size, &meta.remaining).min(*file_len);
            if disk_end > from {
                if request.head_only {
                    let head = format!(
                        "HTTP/1.1 {}\r\nContent-Type: {mime}\r\nContent-Length: {}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n{}",
                        if range.is_some() { "206 Partial Content" } else { "200 OK" },
                        end - from,
                        if range.is_some() { format!("Content-Range: bytes {from}-{}/{}\r\n", end - 1, meta.size) } else { String::new() }
                    );
                    return out.write_all(format!("{head}\r\n").as_bytes()).await;
                }
                return self.serve_file(path, disk_end, meta.size, mime, &Request { head_only: false, path: request.path.clone(), range: Some(format!("bytes={from}-{}", disk_end - 1)) }, input, out).await;
            }
        }

        // 3. Partial file without `.part.meta` (single-stream non-ranged): if offline and requested start
        // is within `file_len`, serve `[from, file_len)` from disk; otherwise fall through to remote if online.
        if let Some(LocalSource::Partial { path, file_len, meta: None }) = &local {
            if !self.ctx.is_online() {
                let known_total = session
                    .as_ref()
                    .and_then(|s| s.stream.lock().unwrap_or_else(|e| e.into_inner()).size_bytes)
                    .filter(|s| *s > 0)
                    .map(|s| s as u64)
                    .unwrap_or(*file_len)
                    .max(*file_len);
                let range = match parse_range(request.range.as_deref().unwrap_or_default(), known_total) {
                    Ok(r) => r,
                    Err(()) => {
                        return refuse(out, "416 Range Not Satisfiable", &format!("Content-Range: bytes */{known_total}\r\n")).await;
                    }
                };
                let (from, end) = range.unwrap_or((0, *file_len));
                let disk_end = end.min(*file_len);
                if disk_end > from {
                    return self.serve_file(path, disk_end, known_total, mime, &Request { head_only: request.head_only, path: request.path.clone(), range: Some(format!("bytes={from}-{}", disk_end - 1)) }, input, out).await;
                }
                return refuse(out, "503 Service Unavailable", "").await;
            }
        }

        // 4. Range is not yet on disk (or file moved to SAF while online): proxy from remote URL (with refresh).
        let Some(session) = session else {
            return refuse(out, "503 Service Unavailable", "").await;
        };
        if !self.ctx.is_online() {
            // Re-check local in case `finalize` just finished during our inspection.
            if let Some(LocalSource::Complete { path, len }) = inspect_local(&self.offline, staging_dir, id) {
                return self.serve_file(&path, len, len, mime, request, input, out).await;
            }
            return refuse(out, "503 Service Unavailable", "").await;
        }
        self.proxy_remote(&session, mime, request, input, out).await
    }

    async fn serve_file(
        &self,
        path: &Path,
        available_end: u64,
        total_len: u64,
        mime: &'static str,
        request: &Request,
        input: &mut ReadHalf<'_>,
        out: &mut WriteHalf<'_>,
    ) -> std::io::Result<()> {
        let range = match parse_range(request.range.as_deref().unwrap_or_default(), total_len) {
            Ok(r) => r,
            Err(()) => {
                return refuse(out, "416 Range Not Satisfiable", &format!("Content-Range: bytes */{total_len}\r\n")).await;
            }
        };
        let (from, end) = match range {
            Some((f, e)) => (f, e.min(available_end)),
            None => (0, available_end),
        };
        if from >= end {
            return refuse(out, "416 Range Not Satisfiable", &format!("Content-Range: bytes */{total_len}\r\n")).await;
        }
        let is_partial = range.is_some() || end < total_len;
        let mut head = format!(
            "HTTP/1.1 {}\r\nContent-Type: {mime}\r\nContent-Length: {}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n",
            if is_partial { "206 Partial Content" } else { "200 OK" },
            end - from,
        );
        if is_partial {
            head.push_str(&format!("Content-Range: bytes {from}-{}/{total_len}\r\n", end - 1));
        }
        head.push_str("\r\n");
        out.write_all(head.as_bytes()).await?;
        if request.head_only {
            return out.shutdown().await;
        }
        let mut file = tokio::fs::File::open(path).await?;
        file.seek(SeekFrom::Start(from)).await?;
        let mut left = end - from;
        let mut buf = vec![0u8; BUFFER];
        while left > 0 {
            let part = left.min(BUFFER as u64) as usize;
            let n = tokio::select! {
                _ = closed(input) => return Ok(()),
                r = file.read(&mut buf[..part]) => r?,
            };
            if n == 0 {
                break;
            }
            out.write_all(&buf[..n]).await?;
            left -= n as u64;
        }
        out.shutdown().await
    }

    async fn fetch_remote(&self, stream: &StreamItem, head_only: bool, range: Option<&str>) -> Result<reqwest::Response, reqwest::StatusCode> {
        let Some(raw_url) = stored::link_of(stream) else {
            return Err(reqwest::StatusCode::BAD_GATEWAY);
        };
        let Ok(mut url) = Url::parse(&raw_url) else {
            return Err(reqwest::StatusCode::BAD_GATEWAY);
        };
        let home = url.clone();
        let mut headers = build_headers(&stream.headers);
        let client = self.plain.as_ref().unwrap_or(&self.ctx.http);
        for _ in 0..=MAX_REDIRECTS {
            let mut req = if head_only { client.head(url.clone()) } else { client.get(url.clone()) }
                .timeout(REMOTE_TIMEOUT);
            if same_server(&url, &home) {
                req = req.headers(headers.clone());
            }
            if let Some(r) = range {
                req = req.header(header::RANGE, r);
            }
            let resp = req.send().await.map_err(|_| reqwest::StatusCode::BAD_GATEWAY)?;
            let status = resp.status();
            if status.is_redirection() {
                let Some(next) = resp
                    .headers()
                    .get(header::LOCATION)
                    .and_then(|v| v.to_str().ok())
                    .and_then(|l| url.join(l.trim()).ok())
                else {
                    return Err(reqwest::StatusCode::BAD_GATEWAY);
                };
                if is_local(&next) && !is_local(&home) {
                    return Err(reqwest::StatusCode::BAD_GATEWAY);
                }
                if !same_server(&url, &next) {
                    headers.clear();
                }
                url = next;
                continue;
            }
            return Ok(resp);
        }
        Err(reqwest::StatusCode::BAD_GATEWAY)
    }

    async fn refresh_session(&self, session: &Session, failed_stream: &StreamItem) -> Option<StreamItem> {
        let mut guard = session.refreshed_at.lock().await;
        let current = session.stream.lock().unwrap_or_else(|e| e.into_inner()).clone();
        if stored::link_of(&current) != stored::link_of(failed_stream) {
            return Some(current);
        }
        if guard.is_some_and(|t| t.elapsed() < REFRESH_COOLDOWN) {
            return None;
        }
        *guard = Some(Instant::now());
        if let Ok(Ok(fresh)) = tokio::time::timeout(Duration::from_secs(10), self.refetch.refetch(failed_stream)).await {
            if matches!(fresh.source, StreamSource::Url { .. }) {
                *session.stream.lock().unwrap_or_else(|e| e.into_inner()) = fresh.clone();
                return Some(fresh);
            }
        }
        None
    }

    async fn proxy_remote(
        &self,
        session: &Arc<Session>,
        mime: &'static str,
        request: &Request,
        input: &mut ReadHalf<'_>,
        out: &mut WriteHalf<'_>,
    ) -> std::io::Result<()> {
        let mut stream = session.stream.lock().unwrap_or_else(|e| e.into_inner()).clone();
        let mut resp = match self.fetch_remote(&stream, request.head_only, request.range.as_deref()).await {
            Ok(r) => r,
            Err(_) => return refuse(out, "502 Bad Gateway", "").await,
        };
        if matches!(resp.status().as_u16(), 401 | 403 | 404 | 410) {
            if let Some(fresh) = self.refresh_session(session, &stream).await {
                stream = fresh;
                resp = match self.fetch_remote(&stream, request.head_only, request.range.as_deref()).await {
                    Ok(r) => r,
                    Err(_) => return refuse(out, "502 Bad Gateway", "").await,
                };
            }
        }
        let status = resp.status();
        if !status.is_success() {
            let line = format!("{} {}", status.as_u16(), status.canonical_reason().unwrap_or("Error"));
            return refuse(out, &line, "").await;
        }
        let content_type = resp
            .headers()
            .get(header::CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .filter(|ct| !ct.trim().is_empty())
            .unwrap_or(mime);
        let mut head = format!(
            "HTTP/1.1 {} {}\r\nContent-Type: {content_type}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n",
            status.as_u16(),
            status.canonical_reason().unwrap_or("OK"),
        );
        if let Some(len) = resp.headers().get(header::CONTENT_LENGTH).and_then(|v| v.to_str().ok()) {
            head.push_str(&format!("Content-Length: {len}\r\n"));
        }
        if let Some(cr) = resp.headers().get(header::CONTENT_RANGE).and_then(|v| v.to_str().ok()) {
            head.push_str(&format!("Content-Range: {cr}\r\n"));
        }
        head.push_str("\r\n");
        out.write_all(head.as_bytes()).await?;
        if request.head_only {
            return out.shutdown().await;
        }
        loop {
            let chunk = tokio::select! {
                _ = closed(input) => return Ok(()),
                c = resp.chunk() => c,
            };
            match chunk {
                Ok(Some(bytes)) => out.write_all(&bytes).await?,
                Ok(None) => break,
                Err(_) => return Ok(()),
            }
        }
        out.shutdown().await
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn contiguous_disk_prefix_respects_remaining_ranges() {
        // Total 1000; [0..200) and [400..700) on disk; remaining: [200..399], [700..999].
        let rem = vec![[200, 399], [700, 999]];
        assert_eq!(contiguous_disk_end(0, 500, 1000, &rem), 200);
        assert_eq!(contiguous_disk_end(50, 200, 1000, &rem), 200);
        assert_eq!(contiguous_disk_end(200, 500, 1000, &rem), 200);
        assert_eq!(contiguous_disk_end(300, 500, 1000, &rem), 300);
        assert_eq!(contiguous_disk_end(400, 1000, 1000, &rem), 700);
        assert_eq!(contiguous_disk_end(700, 1000, 1000, &rem), 700);
    }

    #[test]
    fn staging_path_rejects_traversal() {
        assert_eq!(parse_staging_path("/staging/abc123/video.mkv"), Some(("abc123", "video.mkv")));
        assert_eq!(parse_staging_path("/staging/abc123/video.mp4?x=1"), Some(("abc123", "video.mp4")));
        assert_eq!(parse_staging_path("/staging/../video.mp4"), None);
        assert_eq!(parse_staging_path("/staging/abc/sub/video.mp4"), None);
        assert_eq!(parse_staging_path("/other/abc/video.mp4"), None);
    }
}
