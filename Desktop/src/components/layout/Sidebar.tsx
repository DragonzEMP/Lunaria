import { Folder, Grid3X3, Heart, Home, ListMusic, Mic2, Plus, Search, Settings, User } from "lucide-react";
import { useState } from "react";
import { useAppStore, type LocalNav, type OnlineNav } from "../../store/useAppStore";

const onlineItems: { id: OnlineNav; label: string; icon: typeof Home }[] = [
  { id: "home", label: "Home", icon: Home },
  { id: "search", label: "Search", icon: Search },
  { id: "saved", label: "Saved", icon: Heart },
  { id: "playlists", label: "Playlists", icon: ListMusic },
];

const localItems: { id: LocalNav; label: string; icon: typeof Home }[] = [
  { id: "library", label: "Library", icon: Grid3X3 },
  { id: "albums", label: "Albums", icon: ListMusic },
  { id: "artists", label: "Artists", icon: Mic2 },
  { id: "folders", label: "Folders", icon: Folder },
];

export function Sidebar() {
  const mode = useAppStore((s) => s.mode);
  const onlineNav = useAppStore((s) => s.onlineNav);
  const localNav = useAppStore((s) => s.localNav);
  const setOnlineNav = useAppStore((s) => s.setOnlineNav);
  const setLocalNav = useAppStore((s) => s.setLocalNav);
  const playlists = useAppStore((s) => s.playlists);
  const createPlaylist = useAppStore((s) => s.createPlaylist);
  const [draftName, setDraftName] = useState("");

  return (
    <aside className="flex w-[260px] shrink-0 flex-col border-r border-white/5 bg-[color-mix(in_srgb,var(--lunaria-deep)_40%,var(--lunaria-bg))]">
      <div className="border-b border-white/5 px-5 py-5">
        <div className="neon-glow-text text-2xl font-bold tracking-tight">Lunaria</div>
        <div className="text-xs font-medium text-[var(--lunaria-secondary)]">Midnight & Neon</div>
        <div className="mt-2 h-0.5 w-12 rounded-full bg-[linear-gradient(90deg,var(--lunaria-primary),var(--lunaria-secondary))]" />
      </div>

      <nav className="flex flex-col gap-0.5 p-3">
        {(mode === "online" ? onlineItems : localItems).map((item) => {
          const active = mode === "online" ? onlineNav === item.id : localNav === item.id;
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => (mode === "online" ? setOnlineNav(item.id as OnlineNav) : setLocalNav(item.id as LocalNav))}
              className={`flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${
                active
                  ? "bg-white/10 text-[var(--lunaria-text)]"
                  : "text-[var(--lunaria-text-muted)] hover:bg-white/5 hover:text-[var(--lunaria-text)]"
              }`}
            >
              <Icon className={`size-5 ${active ? "text-[var(--lunaria-secondary)]" : ""}`} />
              {item.label}
            </button>
          );
        })}
      </nav>

      <div className="mt-2 flex items-center justify-between px-5 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
        <span>Your Playlists</span>
        <button
          type="button"
          title="Create playlist"
          onClick={() => {
            const name = draftName.trim() || `Neon Mix ${playlists.length + 1}`;
            createPlaylist(name);
            setDraftName("");
          }}
          className="rounded-md p-1 hover:bg-white/10"
        >
          <Plus className="size-4" />
        </button>
      </div>

      <div className="lunaria-scroll flex-1 overflow-auto px-3 pb-3">
        <div className="mb-2 px-2">
          <input
            value={draftName}
            onChange={(e) => setDraftName(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                const name = draftName.trim() || `Neon Mix ${playlists.length + 1}`;
                createPlaylist(name);
                setDraftName("");
              }
            }}
            placeholder="+ Create playlist"
            className="w-full rounded-lg border border-white/10 bg-white/5 px-2 py-1.5 text-xs outline-none focus:border-[var(--lunaria-primary)]"
          />
        </div>
        {playlists.length === 0 ? (
          <p className="px-3 py-2 text-xs text-[var(--lunaria-text-muted)]">No playlists yet</p>
        ) : (
          playlists.map((p) => (
            <button
              key={p.id}
              type="button"
              onClick={() => {
                useAppStore.getState().setMode("online");
                useAppStore.getState().setOnlineNav("playlists");
              }}
              className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm text-[var(--lunaria-text-muted)] hover:bg-white/5 hover:text-[var(--lunaria-text)]"
            >
              <User className="size-4 shrink-0 opacity-60" />
              <span className="truncate">{p.name}</span>
            </button>
          ))
        )}
      </div>

      <div className="border-t border-white/5 p-3">
        <button
          type="button"
          onClick={() => useAppStore.getState().setSettingsOpen(true)}
          className="flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-semibold text-[var(--lunaria-text)] transition hover:bg-white/10"
        >
          <Settings className="size-5 text-[var(--lunaria-secondary)]" />
          Settings
        </button>
      </div>
    </aside>
  );
}