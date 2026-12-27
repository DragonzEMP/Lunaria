import { useEffect } from "react";
import { useAppStore } from "../store/useAppStore";

export function useGlobalShortcuts(): void {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        useAppStore.getState().setCommandPaletteOpen(true);
      }
      if (e.key === "Escape") {
        const s = useAppStore.getState();
        if (s.commandPaletteOpen) s.setCommandPaletteOpen(false);
        else if (s.syncModalOpen) s.setSyncModalOpen(false);
        else if (s.nowPlayingOpen) s.setNowPlayingOpen(false);
        else if (s.settingsOpen) s.setSettingsOpen(false);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);
}