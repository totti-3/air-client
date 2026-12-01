import React, { useEffect, useRef } from 'react';

/**
 * The animated backdrop of the home page: a night sky with stars and drifting aurora ribbons above
 * a few layers of blocky hills, each layer moving at its own speed. Drawn on a canvas so it stays
 * sharp at any window size; pauses when the window is hidden or animations are turned off.
 */
export function HeroScene({ accent, accent2, animate }: { accent: string; accent2: string; animate: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = ref.current!;
    const ctx = canvas.getContext('2d')!;
    let raf = 0;
    let w = 0;
    let h = 0;
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    const rand = (seed: number) => {
      const x = Math.sin(seed * 127.1 + 311.7) * 43758.5453;
      return x - Math.floor(x);
    };
    const stars = Array.from({ length: 140 }, (_, i) => ({ x: rand(i), y: rand(i + 500) * 0.62, r: 0.4 + rand(i + 900) * 1.2, p: rand(i + 77) * 6.28 }));

    const resize = () => {
      const box = canvas.getBoundingClientRect();
      w = box.width;
      h = box.height;
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };
    const ro = new ResizeObserver(resize);
    ro.observe(canvas);
    resize();

    /** Height of a blocky hill layer at column c: smooth noise snapped to whole blocks. */
    const hill = (c: number, layer: number, block: number, base: number, amp: number) => {
      const n = Math.sin(c * 0.21 + layer * 3.1) * 0.5 + Math.sin(c * 0.067 + layer * 1.7) * 0.8 + Math.sin(c * 0.53 + layer) * 0.18;
      return base - Math.round((n * amp) / block) * block;
    };

    const draw = (ms: number) => {
      const t = ms / 1000;
      ctx.clearRect(0, 0, w, h);
      // sky
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#05070f');
      sky.addColorStop(0.55, '#0b1224');
      sky.addColorStop(1, '#101a33');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      // stars
      for (const s of stars) {
        const a = 0.35 + 0.65 * (0.5 + 0.5 * Math.sin(t * 1.3 + s.p));
        ctx.fillStyle = `rgba(255,255,255,${a * 0.8})`;
        ctx.beginPath();
        ctx.arc(s.x * w, s.y * h, s.r, 0, 6.283);
        ctx.fill();
      }
      // aurora ribbons
      ctx.globalCompositeOperation = 'lighter';
      for (let k = 0; k < 3; k++) {
        const col = k === 1 ? accent2 : accent;
        const g = ctx.createLinearGradient(0, h * 0.05, 0, h * 0.6);
        g.addColorStop(0, 'transparent');
        g.addColorStop(0.5, col + (k === 2 ? '38' : '5a'));
        g.addColorStop(1, 'transparent');
        ctx.fillStyle = g;
        ctx.beginPath();
        const y0 = h * (0.2 + k * 0.08);
        ctx.moveTo(0, h);
        for (let x = 0; x <= w + 20; x += 20) {
          const y = y0 + Math.sin(x * 0.004 + t * (0.25 + k * 0.1) + k * 2) * h * 0.08 + Math.sin(x * 0.011 - t * 0.4 + k) * h * 0.03;
          ctx.lineTo(x, y);
        }
        ctx.lineTo(w, h);
        ctx.closePath();
        ctx.fill();
      }
      ctx.globalCompositeOperation = 'source-over';
      // glow on the horizon
      const glow = ctx.createRadialGradient(w * 0.72, h * 0.95, 10, w * 0.72, h * 0.95, h * 0.9);
      glow.addColorStop(0, accent + '66');
      glow.addColorStop(1, 'transparent');
      ctx.fillStyle = glow;
      ctx.fillRect(0, 0, w, h);
      // blocky hills, back to front
      const layers = [
        { block: 10, base: h * 0.7, amp: h * 0.12, speed: 4, color: '#1a2744' },
        { block: 14, base: h * 0.82, amp: h * 0.1, speed: 9, color: '#111b33' },
        { block: 20, base: h * 0.95, amp: h * 0.08, speed: 16, color: '#090f1e' },
      ];
      layers.forEach((L, li) => {
        const shift = (t * L.speed) % L.block;
        const first = Math.floor((t * L.speed) / L.block);
        ctx.fillStyle = L.color;
        for (let c = -1; c * L.block < w + L.block; c++) {
          const top = hill(c + first, li, L.block, L.base, L.amp);
          const x = c * L.block - shift;
          ctx.fillRect(x, top, L.block + 0.5, h - top);
          // a thin lit edge on top of each column
          ctx.fillStyle = accent + (li === 0 ? '55' : li === 1 ? '40' : '30');
          ctx.fillRect(x, top, L.block + 0.5, 1.5);
          ctx.fillStyle = L.color;
        }
      });
      if (animate && !document.hidden) raf = requestAnimationFrame(draw);
    };
    raf = requestAnimationFrame(draw);
    const vis = () => {
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(draw);
    };
    document.addEventListener('visibilitychange', vis);
    return () => {
      cancelAnimationFrame(raf);
      ro.disconnect();
      document.removeEventListener('visibilitychange', vis);
    };
  }, [accent, accent2, animate]);

  return <canvas ref={ref} className="hero-scene" />;
}
