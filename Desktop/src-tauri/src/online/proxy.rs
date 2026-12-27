use super::youtube::YoutubeEngine;
use axum::{
    body::Body,
    extract::{Path, Query, State},
    http::{header, HeaderMap, HeaderValue, StatusCode},
    response::{IntoResponse, Response},
    routing::get,
    Router,
};
use reqwest::Client;
use serde::Deserialize;
use std::net::SocketAddr;
use std::path::PathBuf;
use std::sync::Arc;
use tokio::io::{AsyncReadExt, AsyncSeekExt};
use tokio::sync::Mutex;

#[derive(Clone)]
pub struct ProxyState {
    pub engine: Arc<Mutex<YoutubeEngine>>,
    pub client: Client,
}

fn cors_builder() -> axum::http::response::Builder {
    Response::builder()
        .header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*")
        .header(header::ACCESS_CONTROL_ALLOW_METHODS, "GET, HEAD, OPTIONS")
        .header(
            header::ACCESS_CONTROL_ALLOW_HEADERS,
            "Range, Origin, Content-Type, Accept",
        )
        .header(
            header::ACCESS_CONTROL_EXPOSE_HEADERS,
            "Content-Length, Content-Range, Accept-Ranges, Content-Type",
        )
        .header(header::ACCESS_CONTROL_MAX_AGE, "86400")
}

async fn preflight() -> Response {
    cors_builder()
        .status(StatusCode::NO_CONTENT)
        .body(Body::empty())
        .unwrap_or_else(|_| StatusCode::NO_CONTENT.into_response())
}

pub async fn start_proxy_server(engine: YoutubeEngine, port: u16) -> Result<u16, String> {
    let state = ProxyState {
        engine: Arc::new(Mutex::new(engine)),
        client: Client::builder()
            .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .build()
            .map_err(|e| e.to_string())?,
    };

    let app = Router::new()
        .route("/stream/{video_id}", get(stream_handler).options(preflight))
        .route("/local", get(local_file_handler).options(preflight))
        .with_state(state);

    let addr = SocketAddr::from(([127, 0, 0, 1], port));
    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .map_err(|e| format!("Proxy bind failed on {addr}: {e}"))?;

    let bound_port = listener.local_addr().map(|a| a.port()).unwrap_or(port);

    tokio::spawn(async move {
        if let Err(err) = axum::serve(listener, app).await {
            eprintln!("Stream proxy stopped: {err}");
        }
    });

    Ok(bound_port)
}

async fn stream_handler(
    Path(video_id): Path<String>,
    State(state): State<ProxyState>,
    headers: HeaderMap,
) -> Result<Response, StatusCode> {
    let url = {
        let engine = state.engine.lock().await;
        engine
            .resolve_stream_url(&video_id)
            .map_err(|_| StatusCode::BAD_GATEWAY)?
    };

    let mut req = state.client.get(&url);
    if let Some(range) = headers.get(header::RANGE) {
        req = req.header(header::RANGE, range);
    }

    let upstream = req.send().await.map_err(|_| StatusCode::BAD_GATEWAY)?;
    let status = upstream.status();
    let mut builder = cors_builder().status(status);

    for key in [
        header::CONTENT_TYPE,
        header::CONTENT_LENGTH,
        header::ACCEPT_RANGES,
        header::CONTENT_RANGE,
    ] {
        if let Some(val) = upstream.headers().get(&key) {
            builder = builder.header(key, val);
        }
    }

    let bytes = upstream.bytes().await.map_err(|_| StatusCode::BAD_GATEWAY)?;
    builder
        .body(Body::from(bytes))
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)
}

#[derive(Deserialize)]
struct LocalQuery {
    path: String,
}

fn mime_for_path(path: &std::path::Path) -> &'static str {
    match path
        .extension()
        .and_then(|e| e.to_str())
        .map(|s| s.to_ascii_lowercase())
        .as_deref()
    {
        Some("mp3") => "audio/mpeg",
        Some("flac") => "audio/flac",
        Some("m4a") | Some("aac") => "audio/mp4",
        Some("wav") => "audio/wav",
        Some("ogg") | Some("opus") => "audio/ogg",
        _ => "application/octet-stream",
    }
}

fn parse_byte_range(header: &HeaderValue, total: u64) -> Option<(u64, u64)> {
    let s = header.to_str().ok()?;
    let spec = s.strip_prefix("bytes=")?;
    let (start_s, end_s) = spec.split_once('-')?;
    if start_s.is_empty() {
        let suffix: u64 = end_s.parse().ok()?;
        let start = total.saturating_sub(suffix);
        return Some((start, total.saturating_sub(1)));
    }
    let start: u64 = start_s.parse().ok()?;
    let end = if end_s.is_empty() {
        total.saturating_sub(1)
    } else {
        end_s.parse::<u64>().ok()?.min(total.saturating_sub(1))
    };
    if start > end || start >= total {
        return None;
    }
    Some((start, end))
}

async fn local_file_handler(
    Query(q): Query<LocalQuery>,
    headers: HeaderMap,
) -> Result<Response, StatusCode> {
    let path = PathBuf::from(&q.path);
    if !path.is_file() {
        return Err(StatusCode::NOT_FOUND);
    }
    let meta = tokio::fs::metadata(&path)
        .await
        .map_err(|_| StatusCode::NOT_FOUND)?;
    let total = meta.len();
    let mime = mime_for_path(&path);

    let range = headers
        .get(header::RANGE)
        .and_then(|v| parse_byte_range(v, total));

    if let Some((start, end)) = range {
        let length = end - start + 1;
        let mut file = tokio::fs::File::open(&path)
            .await
            .map_err(|_| StatusCode::NOT_FOUND)?;
        file.seek(std::io::SeekFrom::Start(start))
            .await
            .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
        let mut buf = vec![0u8; length as usize];
        file.read_exact(&mut buf)
            .await
            .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?;
        return cors_builder()
            .status(StatusCode::PARTIAL_CONTENT)
            .header(header::CONTENT_TYPE, mime)
            .header(header::ACCEPT_RANGES, "bytes")
            .header(header::CONTENT_LENGTH, length)
            .header(
                header::CONTENT_RANGE,
                format!("bytes {start}-{end}/{total}"),
            )
            .body(Body::from(buf))
            .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR);
    }

    let bytes = tokio::fs::read(&path)
        .await
        .map_err(|_| StatusCode::NOT_FOUND)?;
    cors_builder()
        .status(StatusCode::OK)
        .header(header::CONTENT_TYPE, mime)
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_LENGTH, bytes.len())
        .body(Body::from(bytes))
        .map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)
}
