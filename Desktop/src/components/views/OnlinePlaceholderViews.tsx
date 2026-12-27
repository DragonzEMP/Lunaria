import { useState } from "react";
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

export function OnlineSavedView() {
  const saved = useAppStore((s) => s.savedOnline);
  const playTrack = useAppStore((s) => s.playTrack);
  const openContextMenu = useAppStore((s) => s.openContextMenu);
  const downloadDir = useAppStore((s) => s.downloadDir);
  const setDownloadDir = useAppStore((s) => s.setDownloadDir);
  const setToast = useAppStore((s) => s.setToast);
  const [downloading, setDownloading] = useState(false);

  const playAll = () => {
    if (!saved.length) return;
    playTrack(saved[0], saved);
  };

  const shufflePlay = () => {
    if (!saved.length) return;
    const shuffled = shuffleTracks(saved);
    playTrack(shuffled[0], shuffled);
  };

  const downloadAll = async () => {
    if (!saved.length || downloading) return;
    setDownloading(true);
    try {
      let dir = downloadDir ?? (await getDefaultDownloadDir());
      if (!downloadDir) setDownloadDir(dir);
      for (const t of saved) {
        setToast(`Downloading ${t.title}…`);
        await downloadTrackMp3(t, dir);
      }
      setToast("Saved collection downloaded.");
    } catch (e) {
      setToast(e instanceof Error ? e.message : "Download failed");
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="lunaria-scroll p-6 pb-10">
      <CollectionHero
        title="Liked Songs"
        subtitle={`${saved.length} saved track${saved.length === 1 ? "" : "s"} · Your personal neon vault`}
        tracks={saved}
        onPlayAll={playAll}
        onShuffle={shufflePlay}
        onDownloadAll={() => void downloadAll()}
        downloading={downloading}
      />
      {saved.length === 0 ? (
        <p className="text-sm text-[var(--lunaria-text-muted)]">Heart tracks from Home or Search to fill this collection.</p>
      ) : (
        <ul className="space-y-1">
          {saved.map((t) => (
            <li key={t.id}>
              <SearchResultRow track={t} onPlay={() => playTrack(t, saved)} onContext={openContextMenu} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}