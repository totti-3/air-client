// Generates Air Client's own textures (capes, sky) with a canvas, so no third-party art is needed.
//   cd launcher && npx electron ../minecraft-client/tools/make-assets.cjs
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..', '..');
const capeDir = path.join(root, 'shared', 'capes');
const skyDir = path.join(root, 'minecraft-client', 'src', 'shared', 'resources', 'resourcepacks', 'air_sky', 'assets', 'minecraft', 'textures', 'environment', 'celestial');

// Runs inside the page: returns { name: dataUrl }.
function draw() {
  const out = {};
  const S = 8; // cape scale: 64x32 texture drawn at 512x256
  const rnd = (seed) => () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);

  function logo(ctx, x, y, w, color) {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(w / 48, w / 48);
    ctx.strokeStyle = color;
    ctx.lineWidth = 5.4;
    ctx.lineCap = 'round';
    for (const d of ['M5 15h22c5.5 0 8-3 8-6.2 0-3-2.3-5.3-5.3-5.3-2.6 0-4.7 1.8-5.2 4.2', 'M5 24.5h31c4.4 0 7 2.7 7 6 0 3.2-2.5 5.700-5.6 5.700-2.700 0-4.900-1.800-5.500-4.300', 'M5 34h15c3.600 0 5.800 2.300 5.800 5 0 2.600-2 4.600-4.600 4.600-2.100 0-3.900-1.400-4.400-3.300']) ctx.stroke(new Path2D(d));
    ctx.restore();
  }

  function cape(name, paint) {
    const c = document.createElement('canvas');
    c.width = 64 * S;
    c.height = 32 * S;
    const ctx = c.getContext('2d');
    // cape box: 22x17 texels at the top-left; outside face at (1,1) 10x16, inside face at (12,1)
    ctx.save();
    ctx.beginPath();
    ctx.rect(0, 0, 22 * S, 17 * S);
    ctx.clip();
    paint(ctx, 22 * S, 17 * S, { x: 1 * S, y: 1 * S, w: 10 * S, h: 16 * S });
    ctx.restore();
    // elytra layout: wing plates at 22,0 .. 46,22 (outer face of a wing at 24,2 size 10x20)
    ctx.save();
    ctx.beginPath();
    ctx.rect(22 * S, 0, 24 * S, 22 * S);
    ctx.clip();
    ctx.translate(22 * S, 0);
    paint(ctx, 24 * S, 22 * S, { x: 2 * S, y: 2 * S, w: 10 * S, h: 20 * S });
    ctx.restore();
    out['cape/' + name] = c.toDataURL('image/png');
  }
  const grad = (ctx, h, stops) => {
    const g = ctx.createLinearGradient(0, 0, 0, h);
    stops.forEach(([o, col]) => g.addColorStop(o, col));
    return g;
  };

  cape('breeze', (ctx, w, h, f) => {
    ctx.fillStyle = grad(ctx, h, [[0, '#0E1422'], [0.55, '#16304A'], [1, '#65CFFF']]);
    ctx.fillRect(0, 0, w, h);
    logo(ctx, f.x + f.w * 0.14, f.y + f.h * 0.2, f.w * 0.72, '#EAF8FF');
  });
  cape('midnight', (ctx, w, h, f) => {
    ctx.fillStyle = grad(ctx, h, [[0, '#07080F'], [1, '#1B1F45']]);
    ctx.fillRect(0, 0, w, h);
    const r = rnd(7);
    for (let i = 0; i < 70; i++) {
      ctx.fillStyle = `rgba(255,255,255,${0.3 + r() * 0.7})`;
      const s = r() < 0.15 ? 3 : 2;
      ctx.fillRect(Math.floor(r() * w), Math.floor(r() * h), s, s);
    }
    logo(ctx, f.x + f.w * 0.2, f.y + f.h * 0.28, f.w * 0.6, '#8A9FFF');
  });
  cape('ember', (ctx, w, h, f) => {
    ctx.fillStyle = grad(ctx, h, [[0, '#1A0B0E'], [0.6, '#7A1F2B'], [1, '#FFD166']]);
    ctx.fillRect(0, 0, w, h);
    logo(ctx, f.x + f.w * 0.14, f.y + f.h * 0.2, f.w * 0.72, '#FFE9B8');
  });
  cape('aurora', (ctx, w, h, f) => {
    ctx.fillStyle = grad(ctx, h, [[0, '#0B0718'], [0.5, '#3A1D6E'], [0.8, '#7B4DFF'], [1, '#5CE6A1']]);
    ctx.fillRect(0, 0, w, h);
    ctx.globalAlpha = 0.25;
    for (let i = 0; i < 6; i++) {
      ctx.fillStyle = i % 2 ? '#5CE6A1' : '#C7A6FF';
      ctx.fillRect(i * (w / 6), h * 0.35 + Math.sin(i * 1.7) * 14, w / 12, h);
    }
    ctx.globalAlpha = 1;
    logo(ctx, f.x + f.w * 0.14, f.y + f.h * 0.2, f.w * 0.72, '#FFFFFF');
  });
  cape('mono', (ctx, w, h, f) => {
    ctx.fillStyle = '#F2F4F8';
    ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = '#090B10';
    ctx.fillRect(0, h * 0.86, w, h);
    logo(ctx, f.x + f.w * 0.14, f.y + f.h * 0.22, f.w * 0.72, '#090B10');
  });

  // ── sky: a ringed planet instead of the moon, a soft star instead of the sun ──
  function planet(phase) {
    const N = 256;
    const c = document.createElement('canvas');
    c.width = c.height = N;
    const ctx = c.getContext('2d');
    const cx = N / 2, cy = N / 2, R = 62;
    const ring = (front) => {
      ctx.save();
      ctx.translate(cx, cy);
      ctx.rotate(-0.42);
      ctx.scale(1, 0.3);
      ctx.beginPath();
      // half of the ring is drawn behind the planet, half in front
      ctx.rect(-N, front ? 0 : -N, N * 2, N);
      ctx.clip();
      for (let i = 0; i < 5; i++) {
        ctx.beginPath();
        ctx.arc(0, 0, R * (1.42 + i * 0.13), 0, Math.PI * 2);
        ctx.strokeStyle = `rgba(${200 - i * 12},${160 - i * 10},255,${0.55 - i * 0.08})`;
        ctx.lineWidth = 5;
        ctx.stroke();
      }
      ctx.restore();
    };
    ring(false);
    const body = ctx.createRadialGradient(cx - R * 0.35, cy - R * 0.4, R * 0.1, cx, cy, R);
    body.addColorStop(0, '#E9D9FF');
    body.addColorStop(0.45, '#9B6BE0');
    body.addColorStop(1, '#2A1452');
    ctx.fillStyle = body;
    ctx.beginPath();
    ctx.arc(cx, cy, R, 0, Math.PI * 2);
    ctx.fill();
    // cloud bands
    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, R, 0, Math.PI * 2);
    ctx.clip();
    const r = rnd(11);
    for (let i = 0; i < 9; i++) {
      ctx.fillStyle = `rgba(${i % 2 ? '255,235,255' : '40,16,80'},${0.1 + r() * 0.14})`;
      ctx.beginPath();
      ctx.ellipse(cx + (r() - 0.5) * 30, cy - R + i * (R / 4.2), R * 1.2, 5 + r() * 7, -0.42, 0, Math.PI * 2);
      ctx.fill();
    }
    // phase shadow: 0 = full ... 4 = new
    const dark = [0, 0.25, 0.5, 0.75, 1, 0.75, 0.5, 0.25][phase];
    if (dark > 0) {
      const side = phase < 4 ? 1 : -1;
      ctx.fillStyle = 'rgba(6,3,16,0.86)';
      ctx.beginPath();
      ctx.arc(cx + side * R * 2 * (1 - dark), cy, R * 1.05, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.restore();
    ring(true);
    return c.toDataURL('image/png');
  }
  const names = ['full_moon', 'waning_gibbous', 'third_quarter', 'waning_crescent', 'new_moon', 'waxing_crescent', 'first_quarter', 'waxing_gibbous'];
  names.forEach((n, i) => (out['sky/moon/' + n] = planet(i)));

  {
    const N = 128;
    const c = document.createElement('canvas');
    c.width = c.height = N;
    const ctx = c.getContext('2d');
    const g = ctx.createRadialGradient(N / 2, N / 2, 2, N / 2, N / 2, N / 2);
    g.addColorStop(0, 'rgba(255,255,255,1)');
    g.addColorStop(0.16, 'rgba(235,225,255,1)');
    g.addColorStop(0.3, 'rgba(170,140,255,0.55)');
    g.addColorStop(1, 'rgba(120,90,255,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, N, N);
    out['sky/sun'] = c.toDataURL('image/png');
  }
  return out;
}

app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  const win = new BrowserWindow({ show: false, webPreferences: { offscreen: true } });
  await win.loadURL('data:text/html,<html><body></body></html>');
  const images = await win.webContents.executeJavaScript(`(${draw.toString()})()`);
  for (const [name, url] of Object.entries(images)) {
    const data = Buffer.from(url.split(',')[1], 'base64');
    const file = name.startsWith('cape/') ? path.join(capeDir, name.slice(5) + '.png') : path.join(skyDir, name.slice(4) + '.png');
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, data);
  }
  console.log('wrote', Object.keys(images).length, 'textures');
  app.quit();
});
