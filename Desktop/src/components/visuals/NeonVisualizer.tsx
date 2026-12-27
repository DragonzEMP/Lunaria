import {
  decayVisualizerWhenPaused,
  drawAuroraWave,
  drawCyberPulse,
  drawLedSpectrum,
  processByteFrequencies,
  type VisualizerStyleId,
} from "@lunaria/core";
import { memo, useEffect, useRef } from "react";
import { audioEngine } from "../../audio/audioEngine";
import { useAppStore } from "../../store/useAppStore";

export const NeonVisualizer = memo(function NeonVisualizer({ height }: { height?: number }) {
  const wrapRef = useRef<HTMLDivElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const style = useAppStore((s) => s.visualizerStyle);
  const playingRef = useRef(isPlaying);
  const styleRef = useRef(style);
  const phaseRef = useRef(0);

  playingRef.current = isPlaying;
  styleRef.current = style;

  useEffect(() => {
    const canvas = canvasRef.current;
    const wrap = wrapRef.current;
    if (!canvas || !wrap) return;
    const ctx = canvas.getContext("2d", { alpha: true });
    if (!ctx) return;

    let raf = 0;
    let running = true;

    const draw = () => {
      if (!running) return;
      const w = wrap.clientWidth;
      const h = height ?? wrap.clientHeight;
      if (w > 2 && h > 2 && !document.hidden) {
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        if (canvas.width !== Math.floor(w * dpr) || canvas.height !== Math.floor(h * dpr)) {
          canvas.width = Math.floor(w * dpr);
          canvas.height = Math.floor(h * dpr);
        }
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

        const primary =
          getComputedStyle(document.documentElement).getPropertyValue("--lunaria-primary").trim() || "#9C47FC";
        const secondary =
          getComputedStyle(document.documentElement).getPropertyValue("--lunaria-secondary").trim() || "#00F0FF";

        phaseRef.current += 0.035;
        let bars: number[];
        const data = playingRef.current ? audioEngine.getByteFrequencyData() : null;
        if (playingRef.current && data) {
          bars = processByteFrequencies(data, audioEngine.getSampleRate());
        } else {
          bars = decayVisualizerWhenPaused();
        }

        ctx.clearRect(0, 0, w, h);
        drawStyle(ctx, bars, w, h, styleRef.current, phaseRef.current, primary, secondary);
      }
      raf = requestAnimationFrame(draw);
    };

    raf = requestAnimationFrame(draw);
    return () => {
      running = false;
      cancelAnimationFrame(raf);
    };
  }, [height]);

  return (
    <div ref={wrapRef} className="h-full min-h-[120px] w-full" style={height ? { height } : undefined}>
      <canvas ref={canvasRef} className="block h-full w-full" aria-hidden />
    </div>
  );
});

function drawStyle(
  ctx: CanvasRenderingContext2D,
  bars: number[],
  w: number,
  h: number,
  style: VisualizerStyleId,
  phase: number,
  primary: string,
  secondary: string,
) {
  switch (style) {
    case "aurora_wave":
      drawAuroraWave(ctx, bars, w, h, phase, primary, secondary);
      break;
    case "cyber_pulse":
      drawCyberPulse(ctx, bars, w, h, primary, secondary);
      break;
    default:
      drawLedSpectrum(ctx, bars, w, h, primary, secondary);
  }
}
