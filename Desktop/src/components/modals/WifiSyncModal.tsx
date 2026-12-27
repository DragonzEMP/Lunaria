import { invoke } from "@tauri-apps/api/core";
import { Power, RefreshCw, RefreshCcw, Wifi } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import { useCallback, useEffect, useState } from "react";
import { publishSyncDocumentToBackend } from "../../hooks/useSyncBridge";
import { useAppStore } from "../../store/useAppStore";

interface SyncInfo {
  local_ip: string | null;
  pairing_pin: string;
  port: number;
  endpoint: string;
  qr_payload: string;
  server_running: boolean;
  device_id: string;
  last_synced_at: string | null;
  paired_device_name: string | null;
}

export function WifiSyncModal() {
  const open = useAppStore((s) => s.syncModalOpen);
  const setOpen = useAppStore((s) => s.setSyncModalOpen);
  const [info, setInfo] = useState<SyncInfo | null>(null);
  const [loading, setLoading] = useState(false);

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      await publishSyncDocumentToBackend();
      const data = await invoke<SyncInfo>("get_sync_info");
      setInfo(data);
    } catch {
      setInfo(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (open) void refresh();
    const t = open ? setInterval(() => void refresh(), 4000) : undefined;
    return () => {
      if (t) clearInterval(t);
    };
  }, [open, refresh]);

  if (!open) return null;

  const listening =
    info?.server_running && info.local_ip
      ? `Listening on ${info.local_ip}:${info.port}`
      : info?.server_running
        ? `Listening on port ${info?.port ?? 4786}`
        : "Server stopped";

  return (
    <div
      className="fixed inset-0 z-[75] flex items-center justify-center bg-black/65 backdrop-blur-sm"
      onMouseDown={() => setOpen(false)}
    >
      <div
        className="w-full max-w-md rounded-2xl border border-[color-mix(in_srgb,var(--lunaria-secondary)_35%,transparent)] bg-[var(--lunaria-surface)] p-6 shadow-2xl"
        onMouseDown={(e) => e.stopPropagation()}
      >
        <div className="mb-4 flex items-center gap-3">
          <div className="relative grid size-10 place-items-center rounded-xl bg-[var(--lunaria-surface-variant)]">
            <Wifi className="size-5 text-[var(--lunaria-secondary)]" />
            <span
              className={`absolute -right-0.5 -top-0.5 size-2.5 rounded-full shadow-[0_0_8px_#34d399] ${info?.server_running ? "bg-emerald-400" : "bg-amber-500"}`}
            />
          </div>
          <div>
            <h2 className="text-lg font-semibold">Wi‑Fi Sync</h2>
            <p className="text-xs text-[var(--lunaria-text-muted)]">{listening}</p>
          </div>
        </div>

        <div className="flex flex-col items-center gap-4 rounded-xl bg-[var(--lunaria-surface-variant)]/60 p-4">
          <div className="rounded-xl bg-white p-3">
            <QRCodeSVG value={info?.qr_payload ?? "lunaria://sync-pending"} size={168} level="M" />
          </div>
          <div className="text-center">
            <div className="text-xs uppercase tracking-widest text-[var(--lunaria-text-muted)]">Pairing PIN</div>
            <div className="font-mono text-3xl font-bold tracking-[0.35em] text-[var(--lunaria-secondary)]">
              {info?.pairing_pin ?? "····"}
            </div>
          </div>
          <SyncMeta info={info} />
        </div>

        <div className="mt-5 grid grid-cols-2 gap-2">
          <button
            type="button"
            onClick={() => void invoke<string>("rotate_pairing_pin").then(() => refresh())}
            className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm hover:bg-white/10"
          >
            <RefreshCw className={`size-4 ${loading ? "animate-spin" : ""}`} />
            New PIN
          </button>
          <button
            type="button"
            onClick={() => void invoke("sync_now_desktop").then(() => refresh())}
            className="inline-flex items-center justify-center gap-2 rounded-xl border border-[var(--lunaria-secondary)]/40 bg-[var(--lunaria-secondary)]/10 px-3 py-2 text-sm"
          >
            <RefreshCcw className="size-4" />
            Sync Now
          </button>
          <button
            type="button"
            onClick={() =>
              void (info?.server_running
                ? invoke("stop_sync_server_cmd").then(() => refresh())
                : invoke<number>("start_sync_server_cmd").then(() => refresh()))
            }
            className="col-span-2 inline-flex items-center justify-center gap-2 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm"
          >
            <Power className="size-4" />
            {info?.server_running ? "Stop Server" : "Start Server"}
          </button>
          <button
            type="button"
            onClick={() => setOpen(false)}
            className="col-span-2 rounded-xl bg-[linear-gradient(90deg,var(--lunaria-primary),var(--lunaria-secondary))] px-3 py-2 text-sm font-medium text-[#080A15]"
          >
            Done
          </button>
        </div>
      </div>
    </div>
  );
}

function SyncMeta({ info }: { info: SyncInfo | null }) {
  return (
    <div className="w-full text-center text-xs text-[var(--lunaria-text-muted)]">
      Endpoint: <span className="text-[var(--lunaria-text)]">{info?.endpoint ?? "Detecting…"}</span>
      <br />
      {info?.paired_device_name ? <>Paired: {info.paired_device_name}</> : "No phone paired yet"}
      <br />
      {info?.last_synced_at ? <>Last sync: {new Date(info.last_synced_at).toLocaleString()}</> : "Last sync: —"}
    </div>
  );
}