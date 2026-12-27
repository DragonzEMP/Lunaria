import { invoke } from "@tauri-apps/api/core";
import { useAppStore } from "../../store/useAppStore";
import { downloadTrackMp3, getDefaultDownloadDir } from "../../services/onlineApi";

export function TrackContextMenu() {
  const menu = useAppStore((s) => s.contextMenu);
  const close = useAppStore((s) => s.closeContextMenu);
  const playTrack = useAppStore((s) => s.playTrack);
  const queuePlayNext = useAppStore((s) => s.queuePlayNext);
  const queueAdd = useAppStore((s) => s.queueAdd);
  const toggleSave = useAppStore((s) => s.toggleSaveOnline);
  const playlists = useAppStore((s) => s.playlists);
  const addToPlaylist = useAppStore((s) => s.addTrackToPlaylist);
  const downloadDir = useAppStore((s) => s.downloadDir);
  const setToast = useAppStore((s) => s.setToast);
  const localFolder = useAppStore((s) => s.localFolder);
  const setLocalTracks = useAppStore((s) => s.setLocalTracks);

  if (!menu.open || !menu.track) return null;
  const track = menu.track;

  const rescanIfMusicFolder = async () => {
    const music = localFolder ?? (await getDefaultDownloadDir());
    try {
      type Row = { id: string; path: string; title: string; artist: string; album: string; duration_ms: number };
      const rows = await invoke<Row[]>("scan_music_directory", { path: music });
      setLocalTracks(
        rows.map((d) => ({
          id: d.id,
          title: d.title,
          artist: d.artist,
          album: d.album,
          durationMs: d.duration_ms,
          source: "local",
          ref: d.path,
        })),
      );
    } catch {
      /* optional */
    }
  };

  const onDownload = async () => {
    close();
    const dir = downloadDir ?? (await getDefaultDownloadDir());
    if (track.source !== "online") return;
    setToast("Downloading…");
    try {
      await downloadTrackMp3(track, dir);
      setToast(`Saved to ${dir}`);
      await rescanIfMusicFolder();
    } catch (e) {
      setToast(e instanceof Error ? e.message : String(e));
    }
  };

  const items = [
    { label: "Play", action: () => playTrack(track) },
    { label: "Play Next", action: () => queuePlayNext(track) },
    { label: "Add to Queue", action: () => queueAdd(track) },
    ...(track.source === "online"
      ? [
          { label: "Save / Like", action: () => toggleSave(track) },
          { label: "Download .mp3", action: () => void onDownload() },
        ]
      : []),
    {
      label: "Copy title",
      action: () => void navigator.clipboard.writeText(`${track.title} — ${track.artist}`),
    },
  ];

  return (
    <>
      <div className="fixed inset-0 z-[65]" onClick={close} onContextMenu={(e) => e.preventDefault()} />
      <div
        className="fixed z-[66] min-w-48 rounded-xl border border-white/10 bg-[var(--lunaria-surface-variant)] py-1 shadow-2xl"
        style={{ left: menu.x, top: menu.y }}
      >
        {items.map((item) => (
          <button
            key={item.label}
            type="button"
            className="block w-full px-3 py-2 text-left text-sm hover:bg-white/10"
            onClick={() => {
              item.action();
              close();
            }}
          >
            {item.label}
          </button>
        ))}
        {track.source === "online" && playlists.length > 0 ? (
          <div className="border-t border-white/10 px-3 py-2">
            <div className="mb-1 text-[10px] uppercase text-[var(--lunaria-text-muted)]">Add to playlist</div>
            {playlists.slice(0, 6).map((p) => (
              <button
                key={p.id}
                type="button"
                className="block w-full py-1 text-left text-xs hover:text-[var(--lunaria-secondary)]"
                onClick={() => {
                  addToPlaylist(p.id, track);
                  close();
                }}
              >
                {p.name}
              </button>
            ))}
          </div>
        ) : null}
      </div>
    </>
  );
}