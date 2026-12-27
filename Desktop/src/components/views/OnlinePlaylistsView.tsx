import type { Playlist, Track } from "@lunaria/core";
import { ListMusic, Pencil, Trash2 } from "lucide-react";
import { useMemo, useState } from "react";
import { CollectionHero, SearchResultRow } from "../ui/OnlineUi";
import { downloadTrackMp3, getDefaultDownloadDir } from "../../services/onlineApi";
import { useAppStore } from "../../store/useAppStore";

function shuffleTracks<T>(items: T[]): T[] {
  const a = [...items];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

export function OnlinePlaylistsView() {
  const playlists = useAppStore((s) => s.playlists);
  const createPlaylist = useAppStore((s) => s.createPlaylist);
  const renamePlaylist = useAppStore((s) => s.renamePlaylist);
  const deletePlaylist = useAppStore((s) => s.deletePlaylist);
  const removeTrack = useAppStore((s) => s.removeTrackFromPlaylist);
  const reorder = useAppStore((s) => s.reorderPlaylistTrack);
  const playTrack = useAppStore((s) => s.playTrack);
  const openContextMenu = useAppStore((s) => s.openContextMenu);
  const downloadDir = useAppStore((s) => s.downloadDir);
  const setDownloadDir = useAppStore((s) => s.setDownloadDir);
  const setToast = useAppStore((s) => s.setToast);
  const [expanded, setExpanded] = useState<string | null>(null);
  const [name, setName] = useState("");
  const [downloading, setDownloading] = useState(false);

  const allTracks = useMemo(() => {
    const seen = new Set<string>();
    const out: Track[] = [];
    for (const p of playlists) {
      for (const t of p.tracks) {
        if (!seen.has(t.id)) {
          seen.add(t.id);
          out.push(t);
        }
      }
    }
    return out;
  }, [playlists]);

  const playAll = () => {
    if (!allTracks.length) return;
    playTrack(allTracks[0], allTracks);
  };

  const shuffleAll = () => {
    if (!allTracks.length) return;
    const shuffled = shuffleTracks(allTracks);
    playTrack(shuffled[0], shuffled);
  };

  const downloadAll = async () => {
    if (!allTracks.length || downloading) return;
    setDownloading(true);
    try {
      let dir = downloadDir ?? (await getDefaultDownloadDir());
      if (!downloadDir) setDownloadDir(dir);
      for (const t of allTracks) {
        setToast(`Downloading ${t.title}…`);
        await downloadTrackMp3(t, dir);
      }
      setToast("Playlist library downloaded.");
    } catch (e) {
      setToast(e instanceof Error ? e.message : "Download failed");
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="lunaria-scroll p-6 pb-10">
      <CollectionHero
        title="Your Playlists"
        subtitle={`${playlists.length} playlist${playlists.length === 1 ? "" : "s"} · ${allTracks.length} unique tracks`}
        tracks={allTracks}
        onPlayAll={playAll}
        onShuffle={shuffleAll}
        onDownloadAll={() => void downloadAll()}
        downloading={downloading}
      />

      <h1 className="mb-4 flex items-center gap-2 text-xl font-bold">
        <ListMusic className="size-5 text-[var(--lunaria-primary)]" /> Manage playlists
      </h1>
      <div className="mb-6 flex gap-2">
        <input
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="New playlist name"
          className="flex-1 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm outline-none focus:border-[var(--lunaria-primary)]"
        />
        <button
          type="button"
          onClick={() => {
            createPlaylist(name.trim() || `Neon Mix ${playlists.length + 1}`);
            setName("");
          }}
          className="rounded-xl bg-[var(--lunaria-primary)]/90 px-4 py-2 text-sm font-semibold shadow-lg hover:brightness-110"
        >
          Create
        </button>
      </div>

      {playlists.length === 0 ? (
        <p className="text-sm text-[var(--lunaria-text-muted)]">No playlists yet — create one above or from the sidebar.</p>
      ) : (
        <div className="space-y-4">
          {playlists.map((p) => (
            <PlaylistBlock
              key={p.id}
              playlist={p}
              expanded={expanded === p.id}
              onToggle={() => setExpanded(expanded === p.id ? null : p.id)}
              onRename={() => {
                const next = prompt("Rename playlist", p.name);
                if (next?.trim()) renamePlaylist(p.id, next.trim());
              }}
              onDelete={() => deletePlaylist(p.id)}
              onPlay={(t, list) => playTrack(t, list)}
              onContext={openContextMenu}
              onRemove={(trackId) => removeTrack(p.id, trackId)}
              onMoveUp={(idx) => idx > 0 && reorder(p.id, idx, idx - 1)}
              onMoveDown={(idx) => idx < p.tracks.length - 1 && reorder(p.id, idx, idx + 1)}
            />
          ))}
        </div>
      )}
    </div>
  );
}

function PlaylistBlock({
  playlist,
  expanded,
  onToggle,
  onRename,
  onDelete,
  onPlay,
  onContext,
  onRemove,
  onMoveUp,
  onMoveDown,
}: {
  playlist: Playlist;
  expanded: boolean;
  onToggle: () => void;
  onRename: () => void;
  onDelete: () => void;
  onPlay: (t: Track, list: Track[]) => void;
  onContext: (x: number, y: number, t: Track) => void;
  onRemove: (trackId: string) => void;
  onMoveUp: (idx: number) => void;
  onMoveDown: (idx: number) => void;
}) {
  return (
    <div className="overflow-hidden rounded-2xl border border-white/10 bg-[var(--lunaria-surface-variant)]/35">
      <div className="flex items-center justify-between gap-2 p-3">
        <button type="button" className="flex-1 text-left" onClick={onToggle}>
          <div className="font-semibold">{playlist.name}</div>
          <div className="text-xs text-[var(--lunaria-text-muted)]">{playlist.tracks.length} tracks</div>
        </button>
        <button type="button" aria-label="Rename" onClick={onRename} className="rounded p-1 hover:bg-white/10">
          <Pencil className="size-4 opacity-60" />
        </button>
        <button type="button" aria-label="Delete" onClick={onDelete} className="rounded p-1 hover:bg-white/10">
          <Trash2 className="size-4 text-red-300" />
        </button>
      </div>
      {expanded ? (
        <div className="border-t border-white/10 px-2 pb-3 pt-2">
          {playlist.tracks.length > 0 ? (
            <MiniPlaylistHero playlist={playlist} onPlay={(t) => onPlay(t, playlist.tracks)} />
          ) : null}
          <ul className="mt-2 space-y-1">
            {playlist.tracks.length === 0 ? (
              <li className="px-2 text-xs text-[var(--lunaria-text-muted)]">Add tracks via right-click on Search/Home.</li>
            ) : (
              playlist.tracks.map((t, idx) => (
                <li key={t.id} className="flex items-center gap-1">
                  <div className="flex flex-col text-[10px] text-[var(--lunaria-text-muted)]">
                    <button type="button" onClick={() => onMoveUp(idx)}>
                      ▲
                    </button>
                    <button type="button" onClick={() => onMoveDown(idx)}>
                      ▼
                    </button>
                  </div>
                  <div className="min-w-0 flex-1">
                    <SearchResultRow
                      track={t}
                      onPlay={() => onPlay(t, playlist.tracks)}
                      onContext={onContext}
                    />
                  </div>
                  <button type="button" onClick={() => onRemove(t.id)} className="px-2 text-xs text-red-300">
                    ✕
                  </button>
                </li>
              ))
            )}
          </ul>
        </div>
      ) : null}
    </div>
  );
}

function MiniPlaylistHero({ playlist, onPlay }: { playlist: Playlist; onPlay: (t: Track) => void }) {
  const playTrack = useAppStore((s) => s.playTrack);
  const tracks = playlist.tracks;
  return (
    <div className="rounded-xl bg-white/[0.03] p-3">
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => playTrack(tracks[0], tracks)}
          className="rounded-full bg-[var(--lunaria-secondary)] px-4 py-1.5 text-xs font-bold text-[#080A15]"
        >
          Play playlist
        </button>
        <button
          type="button"
          onClick={() => {
            const s = shuffleTracks(tracks);
            playTrack(s[0], s);
          }}
          className="rounded-full border border-white/15 px-3 py-1.5 text-xs font-semibold"
        >
          Shuffle
        </button>
        {tracks[0] ? (
          <button type="button" onClick={() => onPlay(tracks[0])} className="text-xs text-[var(--lunaria-text-muted)]">
            Preview first track
          </button>
        ) : null}
      </div>
    </div>
  );
}
