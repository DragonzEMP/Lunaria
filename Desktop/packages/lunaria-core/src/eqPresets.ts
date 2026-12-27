import { createDefaultEqState, type EqState } from "./types";

export const EQ_PRESET_NAMES = [
  "Flat",
  "Rock",
  "Pop",
  "Classical",
  "Electronic",
  "Bass Boost",
  "Vocal Boost",
  "Custom",
] as const;

type PresetName = (typeof EQ_PRESET_NAMES)[number];

const PRESET_GAINS: Record<PresetName, number[]> = {
  Flat: [0, 0, 0, 0, 0, 0, 0, 0],
  Rock: [4, 2, -1, 1, 3, 4, 4, 3],
  Pop: [-1, 1, 3, 4, 3, 1, 0, -1],
  Classical: [3, 2, 0, 0, 0, 1, 2, 3],
  Electronic: [5, 3, 0, 1, 2, 3, 4, 3],
  "Bass Boost": [7, 5, 2, 0, 0, 0, 0, 0],
  "Vocal Boost": [-2, -1, 0, 3, 5, 5, 3, 0],
  Custom: [0, 0, 0, 0, 0, 0, 0, 0],
};

export function applyEqPreset(state: EqState, preset: PresetName): EqState {
  const gains = PRESET_GAINS[preset] ?? PRESET_GAINS.Flat;
  return {
    ...state,
    preset,
    bands: state.bands.map((b, i) => ({ ...b, gainDb: gains[i] ?? 0 })),
  };
}

export function computeAutoPreampGainDb(eq: EqState): { preampGainDb: number; autoPreampActive: boolean } {
  const maxBoost = Math.max(0, ...eq.bands.map((b) => b.gainDb));
  const maxBoostDb = maxBoost;
  if (!eq.autoPreampEnabled || maxBoostDb <= 0.5) {
    return { preampGainDb: eq.baselinePreampGainDb, autoPreampActive: false };
  }
  const effective = Math.max(0, eq.baselinePreampGainDb - maxBoostDb);
  return { preampGainDb: effective, autoPreampActive: true };
}

export function createEqWithPreset(preset: PresetName = "Electronic"): EqState {
  return applyEqPreset(createDefaultEqState(), preset);
}