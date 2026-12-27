# Lunaria — Project Context & Handoff Report (v3.0.2)

## 1. Project Overview
- **App Name:** Lunaria
- **Current Version:** **v3.0.2** (Android `versionName` `3.0.2` / `versionCode` **13**; Desktop **v3.0.2**)
- **Distribution:** Personal-use / friend-distributed
  - Android: `Lunaria.apk` (`arm64-v8a` only)
  - Desktop: Windows NSIS `setup.exe` (Desktop + Start Menu shortcuts)
- **Repository:** Private GitHub backup at `https://github.com/DragonzEMP/Lunaria.git`
- **Core Concept:** Dual-app music player — **Android** (Kotlin + Compose + Media3) and **Desktop** (Tauri 2 + React + TypeScript). Same-Wi-Fi library sync (QR + 4-digit PIN) and Spotify Connect-style remote control (phone drives Desktop speakers).
- **Branding:** Midnight & Neon · `© 2026 DRAGONzEMP`

## 2. Linked Apps

### Android (`G:\Work\Lunaria`)
- Kotlin + Jetpack Compose + Media3 / ExoPlayer
- Online extraction: NewPipeExtractor `v0.27.1` + InnerTube search
- Lyrics: LRCLIB (`lrclib.net`)
- Target ABI: **`arm64-v8a`** → output **`Lunaria.apk`**
- Dual mode: **Local Play** + **Online Play** (YouTube stream/download)

### Desktop (`G:\Work\Lunaria\Desktop`)
- Tauri 2 + React + TypeScript + Vite + Tailwind + Zustand
- Axum **sync/remote server** on port **`4786`**
- Stream proxy on port **`4785`** (YouTube audio + local files, CORS `Access-Control-Allow-Origin: *`)
- Bundled `yt-dlp.exe` + `ffmpeg.exe` in `src-tauri/resources/bin/`
- Fast InnerTube search, click-to-toggle Song Page (Art ↔ Spinning Vinyl + LRCLIB lyrics)
- Windows install (NSIS `currentUser`): **`C:\Users\<user>\AppData\Local\Lunaria\`**

## 3. Visual Identity & UI/UX
- Deep midnight background: `#080A15`
- Primary accent `PrimaryGlow` (neon purple) · Secondary `SecondaryAccent` (electric cyan)
- Live themes: 6 selectable neon palettes (persisted)
- **Song Page:** square art → spinning vinyl + transparent synced lyrics over cosmic particles; tap-to-seek lyric lines
- Desktop Song Page: large Lucide transport icons, large LRCLIB lyrics (bright active line + theme glow, muted inactive), `scrollIntoView({ behavior: 'smooth', block: 'center' })`

## 4. Audio, Equalizer & Visualizer
- **8-Band Equalizer** with Auto-Preamp anti-clipping
- **36-band logarithmic FFT visualizer** with AGC + soft-knee, cap **`MAX_BAR_HEIGHT_RATIO = 0.82`**
- Styles (`led_spectrum`, `aurora_wave`, `cyber_pulse`) — Android `Visualizer` FFT and Desktop Web Audio `getByteFrequencyData()`
- Desktop visualizer: `AudioContext` resume on play, `createMediaElementSource`, `crossOrigin="anonymous"`, CORS-safe proxy so `AnalyserNode` is not silenced; `devicePixelRatio` canvas scaling; rAF loop while Song Page is open

## 5. Sync & Remote Control
- Same-Wi-Fi pairing: QR + 4-digit PIN, token on `GET /sync/*`
- Remote: `GET /remote/state`, `POST /remote/command` (`play_track`, `toggle`, `next`, `prev`, `seek`, `volume`, `shuffle`, `repeat`)
- **Android PC Remote Mode:** full Now Playing + mini-player stay identical to local playback (play/pause, skip, seek, volume, art, title/artist). A glowing **PC / Desktop badge** (computer icon, theme accent) indicates audio is on the PC; tap switches back to Phone.

## 6. Online Play & Downloads
- Tabs: **Home | Search | Saved | Playlists**
- Home feed from last searches; live YouTube autocomplete
- Direct `.mp3` download to `Download/Lunaria` with ID3v2.3 + APIC cover art (`Mp3MetadataWriter.kt`)
- Desktop downloads via bundled yt-dlp/ffmpeg into the configured Download folder

## 7. Completed Milestones
- **v2.3–v2.8:** Vinyl + lyrics, LED visualizer + AGC, extra visualizer styles, Home tab, ABI filter, MP3 pipeline + ID3 tags
- **v3.0:** Desktop Tauri app; Wi-Fi sync; PC remote control with full phone player chrome + PC badge; Song Page polish; Desktop visualizer CORS/`getByteFrequencyData` fix; dedicated Settings (sidebar + top bar); Windows `setup.exe` with Desktop shortcut

## 8. Key Files
### Android
- `app/build.gradle.kts` — v3.0 / versionCode 11, `arm64-v8a`, `Lunaria.apk`
- `NowPlayingScreen.kt` / `MiniPlayer.kt` — player chrome + PC output badge
- `PcRemoteManager.kt` / `PcRemoteToggle.kt` / `PcRemoteBanner.kt` — remote session
- `VisualizerManager.kt` / `NeonVisualizer.kt` — FFT + 3 styles
- `PlaybackManager.kt` — local + remote command routing

### Desktop
- `src-tauri/tauri.conf.json` — v3.0.0, NSIS `currentUser` + `windows/hooks.nsh` Desktop shortcut
- `src/audio/audioEngine.ts` — Web Audio graph, CORS media, analyser
- `src-tauri/src/online/proxy.rs` — stream + local file proxy with CORS
- `src/components/layout/NowPlayingOverlay.tsx` — Song Page
- `src/components/visuals/NeonVisualizer.tsx` — 36-band canvas
- `src/components/layout/Sidebar.tsx` / `TopBar.tsx` / `SettingsModal.tsx` — Settings access

## 9. Packaging (v3.0 build artifacts)
- **Android APK:** `G:\Work\Lunaria\app\build\outputs\apk\debug\Lunaria.apk`  
  **43.03 MB** (45,123,902 bytes) · `versionName` 3.0 / `versionCode` 11 · ABI **`arm64-v8a` only**
- **Windows installer:** `G:\Work\Lunaria\Desktop\src-tauri\target\release\bundle\nsis\Lunaria_3.0.0_x64-setup.exe`  
  **120.26 MB** (126,104,228 bytes) · NSIS `currentUser` + Desktop shortcut (`windows/hooks.nsh`)
- **Install folder after running setup.exe:** **`C:\Users\fahim\AppData\Local\Lunaria\`**  
  (NSIS `$LOCALAPPDATA\Lunaria`; Start Menu + Desktop shortcuts named **Lunaria**)
