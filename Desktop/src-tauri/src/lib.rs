mod online;
mod sync;

use lofty::file::AudioFile;
use online::{
    check_tools, default_music_lunaria_dir, download::download_track_mp3,
    ensure_engine, fetch_search_suggestions, innertube_search, start_proxy_server,
    OnlineToolsStatus, OnlineTrackDto,
};
use lofty::prelude::TaggedFileExt;
use lofty::probe::Probe;
use lofty::tag::Accessor;
use rand::RngExt;
use serde::Serialize;
use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};
use std::net::UdpSocket;
use std::path::Path;
use std::sync::Mutex;
use sync::{
    apply_remote_snapshot_from_frontend, start_sync_server, stop_sync_server, RemotePlaybackSnapshot,
    SyncServerState, DEFAULT_SYNC_PORT,
};
use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Emitter, Manager,
};
use tauri_plugin_dialog::DialogExt;
use walkdir::WalkDir;

const MUSIC_EXTENSIONS: &[&str] = &["mp3", "flac", "m4a", "wav", "ogg", "opus"];

#[derive(Serialize, Clone)]
pub struct ScannedTrackDto {
    pub id: String,
    pub path: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: u64,
}

#[derive(Serialize)]
pub struct SyncInfoDto {
    pub local_ip: Option<String>,
    pub pairing_pin: String,
    pub port: u16,
    pub endpoint: String,
    pub qr_payload: String,
    pub server_running: bool,
    pub device_id: String,
    pub last_synced_at: Option<String>,
    pub paired_device_name: Option<String>,
}

struct AppState {
    ytdlp_path: Mutex<Option<std::path::PathBuf>>,
    ffmpeg_path: Mutex<Option<std::path::PathBuf>>,
    stream_port: Mutex<u16>,
}

fn generate_pin() -> String {
    format!("{:04}", rand::rng().random_range(0..10000))
}

fn detect_local_ip() -> Option<String> {
    let socket = UdpSocket::bind("0.0.0.0:0").ok()?;
    socket.connect("8.8.8.8:80").ok()?;
    Some(socket.local_addr().ok()?.ip().to_string())
}

fn load_or_create_device_id(app: &AppHandle) -> String {
    let dir = app.path().app_data_dir().ok();
    if let Some(dir) = dir {
        let _ = std::fs::create_dir_all(&dir);
        let file = dir.join("lunaria-device-id.txt");
        if let Ok(id) = std::fs::read_to_string(&file) {
            let t = id.trim();
            if !t.is_empty() {
                return t.to_string();
            }
        }
        let id = uuid::Uuid::new_v4().to_string();
        let _ = std::fs::write(&file, &id);
        return id;
    }
    uuid::Uuid::new_v4().to_string()
}

fn build_sync_info(sync: &SyncServerState) -> SyncInfoDto {
    let ip = detect_local_ip();
    let port = sync.port.lock().map(|p| *p).unwrap_or(DEFAULT_SYNC_PORT);
    let pin = sync
        .pin
        .lock()
        .map(|g| g.clone())
        .unwrap_or_else(|_| "0000".into());
    let host = ip.clone().unwrap_or_else(|| "127.0.0.1".into());
    let endpoint = format!("http://{host}:{port}");
    let qr_payload = serde_json::json!({
        "app": "lunaria",
        "host": host,
        "port": port,
        "pin": pin,
        "deviceId": sync.device_id,
    })
    .to_string();
    let server_running = sync
        .server_running
        .lock()
        .map(|r| *r)
        .unwrap_or(false);
    let last_synced_at = sync.last_synced_at.lock().ok().and_then(|g| g.clone());
    let paired_device_name = sync.tokens.lock().ok().and_then(|tokens| {
        tokens
            .values()
            .last()
            .map(|d| d.device_name.clone())
    });

    SyncInfoDto {
        local_ip: ip,
        pairing_pin: pin,
        port,
        endpoint,
        qr_payload,
        server_running,
        device_id: sync.device_id.clone(),
        last_synced_at,
        paired_device_name,
    }
}

fn read_tags(path: &Path) -> (String, String, String, u64) {
    let file_name = path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Unknown Track")
        .to_string();

    let default = (file_name.clone(), "Unknown Artist".into(), "Unknown Album".into(), 0u64);

    let Ok(tagged) = Probe::open(path).and_then(|p| p.read()) else {
        return default;
    };

    let props = tagged.properties();
    let duration_ms = props.duration().as_millis() as u64;

    let tag = tagged
        .primary_tag()
        .or_else(|| tagged.tags().first());
    let Some(tag) = tag else {
        return (file_name, "Unknown Artist".into(), "Unknown Album".into(), duration_ms);
    };

    let title = tag
        .title()
        .map(|t| t.to_string())
        .filter(|t| !t.is_empty())
        .unwrap_or(file_name);
    let artist = tag
        .artist()
        .map(|a| a.to_string())
        .filter(|a| !a.is_empty())
        .unwrap_or_else(|| "Unknown Artist".into());
    let album = tag
        .album()
        .map(|a| a.to_string())
        .filter(|a| !a.is_empty())
        .unwrap_or_else(|| "Unknown Album".into());

    (title, artist, album, duration_ms)
}

#[tauri::command]
fn pick_music_folder(app: AppHandle) -> Result<Option<String>, String> {
    let folder = app
        .dialog()
        .file()
        .set_title("Select music folder")
        .blocking_pick_folder();

    Ok(folder.map(|p| p.to_string()))
}

#[tauri::command]
fn scan_music_directory(path: String) -> Result<Vec<ScannedTrackDto>, String> {
    let root = Path::new(&path);
    if !root.is_dir() {
        return Err("Path is not a directory".into());
    }

    let mut tracks = Vec::new();

    for entry in WalkDir::new(root).follow_links(false).into_iter().filter_map(|e| e.ok()) {
        let entry_path = entry.path();
        if !entry_path.is_file() {
            continue;
        }
        let ext = entry_path
            .extension()
            .and_then(|e| e.to_str())
            .map(|e| e.to_ascii_lowercase())
            .unwrap_or_default();
        if !MUSIC_EXTENSIONS.contains(&ext.as_str()) {
            continue;
        }

        let path_str = entry_path.to_string_lossy().to_string();
        let mut hasher = DefaultHasher::new();
        path_str.hash(&mut hasher);
        let id = format!("local-{:016x}", hasher.finish());
        let (title, artist, album, duration_ms) = read_tags(entry_path);

        tracks.push(ScannedTrackDto {
            id,
            path: path_str,
            title,
            artist,
            album,
            duration_ms,
        });
    }

    tracks.sort_by(|a, b| a.title.to_lowercase().cmp(&b.title.to_lowercase()));
    Ok(tracks)
}

#[tauri::command]
fn get_sync_info(sync: tauri::State<SyncServerState>) -> SyncInfoDto {
    build_sync_info(&sync)
}

#[tauri::command]
fn publish_sync_document(
    document_json: String,
    sync: tauri::State<SyncServerState>,
) -> Result<(), String> {
    let value: serde_json::Value =
        serde_json::from_str(&document_json).map_err(|e| format!("Invalid sync JSON: {e}"))?;
    if let Ok(mut guard) = sync.document.lock() {
        *guard = value;
    }
    Ok(())
}

#[tauri::command]
async fn start_sync_server_cmd(
    sync: tauri::State<'_, SyncServerState>,
) -> Result<u16, String> {
    let running = sync
        .server_running
        .lock()
        .map(|r| *r)
        .unwrap_or(false);
    if running {
        return sync.port.lock().map(|p| *p).map_err(|_| "lock".into());
    }
    let app = sync.app.clone();
    let state = sync.inner().clone();
    start_sync_server(app, state, DEFAULT_SYNC_PORT).await
}

#[tauri::command]
fn stop_sync_server_cmd(sync: tauri::State<SyncServerState>) {
    stop_sync_server(&sync);
}

#[tauri::command]
fn sync_now_desktop(sync: tauri::State<SyncServerState>, app: AppHandle) -> Result<(), String> {
    let _ = app.emit("sync-publish-requested", ());
    let now = chrono::Utc::now().to_rfc3339();
    if let Ok(mut ls) = sync.last_synced_at.lock() {
        *ls = Some(now);
    }
    Ok(())
}

fn refresh_tool_paths(state: &AppState) -> (Option<std::path::PathBuf>, Option<std::path::PathBuf>) {
    let ytdlp = online::tools::resolve_binary(online::tools::ytdlp_name());
    let ffmpeg = online::tools::resolve_binary(online::tools::ffmpeg_name());
    if let Ok(mut g) = state.ytdlp_path.lock() {
        *g = ytdlp.clone();
    }
    if let Ok(mut g) = state.ffmpeg_path.lock() {
        *g = ffmpeg.clone();
    }
    (ytdlp, ffmpeg)
}

#[tauri::command]
fn check_online_tools(state: tauri::State<AppState>) -> OnlineToolsStatus {
    let (ytdlp, ffmpeg) = refresh_tool_paths(&state);
    check_tools(ytdlp.as_ref(), ffmpeg.as_ref())
}

#[tauri::command]
fn get_default_download_dir() -> String {
    default_music_lunaria_dir().to_string_lossy().to_string()
}

#[tauri::command]
fn get_stream_proxy_port(state: tauri::State<AppState>) -> u16 {
    state.stream_port.lock().map(|p| *p).unwrap_or(4785)
}

#[tauri::command]
async fn youtube_search(
    query: String,
    limit: usize,
    state: tauri::State<'_, AppState>,
) -> Result<Vec<OnlineTrackDto>, String> {
    let lim = limit.clamp(1, 25);
    match innertube_search(&query, lim).await {
        Ok(tracks) if !tracks.is_empty() => return Ok(tracks),
        Ok(_) => {}
        Err(_) => {}
    }
    let (ytdlp, _) = refresh_tool_paths(&state);
    let engine = ensure_engine(&ytdlp)?;
    let q = query.clone();
    tauri::async_runtime::spawn_blocking(move || engine.search_ytdlp(&q, lim))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn youtube_suggest(query: String) -> Result<Vec<String>, String> {
    fetch_search_suggestions(&query).await
}

#[tauri::command]
async fn download_track_mp3_cmd(
    app: AppHandle,
    video_id: String,
    title: String,
    artist: String,
    album: String,
    thumbnail_url: String,
    output_dir: Option<String>,
    state: tauri::State<'_, AppState>,
) -> Result<String, String> {
    let (ytdlp, ffmpeg) = refresh_tool_paths(&state);
    let ytdlp = ytdlp.ok_or_else(|| {
        format!(
            "yt-dlp missing — place {} in src-tauri/resources/bin/",
            online::tools::ytdlp_name()
        )
    })?;
    let ffmpeg = ffmpeg.ok_or_else(|| "ffmpeg missing — install or bundle in resources/bin".to_string())?;
    let engine = ensure_engine(&Some(ytdlp.clone()))?;
    let dir = output_dir.unwrap_or_else(|| default_music_lunaria_dir().to_string_lossy().to_string());
    download_track_mp3(
        app,
        &engine,
        &ytdlp,
        &ffmpeg,
        video_id,
        title,
        artist,
        album,
        thumbnail_url,
        dir,
    )
    .await
}

#[tauri::command]
async fn open_mini_player(app: AppHandle) -> Result<(), String> {
    use tauri::{WebviewUrl, WebviewWindowBuilder};
    if let Some(w) = app.get_webview_window("mini-player") {
        w.show().map_err(|e| e.to_string())?;
        w.set_focus().map_err(|e| e.to_string())?;
        return Ok(());
    }
    WebviewWindowBuilder::new(&app, "mini-player", WebviewUrl::App("mini.html".into()))
        .title("Lunaria Mini")
        .inner_size(360.0, 140.0)
        .resizable(false)
        .always_on_top(true)
        .decorations(true)
        .build()
        .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn push_remote_playback_snapshot(
    snapshot: RemotePlaybackSnapshot,
    sync: tauri::State<SyncServerState>,
) {
    apply_remote_snapshot_from_frontend(&sync.remote_snapshot, snapshot);
}

#[tauri::command]
fn rotate_pairing_pin(sync: tauri::State<SyncServerState>) -> String {
    let pin = generate_pin();
    if let Ok(mut guard) = sync.pin.lock() {
        *guard = pin.clone();
    }
    if let Ok(mut tokens) = sync.tokens.lock() {
        tokens.clear();
    }
    pin
}

fn build_tray(app: &AppHandle) -> tauri::Result<()> {
    let show_i = MenuItem::with_id(app, "tray_show", "Show Lunaria", true, None::<&str>)?;
    let play_i = MenuItem::with_id(app, "tray_play", "Play / Pause", true, None::<&str>)?;
    let quit_i = MenuItem::with_id(app, "tray_quit", "Quit", true, None::<&str>)?;
    let menu = Menu::with_items(app, &[&show_i, &play_i, &quit_i])?;

    let icon = app.default_window_icon().cloned().expect("tray icon");
    let _tray = TrayIconBuilder::new()
        .icon(icon)
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(|app, event| match event.id.as_ref() {
            "tray_quit" => {
                app.exit(0);
            }
            "tray_show" => {
                if let Some(w) = app.get_webview_window("main") {
                    let _ = w.show();
                    let _ = w.unminimize();
                    let _ = w.set_focus();
                }
            }
            "tray_play" => {
                let _ = app.emit("tray-play-pause", ());
            }
            _ => {}
        })
        .on_tray_icon_event(|tray, event| {
            if let TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            } = event
            {
                let app = tray.app_handle();
                if let Some(w) = app.get_webview_window("main") {
                    let _ = w.show();
                    let _ = w.unminimize();
                    let _ = w.set_focus();
                }
            }
        })
        .build(app)?;

    Ok(())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
  tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
            if let Some(w) = app.get_webview_window("main") {
                let _ = w.show();
                let _ = w.unminimize();
                let _ = w.set_focus();
            }
        }))
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_dialog::init())
        .manage(AppState {
            ytdlp_path: Mutex::new(online::tools::resolve_binary(online::tools::ytdlp_name())),
            ffmpeg_path: Mutex::new(online::tools::resolve_binary(online::tools::ffmpeg_name())),
            stream_port: Mutex::new(4785),
        })
        .setup(|app| {
            build_tray(app.handle())?;

            let device_id = load_or_create_device_id(app.handle());
            let empty_doc = serde_json::json!({
                "syncVersion": 1,
                "updatedAt": chrono::Utc::now().to_rfc3339_opts(chrono::SecondsFormat::Millis, true),
                "deviceId": device_id,
                "theme": { "paletteId": "celestial", "visualizerStyle": "led_spectrum" },
                "eq": {},
                "online": { "searchHistory": [], "savedTracks": [], "playlists": [], "recentPlays": [] },
                "localBookmarks": { "folderRoots": [] },
            });

            let sync_state = SyncServerState::new(
                empty_doc,
                generate_pin(),
                device_id,
                "Lunaria Desktop".into(),
                app.handle().clone(),
            );

            app.manage(sync_state.clone());

            let sync_boot = sync_state.clone();
            let handle = app.handle().clone();
            tauri::async_runtime::spawn(async move {
                if let Err(err) = start_sync_server(handle, sync_boot, DEFAULT_SYNC_PORT).await {
                    eprintln!("Sync server failed to start: {err}");
                }
            });

            let ytdlp = online::tools::resolve_binary(online::tools::ytdlp_name());
            if let Ok(engine) = ensure_engine(&ytdlp) {
                let handle = app.handle().clone();
                tauri::async_runtime::block_on(async move {
                    match start_proxy_server(engine, 4785).await {
                        Ok(port) => {
                            let state = handle.state::<AppState>();
                            if let Ok(mut guard) = state.stream_port.lock() {
                                *guard = port;
                            }
                        }
                        Err(err) => eprintln!("Stream proxy failed to start: {err}"),
                    }
                });
            }
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            pick_music_folder,
            scan_music_directory,
            get_sync_info,
            publish_sync_document,
            start_sync_server_cmd,
            stop_sync_server_cmd,
            sync_now_desktop,
            rotate_pairing_pin,
            check_online_tools,
            get_default_download_dir,
            get_stream_proxy_port,
            youtube_search,
            youtube_suggest,
            download_track_mp3_cmd,
            open_mini_player,
            push_remote_playback_snapshot
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}