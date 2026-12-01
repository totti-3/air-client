// Renders the artwork of the Windows installer (MSI, WiX UI) into build-installer/:
//   dialog.bmp  493x312  welcome and finish pages (the left 164 px are the picture, text sits on the right)
//   banner.bmp  493x58   top of the other pages (the title text sits on the left)
// WiX draws its text in black, so the text areas stay light; the Air look goes where there is no text.
//   npx electron scripts/make-installer-art.cjs
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const out = path.join(root, 'build-installer');
const fontDir = path.join(root, '..', 'minecraft-client', 'src', 'shared', 'resources', 'assets', 'airclient', 'font', 'lyrics');
const font = (f) => 'data:font/ttf;base64,' + fs.readFileSync(path.join(fontDir, f)).toString('base64');

function draw(fonts) {
  const ACCENT = '#65CFFF', ACCENT2 = '#8A9FFF';
  const LOGO = [
    'M5 15h22c5.5 0 8-3 8-6.2 0-3-2.3-5.3-5.3-5.3-2.6 0-4.7 1.8-5.2 4.2',
    'M5 24.5h31c4.4 0 7 2.7 7 6 0 3.2-2.5 5.7-5.6 5.7-2.7 0-4.9-1.8-5.5-4.3',
    'M5 34h15c3.6 0 5.8 2.3 5.8 5 0 2.6-2 4.6-4.6 4.6-2.1 0-3.9-1.4-4.4-3.3',
  ];
  const rand = (seed) => {
    const x = Math.sin(seed * 127.1 + 311.7) * 43758.5453;
    return x - Math.floor(x);
  };
  // a small night scene in the rectangle x, y, w, h
  function scene(ctx, x, y, w, h, block) {
    ctx.save();
    ctx.beginPath();
    ctx.rect(x, y, w, h);
    ctx.clip();
    const sky = ctx.createLinearGradient(0, y, 0, y + h);
    sky.addColorStop(0, '#04060d');
    sky.addColorStop(0.6, '#0b1428');
    sky.addColorStop(1, '#13203f');
    ctx.fillStyle = sky;
    ctx.fillRect(x, y, w, h);
    for (let i = 0; i < 60; i++) {
      ctx.fillStyle = `rgba(255,255,255,${0.3 + rand(i + 3) * 0.6})`;
      ctx.fillRect(x + rand(i) * w, y + rand(i + 99) * h * 0.7, 1, 1);
    }
    ctx.globalCompositeOperation = 'lighter';
    for (let k = 0; k < 3; k++) {
      const g = ctx.createLinearGradient(0, y, 0, y + h * 0.8);
      g.addColorStop(0, 'rgba(0,0,0,0)');
      g.addColorStop(0.5, (k % 2 ? ACCENT2 : ACCENT) + '50');
      g.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.moveTo(x, y + h);
      for (let px = 0; px <= w + 4; px += 4) ctx.lineTo(x + px, y + h * (0.25 + k * 0.09) + Math.sin(px / w * 6 + k * 2) * h * 0.08);
      ctx.lineTo(x + w, y + h);
      ctx.closePath();
      ctx.fill();
    }
    ctx.globalCompositeOperation = 'source-over';
    [['#18243f', 0.78, 0.1], ['#0f182d', 0.88, 0.08], ['#080e1c', 0.97, 0.06]].forEach(([col, base, amp], li) => {
      const b = block * (1 + li * 0.5);
      for (let c = 0; c * b < w + b; c++) {
        const n = Math.sin(c * 0.4 + li * 3.1) * 0.6 + Math.sin(c * 0.13 + li) * 0.8;
        const top = y + h * base - Math.round((n * h * amp) / b) * b;
        ctx.fillStyle = col;
        ctx.fillRect(x + c * b, top, b + 0.5, y + h - top);
        ctx.fillStyle = ACCENT + '50';
        ctx.fillRect(x + c * b, top, b + 0.5, 1);
      }
    });
    ctx.restore();
  }
  function logo(ctx, x, y, size, glow) {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(size / 48, size / 48);
    const g = ctx.createLinearGradient(4, 8, 44, 40);
    g.addColorStop(0, ACCENT);
    g.addColorStop(1, ACCENT2);
    ctx.strokeStyle = g;
    ctx.lineWidth = 4.6;
    ctx.lineCap = 'round';
    ctx.shadowColor = ACCENT;
    ctx.shadowBlur = glow;
    for (const d of LOGO) ctx.stroke(new Path2D(d));
    ctx.shadowBlur = 0;
    for (const d of LOGO) ctx.stroke(new Path2D(d));
    ctx.restore();
  }
  function lightArea(ctx, x, y, w, h) {
    const g = ctx.createLinearGradient(x, y, x + w, y + h);
    g.addColorStop(0, '#ffffff');
    g.addColorStop(1, '#eef5ff');
    ctx.fillStyle = g;
    ctx.fillRect(x, y, w, h);
  }
  return (async () => {
    for (const [family, url, weight] of fonts) {
      const f = new FontFace(family, `url(${url})`, { weight: String(weight) });
      await f.load();
      document.fonts.add(f);
    }
    const res = {};
    // welcome / finish page
    {
      const c = document.createElement('canvas');
      c.width = 493;
      c.height = 312;
      const ctx = c.getContext('2d');
      lightArea(ctx, 0, 0, 493, 312);
      // a soft accent in the bottom right corner of the text area
      const corner = ctx.createRadialGradient(493, 312, 0, 493, 312, 200);
      corner.addColorStop(0, 'rgba(101,207,255,0.16)');
      corner.addColorStop(1, 'rgba(101,207,255,0)');
      ctx.fillStyle = corner;
      ctx.fillRect(164, 0, 329, 312);
      scene(ctx, 0, 0, 164, 312, 8);
      const fade = ctx.createLinearGradient(150, 0, 164, 0);
      fade.addColorStop(0, 'rgba(101,207,255,0)');
      fade.addColorStop(1, 'rgba(101,207,255,0.9)');
      ctx.fillStyle = fade;
      ctx.fillRect(160, 0, 4, 312);
      logo(ctx, 42, 52, 80, 14);
      ctx.textAlign = 'center';
      ctx.fillStyle = '#ffffff';
      ctx.font = '700 22px Exo2';
      ctx.shadowColor = 'rgba(101,207,255,0.6)';
      ctx.shadowBlur = 10;
      const plate = ctx.createRadialGradient(82, 182, 0, 82, 182, 70);
      plate.addColorStop(0, 'rgba(4,6,13,0.7)');
      plate.addColorStop(1, 'rgba(4,6,13,0)');
      ctx.fillStyle = plate;
      ctx.fillRect(0, 120, 164, 120);
      ctx.fillStyle = '#ffffff';
      ctx.fillText('AIR', 82, 168);
      const g = ctx.createLinearGradient(40, 0, 124, 0);
      g.addColorStop(0, ACCENT);
      g.addColorStop(1, ACCENT2);
      ctx.fillStyle = g;
      ctx.fillText('CLIENT', 82, 192);
      ctx.shadowBlur = 0;
      ctx.fillStyle = 'rgba(255,255,255,0.75)';
      ctx.font = '300 9px Exo2';
      ctx.fillText('P L A Y   F R E E L Y .', 82, 210);
      res['dialog'] = ctx.getImageData(0, 0, 493, 312);
    }
    // banner on the inner pages
    {
      const c = document.createElement('canvas');
      c.width = 493;
      c.height = 58;
      const ctx = c.getContext('2d');
      lightArea(ctx, 0, 0, 493, 58);
      scene(ctx, 300, 0, 193, 58, 5);
      const fade = ctx.createLinearGradient(300, 0, 400, 0);
      fade.addColorStop(0, 'rgba(255,255,255,1)');
      fade.addColorStop(1, 'rgba(255,255,255,0)');
      ctx.fillStyle = fade;
      ctx.fillRect(300, 0, 100, 58);
      logo(ctx, 440, 10, 38, 8);
      const line = ctx.createLinearGradient(0, 0, 493, 0);
      line.addColorStop(0, ACCENT);
      line.addColorStop(1, ACCENT2);
      ctx.fillStyle = line;
      ctx.fillRect(0, 56, 493, 2);
      res['banner'] = ctx.getImageData(0, 0, 493, 58);
    }
    // PNG previews for the docs
    const toUrl = (img) => {
      const c = document.createElement('canvas');
      c.width = img.width;
      c.height = img.height;
      c.getContext('2d').putImageData(img, 0, 0);
      return c.toDataURL('image/png');
    };
    return Object.fromEntries(Object.entries(res).map(([k, img]) => [k, { w: img.width, h: img.height, rgba: Array.from(img.data), png: toUrl(img) }]));
  })();
}

/** A 24-bit Windows bitmap (bottom-up rows, padded to 4 bytes), as WiX wants it. */
function bmp(w, h, rgba) {
  const row = Math.ceil((w * 3) / 4) * 4;
  const size = 54 + row * h;
  const b = Buffer.alloc(size);
  b.write('BM', 0);
  b.writeUInt32LE(size, 2);
  b.writeUInt32LE(54, 10);
  b.writeUInt32LE(40, 14);
  b.writeInt32LE(w, 18);
  b.writeInt32LE(h, 22);
  b.writeUInt16LE(1, 26);
  b.writeUInt16LE(24, 28);
  b.writeUInt32LE(row * h, 34);
  b.writeInt32LE(2835, 38);
  b.writeInt32LE(2835, 42);
  for (let y = 0; y < h; y++) {
    const o = 54 + (h - 1 - y) * row;
    for (let x = 0; x < w; x++) {
      const i = (y * w + x) * 4;
      b[o + x * 3] = rgba[i + 2];
      b[o + x * 3 + 1] = rgba[i + 1];
      b[o + x * 3 + 2] = rgba[i];
    }
  }
  return b;
}

app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  fs.mkdirSync(out, { recursive: true });
  const fonts = [
    ['Exo2', font('exo-2-700-latin.ttf'), 700],
    ['Exo2', font('exo-2-300-latin.ttf'), 300],
  ];
  const win = new BrowserWindow({ show: false, webPreferences: { offscreen: true } });
  await win.loadURL('data:text/html,<html><body></body></html>');
  const images = await win.webContents.executeJavaScript(`(${draw.toString()})(${JSON.stringify(fonts)})`);
  for (const [name, img] of Object.entries(images)) {
    fs.writeFileSync(path.join(out, `${name}.bmp`), bmp(img.w, img.h, img.rgba));
    fs.writeFileSync(path.join(out, `${name}-preview.png`), Buffer.from(img.png.split(',')[1], 'base64'));
    console.log('wrote', `${name}.bmp`);
  }
  app.quit();
});
