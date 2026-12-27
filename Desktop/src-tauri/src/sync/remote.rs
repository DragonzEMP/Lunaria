use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Emitter};

#[derive(Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoteTrackSnapshot {
    pub id: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub video_id: Option<String>,
    pub title: String,
    pub artist: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub album: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub thumbnail_url: Option<String>,
    pub duration: f64,
    pub source: String,
}

#[derive(Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemotePlaybackSnapshot {
    #[serde(skip_serializing_if = "Option::is_none")]
    pub track: Option<RemoteTrackSnapshot>,
    pub is_playing: bool,
    pub position_sec: f64,
    pub volume: f64,
    pub shuffle: bool,
    pub repeat_mode: String,
    pub updated_at: String,
}

pub type RemoteSnapshotStore = Arc<Mutex<RemotePlaybackSnapshot>>;

pub fn new_remote_snapshot_store() -> RemoteSnapshotStore {
    Arc::new(Mutex::new(RemotePlaybackSnapshot {
        updated_at: chrono::Utc::now().to_rfc3339(),
        volume: 0.85,
        ..Default::default()
    }))
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase", tag = "type")]
pub enum RemoteCommand {
    PlayTrack { track: RemotePlayTrackPayload },
    Play,
    Pause,
    Toggle,
    Next,
    Prev,
    Seek { position_sec: f64 },
    Volume { volume: f64 },
    Shuffle { enabled: bool },
    Repeat { mode: String },
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemotePlayTrackPayload {
    pub video_id: String,
    pub title: String,
    #[serde(alias = "channel")]
    pub artist: String,
    #[serde(default)]
    pub thumbnail_url: Option<String>,
    /// Duration in seconds when provided by clients
    #[serde(default)]
    pub duration: Option<f64>,
}

pub async fn remote_state_handler(
    store: RemoteSnapshotStore,
) -> axum::Json<RemotePlaybackSnapshot> {
    let snap = store.lock().map(|g| g.clone()).unwrap_or_default();
    axum::Json(snap)
}

pub async fn remote_command_handler(
    app: AppHandle,
    body: Value,
) -> axum::Json<serde_json::Value> {
    let _ = app.emit("remote-command", body);
    axum::Json(serde_json::json!({ "ok": true }))
}

pub fn apply_remote_snapshot_from_frontend(
    store: &RemoteSnapshotStore,
    payload: RemotePlaybackSnapshot,
) {
    if let Ok(mut guard) = store.lock() {
        *guard = payload;
    }
}