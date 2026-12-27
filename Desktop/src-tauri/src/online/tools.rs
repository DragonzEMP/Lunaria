use serde::Serialize;
use std::ffi::OsStr;
use std::path::{Path, PathBuf};
use std::process::Command;

/// Windows `CREATE_NO_WINDOW` — hide console flashes from yt-dlp / ffmpeg / where.
#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x0800_0000;

/// Build a [`Command`] that never allocates a console window on Windows.
pub fn hidden_command(program: impl AsRef<OsStr>) -> Command {
    #[allow(unused_mut)]
    let mut cmd = Command::new(program);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(CREATE_NO_WINDOW);
    }
    cmd
}

#[cfg(windows)]
const YTDLP_NAME: &str = "yt-dlp.exe";
#[cfg(not(windows))]
const YTDLP_NAME: &str = "yt-dlp";

#[cfg(windows)]
const FFMPEG_NAME: &str = "ffmpeg.exe";
#[cfg(not(windows))]
const FFMPEG_NAME: &str = "ffmpeg";

#[derive(Debug, Clone, Serialize)]
pub struct ToolStatus {
    pub available: bool,
    pub path: Option<String>,
    pub bundled: bool,
    pub version: Option<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct OnlineToolsStatus {
    pub ytdlp: ToolStatus,
    pub ffmpeg: ToolStatus,
    pub ready: bool,
}

pub fn resolve_binary(name: &str) -> Option<PathBuf> {
    for path in bundled_candidates(name) {
        if path.is_file() {
            return Some(path);
        }
    }
    which_on_path(name)
}

fn bundled_candidates(name: &str) -> Vec<PathBuf> {
    let mut paths = Vec::new();
    let manifest = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
    paths.push(manifest.join("resources").join("bin").join(name));

    if let Ok(cwd) = std::env::current_dir() {
        let mut dir = cwd;
        for _ in 0..5 {
            paths.push(dir.join("src-tauri").join("resources").join("bin").join(name));
            paths.push(dir.join("resources").join("bin").join(name));
            if !dir.pop() {
                break;
            }
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        let mut dir = exe;
        for _ in 0..6 {
            if !dir.pop() {
                break;
            }
            paths.push(dir.join("resources").join("bin").join(name));
            paths.push(dir.join("src-tauri").join("resources").join("bin").join(name));
            paths.push(dir.join(name));
        }
    }
    paths
}

#[cfg(windows)]
fn which_on_path(name: &str) -> Option<PathBuf> {
    let output = hidden_command("where").arg(name).output().ok()?;
    if !output.status.success() {
        return None;
    }
    let line = String::from_utf8_lossy(&output.stdout)
        .lines()
        .next()?
        .trim()
        .to_string();
    let path = PathBuf::from(line);
    if path.is_file() {
        Some(path)
    } else {
        None
    }
}

#[cfg(not(windows))]
fn which_on_path(name: &str) -> Option<PathBuf> {
    let output = hidden_command("which").arg(name).output().ok()?;
    if !output.status.success() {
        return None;
    }
    let line = String::from_utf8_lossy(&output.stdout).lines().next()?.trim().to_string();
    let path = PathBuf::from(line);
    if path.is_file() {
        Some(path)
    } else {
        None
    }
}

fn tool_version(path: &Path, args: &[&str]) -> Option<String> {
    let output = hidden_command(path).args(args).output().ok()?;
    if !output.status.success() {
        return None;
    }
    let stdout = String::from_utf8_lossy(&output.stdout);
    let line = stdout.lines().next()?.trim().to_string();
    if line.is_empty() {
        None
    } else {
        Some(line.chars().take(80).collect())
    }
}

pub fn check_tools(ytdlp: Option<&PathBuf>, ffmpeg: Option<&PathBuf>) -> OnlineToolsStatus {
    let ytdlp = ytdlp.cloned().or_else(|| resolve_binary(YTDLP_NAME));
    let ffmpeg = ffmpeg.cloned().or_else(|| resolve_binary(FFMPEG_NAME));

    let ytdlp_status = ToolStatus {
        available: ytdlp.as_ref().is_some_and(|p| p.is_file()),
        path: ytdlp.as_ref().map(|p| p.to_string_lossy().to_string()),
        bundled: ytdlp
            .as_ref()
            .is_some_and(|p| p.to_string_lossy().contains("resources\\bin") || p.to_string_lossy().contains("resources/bin")),
        version: ytdlp
            .as_ref()
            .and_then(|p| tool_version(p, &["--version"])),
    };

    let ffmpeg_status = ToolStatus {
        available: ffmpeg.as_ref().is_some_and(|p| p.is_file()),
        path: ffmpeg.as_ref().map(|p| p.to_string_lossy().to_string()),
        bundled: ffmpeg
            .as_ref()
            .is_some_and(|p| p.to_string_lossy().contains("resources\\bin") || p.to_string_lossy().contains("resources/bin")),
        version: ffmpeg
            .as_ref()
            .and_then(|p| tool_version(p, &["-version"])),
    };

    let ready = ytdlp_status.available && ffmpeg_status.available;
    OnlineToolsStatus {
        ytdlp: ytdlp_status,
        ffmpeg: ffmpeg_status,
        ready,
    }
}

pub fn ytdlp_name() -> &'static str {
    YTDLP_NAME
}

pub fn ffmpeg_name() -> &'static str {
    FFMPEG_NAME
}