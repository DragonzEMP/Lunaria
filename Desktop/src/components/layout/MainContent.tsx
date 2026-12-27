import { memo } from "react";
import { useAppStore } from "../../store/useAppStore";
import { LocalLibraryView } from "../views/LocalLibraryView";
import { OnlineHomeView } from "../views/OnlineHomeView";
import { OnlineSavedView } from "../views/OnlinePlaceholderViews";
import { OnlinePlaylistsView } from "../views/OnlinePlaylistsView";
import { OnlineSearchView } from "../views/OnlineSearchView";

export const MainContent = memo(function MainContent() {
  const mode = useAppStore((s) => s.mode);
  const onlineNav = useAppStore((s) => s.onlineNav);

  if (mode === "local") return <LocalLibraryView />;

  switch (onlineNav) {
    case "search":
      return <OnlineSearchView />;
    case "saved":
      return <OnlineSavedView />;
    case "playlists":
      return <OnlinePlaylistsView />;
    default:
      return <OnlineHomeView />;
  }
});