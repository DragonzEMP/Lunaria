import {
  applyEqPreset,
  computeAutoPreampGainDb,
  EQ_PRESET_NAMES,
  type EqState,
} from "@lunaria/core";
import { X } from "lucide-react";
import { audioEngine } from "../../audio/audioEngine";
import { useAppStore } from "../../store/useAppStore";

export function EqModal() {
  const open = useAppStore((s) => s.eqModalOpen);
  const setOpen = useAppStore((s) => s.setEqModalOpen);
  const eq = useAppStore((s) => s.eq);
  const setEq = useAppStore((s) => s.setEq);

  if (!open) return null;

  const auto = computeAutoPreampGainDb(eq);

  const update = (next: EqState) => {
    setEq(next);
    audioEngine.applyEq(next);
  };

  return (
    <div className="fixed inset-0 z-[72] flex items-center justify-center bg-black/60 backdrop-blur-sm" onMouseDown={() => setOpen(false)}>
      <div className="w-full max-w-2xl rounded-2xl border border-white/10 bg-[var(--lunaria-surface)] p-5" onMouseDown={(e) => e.stopPropagation()}>
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold">8-Band Equalizer</h2>
          <button type="button" onClick={() => setOpen(false)} className="rounded-lg p-1 hover:bg-white/10">
            <X className="size-5" />
          </button>
        </div>

        <div className="mb-4 flex flex-wrap gap-2">
          {EQ_PRESET_NAMES.map((preset) => (
            <button
              key={preset}
              type="button"
              onClick={() => update(applyEqPreset(eq, preset))}
              className={`rounded-full px-3 py-1 text-xs ${eq.preset === preset ? "bg-[var(--lunaria-primary)]/30 text-[var(--lunaria-secondary)]" : "bg-white/5"}`}
            >
              {preset}
            </button>
          ))}
        </div>

        <div className="flex items-end justify-between gap-2">
          {eq.bands.map((band) => (
            <div key={band.index} className="flex flex-1 flex-col items-center gap-2">
              <input
                type="range"
                min={-12}
                max={12}
                step={0.5}
                value={band.gainDb}
                className="h-32 w-full [writing-mode:vertical-lr] accent-[var(--lunaria-secondary)]"
                onChange={(e) => {
                  const gainDb = Number(e.target.value);
                  const bands = eq.bands.map((b) => (b.index === band.index ? { ...b, gainDb } : b));
                  update({ ...eq, preset: "Custom", bands });
                }}
              />
              <span className="text-[10px] text-[var(--lunaria-text-muted)]">{band.label}</span>
            </div>
          ))}
        </div>

        <div className="mt-4 grid gap-3 md:grid-cols-3">
          <label className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={eq.enabled}
              onChange={(e) => update({ ...eq, enabled: e.target.checked })}
            />
            EQ enabled
          </label>
          <label className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={eq.autoPreampEnabled}
              onChange={(e) => update({ ...eq, autoPreampEnabled: e.target.checked })}
            />
            Auto-Preamp anti-clip
          </label>
          <div className="text-xs text-[var(--lunaria-text-muted)]">
            Preamp: {auto.preampGainDb.toFixed(1)} dB {auto.autoPreampActive ? "(auto)" : ""}
          </div>
        </div>
      </div>
    </div>
  );
}