import { themePresets, visualizerStyles, type LunariaPaletteId, type VisualizerStyleId } from "@lunaria/core";
import { invoke } from "@tauri-apps/api/core";
import { openUrl } from "@tauri-apps/plugin-opener";
import { FolderOpen, RefreshCw, Wifi, X } from "lucide-react";
import { checkOnlineTools, getDefaultDownloadDir } from "../../services/onlineApi";
import { useAppStore } from "../../store/useAppStore";

const PORTFOLIO_URL = "https://portfolio-mu-swart-alhbvk5tux.vercel.app/";

interface ScannedTrackDto {
  id: string;
  path: string;
  title: string;
  artist: string;
  album: string;
  duration_ms: number;
}

export function SettingsModal() {
  const open = useAppStore((s) => s.settingsOpen);
  const setOpen = useAppStore((s) => s.setSettingsOpen);
  const paletteId = useAppStore((s) => s.paletteId);
  const applyTheme = useAppStore((s) => s.applyTheme);
  const visualizerStyle = useAppStore((s) => s.visualizerStyle);
  const setVisualizerStyle = useAppStore((s) => s.setVisualizerStyle);
  const downloadDir = useAppStore((s) => s.downloadDir);
  const setDownloadDir = useAppStore((s) => s.setDownloadDir);
  const localFolder = useAppStore((s) => s.localFolder);
  const setLocalFolder = useAppStore((s) => s.setLocalFolder);
  const setLocalTracks = useAppStore((s) => s.setLocalTracks);
  const setSyncModalOpen = useAppStore((s) => s.setSyncModalOpen);
  const tools = useAppStore((s) => s.onlineTools);
  const setOnlineTools = useAppStore((s) => s.setOnlineTools);

  const pickLocalFolder = async () => {
    const path = await invoke<string | null>("pick_music_folder");
    if (!path) return;
    setLocalFolder(path);
    const scanned = await invoke<ScannedTrackDto[]>("scan_music_directory", { path });
    setLocalTracks(
      scanned.map((d) => ({
        id: d.id,
        title: d.title,
        artist: d.artist,
        album: d.album,
        durationMs: d.duration_ms,
        source: "local" as const,
        ref: d.path,
      })),
    );
  };

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-[70] flex items-center justify-center bg-black/55 backdrop-blur-sm"
      onMouseDown={() => setOpen(false)}
    >
      <div
        className="max-h-[80vh] w-full max-w-lg overflow-auto rounded-2xl border border-white/10 bg-[var(--lunaria-surface)] p-5"
        onMouseDown={(e) => e.stopPropagation()}
      >
        <div className="mb-4 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-semibold">Settings</h2>
            <p className="text-xs text-[var(--lunaria-text-muted)]">Lunaria Desktop v3.0.2</p>
          </div>
          <button type="button" onClick={() => setOpen(false)} className="rounded-lg p-1 hover:bg-white/10">
            <X className="size-5" />
          </button>
        </div>

        <section className="mb-6">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            Wi‑Fi Sync
          </h3>
          <button
            type="button"
            onClick={() => {
              setOpen(false);
              setSyncModalOpen(true);
            }}
            className="inline-flex w-full items-center justify-center gap-2 rounded-xl border border-[color-mix(in_srgb,var(--lunaria-secondary)_40%,transparent)] bg-white/5 px-3 py-2.5 text-sm font-medium hover:bg-white/10"
          >
            <Wifi className="size-4 text-[var(--lunaria-secondary)]" />
            Pair phone / show QR & PIN
          </button>
        </section>

        <section className="mb-6">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            Local music folder
          </h3>
          <p className="mb-2 truncate text-xs text-[var(--lunaria-text-muted)]">
            {localFolder ?? "No folder selected"}
          </p>
          <button
            type="button"
            onClick={() => void pickLocalFolder()}
            className="inline-flex items-center gap-2 rounded-lg border border-white/10 px-3 py-1.5 text-xs hover:bg-white/10"
          >
            <FolderOpen className="size-3.5" />
            {localFolder ? "Change folder" : "Choose music folder"}
          </button>
        </section>

        <section className="mb-6">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            Online tools & downloads
          </h3>
          <ToolsStatusPanel tools={tools} onRefresh={() => void checkOnlineTools().then(setOnlineTools)} />
          <label className="mt-3 block text-xs text-[var(--lunaria-text-muted)]">Download folder (.mp3)</label>
          <div className="mt-1 flex gap-2">
            <input
              value={downloadDir ?? ""}
              onChange={(e) => setDownloadDir(e.target.value || null)}
              className="flex-1 rounded-lg border border-white/10 bg-white/5 px-2 py-1.5 text-xs"
            />
            <button
              type="button"
              onClick={() => void getDefaultDownloadDir().then(setDownloadDir)}
              className="rounded-lg border border-white/10 px-2 text-xs"
            >
              Default
            </button>
          </div>
        </section>

        <section className="mb-6">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            Midnight & Neon themes
          </h3>
          <div className="grid grid-cols-2 gap-2">
            {themePresets.map((p) => (
              <button
                key={p.id}
                type="button"
                onClick={() => applyTheme(p.id as LunariaPaletteId)}
                className={`rounded-xl border px-3 py-2 text-left text-sm transition ${
                  paletteId === p.id
                    ? "border-[var(--lunaria-secondary)] bg-white/10"
                    : "border-white/10 hover:border-white/20"
                }`}
              >
                <div className="mb-1 flex gap-1">
                  <span className="size-2 rounded-full" style={{ background: p.primaryGlow }} />
                  <span className="size-2 rounded-full" style={{ background: p.secondaryAccent }} />
                </div>
                <div className="font-medium">{p.title}</div>
              </button>
            ))}
          </div>
        </section>

        <section className="mb-6">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            Visualizer style
          </h3>
          <div className="space-y-2">
            {visualizerStyles.map((v) => (
              <button
                key={v.id}
                type="button"
                onClick={() => setVisualizerStyle(v.id as VisualizerStyleId)}
                className={`w-full rounded-xl border px-3 py-2 text-left text-sm ${
                  visualizerStyle === v.id ? "border-[var(--lunaria-primary)] bg-white/5" : "border-white/10"
                }`}
              >
                <div className="font-medium">{v.title}</div>
                <div className="text-xs text-[var(--lunaria-text-muted)]">{v.description}</div>
              </button>
            ))}
          </div>
        </section>

        <section>
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            About
          </h3>
          <div className="rounded-xl border border-white/10 bg-white/5 p-4 text-center text-sm">
            <p className="font-semibold">Lunaria Desktop</p>
            <p className="mt-1 text-xs text-[var(--lunaria-text-muted)]">Version 3.1.2 · Midnight &amp; Neon</p>
            <p className="mt-2 text-[10px] text-[var(--lunaria-text-muted)]">© 2026 DRAGONzEMP</p>
            <button
              type="button"
              onClick={() => void openUrl(PORTFOLIO_URL)}
              className="mt-3 text-xs font-medium text-[var(--lunaria-secondary)] underline-offset-2 hover:underline"
            >
              Created by DRAGONzEMP / Portfolio
            </button>
          </div>
        </section>
      </div>
    </div>
  );
}

function ToolsStatusPanel({
  tools,
  onRefresh,
}: {
  tools: ReturnType<typeof useAppStore.getState>["onlineTools"];
  onRefresh: () => void;
}) {
  return (
    <div className="rounded-lg border border-white/10 bg-white/5 p-3 text-xs">
      <div className="mb-2 flex items-center justify-between">
        <span>yt-dlp / ffmpeg status</span>
        <button type="button" onClick={onRefresh} className="inline-flex items-center gap-1 hover:text-[var(--lunaria-secondary)]">
          <RefreshCw className="size-3.5" /> Refresh
        </button>
      </div>
      {!tools ? (
        <p className="text-[var(--lunaria-text-muted)]">Checking…</p>
      ) : (
        <ul className="space-y-1 text-[var(--lunaria-text-muted)]">
          <li>yt-dlp: {tools.ytdlp.available ? tools.ytdlp.path : "not found"}</li>
          <li>ffmpeg: {tools.ffmpeg.available ? tools.ffmpeg.path : "not found"}</li>
        </ul>
      )}
    </div>
  );
}
