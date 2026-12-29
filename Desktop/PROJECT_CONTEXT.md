# Lunaria — Project Context & Handoff Report (v3.1.2)

## 1. Project Overview
- **App Name:** Lunaria
- **Current Version:** **v3.1.2** (Android `versionName` `3.1.2` / `versionCode` **16**; Desktop **v3.1.2**)
- **Distribution:** Personal-use / friend-distributed
  - Android: `Lunaria.apk` (`arm64-v8a` only)
  - Desktop: Windows NSIS `setup.exe` (Desktop + Start Menu shortcuts, clean upgrade in `%LOCALAPPDATA%\Lunaria\`)
- **Repository:** GitHub backup at `https://github.com/DragonzEMP/Lunaria.git`
- **Core Concept:** Dual-app music player — **Android** (Kotlin + Compose + Media3) and **Desktop** (Tauri 2 + React + TypeScript). Same-Wi-Fi library sync (QR + 4-digit PIN), `recentPlays` merge, and Spotify Connect-style remote control.
- **Branding:** Midnight & Neon · `© 2026 DRAGONzEMP`

## 2. v3.1.2 Highlights
- **LRCLIB lyrics (strict `v4|` cache):** `splitDashTitleAndArtist`, `passesTitleGate`, expanded noise-tag stripping — fewer wrong-title matches (e.g. dash-split artist/title fixes).
- **Official-first InnerTube search:** Topic / Official Audio tier 1, verified or Official Video tier 2; in-memory stable sort on Desktop (`youtube.rs`) and Android (`YouTubeApiConfig.kt`).
- **Song Page lyrics:** Clean lyrics region (no decorative gap icon), per-track `±0.5s` offset, tap-to-seek, instrumental gaps as inline `♪` only.
- **Online Home:** Multi-row personalized feed (parallel InnerTube queries, mood chips, `recentPlays` + search/saved seeds); horizontal rows on both apps.
- **Wi-Fi sync:** `recentPlays` in `LunariaSyncDocument` (merge on Desktop + Android).

## 3. Linked Apps

### Android (`G:\Work\Lunaria`)
- Kotlin + Jetpack Compose + Media3 / ExoPlayer
- InnerTube search + NewPipeExtractor streaming
- Lyrics: LRCLIB (`lrclib.net`), `LyricsRepository` + `LyricsPreferences`
- Target ABI: **`arm64-v8a`** → **`Lunaria.apk`**

### Desktop (`G:\Work\Lunaria\Desktop`)
- Tauri 2 + React + TypeScript + Vite + Tailwind + Zustand
- Axum sync/remote **`4786`**, stream proxy **`4785`**
- `packages/lunaria-core/` — themes, sync merge, lyrics client, FFT math
- Bundled `yt-dlp.exe` + `ffmpeg.exe` (`CREATE_NO_WINDOW` spawns)
- NSIS upgrade: kill running app, wipe `$INSTDIR` binaries/resources, preserve `%APPDATA%` / `%LOCALAPPDATA%` `com.lunaria.desktop`

## 4. Visual Identity & Song Page
- Background `#080A15` · Primary `#9C47FC` · Secondary `#00F0FF`
- **Song Page:** Art ↔ spinning vinyl + LRCLIB synced lyrics; active-line glow; smooth scroll-to-line
- Desktop: `NowPlayingOverlay.tsx` + optional `RightPanel` lyrics tab with `LyricsOffsetBar`

## 5. Sync & Remote
- QR + PIN pairing, bearer token on sync routes
- Remote: `GET /remote/state`, `POST /remote/command`
- Android PC Remote: full Now Playing + mini-player + PC badge

## 6. Key Files
| Area | Path |
|------|------|
| Android search rank | `app/.../online/YouTubeApiConfig.kt` |
| Desktop search rank | `Desktop/src-tauri/src/online/youtube.rs` |
| Lyrics | `LyricsRepository.kt`, `packages/lunaria-core/src/lyrics.ts` |
| Home feed | `OnlineViewModel.kt`, `Desktop/src/services/homeFeed.ts` |
| NSIS hooks | `Desktop/src-tauri/windows/hooks.nsh` |
| Versions | `app/build.gradle.kts`, `Desktop/package.json`, `Cargo.toml`, `tauri.conf.json` |

## 7. Packaging (v3.1.2)
- **Android APK:** `G:\Work\Lunaria\app\build\outputs\apk\debug\Lunaria.apk` · `versionCode` **16**
- **Windows installer:** `G:\Work\Lunaria\Desktop\src-tauri\target\release\bundle\nsis\Lunaria_3.1.2_x64-setup.exe`
- **Install folder:** `C:\Users\<user>\AppData\Local\Lunaria\`