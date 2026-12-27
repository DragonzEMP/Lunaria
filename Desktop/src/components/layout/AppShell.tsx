import { listen } from "@tauri-apps/api/event";
import { useEffect } from "react";
import { checkOnlineTools, getDefaultDownloadDir } from "../../services/onlineApi";
import { usePlayback } from "../../hooks/usePlayback";
import { useGlobalShortcuts } from "../../hooks/useGlobalShortcuts";
import { useLyrics } from "../../hooks/useLyrics";
import { useAutoRescan } from "../../hooks/useAutoRescan";
import { useMiniPlayerBridgeMain } from "../../hooks/useMiniPlayerBridge";
import { useRemoteBridge } from "../../hooks/useRemoteBridge";
import { useRemoteSnapshot } from "../../hooks/useRemoteSnapshot";
import { useSyncBridge } from "../../hooks/useSyncBridge";
import { CommandPalette } from "../modals/CommandPalette";
import { EqModal } from "../modals/EqModal";
import { SettingsModal } from "../modals/SettingsModal";
import { WifiSyncModal } from "../modals/WifiSyncModal";
import { TrackContextMenu } from "../ui/TrackContextMenu";
import { Toast } from "../ui/Toast";
import { MainContent } from "./MainContent";
import { NowPlayingOverlay } from "./NowPlayingOverlay";
import { PlayerBar } from "./PlayerBar";
import { RightPanel } from "./RightPanel";
import { Sidebar } from "./Sidebar";
import { TopBar } from "./TopBar";
import { useAppStore } from "../../store/useAppStore";

export function AppShell() {
  usePlayback();
  useGlobalShortcuts();
  useLyrics();
  useAutoRescan();
  useMiniPlayerBridgeMain();
  useSyncBridge();
  useRemoteBridge();
  useRemoteSnapshot();

  useEffect(() => {
    void checkOnlineTools().then(useAppStore.getState().setOnlineTools);
    const s = useAppStore.getState();
    if (!s.downloadDir) {
      void getDefaultDownloadDir().then((dir) => useAppStore.getState().setDownloadDir(dir));
    }
  }, []);

  useEffect(() => {
    const unsubs: (() => void)[] = [];
    void listen<{ message: string; done: boolean; error: boolean }>("download-progress", (e) => {
      if (e.payload.message) useAppStore.getState().setToast(e.payload.message);
    }).then((u) => unsubs.push(u));
    return () => unsubs.forEach((u) => u());
  }, []);

  return (
    <div className="flex h-full flex-col overflow-hidden">
      <div className="flex min-h-0 flex-1">
        <Sidebar />
        <div className="flex min-w-0 flex-1 flex-col">
          <TopBar />
          <main className="lunaria-scroll min-h-0 flex-1 overflow-auto bg-[radial-gradient(ellipse_at_top,var(--lunaria-surface)_0%,var(--lunaria-bg)_55%)]">
            <MainContent />
          </main>
        </div>
        <RightPanel />
      </div>
      <PlayerBar />
      <NowPlayingOverlay />
      <CommandPalette />
      <WifiSyncModal />
      <SettingsModal />
      <EqModal />
      <TrackContextMenu />
      <Toast />
    </div>
  );
}