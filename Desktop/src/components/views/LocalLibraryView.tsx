import type { Track } from "@lunaria/core";
import { invoke } from "@tauri-apps/api/core";
import { FolderOpen, Music, Play } from "lucide-react";
import { useAppStore } from "../../store/useAppStore";
import { formatDuration } from "../../utils/format";

interface ScannedTrackDto {
  id: string;
  path: string;
  title: string;
  artist: string;
  album: string;
  duration_ms: number;
}

function dtoToTrack(d: ScannedTrackDto): Track {
  return {
    id: d.id,
    title: d.title,
    artist: d.artist,
    album: d.album,
    durationMs: d.duration_ms,
    source: "local",
    ref: d.path,
  };
}

export function LocalLibraryView() {
  const localNav = useAppStore((s) => s.localNav);
  const localFolder = useAppStore((s) => s.localFolder);
  const localTracks = useAppStore((s) => s.localTracks);
  const setLocalFolder = useAppStore((s) => s.setLocalFolder);
  const setLocalTracks = useAppStore((s) => s.setLocalTracks);
  const playTrack = useAppStore((s) => s.playTrack);
  const openContextMenu = useAppStore((s) => s.openContextMenu);
  const currentId = useAppStore((s) => s.currentTrack?.id);

  const pickFolder = async () => {
    const path = await invoke<string | null>("pick_music_folder");
    if (!path) return;
    setLocalFolder(path);
    const scanned = await invoke<ScannedTrackDto[]>("scan_music_directory", { path });
    setLocalTracks(scanned.map(dtoToTrack));
  };

  const groupedAlbums = groupBy(localTracks, (t) => t.album);
  const groupedArtists = groupBy(localTracks, (t) => t.artist);

  const title =
    localNav === "library"
      ? "Library"
      : localNav === "albums"
        ? "Albums"
        : localNav === "artists"
          ? "Artists"
          : "Folders";

  return (
    <div className="flex h-full flex-col p-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold">{title}</h1>
          {localFolder ? (
            <p className="max-w-xl truncate text-xs text-[var(--lunaria-text-muted)]">{localFolder}</p>
          ) : null}
        </div>
        <button
          type="button"
          onClick={() => void pickFolder()}
          className="inline-flex items-center gap-2 rounded-full bg-[linear-gradient(90deg,var(--lunaria-primary),var(--lunaria-secondary))] px-4 py-2 text-sm font-semibold text-[#080A15]"
        >
          <FolderOpen className="size-4" />
          {localTracks.length > 0 ? "Rescan folder" : "Choose music folder"}
        </button>
      </div>

      {localTracks.length === 0 ? (
        <div className="flex flex-1 flex-col items-center justify-center gap-3 text-[var(--lunaria-text-muted)]">
          <Music className="size-12 opacity-40" />
          <p>Select a music folder to scan .mp3, .flac, .m4a, .wav</p>
        </div>
      ) : localNav === "library" ? (
        <div className="mt-4 flex-1 overflow-auto rounded-xl border border-white/5">
          <table className="w-full text-left text-sm">
            <thead className="sticky top-0 bg-[var(--lunaria-surface)] text-xs uppercase text-[var(--lunaria-text-muted)]">
              <tr>
                <th className="px-4 py-2 font-medium">#</th>
                <th className="px-4 py-2 font-medium">Title</th>
                <th className="px-4 py-2 font-medium">Album</th>
                <th className="px-4 py-2 font-medium">Duration</th>
                <th className="px-2 py-2" />
              </tr>
            </thead>
            <tbody>
              {localTracks.map((t, i) => (
                <tr
                  key={t.id}
                  className={`cursor-pointer border-t border-white/5 hover:bg-white/5 ${currentId === t.id ? "bg-white/5" : ""}`}
                  onClick={() => playTrack(t, localTracks)}
                  onContextMenu={(e) => {
                    e.preventDefault();
                    openContextMenu(e.clientX, e.clientY, t);
                  }}
                >
                  <td className="px-4 py-2 text-[var(--lunaria-text-muted)]">{i + 1}</td>
                  <td className="px-4 py-2">
                    <div className="font-medium">{t.title}</div>
                    <div className="text-xs text-[var(--lunaria-text-muted)]">{t.artist}</div>
                  </td>
                  <td className="px-4 py-2 text-[var(--lunaria-text-muted)]">{t.album}</td>
                  <td className="px-4 py-2 text-[var(--lunaria-text-muted)]">
                    {formatDuration(t.durationMs / 1000)}
                  </td>
                  <td className="px-2 py-2">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        playTrack(t, localTracks);
                      }}
                      className="grid size-8 place-items-center rounded-full hover:bg-[var(--lunaria-primary)]/20"
                    >
                      <Play className="size-4" />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : localNav === "albums" ? (
        <GroupGrid groups={groupedAlbums} onPlay={(tracks) => playTrack(tracks[0], tracks)} />
      ) : localNav === "artists" ? (
        <GroupGrid groups={groupedArtists} onPlay={(tracks) => playTrack(tracks[0], tracks)} />
      ) : (
        <div className="mt-4 rounded-xl border border-dashed border-white/10 p-6 text-sm text-[var(--lunaria-text-muted)]">
          Watching folder: <span className="text-[var(--lunaria-text)]">{localFolder}</span>
        </div>
      )}
    </div>
  );
}

function GroupGrid({
  groups,
  onPlay,
}: {
  groups: Map<string, Track[]>;
  onPlay: (tracks: Track[]) => void;
}) {
  return (
    <div className="mt-4 grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-4">
      {[...groups.entries()].map(([name, tracks]) => (
        <button
          key={name}
          type="button"
          onClick={() => onPlay(tracks)}
          className="rounded-xl bg-[var(--lunaria-surface-variant)]/60 p-4 text-left hover:bg-white/5"
        >
          <div className="mb-8 aspect-square w-full rounded-lg bg-[linear-gradient(135deg,var(--lunaria-primary),var(--lunaria-deep))] opacity-80" />
          <div className="truncate font-semibold">{name}</div>
          <div className="text-xs text-[var(--lunaria-text-muted)]">{tracks.length} tracks</div>
        </button>
      ))}
    </div>
  );
}

function groupBy<T>(items: T[], keyFn: (item: T) => string): Map<string, T[]> {
  const map = new Map<string, T[]>();
  for (const item of items) {
    const k = keyFn(item) || "Unknown";
    if (!map.has(k)) map.set(k, []);
    map.get(k)!.push(item);
  }
  return map;
}