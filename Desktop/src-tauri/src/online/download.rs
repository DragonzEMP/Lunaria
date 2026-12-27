use super::tools;
use super::youtube::YoutubeEngine;
use id3::frame::{Picture, PictureType};
use id3::{Tag, TagLike, Version};
use reqwest::Client;
use serde::Serialize;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use tauri::{AppHandle, Emitter};
use tokio::fs;

#[derive(Clone, Serialize)]
pub struct DownloadProgress {
    pub video_id: String,
    pub progress: f32,
    pub message: String,
    pub done: bool,
    pub error: bool,
    pub output_path: Option<String>,
}

fn sanitize_filename(input: &str) -> String {
    let mut out = String::new();
    for ch in input.chars() {
        if "\\/:*?\"<>|".contains(ch) {
            out.push('_');
        } else {
            out.push(ch);
        }
    }
    out.trim().chars().take(120).collect()
}

async fn fetch_cover_jpeg(client: &Client, video_id: &str, thumb_url: &str) -> Option<Vec<u8>> {
    let urls = [
        format!("https://i.ytimg.com/vi/{video_id}/maxresdefault.jpg"),
        thumb_url.to_string(),
        format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"),
    ];
    for url in urls {
        if let Ok(resp) = client.get(&url).send().await {
            if resp.status().is_success() {
                if let Ok(bytes) = resp.bytes().await {
                    if bytes.len() > 1024 {
                        return Some(bytes.to_vec());
                    }
                }
            }
        }
    }
    None
}

fn write_id3(path: &Path, title: &str, artist: &str, album: &str, cover: Option<Vec<u8>>) -> Result<(), String> {
    let mut tag = Tag::new();
    tag.set_title(title);
    tag.set_artist(artist);
    tag.set_album(album);
    let year: i32 = chrono::Utc::now().format("%Y").to_string().parse().unwrap_or(2026);
    tag.set_year(year);
    tag.set_genre("Music");
    tag.add_comment(id3::frame::Comment {
        lang: "eng".to_string(),
        description: "".to_string(),
        text: "Downloaded via Lunaria".to_string(),
    });

    if let Some(jpeg) = cover {
        tag.add_frame(Picture {
            mime_type: "image/jpeg".to_string(),
            picture_type: PictureType::CoverFront,
            description: "Cover".to_string(),
            data: jpeg,
        });
    }

    tag.write_to_path(path, Version::Id3v23)
        .map_err(|e| format!("ID3 write failed: {e}"))
}

pub async fn download_track_mp3(
    app: AppHandle,
    engine: &YoutubeEngine,
    ytdlp: &PathBuf,
    ffmpeg: &PathBuf,
    video_id: String,
    title: String,
    artist: String,
    album: String,
    thumbnail_url: String,
    output_dir: String,
) -> Result<String, String> {
    let emit = |progress: f32, message: &str, done: bool, error: bool, output_path: Option<String>| {
        let _ = app.emit(
            "download-progress",
            DownloadProgress {
                video_id: video_id.clone(),
                progress,
                message: message.to_string(),
                done,
                error,
                output_path,
            },
        );
    };

    emit(0.05, "Preparing download…", false, false, None);

    fs::create_dir_all(&output_dir).await.map_err(|e| e.to_string())?;

    let safe = sanitize_filename(&title);
    let out_file = PathBuf::from(&output_dir).join(format!("{safe}.mp3"));
    let output_template = PathBuf::from(&output_dir).join(format!(".lunaria_{video_id}.%(ext)s"));

    let watch = format!("https://www.youtube.com/watch?v={video_id}");
    let ffmpeg_loc = ffmpeg
        .parent()
        .map(|p| p.to_string_lossy().to_string())
        .unwrap_or_else(|| ffmpeg.to_string_lossy().to_string());

    emit(0.15, "Extracting audio via yt-dlp…", false, false, None);

    let output = tools::hidden_command(ytdlp)
        .args([
            watch.as_str(),
            "-f",
            "bestaudio/best",
            "-x",
            "--audio-format",
            "mp3",
            "--ffmpeg-location",
            ffmpeg_loc.as_str(),
            "-o",
            output_template.to_string_lossy().as_ref(),
            "--print",
            "after_move:filepath",
            "--no-playlist",
            "--no-warnings",
        ])
        .stderr(Stdio::piped())
        .output()
        .map_err(|e| e.to_string())?;

    if !output.status.success() {
        let stderr = String::from_utf8_lossy(&output.stderr);
        emit(1.0, "yt-dlp download failed", true, true, None);
        return Err(format!("yt-dlp failed: {}", stderr.trim()));
    }

    emit(0.65, "Locating output file…", false, false, None);

    let stdout = String::from_utf8_lossy(&output.stdout);
    let mut src = stdout
        .lines()
        .map(|l| l.trim())
        .filter(|l| !l.is_empty())
        .last()
        .map(PathBuf::from)
        .filter(|p| p.exists())
        .unwrap_or_else(|| PathBuf::from(&output_dir).join(format!(".lunaria_{video_id}.mp3")));

    if !src.exists() {
        emit(1.0, "Downloaded file not found", true, true, None);
        return Err("Could not locate downloaded mp3".into());
    }

    if src != out_file {
        let _ = fs::remove_file(&out_file).await;
        fs::rename(&src, &out_file).await.map_err(|e| e.to_string())?;
    }

    emit(0.82, "Embedding ID3 tags & cover art…", false, false, None);

    let client = Client::new();
    let cover = fetch_cover_jpeg(&client, &video_id, &thumbnail_url).await;
    let clean_artist = artist
        .replace("- Topic", "")
        .trim()
        .to_string();
    let album_name = if album.trim().is_empty() {
        "Lunaria Downloads".to_string()
    } else {
        album
    };

    write_id3(&out_file, &title, &clean_artist, &album_name, cover)?;

    let _ = engine;
    emit(1.0, "Saved to Music/Lunaria", true, false, Some(out_file.to_string_lossy().to_string()));
    Ok(out_file.to_string_lossy().to_string())
}

pub fn default_music_lunaria_dir() -> PathBuf {
    if let Some(music) = dirs::audio_dir().or_else(dirs::home_dir) {
        music.join("Lunaria")
    } else {
        PathBuf::from(".").join("Music").join("Lunaria")
    }
}