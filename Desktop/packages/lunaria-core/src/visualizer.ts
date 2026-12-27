/** Ported from Android `VisualizerManager.kt` — 36-band AGC + soft-knee. */
export const NUM_BARS = 36;
export const MAX_BAR_HEIGHT_RATIO = 0.82;
const MIN_RUNNING_PEAK = 28;

let runningPeak = 45;
const smoothedMagnitudes = new Float32Array(NUM_BARS);

export function resetVisualizerState(): void {
  runningPeak = 45;
  for (let i = 0; i < NUM_BARS; i++) smoothedMagnitudes[i] = 0.04;
}

/**
 * Process Web Audio `AnalyserNode.getByteFrequencyData()` (0–255 magnitudes)
 * into normalized bar heights using the same 36-band log AGC as Android.
 *
 * Byte magnitudes match `MIN_RUNNING_PEAK = 28`. Float dB data (typically −100..0)
 * was collapsing under that peak and made the visualizer look dead.
 */
export function processByteFrequencies(frequencyData: Uint8Array, sampleRate: number): number[] {
  const n = frequencyData.length;
  if (n < 4) return Array.from(smoothedMagnitudes);

  const nyquist = sampleRate / 2;
  const minFreq = 35;
  const maxFreq = Math.min(14000, nyquist - 200);
  const rawBands = new Float32Array(NUM_BARS);
  let framePeak = 0;

  for (let i = 0; i < NUM_BARS; i++) {
    const t0 = i / NUM_BARS;
    const t1 = (i + 1) / NUM_BARS;
    const fStart = minFreq * (maxFreq / minFreq) ** t0;
    const fEnd = minFreq * (maxFreq / minFreq) ** t1;

    const binStart = Math.max(1, Math.floor((fStart / nyquist) * n));
    const binEnd = Math.min(n - 1, Math.max(binStart + 1, Math.ceil((fEnd / nyquist) * n)));

    let peakMag = 0;
    for (let k = binStart; k < binEnd; k++) {
      const mag = frequencyData[k];
      if (mag > peakMag) peakMag = mag;
    }

    const compressed = peakMag ** 0.78;
    const progress = i / (NUM_BARS - 1);
    const compensation = 1 + 2.4 * progress ** 1.25;
    const rawValue = compressed * compensation;
    rawBands[i] = rawValue;
    if (rawValue > framePeak) framePeak = rawValue;
  }

  runningPeak =
    framePeak > runningPeak
      ? Math.max(MIN_RUNNING_PEAK, runningPeak * 0.55 + framePeak * 0.45)
      : Math.max(MIN_RUNNING_PEAK, runningPeak * 0.985);

  const safePeak = Math.max(MIN_RUNNING_PEAK, runningPeak);
  const out: number[] = new Array(NUM_BARS);

  for (let i = 0; i < NUM_BARS; i++) {
    const normalized = Math.max(0, rawBands[i] / safePeak);
    const softKnee = Math.tanh(normalized * 1.4);
    const target = Math.min(MAX_BAR_HEIGHT_RATIO, Math.max(0.03, softKnee * MAX_BAR_HEIGHT_RATIO));
    const current = smoothedMagnitudes[i];
    smoothedMagnitudes[i] =
      target >= current ? current * 0.14 + target * 0.86 : current * 0.76 + target * 0.24;
    out[i] = smoothedMagnitudes[i];
  }

  return out;
}

/** @deprecated Use `processByteFrequencies` with `getByteFrequencyData()`. */
export function processAnalyserFrequencies(
  frequencyData: Float32Array | Uint8Array,
  sampleRate: number,
): number[] {
  if (frequencyData instanceof Uint8Array) {
    return processByteFrequencies(frequencyData, sampleRate);
  }
  const bytes = new Uint8Array(frequencyData.length);
  for (let i = 0; i < frequencyData.length; i++) {
    const db = frequencyData[i];
    bytes[i] = Number.isFinite(db) ? Math.max(0, Math.min(255, Math.round(((db + 100) / 70) * 255))) : 0;
  }
  return processByteFrequencies(bytes, sampleRate);
}

export function decayVisualizerWhenPaused(): number[] {
  runningPeak = Math.max(MIN_RUNNING_PEAK, runningPeak * 0.96);
  for (let i = 0; i < NUM_BARS; i++) {
    if (smoothedMagnitudes[i] > 0.04) {
      smoothedMagnitudes[i] = Math.max(0.03, smoothedMagnitudes[i] * 0.85);
    }
  }
  return Array.from(smoothedMagnitudes);
}