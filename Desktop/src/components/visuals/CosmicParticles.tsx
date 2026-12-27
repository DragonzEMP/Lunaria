import { memo, useEffect, useRef } from "react";

interface Particle {
  x: number;
  y: number;
  r: number;
  vx: number;
  vy: number;
  hue: number;
}

export const CosmicParticles = memo(function CosmicParticles({ className = "" }: { className?: string }) {
  const canvasRef = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d", { alpha: true });
    if (!ctx) return;

    let anim = 0;
    let visible = !document.hidden;
    const particles: Particle[] = Array.from({ length: 22 }, () => ({
      x: Math.random(),
      y: Math.random(),
      r: 0.4 + Math.random() * 1.6,
      vx: (Math.random() - 0.5) * 0.00022,
      vy: (Math.random() - 0.5) * 0.00022,
      hue: Math.random() > 0.5 ? 280 : 190,
    }));

    const resize = () => {
      const rect = canvas.parentElement?.getBoundingClientRect();
      const w = rect?.width ?? 800;
      const h = rect?.height ?? 600;
      const dpr = Math.min(devicePixelRatio, 2);
      canvas.width = w * dpr;
      canvas.height = h * dpr;
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    const io = new IntersectionObserver(([entry]) => {
      visible = entry.isIntersecting && !document.hidden;
    });
    io.observe(canvas);
    const onVis = () => {
      visible = !document.hidden;
    };
    document.addEventListener("visibilitychange", onVis);

    const draw = () => {
      if (!visible) {
        anim = requestAnimationFrame(draw);
        return;
      }
      const w = canvas.width / Math.min(devicePixelRatio, 2);
      const h = canvas.height / Math.min(devicePixelRatio, 2);
      ctx.clearRect(0, 0, w, h);
      const primary = getComputedStyle(document.documentElement).getPropertyValue("--lunaria-primary").trim() || "#9C47FC";
      const secondary = getComputedStyle(document.documentElement).getPropertyValue("--lunaria-secondary").trim() || "#00F0FF";
      for (const p of particles) {
        p.x += p.vx;
        p.y += p.vy;
        if (p.x < 0 || p.x > 1) p.vx *= -1;
        if (p.y < 0 || p.y > 1) p.vy *= -1;
        ctx.beginPath();
        ctx.arc(p.x * w, p.y * h, p.r, 0, Math.PI * 2);
        ctx.fillStyle = p.hue < 240 ? primary : secondary;
        ctx.globalAlpha = 0.32;
        ctx.fill();
      }
      ctx.globalAlpha = 1;
      anim = requestAnimationFrame(draw);
    };

    resize();
    draw();
    const ro = new ResizeObserver(resize);
    ro.observe(canvas.parentElement ?? canvas);
    return () => {
      cancelAnimationFrame(anim);
      ro.disconnect();
      io.disconnect();
      document.removeEventListener("visibilitychange", onVis);
    };
  }, []);

  return <canvas ref={canvasRef} className={`pointer-events-none absolute inset-0 ${className}`} />;
});