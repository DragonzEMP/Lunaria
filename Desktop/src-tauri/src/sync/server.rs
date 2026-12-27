use axum::{
    extract::{Request, State},
    http::{HeaderMap, StatusCode},
    middleware::{from_fn_with_state, Next},
    response::{IntoResponse, Response},
    routing::{get, post},
    Json, Router,
};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use tokio::sync::oneshot;
use tauri::{AppHandle, Emitter};
use uuid::Uuid;

use super::merge::merge_sync_documents;
use super::remote::RemoteSnapshotStore;

pub const DEFAULT_SYNC_PORT: u16 = 4786;

#[derive(Clone)]
pub struct SyncServerState {
    pub document: Arc<Mutex<serde_json::Value>>,
    pub pin: Arc<Mutex<String>>,
    pub tokens: Arc<Mutex<HashMap<String, PairedDevice>>>,
    pub last_synced_at: Arc<Mutex<Option<String>>>,
    pub server_running: Arc<Mutex<bool>>,
    pub port: Arc<Mutex<u16>>,
    pub device_id: String,
    pub device_name: String,
    pub app: AppHandle,
    pub shutdown_tx: Arc<Mutex<Option<oneshot::Sender<()>>>>,
    pub remote_snapshot: RemoteSnapshotStore,
}

impl SyncServerState {
    pub fn new(
        document: serde_json::Value,
        pin: String,
        device_id: String,
        device_name: String,
        app: AppHandle,
    ) -> Self {
        Self {
            document: Arc::new(Mutex::new(document)),
            pin: Arc::new(Mutex::new(pin)),
            tokens: Arc::new(Mutex::new(HashMap::new())),
            last_synced_at: Arc::new(Mutex::new(None)),
            server_running: Arc::new(Mutex::new(false)),
            port: Arc::new(Mutex::new(DEFAULT_SYNC_PORT)),
            device_id,
            device_name,
            app,
            shutdown_tx: Arc::new(Mutex::new(None)),
            remote_snapshot: super::remote::new_remote_snapshot_store(),
        }
    }
}

#[derive(Clone, Serialize, Deserialize)]
pub struct PairedDevice {
    pub device_name: String,
    pub device_id: String,
    pub paired_at: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PingResponse {
    pub device_name: String,
    pub sync_version: u32,
    pub updated_at: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PairRequest {
    pub pin: String,
    pub device_name: String,
    pub device_id: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PairResponse {
    pub paired: bool,
    pub token: String,
}

fn unauthorized() -> Response {
    (StatusCode::UNAUTHORIZED, "Unauthorized").into_response()
}

async fn auth_middleware(
    State(state): State<SyncServerState>,
    headers: HeaderMap,
    request: Request,
    next: Next,
) -> Response {
    let path = request.uri().path();
    if path == "/sync/ping" || path == "/sync/pair" {
        return next.run(request).await;
    }
    let token = headers
        .get("authorization")
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.strip_prefix("Bearer "))
        .map(str::trim);
    if let Some(tok) = token {
        let ok = state
            .tokens
            .lock()
            .map(|g| g.contains_key(tok))
            .unwrap_or(false);
        if ok {
            return next.run(request).await;
        }
    }
    unauthorized()
}

async fn ping_handler(State(state): State<SyncServerState>) -> Json<PingResponse> {
    let updated = state
        .document
        .lock()
        .ok()
        .and_then(|g| {
            g.get("updatedAt")
                .and_then(|x| x.as_str())
                .map(|s| s.to_string())
        })
        .unwrap_or_else(|| chrono::Utc::now().to_rfc3339());
    Json(PingResponse {
        device_name: state.device_name.clone(),
        sync_version: 1,
        updated_at: updated,
    })
}

async fn pair_handler(
    State(state): State<SyncServerState>,
    Json(body): Json<PairRequest>,
) -> Result<Json<PairResponse>, StatusCode> {
    let pin_ok = state
        .pin
        .lock()
        .map(|g| g.as_str() == body.pin.trim())
        .unwrap_or(false);
    if !pin_ok {
        return Err(StatusCode::FORBIDDEN);
    }
    let token = Uuid::new_v4().to_string();
    let paired = PairedDevice {
        device_name: body.device_name.clone(),
        device_id: body.device_id.clone(),
        paired_at: chrono::Utc::now().to_rfc3339(),
    };
    if let Ok(mut tokens) = state.tokens.lock() {
        tokens.insert(token.clone(), paired);
    }
    Ok(Json(PairResponse {
        paired: true,
        token,
    }))
}

async fn pull_handler(State(state): State<SyncServerState>) -> Json<serde_json::Value> {
    let doc = state
        .document
        .lock()
        .map(|g| g.clone())
        .unwrap_or_else(|_| serde_json::json!({}));
    Json(doc)
}

async fn remote_state_route(State(state): State<SyncServerState>) -> Json<super::remote::RemotePlaybackSnapshot> {
    let snap = state
        .remote_snapshot
        .lock()
        .map(|g| g.clone())
        .unwrap_or_default();
    Json(snap)
}

async fn remote_command_route(
    State(state): State<SyncServerState>,
    Json(body): Json<serde_json::Value>,
) -> Json<serde_json::Value> {
    let _ = state.app.emit("remote-command", body);
    Json(serde_json::json!({ "ok": true }))
}

async fn push_handler(
    State(state): State<SyncServerState>,
    Json(remote): Json<serde_json::Value>,
) -> Result<Json<serde_json::Value>, StatusCode> {
    let merged = {
        let local = state
            .document
            .lock()
            .map(|g| g.clone())
            .unwrap_or_else(|_| serde_json::json!({}));
        merge_sync_documents(&local, &remote)
    };
    if let Ok(mut guard) = state.document.lock() {
        *guard = merged.clone();
    }
    let now = chrono::Utc::now().to_rfc3339();
    if let Ok(mut ls) = state.last_synced_at.lock() {
        *ls = Some(now);
    }
    let _ = state.app.emit("sync-document-updated", merged.clone());
    Ok(Json(merged))
}

pub async fn start_sync_server(_app: AppHandle, state: SyncServerState, port: u16) -> Result<u16, String> {
    {
        let mut running = state.server_running.lock().map_err(|_| "lock")?;
        if *running {
            return state.port.lock().map(|p| *p).map_err(|_| "lock".into());
        }
        *running = true;
    }
    if let Ok(mut guard) = state.shutdown_tx.lock() {
        *guard = None;
    }

    let router = Router::new()
        .route("/sync/ping", get(ping_handler))
        .route("/sync/pair", post(pair_handler))
        .route("/sync/pull", get(pull_handler))
        .route("/sync/push", post(push_handler))
        .route("/remote/state", get(remote_state_route))
        .route("/remote/command", post(remote_command_route))
        .layer(from_fn_with_state(state.clone(), auth_middleware))
        .with_state(state.clone());

    let listener = tokio::net::TcpListener::bind(("0.0.0.0", port))
        .await
        .map_err(|e| format!("Sync server bind failed: {e}"))?;
    let bound = listener
        .local_addr()
        .map_err(|e| e.to_string())?
        .port();

    if let Ok(mut p) = state.port.lock() {
        *p = bound;
    }

    let (tx, rx) = oneshot::channel();
    if let Ok(mut guard) = state.shutdown_tx.lock() {
        *guard = Some(tx);
    }

    let state_task = state.clone();
    tokio::spawn(async move {
        let shutdown = async {
            let _ = rx.await;
        };
        if let Err(e) = axum::serve(listener, router)
            .with_graceful_shutdown(shutdown)
            .await
        {
            eprintln!("Sync server stopped: {e}");
        }
        if let Ok(mut r) = state_task.server_running.lock() {
            *r = false;
        }
    });

    Ok(bound)
}

pub fn stop_sync_server(state: &SyncServerState) {
    if let Ok(mut guard) = state.shutdown_tx.lock() {
        if let Some(tx) = guard.take() {
            let _ = tx.send(());
        }
    }
    if let Ok(mut r) = state.server_running.lock() {
        *r = false;
    }
}