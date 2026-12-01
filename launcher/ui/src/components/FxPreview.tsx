import React, { useEffect, useRef } from 'react';

const rgbaCache = new Map<string, string>();

function rgba(argb: string, mul = 1): string {
  const key = argb + '|' + mul;
  const hit = rgbaCache.get(key);
  if (hit) return hit;
  if (rgbaCache.size > 512) rgbaCache.clear();
  const v = rgbaRaw(argb, mul);
  rgbaCache.set(key, v);
  return v;
}

function rgbaRaw(argb: string, mul = 1): string {
  const h = String(argb || '#FFFFFFFF').replace('#', '').padStart(8, 'F');
  return `rgba(${parseInt(h.slice(2, 4), 16)},${parseInt(h.slice(4, 6), 16)},${parseInt(h.slice(6, 8), 16)},${((parseInt(h.slice(0, 2), 16) / 255) * mul).toFixed(3)})`;
}

interface P {
  x: number;
  y: number;
  vx: number;
  vy: number;
  g: number;
  life: number;
  max: number;
  size: number;
  t: number;
}

function shapePath(ctx: CanvasRenderingContext2D, shape: string, x: number, y: number, s: number) {
  ctx.beginPath();
  switch (shape) {
    case 'square':
      ctx.rect(x - s / 2, y - s / 2, s, s);
      break;
    case 'star':
    case 'spark': {
      const inner = shape === 'spark' ? 0.14 : 0.32;
      for (let i = 0; i < 8; i++) {
        const r = i % 2 === 0 ? s / 2 : (s / 2) * inner;
        const a = (i * Math.PI) / 4 - Math.PI / 2;
        ctx.lineTo(x + Math.cos(a) * r, y + Math.sin(a) * r);
      }
      ctx.closePath();
      break;
    }
    case 'heart':
      ctx.moveTo(x, y + s * 0.38);
      ctx.bezierCurveTo(x - s * 0.7, y - s * 0.1, x - s * 0.3, y - s * 0.6, x, y - s * 0.2);
      ctx.bezierCurveTo(x + s * 0.3, y - s * 0.6, x + s * 0.7, y - s * 0.1, x, y + s * 0.38);
      break;
    default:
      ctx.arc(x, y, s / 2, 0, Math.PI * 2);
  }
}

/**
 * Each particle look (shape, colour, glow) is drawn once into a small canvas with its glow baked in;
 * the frames then only copy these sprites. Blurring every particle in every frame (canvas
 * shadowBlur) was what made the previews crawl.
 */
const SPRITE = 64;
const SHAPE = 22;
const sprites = new Map<string, HTMLCanvasElement>();

function sprite(shape: string, color: string, glow: number): HTMLCanvasElement {
  const g = Math.round(glow * 10) / 10;
  const key = shape + '|' + color + '|' + g;
  let c = sprites.get(key);
  if (c) return c;
  if (sprites.size > 160) sprites.clear();
  c = document.createElement('canvas');
  c.width = c.height = SPRITE;
  const x = c.getContext('2d')!;
  const fill = rgba(color, 1);
  x.shadowColor = fill;
  x.shadowBlur = 14 * g;
  x.fillStyle = fill;
  x.strokeStyle = fill;
  x.lineWidth = Math.max(1, SHAPE * 0.18);
  shapePath(x, shape, SPRITE / 2, SPRITE / 2, SHAPE);
  if (shape === 'ring') x.stroke();
  else x.fill();
  // a second pass makes the core solid again after the glow
  x.shadowBlur = 0;
  if (shape === 'ring') x.stroke();
  else x.fill();
  sprites.set(key, c);
  return c;
}

/**
 * Live preview of a particle effect module in the launcher. It mirrors the
 * in-game engine's styles (burst, fountain, spiral, shockwave, confetti, nova)
 * closely enough to judge colors, shape, amount, size, speed and glow.
 */
export function FxPreview({ get, style, gap = 0.7 }: { get: (id: string) => any; style: string; gap?: number }) {
  const ref = useRef<HTMLCanvasElement>(null);
  const cfg = useRef({ get, style, gap });
  cfg.current = { get, style, gap };

  useEffect(() => {
    const canvas = ref.current!;
    const ctx = canvas.getContext('2d')!;
    let raf = 0;
    let last = performance.now();
    let parts: P[] = [];
    let rings: Array<{ r: number; life: number; max: number }> = [];
    let timer = 0;
    let visible = false;
    const io = new IntersectionObserver((e) => {
      visible = e[0]?.isIntersecting ?? false;
      if (visible && !raf) {
        last = performance.now();
        raf = requestAnimationFrame(frame);
      }
    });
    io.observe(canvas);

    const emit = () => {
      const { get, style } = cfg.current;
      const n = Math.round(Number(get('amount') ?? 20));
      const sp = Number(get('speed') ?? 1) * 60;
      const dur = Number(get('duration') ?? 0.7);
      const size = Number(get('size') ?? 1) * 9;
      const cx = canvas.width / 2, cy = canvas.height * 0.56;
      const near: Record<string, string> = { lightning: 'nova', blackhole: 'nova', firework: 'nova', vortex: 'spiral', galaxy: 'spiral', shatter: 'confetti', pillar: 'fountain', soul: 'fountain', rings: 'shockwave' };
      const st = ['ribbon', 'sparkle', 'comet', 'helix'].includes(style) ? 'spiral' : near[style] || style;
      for (let i = 0; i < n; i++) {
        const a = Math.random() * Math.PI * 2;
        const t = i / n;
        let p: P;
        if (st === 'fountain') p = { x: cx, y: cy + 30, vx: Math.cos(a) * sp * 0.5, vy: -(2.2 + Math.random() * 1.6) * sp, g: 300, life: dur * 1.2, max: dur * 1.2, size, t: Math.random() };
        else if (st === 'spiral') p = { x: cx + Math.cos(t * 12.6) * (10 + t * 30), y: cy + 30 - t * 80, vx: -Math.sin(t * 12.6) * sp, vy: -sp * 0.4, g: 0, life: dur * (0.7 + t * 0.6), max: dur * (0.7 + t * 0.6), size, t };
        else if (st === 'shockwave') p = { x: cx, y: cy, vx: Math.cos((t * Math.PI * 2)) * sp * 2.6, vy: Math.sin(t * Math.PI * 2) * sp * 0.9, g: 0, life: dur, max: dur, size, t: Math.random() };
        else if (st === 'confetti') p = { x: cx, y: cy, vx: Math.cos(a) * sp * (0.8 + Math.random() * 1.6), vy: -(1 + Math.random() * 2.4) * sp, g: 260, life: dur * 1.5, max: dur * 1.5, size: size * 0.9, t: Math.random() };
        else if (st === 'nova') p = { x: cx, y: cy, vx: Math.cos(a) * sp * (1.6 + Math.random() * 1.8), vy: Math.sin(a) * sp * (1.6 + Math.random() * 1.8), g: 40, life: dur, max: dur, size: size * 1.1, t: Math.random() };
        else p = { x: cx, y: cy, vx: Math.cos(a) * sp * (0.8 + Math.random() * 1.2), vy: Math.sin(a) * sp * (0.8 + Math.random() * 1.2) - sp * 0.5, g: 200, life: dur, max: dur, size, t: Math.random() };
        parts.push(p);
      }
      const ringCount = get('rings') != null ? Number(get('rings')) : st === 'shockwave' ? 1 : 0;
      for (let r = 0; r < ringCount; r++) rings.push({ r: 4 + r * 8, life: dur * (0.8 + r * 0.12), max: dur * (0.8 + r * 0.12) });
    };

    const frame = (now: number) => {
      // 40 frames a second is plenty for a small preview and keeps the graphics card relaxed
      if (now - last < 24 && visible && !document.hidden) {
        raf = requestAnimationFrame(frame);
        return;
      }
      const dt = Math.min(0.05, (now - last) / 1000);
      last = now;
      const { get } = cfg.current;
      if (!visible || document.hidden) {
        // paused while scrolled away or the window is hidden; the observer starts it again
        raf = 0;
        return;
      }
      const dpr = Math.min(1.5, window.devicePixelRatio || 1);
      const cw = Math.round(canvas.clientWidth * dpr), ch = Math.round(canvas.clientHeight * dpr);
      if (canvas.width !== cw || canvas.height !== ch) {
        canvas.width = cw;
        canvas.height = ch;
      }
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      timer -= dt;
      if (timer <= 0) {
        emit();
        timer = Number(get('duration') ?? 0.7) * (cfg.current.gap > 0 ? 1 : 0.45) + cfg.current.gap;
      }
      const shape = String(get('shape') ?? 'circle');
      const glow = Number(get('glow') ?? 0.6);
      const opacity = Number(get('opacity') ?? 1);
      const fade = get('fade') !== false;
      const c1 = get('color1'), c2 = get('color2');
      ctx.globalCompositeOperation = 'lighter';
      for (const r of rings) {
        r.life -= dt;
        r.r += 150 * dt * Number(get('speed') ?? 1);
        const k = Math.max(0, r.life / r.max);
        ctx.strokeStyle = rgba(c1, Math.round(k * opacity * 50) / 50);
        ctx.lineWidth = 2 * dpr;
        ctx.beginPath();
        ctx.ellipse(canvas.width / 2, canvas.height * 0.62, r.r * dpr, r.r * 0.32 * dpr, 0, 0, Math.PI * 2);
        ctx.stroke();
      }
      rings = rings.filter((r) => r.life > 0);
      for (const p of parts) {
        p.life -= dt;
        p.vy += p.g * dt;
        p.vx *= 1 - 1.6 * dt;
        p.vy *= 1 - 0.8 * dt;
        p.x += p.vx * dt * dpr;
        p.y += p.vy * dt * dpr;
        const age = 1 - p.life / p.max;
        const a = opacity * (fade ? Math.min(1, (1 - age) * 1.6) : 1);
        const s = p.size * dpr * (1 - age * 0.45);
        const col = p.t < 0.5 ? c1 : c2;
        if (a <= 0.01 || s <= 0.3) continue;
        const img = sprite(shape, col, glow);
        const d = (s * SPRITE) / SHAPE;
        ctx.globalAlpha = a;
        ctx.drawImage(img, p.x - d / 2, p.y - d / 2, d, d);
      }
      ctx.globalAlpha = 1;
      parts = parts.filter((p) => p.life > 0);
      if (parts.length > 600) parts = parts.slice(-600);
      ctx.globalCompositeOperation = 'source-over';
      raf = requestAnimationFrame(frame);
    };
    const wake = () => {
      if (!document.hidden && visible && !raf) {
        last = performance.now();
        raf = requestAnimationFrame(frame);
      }
    };
    document.addEventListener('visibilitychange', wake);
    return () => {
      cancelAnimationFrame(raf);
      io.disconnect();
      document.removeEventListener('visibilitychange', wake);
    };
  }, []);

  return <canvas ref={ref} className="fx-preview" />;
}
