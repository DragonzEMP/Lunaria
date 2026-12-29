use super::tools;
use reqwest::Client;
use serde::Serialize;
use serde_json::Value;
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

const STREAM_TTL: Duration = Duration::from_secs(6 * 3600);
const SEARCH_TTL: Duration = Duration::from_secs(180);
const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";
const INNERTUBE_SEARCH_URL: &str = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false";

static HTTP: OnceLock<Client> = OnceLock::new();
static SEARCH_CACHE: OnceLock<Mutex<HashMap<String, (Instant, Vec<OnlineTrackDto>)>>> = OnceLock::new();

fn search_cache() -> &'static Mutex<HashMap<String, (Instant, Vec<OnlineTrackDto>)>> {
    SEARCH_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn cache_key(query: &str, limit: usize) -> String {
    format!("{}|{}", query.trim().to_lowercase().split_whitespace().collect::<Vec<_>>().join(" "), limit)
}

fn client() -> &'static Client {
    HTTP.get_or_init(|| {
        Client::builder()
            .user_agent(USER_AGENT)
            .timeout(Duration::from_secs(20))
            .build()
            .expect("http client")
    })
}

#[derive(Debug, Clone, Serialize)]
pub struct OnlineTrackDto {
    pub video_id: String,
    pub title: String,
    pub channel: String,
    pub duration_ms: u64,
    pub thumbnail_url: String,
}

#[derive(Clone)]
pub struct YoutubeEngine {
    ytdlp: PathBuf,
    stream_cache: Arc<Mutex<HashMap<String, (String, Instant)>>>,
}

impl YoutubeEngine {
    pub fn new(ytdlp: PathBuf) -> Self {
        Self {
            ytdlp,
            stream_cache: Arc::new(Mutex::new(HashMap::new())),
        }
    }

    pub fn search_ytdlp(&self, query: &str, limit: usize) -> Result<Vec<OnlineTrackDto>, String> {
        let trimmed = query.trim();
        if trimmed.is_empty() {
            return Ok(vec![]);
        }
        let lim = limit.clamp(1, 25);
        let search_url = format!("ytsearch{lim}:{}", trimmed);

        let output = tools::hidden_command(&self.ytdlp)
            .args([
                search_url.as_str(),
                "--flat-playlist",
                "--dump-single-json",
                "--no-warnings",
                "--quiet",
            ])
            .output()
            .map_err(|e| format!("Failed to run yt-dlp: {e}"))?;

        if !output.status.success() {
            let stderr = String::from_utf8_lossy(&output.stderr);
            return Err(format!("yt-dlp search failed: {}", stderr.trim()));
        }

        let stdout = String::from_utf8_lossy(&output.stdout);
        let mut tracks = Vec::new();

        if let Ok(val) = serde_json::from_str::<Value>(stdout.trim()) {
            if let Some(entries) = val.get("entries").and_then(|e| e.as_array()) {
                for entry in entries {
                    if let Some(t) = parse_entry(entry) {
                        tracks.push(t);
                    }
                }
            } else if let Some(t) = parse_entry(&val) {
                tracks.push(t);
            }
        } else {
            for line in stdout.lines() {
                if line.trim().is_empty() {
                    continue;
                }
                if let Ok(entry) = serde_json::from_str::<Value>(line) {
                    if let Some(t) = parse_entry(&entry) {
                        tracks.push(t);
                    }
                }
            }
        }

        Ok(tracks)
    }

    pub fn resolve_stream_url(&self, video_id: &str) -> Result<String, String> {
        let id = video_id.trim();
        if id.is_empty() {
            return Err("Missing video id".into());
        }

        if let Ok(mut cache) = self.stream_cache.lock() {
            if let Some((url, at)) = cache.get(id) {
                if at.elapsed() < STREAM_TTL {
                    return Ok(url.clone());
                }
            }
        }

        let watch = format!("https://www.youtube.com/watch?v={id}");
        let output = tools::hidden_command(&self.ytdlp)
            .args(["-f", "bestaudio/best", "-g", "--no-warnings", watch.as_str()])
            .output()
            .map_err(|e| format!("Failed to run yt-dlp: {e}"))?;

        if !output.status.success() {
            let stderr = String::from_utf8_lossy(&output.stderr);
            return Err(format!("Stream resolve failed: {}", stderr.trim()));
        }

        let url = String::from_utf8_lossy(&output.stdout).lines().next().unwrap_or("").trim().to_string();
        if url.is_empty() || !url.starts_with("http") {
            return Err("yt-dlp returned empty stream URL".into());
        }

        if let Ok(mut cache) = self.stream_cache.lock() {
            cache.insert(id.to_string(), (url.clone(), Instant::now()));
        }

        Ok(url)
    }
}

pub async fn innertube_search(query: &str, limit: usize) -> Result<Vec<OnlineTrackDto>, String> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Ok(vec![]);
    }
    let lim = limit.clamp(1, 25);
    let key = cache_key(trimmed, lim);
    if let Ok(cache) = search_cache().lock() {
        if let Some((at, tracks)) = cache.get(&key) {
            if at.elapsed() < SEARCH_TTL {
                return Ok(tracks.clone());
            }
        }
    }

    let search_query = if trimmed.to_lowercase().contains("audio") {
        trimmed.to_string()
    } else {
        format!("{trimmed} audio")
    };

    let payload = serde_json::json!({
        "context": {
            "client": {
                "clientName": "WEB",
                "clientVersion": "2.20240501.00.00",
                "hl": "en",
                "gl": "US"
            }
        },
        "query": search_query
    });

    let body: Value = client()
        .post(INNERTUBE_SEARCH_URL)
        .header("Content-Type", "application/json")
        .json(&payload)
        .send()
        .await
        .map_err(|e| format!("InnerTube request failed: {e}"))?
        .error_for_status()
        .map_err(|e| format!("InnerTube HTTP error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("InnerTube parse failed: {e}"))?;

    let mut renderers = Vec::new();
    collect_video_renderers(&body, &mut renderers, lim.max(20));

    let mut indexed = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for vr in renderers {
        let verified = is_verified_channel(&vr);
        if let Some(t) = parse_video_renderer(&vr) {
            if seen.insert(t.video_id.clone()) {
                let tier = official_search_tier(&t.title, &t.channel, verified);
                let order = indexed.len();
                indexed.push((tier, order, t));
            }
        }
        if indexed.len() >= lim.max(20) {
            break;
        }
    }

    indexed.sort_by(|a, b| a.0.cmp(&b.0).then(a.1.cmp(&b.1)));
    let tracks: Vec<OnlineTrackDto> = indexed.into_iter().map(|(_, _, t)| t).take(lim).collect();

    if tracks.is_empty() {
        return Err("InnerTube returned no videos".into());
    }

    if let Ok(mut cache) = search_cache().lock() {
        if cache.len() > 64 {
            cache.clear();
        }
        cache.insert(key, (Instant::now(), tracks.clone()));
    }
    Ok(tracks)
}

/// Tier 1 = official audio / Topic; 2 = verified or official video; 3 = everything else.
fn official_search_tier(title: &str, channel: &str, verified_channel: bool) -> u8 {
    let t = title.to_lowercase();
    let c_lower = channel.trim().to_lowercase();

    if c_lower.ends_with(" - topic") {
        return 1;
    }
    if contains_official_audio(&t) {
        return 1;
    }
    if verified_channel || contains_official_video(&t) {
        return 2;
    }
    3
}

fn contains_official_audio(t: &str) -> bool {
    t.contains("(official audio)")
        || t.contains("[official audio]")
        || t.contains("official audio")
}

fn contains_official_video(t: &str) -> bool {
    t.contains("(official video)")
        || t.contains("[official video]")
        || t.contains("official music video")
        || t.contains("(official lyric video)")
        || t.contains("[official lyric video]")
}

fn is_verified_channel(vr: &Value) -> bool {
    let check_badges = |badges: &Value| -> bool {
        let Some(arr) = badges.as_array() else {
            return false;
        };
        for b in arr {
            let Some(renderer) = b.get("metadataBadgeRenderer") else {
                continue;
            };
            if let Some(style) = renderer.get("style").and_then(|v| v.as_str()) {
                let s = style.to_uppercase();
                if s.contains("VERIFIED") || s.contains("OFFICIAL") {
                    return true;
                }
            }
            if let Some(icon_type) = renderer
                .get("icon")
                .and_then(|i| i.get("iconType"))
                .and_then(|v| v.as_str())
            {
                let s = icon_type.to_uppercase();
                if s.contains("VERIFIED") || s.contains("OFFICIAL") {
                    return true;
                }
            }
        }
        false
    };
    vr.get("ownerBadges")
        .is_some_and(check_badges)
        || vr.get("badges").is_some_and(check_badges)
}

fn collect_video_renderers(value: &Value, out: &mut Vec<Value>, limit: usize) {
    if out.len() >= limit {
        return;
    }
    match value {
        Value::Object(map) => {
            if let Some(vr) = map.get("videoRenderer") {
                out.push(vr.clone());
                if out.len() >= limit {
                    return;
                }
            }
            for child in map.values() {
                collect_video_renderers(child, out, limit);
                if out.len() >= limit {
                    return;
                }
            }
        }
        Value::Array(arr) => {
            for child in arr {
                collect_video_renderers(child, out, limit);
                if out.len() >= limit {
                    return;
                }
            }
        }
        _ => {}
    }
}

fn runs_text(obj: &Value, key: &str) -> Option<String> {
    let node = obj.get(key)?;
    if let Some(simple) = node.get("simpleText").and_then(|v| v.as_str()) {
        let t = simple.trim();
        if !t.is_empty() {
            return Some(t.to_string());
        }
    }
    let runs = node.get("runs")?.as_array()?;
    let mut out = String::new();
    for run in runs {
        if let Some(t) = run.get("text").and_then(|v| v.as_str()) {
            out.push_str(t);
        }
    }
    let t = out.trim();
    if t.is_empty() { None } else { Some(t.to_string()) }
}

fn parse_clock_ms(text: &str) -> u64 {
    let parts: Vec<u64> = text
        .split(':')
        .filter_map(|p| p.trim().parse::<u64>().ok())
        .collect();
    let secs = match parts.as_slice() {
        [h, m, s] => h * 3600 + m * 60 + s,
        [m, s] => m * 60 + s,
        [s] => *s,
        _ => 0,
    };
    secs * 1000
}

fn decode_html(s: &str) -> String {
    s.replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}

fn parse_video_renderer(vr: &Value) -> Option<OnlineTrackDto> {
    let video_id = vr.get("videoId")?.as_str()?.trim().to_string();
    if video_id.len() < 6 {
        return None;
    }
    let title = runs_text(vr, "title")
        .or_else(|| {
            vr.get("accessibility")
                .and_then(|a| a.get("accessibilityData"))
                .and_then(|d| d.get("label"))
                .and_then(|v| v.as_str())
                .map(|s| s.to_string())
        })?;
    let channel = runs_text(vr, "ownerText")
        .or_else(|| runs_text(vr, "shortBylineText"))
        .or_else(|| runs_text(vr, "longBylineText"))
        .unwrap_or_else(|| "YouTube".into());
    let duration_ms = runs_text(vr, "lengthText")
        .map(|t| parse_clock_ms(&t))
        .unwrap_or(0);

    Some(OnlineTrackDto {
        video_id: video_id.clone(),
        title: decode_html(&title),
        channel: decode_html(&channel),
        duration_ms,
        thumbnail_url: format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"),
    })
}

fn parse_entry(entry: &Value) -> Option<OnlineTrackDto> {
    let video_id = entry
        .get("id")
        .or_else(|| entry.get("url").and_then(|u| u.as_str()).map(|_| entry.get("id")).flatten())
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty() && s.len() >= 6)?;

    let title = entry
        .get("title")
        .and_then(|v| v.as_str())
        .unwrap_or("Unknown Title")
        .trim()
        .to_string();

    let channel = entry
        .get("channel")
        .or_else(|| entry.get("uploader"))
        .and_then(|v| v.as_str())
        .unwrap_or("YouTube")
        .trim()
        .to_string();

    let duration_ms = entry
        .get("duration")
        .and_then(|v| v.as_f64().or_else(|| v.as_u64().map(|u| u as f64)))
        .map(|s| (s * 1000.0) as u64)
        .unwrap_or(0);

    Some(OnlineTrackDto {
        video_id: video_id.clone(),
        title,
        channel,
        duration_ms,
        thumbnail_url: format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"),
    })
}

pub async fn fetch_search_suggestions(query: &str) -> Result<Vec<String>, String> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Ok(vec![]);
    }

    let url = format!(
        "https://suggestqueries.google.com/complete/search?client=youtube&ds=yt&alt=json&q={}",
        urlencoding::encode(trimmed)
    );

    let text = client()
        .get(url)
        .send()
        .await
        .map_err(|e| e.to_string())?
        .text()
        .await
        .map_err(|e| e.to_string())?;

    let json_payload = if text.trim().starts_with('[') {
        text
    } else {
        let start = text.find('[').ok_or("Invalid suggest payload")?;
        let end = text.rfind(']').ok_or("Invalid suggest payload")?;
        text[start..=end].to_string()
    };

    let root: Value = serde_json::from_str(&json_payload).map_err(|e| e.to_string())?;
    let suggestions = root
        .get(1)
        .and_then(|v| v.as_array())
        .ok_or("Missing suggestions array")?;

    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for entry in suggestions {
        let text = if entry.is_string() {
            entry.as_str().map(|s| s.to_string())
        } else if let Some(arr) = entry.as_array() {
            arr.first().and_then(|v| v.as_str()).map(|s| s.to_string())
        } else {
            None
        };
        if let Some(s) = text {
            let key = s.to_lowercase();
            if seen.insert(key) {
                out.push(s);
            }
        }
        if out.len() >= 10 {
            break;
        }
    }
    Ok(out)
}

pub fn ensure_engine(ytdlp: &Option<PathBuf>) -> Result<YoutubeEngine, String> {
    let path = ytdlp
        .clone()
        .or_else(|| tools::resolve_binary(tools::ytdlp_name()))
        .ok_or_else(|| {
            format!(
                "yt-dlp not found. Place {} in PATH or src-tauri/resources/bin/",
                tools::ytdlp_name()
            )
        })?;
    Ok(YoutubeEngine::new(path))
}