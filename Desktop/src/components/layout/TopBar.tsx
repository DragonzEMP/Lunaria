import { ChevronLeft, ChevronRight, Search, Settings, Wifi } from "lucide-react";
import { useAppStore } from "../../store/useAppStore";

export function TopBar() {
  const mode = useAppStore((s) => s.mode);
  const setMode = useAppStore((s) => s.setMode);
  const navBack = useAppStore((s) => s.navBack);
  const navForward = useAppStore((s) => s.navForward);
  const setCommandPaletteOpen = useAppStore((s) => s.setCommandPaletteOpen);
  const setSyncModalOpen = useAppStore((s) => s.setSyncModalOpen);
  const setSettingsOpen = useAppStore((s) => s.setSettingsOpen);

  return (
    <header className="flex h-14 shrink-0 items-center gap-3 border-b border-white/5 px-4">
      <div className="flex items-center gap-1">
        <IconBtn label="Back" onClick={navBack}>
          <ChevronLeft className="size-5" />
        </IconBtn>
        <IconBtn label="Forward" onClick={navForward}>
          <ChevronRight className="size-5" />
        </IconBtn>
      </div>

      <button
        type="button"
        onClick={() => setCommandPaletteOpen(true)}
        className="flex h-9 max-w-xl flex-1 items-center gap-2 rounded-full border border-white/10 bg-[var(--lunaria-surface-variant)]/80 px-4 text-sm text-[var(--lunaria-text-muted)] transition hover:border-[color-mix(in_srgb,var(--lunaria-primary)_40%,transparent)]"
      >
        <Search className="size-4" />
        <span className="flex-1 text-left">Search Lunaria…</span>
        <kbd className="rounded border border-white/10 px-1.5 text-[10px]">Ctrl K</kbd>
      </button>

      <div className="flex items-center gap-2">
        <div className="flex rounded-full border border-white/10 bg-[var(--lunaria-surface-variant)] p-0.5 text-xs font-medium">
          <ModePill active={mode === "online"} onClick={() => setMode("online")}>
            Online
          </ModePill>
          <ModePill active={mode === "local"} onClick={() => setMode("local")}>
            Offline / Local
          </ModePill>
        </div>

        <button
          type="button"
          onClick={() => setSyncModalOpen(true)}
          className="relative grid size-9 place-items-center rounded-full border border-white/10 hover:bg-white/5"
          title="Wi‑Fi Sync"
        >
          <Wifi className="size-4 text-[var(--lunaria-secondary)]" />
          <span className="absolute right-1 top-1 size-2 rounded-full bg-emerald-400" />
        </button>

        <button
          type="button"
          onClick={() => setSettingsOpen(true)}
          className="inline-flex h-9 items-center gap-2 rounded-full border border-white/10 px-3 text-sm font-medium text-[var(--lunaria-text)] hover:bg-white/5"
          title="Themes, visualizer, folders & Wi‑Fi Sync"
        >
          <Settings className="size-4 text-[var(--lunaria-primary)]" />
          Settings
        </button>
      </div>
    </header>
  );
}

function ModePill({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`rounded-full px-3 py-1.5 transition ${
        active
          ? "bg-[linear-gradient(90deg,color-mix(in_srgb,var(--lunaria-primary)_85%,#000),color-mix(in_srgb,var(--lunaria-secondary)_55%,#000))] text-white shadow-[0_0_16px_color-mix(in_srgb,var(--lunaria-primary)_35%,transparent)]"
          : "text-[var(--lunaria-text-muted)] hover:text-[var(--lunaria-text)]"
      }`}
    >
      {children}
    </button>
  );
}

function IconBtn({
  children,
  onClick,
  label,
}: {
  children: React.ReactNode;
  onClick: () => void;
  label: string;
}) {
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className="grid size-8 place-items-center rounded-full text-[var(--lunaria-text-muted)] hover:bg-white/5 hover:text-[var(--lunaria-text)]"
    >
      {children}
    </button>
  );
}