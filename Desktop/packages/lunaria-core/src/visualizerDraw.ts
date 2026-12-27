import { MAX_BAR_HEIGHT_RATIO, NUM_BARS } from "./visualizer";

const LED_COLORS = ["#FFB300", "#FF2A6D", "#00F0FF", "#00FF88"];

const peakDots = new Float32Array(NUM_BARS);

export function resetPeakDots(): void {
  for (let i = 0; i < NUM_BARS; i++) peakDots[i] = 0;
}

export function drawLedSpectrum(
  ctx: CanvasRenderingContext2D,
  bars: number[],
  w: number,
  h: number,
  primary: string,
  secondary: string,
): void {
  const segH = Math.max(4, h * 0.055);
  const gap = 2;
  const barW = w / bars.length;
  for (let i = 0; i < bars.length; i++) {
    const magnitude = bars[i];
    const x = i * barW + gap;
    const bw = Math.max(2, barW - gap * 2);
    const totalH = magnitude * h;
    const segs = Math.floor(totalH / (segH + 1));
    const color = LED_COLORS[i % LED_COLORS.length];
    for (let s = 0; s < segs; s++) {
      const y = h - (s + 1) * (segH + 1);
      ctx.fillStyle = color;
      ctx.globalAlpha = 0.92;
      ctx.shadowBlur = 8;
      ctx.shadowColor = color;
      ctx.fillRect(x, y, bw, segH);
      ctx.globalAlpha = 0.16;
      ctx.shadowBlur = 0;
      ctx.fillRect(x, h - 3, bw, Math.min(12, segH * 0.55));
    }
    if (magnitude < 0.08) {
      ctx.globalAlpha = 0.25;
      ctx.fillStyle = secondary;
      ctx.fillRect(x, h - segH, bw, segH * 0.35);
    }
  }
  ctx.globalAlpha = 1;
  ctx.shadowBlur = 0;
  void primary;
}

export function drawAuroraWave(
  ctx: CanvasRenderingContext2D,
  bars: number[],
  w: number,
  h: number,
  phase: number,
  primary: string,
  secondary: string,
): void {
  const ribbons = [
    { color: secondary, alpha: 0.55, offset: 0 },
    { color: primary, alpha: 0.45, offset: 0.35 },
    { color: "#FF2A85", alpha: 0.35, offset: 0.7 },
  ];
  for (const ribbon of ribbons) {
    ctx.beginPath();
    for (let i = 0; i < bars.length; i++) {
      const x = (i / (bars.length - 1)) * w;
      const y =
        h * 0.72 -
        bars[i] * h * MAX_BAR_HEIGHT_RATIO * 0.95 +
        Math.sin(phase + i * 0.22 + ribbon.offset * 6) * 6;
      if (i === 0) ctx.moveTo(x, y);
      else {
        const px = ((i - 1) / (bars.length - 1)) * w;
        const py =
          h * 0.72 -
          bars[i - 1] * h * MAX_BAR_HEIGHT_RATIO * 0.95 +
          Math.sin(phase + (i - 1) * 0.22 + ribbon.offset * 6) * 6;
        const cx = (px + x) / 2;
        ctx.quadraticCurveTo(cx, py, x, y);
      }
    }
    ctx.lineTo(w, h);
    ctx.lineTo(0, h);
    ctx.closePath();
    ctx.fillStyle = ribbon.color;
    ctx.globalAlpha = ribbon.alpha;
    ctx.shadowBlur = 16;
    ctx.shadowColor = ribbon.color;
    ctx.fill();
  }
  ctx.globalAlpha = 1;
  ctx.shadowBlur = 0;
}

export function drawCyberPulse(
  ctx: CanvasRenderingContext2D,
  bars: number[],
  w: number,
  h: number,
  primary: string,
  secondary: string,
): void {
  const barW = w / bars.length;
  const gap = Math.max(1, barW * 0.28);
  for (let i = 0; i < bars.length; i++) {
    const magnitude = bars[i];
    const barHeight = magnitude * h;
    const x = i * barW + gap / 2;
    const y = h - barHeight;
    const bw = Math.max(2, barW - gap);
    const grad = ctx.createLinearGradient(0, y, 0, h);
    grad.addColorStop(0, secondary);
    grad.addColorStop(1, primary);
    ctx.fillStyle = grad;
    ctx.globalAlpha = 0.92;
    ctx.beginPath();
    ctx.roundRect(x, y, bw, barHeight, Math.min(6, bw));
    ctx.fill();

    const peakY = h - magnitude * h - 4;
    peakDots[i] = Math.max(peakY, peakDots[i] * 0.94);
    ctx.globalAlpha = 0.9;
    ctx.fillStyle = secondary;
    ctx.shadowBlur = 10;
    ctx.shadowColor = secondary;
    ctx.beginPath();
    ctx.arc(x + bw / 2, peakDots[i], Math.max(2, bw * 0.22), 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.globalAlpha = 1;
  ctx.shadowBlur = 0;
}