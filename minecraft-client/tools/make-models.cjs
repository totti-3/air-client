// Generates the wing textures with a canvas (the knife packs come from tools/make-knives.cjs).
//   cd launcher && npx electron ../minecraft-client/tools/make-models.cjs
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..', '..');
const wingsDir = path.join(root, 'shared', 'wings');
const packs = path.join(root, 'minecraft-client', 'src', 'shared', 'resources', 'resourcepacks');

const SWORDS = ['wooden', 'stone', 'copper', 'iron', 'golden', 'diamond', 'netherite'];
const MATERIAL = {
  wooden: ['#8A6A3B', '#B08A52', '#5E4525'],
  stone: ['#8C8F96', '#B4B8C0', '#5C5F66'],
  copper: ['#C8733F', '#EFA06A', '#8A4A22'],
  iron: ['#D4D8DE', '#FFFFFF', '#8E949E'],
  golden: ['#F2C53D', '#FFF0A0', '#A9801A'],
  diamond: ['#58E0D8', '#C8FFFA', '#1F8F8A'],
  netherite: ['#4A4046', '#7B6E78', '#241D22'],
};
const FINISHES = ['material', 'marble', 'fade', 'doppler', 'tiger', 'crimson'];

/**
 * Knife shapes as cuboids in model units (0..16, y up), side view in the XY plane.
 * kind: 'blade' takes the finish, 'grip' the handle colour, 'metal' the fittings.
 */
const SHAPES = {
  // open balisong: two handles side by side, long tapered blade
  butterfly: [
    // part a: the handle that stays in the hand; part b: the free handle with the latch
    { kind: 'grip', part: 'a', from: [5.0, 0, 7.25], to: [6.7, 7.4, 8.0] },
    { kind: 'grip', part: 'b', from: [7.3, 0, 8.0], to: [9.0, 7.4, 8.75] },
    { kind: 'metal', part: 'a', from: [5.3, 6.5, 7.05], to: [6.4, 7.5, 8.2] },
    { kind: 'metal', part: 'b', from: [7.6, 6.5, 7.8], to: [8.7, 7.5, 8.95] },
    { kind: 'metal', part: 'b', from: [6.7, 0.2, 7.6], to: [7.3, 1.0, 8.4] },
    // tang: joins the two pins (5.85 / 8.15, 7.0) the handles turn around
    { kind: 'metal', from: [5.45, 6.55, 7.84], to: [8.55, 7.45, 8.16] },
    { kind: 'blade', from: [5.9, 7.4, 7.78], to: [8.1, 12.6, 8.22] },
    { kind: 'blade', from: [6.15, 12.6, 7.8], to: [7.85, 14.6, 8.2] },
    { kind: 'blade', from: [6.45, 14.6, 7.82], to: [7.55, 15.6, 8.18] },
    { kind: 'blade', from: [6.8, 15.6, 7.85], to: [7.2, 16, 8.15] },
  ],
  // curved claw knife with a finger ring
  karambit: [
    { kind: 'metal', from: [4.5, 0.5, 7.55], to: [8, 1.3, 8.45] },
    { kind: 'metal', from: [4.5, 3.2, 7.55], to: [8, 4, 8.45] },
    { kind: 'metal', from: [4.5, 1.3, 7.55], to: [5.3, 3.2, 8.45] },
    { kind: 'metal', from: [7.2, 1.3, 7.55], to: [8, 3.2, 8.45] },
    { kind: 'grip', from: [5, 4, 7.4], to: [7.5, 9, 8.6] },
    { kind: 'metal', from: [4.4, 9, 7.3], to: [8.2, 9.8, 8.7] },
    { kind: 'blade', from: [5.2, 9.8, 7.72], to: [7.4, 12.4, 8.28] },
    { kind: 'blade', from: [5.2, 12.2, 7.75], to: [7.1, 14.4, 8.25], rotation: { angle: 22.5, axis: 'z', origin: [5.2, 12.2, 8] } },
    { kind: 'blade', from: [4.5, 13.9, 7.8], to: [5.9, 15.9, 8.2], rotation: { angle: 45, axis: 'z', origin: [4.5, 13.9, 8] } },
  ],
  // straight fighting knife with a cross guard
  bayonet: [
    { kind: 'metal', from: [6.2, 0, 7.3], to: [7.8, 0.8, 8.7] },
    { kind: 'grip', from: [6, 0.8, 7.4], to: [8, 6, 8.6] },
    { kind: 'metal', from: [4.8, 6, 7.3], to: [9.2, 6.8, 8.7] },
    { kind: 'blade', from: [6.1, 6.8, 7.76], to: [7.9, 13.4, 8.24] },
    { kind: 'blade', from: [6.4, 13.4, 7.8], to: [7.8, 15, 8.2] },
    { kind: 'blade', from: [6.9, 15, 7.84], to: [7.6, 16, 8.16] },
  ],
};

// Runs inside the page: returns { name: dataUrl }.
function draw(SHAPES, MATERIAL, FINISHES) {
  const out = {};
  const rnd = (seed) => () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);
  const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));

  // smooth value noise for the finishes
  function makeNoise(seed) {
    const r = rnd(seed);
    const g = Array.from({ length: 64 }, () => r());
    const at = (x, y) => g[((x & 7) + (y & 7) * 8) & 63];
    return (x, y) => {
      const xi = Math.floor(x), yi = Math.floor(y), fx = x - xi, fy = y - yi;
      const sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
      return (at(xi, yi) * (1 - sx) + at(xi + 1, yi) * sx) * (1 - sy) + (at(xi, yi + 1) * (1 - sx) + at(xi + 1, yi + 1) * sx) * sy;
    };
  }

  /** Colour of a finish at texture position u,v in 0..1. */
  function finishColour(finish, material, u, v, noise) {
    switch (finish) {
      case 'marble': {
        // red, blue and yellow blobs with dark borders
        const n = noise(u * 5.2, v * 5.2) * 0.65 + noise(u * 11, v * 11 + 3) * 0.35;
        const m = noise(u * 4 + 9, v * 4 + 5);
        let c = n < 0.42 ? [20, 60, 190] : n < 0.6 ? [215, 30, 35] : [245, 200, 40];
        if (m > 0.62) c = mix(c, [15, 25, 90], 0.75);
        const edge = Math.min(Math.abs(n - 0.42), Math.abs(n - 0.6));
        return mix(c, [10, 10, 30], edge < 0.025 ? 0.6 : 0);
      }
      case 'fade': {
        const t = Math.min(1, Math.max(0, v * 0.9 + u * 0.4 + (noise(u * 6, v * 6) - 0.5) * 0.12));
        return t < 0.5 ? mix([255, 214, 79], [255, 79, 163], t * 2) : mix([255, 79, 163], [90, 79, 255], (t - 0.5) * 2);
      }
      case 'doppler': {
        const n = noise(u * 4 + Math.sin(v * 9) * 0.8, v * 4);
        return n < 0.4 ? mix([20, 10, 40], [90, 30, 190], n / 0.4) : mix([90, 30, 190], [40, 150, 255], (n - 0.4) / 0.6);
      }
      case 'tiger': {
        const stripe = Math.sin((v * 16 + u * 7 + noise(u * 8, v * 8) * 2.5) * 2.2);
        return stripe > 0.25 ? [25, 15, 8] : mix([255, 140, 20], [255, 190, 60], noise(u * 9, v * 9));
      }
      case 'crimson': {
        const w = Math.abs(noise(u * 9, v * 9) - 0.5) < 0.035 || Math.abs(noise(u * 9 + 4, v * 9 + 7) - 0.5) < 0.03;
        return w ? [15, 5, 8] : mix([150, 12, 24], [215, 30, 44], noise(u * 4, v * 4));
      }
      default: {
        const [base, light, edge] = MATERIAL[material].map(hex);
        const t = u * 1.6 - 0.3 + (noise(u * 10, v * 10) - 0.5) * 0.1;
        return t < 0.5 ? mix(edge, base, Math.max(0, t * 2)) : mix(base, light, Math.min(1, (t - 0.5) * 2));
      }
    }
  }

  // ── knife textures: a 64x64 colour map. North/south faces take their UV from the element
  //    position, so the texture is painted like a side view; the top-right corner holds swatches. ──
  const N = 64, k = 4; // four texture pixels per model unit
  function knifeTexture(shape, finish, material) {
    const c = document.createElement('canvas');
    c.width = c.height = N;
    const ctx = c.getContext('2d');
    const img = ctx.createImageData(N, N);
    const noise = makeNoise(finish.length * 7 + 3);
    let mid = [128, 128, 128];
    for (let y = 0; y < N; y++) {
      for (let x = 0; x < N; x++) {
        const col = finishColour(finish, material, x / N, 1 - y / N, noise);
        if (x === 28 && y === 20) mid = col;
        img.data.set([col[0], col[1], col[2], 255], (y * N + x) * 4);
      }
    }
    ctx.putImageData(img, 0, 0);
    const rect = (x, y, w, h, col) => {
      ctx.fillStyle = col;
      ctx.fillRect(Math.round(x * k), Math.round(N - (y + h) * k), Math.round(w * k), Math.round(h * k));
    };
    for (const p of SHAPES[shape]) {
      const [x1, y1] = p.from, [x2, y2] = p.to;
      if (p.kind === 'grip') {
        rect(x1, y1, x2 - x1, y2 - y1, '#111318');
        // brass rings down the handle, like a skeletonised balisong grip
        for (let cy = y1 + 1.1; cy < y2 - 0.6; cy += 1.5) {
          ctx.strokeStyle = '#C9A24A';
          ctx.lineWidth = 1;
          ctx.beginPath();
          ctx.arc(((x1 + x2) / 2) * k, N - cy * k, 1.6, 0, Math.PI * 2);
          ctx.stroke();
        }
      } else if (p.kind === 'metal') {
        rect(x1, y1, x2 - x1, y2 - y1, '#8E949E');
        rect(x1, y2 - 0.25, x2 - x1, 0.25, '#D4D8DE');
      } else {
        // sharpened edge: a light line down one side of the blade
        rect(x1, y1, 0.3, y2 - y1, 'rgba(255,255,255,0.55)');
      }
    }
    // swatches (4x4 px each) for the side faces: finish, grip, metal
    ctx.fillStyle = `rgb(${mid.join(',')})`;
    ctx.fillRect(56, 0, 8, 8);
    ctx.fillStyle = '#111318';
    ctx.fillRect(56, 8, 8, 8);
    ctx.fillStyle = '#8E949E';
    ctx.fillRect(56, 16, 8, 8);
    return c.toDataURL('image/png');
  }
  for (const shape of Object.keys(SHAPES)) {
    for (const finish of FINISHES) {
      if (finish === 'material') for (const m of Object.keys(MATERIAL)) out[`knife/${shape}/${finish}/${m}`] = knifeTexture(shape, finish, m);
      else out[`knife/${shape}/${finish}/all`] = knifeTexture(shape, finish, 'iron');
    }
  }

  // ── wings: one wing per texture, root at the left edge, drawn large with real transparency ──
  const W = 512;
  function wing(name, paint) {
    const c = document.createElement('canvas');
    c.width = c.height = W;
    const ctx = c.getContext('2d');
    paint(ctx);
    out['wings/' + name] = c.toDataURL('image/png');
  }
  /** Feathered wing: three fans of tapered feathers along a curved arm. */
  function feathered(ctx, inner, outer, line, glow) {
    const arm = (t) => [20 + t * 300 + Math.sin(t * Math.PI) * 30, 250 - Math.sin(t * Math.PI * 0.85) * 190];
    const fan = (count, len, width, spread, shade) => {
      for (let i = count - 1; i >= 0; i--) {
        const t = (i + 0.5) / count;
        const [ax, ay] = arm(0.12 + t * 0.88);
        const angle = Math.PI * 0.5 - spread * (t - 0.15) * 1.25;
        const l = len * (0.55 + 0.45 * Math.sin(t * Math.PI * 0.95 + 0.25));
        ctx.save();
        ctx.translate(ax, ay);
        ctx.rotate(angle - Math.PI / 2);
        const g = ctx.createLinearGradient(0, 0, 0, l);
        g.addColorStop(0, inner);
        g.addColorStop(1, shade);
        ctx.fillStyle = g;
        ctx.strokeStyle = line;
        ctx.lineWidth = 2.5;
        ctx.beginPath();
        ctx.moveTo(-width * 0.5, 0);
        ctx.quadraticCurveTo(-width * 0.75, l * 0.6, 0, l);
        ctx.quadraticCurveTo(width * 0.75, l * 0.6, width * 0.5, 0);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        // shaft
        ctx.beginPath();
        ctx.moveTo(0, 4);
        ctx.lineTo(0, l * 0.92);
        ctx.lineWidth = 1.2;
        ctx.stroke();
        ctx.restore();
      }
    };
    if (glow) {
      ctx.shadowColor = glow;
      ctx.shadowBlur = 18;
    }
    fan(11, 255, 44, 1.5, outer); // primaries
    fan(10, 165, 40, 1.35, outer); // secondaries
    fan(9, 95, 36, 1.2, inner); // coverts
    // the arm itself
    ctx.shadowBlur = 0;
    ctx.strokeStyle = line;
    ctx.fillStyle = inner;
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    for (let t = 0; t <= 1.001; t += 0.05) {
      const [x, y] = arm(t);
      ctx.lineTo(x, y - 9 * (1 - t * 0.6));
    }
    for (let t = 1; t >= -0.001; t -= 0.05) {
      const [x, y] = arm(t);
      ctx.lineTo(x, y + 12 * (1 - t * 0.6));
    }
    ctx.closePath();
    ctx.fill();
    ctx.stroke();
  }
  /** Bat-like wing: finger bones with a scalloped membrane. */
  function membrane(ctx, skin, bone, line) {
    const root = [24, 150];
    const tips = [[470, 60], [450, 250], [360, 400], [220, 470], [90, 430]];
    const wrist = [250, 40];
    ctx.fillStyle = skin;
    ctx.strokeStyle = line;
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.moveTo(...root);
    ctx.lineTo(...wrist);
    ctx.lineTo(...tips[0]);
    for (let i = 1; i < tips.length; i++) {
      const [px, py] = tips[i - 1], [x, y] = tips[i];
      // scallop between two fingers curves back towards the wrist
      ctx.quadraticCurveTo((px + x) / 2 - (y - py) * 0.22, (py + y) / 2 - (px - x) * 0.22 - 28, x, y);
    }
    ctx.quadraticCurveTo(40, 330, ...root);
    ctx.closePath();
    ctx.fill();
    ctx.stroke();
    ctx.strokeStyle = bone;
    ctx.lineCap = 'round';
    ctx.lineWidth = 9;
    ctx.beginPath();
    ctx.moveTo(...root);
    ctx.lineTo(...wrist);
    ctx.stroke();
    for (const [x, y] of tips) {
      ctx.lineWidth = 6;
      ctx.beginPath();
      ctx.moveTo(...wrist);
      ctx.lineTo(x, y);
      ctx.stroke();
    }
  }
  wing('angel', (ctx) => feathered(ctx, '#FFFFFF', '#C3D0E6', 'rgba(90,110,145,0.8)', null));
  wing('zephyr', (ctx) => feathered(ctx, '#E9FAFF', '#4FC3F7', 'rgba(15,70,120,0.85)', 'rgba(101,207,255,0.8)'));
  wing('void', (ctx) => {
    feathered(ctx, '#3A1D6E', '#0B0718', 'rgba(170,130,255,0.9)', 'rgba(140,90,255,0.9)');
    const r = rnd(9);
    ctx.globalCompositeOperation = 'source-atop';
    for (let i = 0; i < 160; i++) {
      ctx.fillStyle = `rgba(${200 + r() * 55},${170 + r() * 60},255,${0.4 + r() * 0.6})`;
      ctx.fillRect(r() * W, r() * W, 3, 3);
    }
  });
  wing('dragon', (ctx) => membrane(ctx, '#7A1F2B', '#1B0A10', '#12060A'));
  return out;
}

/** The whole knife, or with a part name only that part and no display transform (the mod places the parts itself). */
function knifeModel(shape, part) {
  const sw = { blade: [14, 0, 16, 2], grip: [14, 2, 16, 4], metal: [14, 4, 16, 6] };
  const model = {
    gui_light: 'front',
    textures: { particle: '#knife' },
    elements: SHAPES[shape].filter((p) => !part || (p.part || 'blade') === part).map((p) => {
      const side = { uv: sw[p.kind], texture: '#knife' };
      const el = { from: p.from, to: p.to, faces: { north: { texture: '#knife' }, south: { texture: '#knife' }, east: side, west: side, up: side, down: side } };
      if (p.rotation) el.rotation = p.rotation;
      return el;
    }),
  };
  if (part) return model;
  return {
    ...model,
    display: {
      thirdperson_righthand: { rotation: [0, -90, 55], translation: [0, 5, 1], scale: [1.2, 1.2, 1.2] },
      thirdperson_lefthand: { rotation: [0, 90, -55], translation: [0, 5, 1], scale: [1.2, 1.2, 1.2] },
      firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 2.4, 1.13], scale: [1.25, 1.25, 1.25] },
      firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 2.4, 1.13], scale: [1.25, 1.25, 1.25] },
      gui: { rotation: [0, 0, -40], translation: [-1.5, -1, 0], scale: [1.5, 1.5, 1.5] },
      ground: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.5, 0.5, 0.5] },
      fixed: { rotation: [0, 180, -40], translation: [1, -0.5, 0], scale: [1, 1, 1] },
    },
  };
}

app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  const win = new BrowserWindow({ show: false, webPreferences: { offscreen: true } });
  await win.loadURL('data:text/html,<html><body></body></html>');
  const images = await win.webContents.executeJavaScript(`(${draw.toString()})(${JSON.stringify(SHAPES)}, ${JSON.stringify(MATERIAL)}, ${JSON.stringify(FINISHES)})`);
  const write = (file, data) => {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, data);
  };
  const png = (url) => Buffer.from(url.split(',')[1], 'base64');

  for (const [name, url] of Object.entries(images)) {
    if (name.startsWith('wings/')) write(path.join(wingsDir, name.slice(6) + '.png'), png(url));
  }
  // the knife packs are made by tools/make-knives.cjs
  console.log('wrote', Object.keys(images).filter((n) => n.startsWith('wings/')).length, 'wing textures');
  app.quit();
});
