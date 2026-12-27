import { decayVisualizerWhenPaused, processByteFrequencies } from "@lunaria/core";
import { useEffect, useRef } from "react";
import { audioEngine } from "../../audio/audioEngine";
import { useAppStore } from "../../store/useAppStore";

export function LiveVisualizer({ height = 96 }: { height?: number }) {
  const wrapRef = useRef<HTMLDivElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const playingRef = useRef(isPlaying);
  playingRef.current = isPlaying;

  useEffect(() => {
    const canvas = canvasRef.current;
    const wrap = wrapRef.current;
    if (!canvas || !wrap) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    let raf = 0;
    let running = true;

    const draw = () => {
      if (!running) return;
      const w = wrap.clientWidth || canvas.clientWidth;
      const h = height;
      if (w > 2 && h > 2 && !document.hidden) {
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        if (canvas.width !== Math.floor(w * dpr) || canvas.height !== Math.floor(h * dpr)) {
          canvas.width = Math.floor(w * dpr);
          canvas.height = Math.floor(h * dpr);
        }
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

        const primary = getComputedStyle(document.documentElement).getPropertyValue("--lunaria-primary").trim();
        const secondary = getComputedStyle(document.documentElement).getPropertyValue("--lunaria-secondary").trim();

        let bars: number[];
        const data = playingRef.current ? audioEngine.getByteFrequencyData() : null;
        if (playingRef.current && data) {
          bars = processByteFrequencies(data, audioEngine.getSampleRate());
        } else {
          bars = decayVisualizerWhenPaused();
        }

        ctx.clearRect(0, 0, w, h);
        const barW = w / bars.length;
        const gap = Math.max(1, barW * 0.22);

        bars.forEach((magnitude, i) => {
          const barHeight = magnitude * h;
          const x = i * barW + gap / 2;
          const y = h - barHeight;
          const grad = ctx.createLinearGradient(0, y, 0, h);
          grad.addColorStop(0, secondary || "#00F0FF");
          grad.addColorStop(1, primary || "#9C47FC");
          ctx.fillStyle = grad;
          ctx.globalAlpha = 0.9;
          const bw = Math.max(2, barW - gap);
          ctx.beginPath();
          ctx.roundRect(x, y, bw, barHeight, 3);
          ctx.fill();
          ctx.globalAlpha = 0.18;
          ctx.fillRect(x, h - 4, bw, Math.min(14, barHeight * 0.35));
          ctx.globalAlpha = 1;
        });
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
    <div ref={wrapRef} className="w-full" style={{ height }}>
      <canvas ref={canvasRef} className="block h-full w-full" aria-hidden />
    </div>
  );
}
