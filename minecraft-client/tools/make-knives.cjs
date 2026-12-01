// Generates the knife resource packs: three knife shapes x ten finishes, drawn by Air Client.
//
// Every part (blade, handles) is a 256x256 picture of the part seen from the side - 16 pixels per
// model unit - with real holes (transparent pixels). The game turns such a picture into a solid 3D
// body (item/generated), so the knives get smooth outlines, bevels, grinds, screws and skeleton
// handles instead of blocky cuboids. Layout and pivot points match Knives.java.
//
//   cd launcher && npx electron ../minecraft-client/tools/make-knives.cjs
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..', '..');
const packs = path.join(root, 'minecraft-client', 'src', 'shared', 'resources', 'resourcepacks');

const SWORDS = ['wooden', 'stone', 'copper', 'iron', 'golden', 'diamond', 'netherite'];
const MATERIAL = {
  wooden: ['#8A6A3B', '#C9A06A', '#4E381C'],
  stone: ['#8C8F96', '#C4C8D0', '#4C4F56'],
  copper: ['#C8733F', '#F2B089', '#7A3E1A'],
  iron: ['#B9BEC6', '#FFFFFF', '#6E747E'],
  golden: ['#E8B931', '#FFF3B0', '#9A7012'],
  diamond: ['#4FD6CE', '#D8FFFC', '#167C78'],
  netherite: ['#4A4046', '#8E8190', '#1E181C'],
};
const FINISHES = ['material', 'marble', 'fade', 'doppler', 'tiger', 'crimson', 'damascus', 'chrome', 'carbon', 'night'];
/** parts of each shape; the butterfly knife has two handles ("a" stays in the hand) */
const PARTS = { butterfly: ['a', 'blade', 'b'], karambit: ['blade'], bayonet: ['blade'] };

// Runs inside the page: returns { "shape/part/finish/material": dataUrl }.
function draw(PARTS, MATERIAL, FINISHES) {
  const S = 256, U = S / 16;
  const out = {};
  const rnd = (seed) => () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);
  const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * Math.max(0, Math.min(1, t))));
  const X = (x) => x * U, Y = (y) => (16 - y) * U;

  function makeNoise(seed) {
    const r = rnd(seed);
    const g = Array.from({ length: 256 }, () => r());
    const at = (x, y) => g[((x & 15) + (y & 15) * 16) & 255];
    return (x, y) => {
      const xi = Math.floor(x), yi = Math.floor(y), fx = x - xi, fy = y - yi;
      const sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
      return (at(xi, yi) * (1 - sx) + at(xi + 1, yi) * sx) * (1 - sy) + (at(xi, yi + 1) * (1 - sx) + at(xi + 1, yi + 1) * sx) * sy;
    };
  }
  const fbm = (n, x, y) => n(x, y) * 0.55 + n(x * 2.1 + 3, y * 2.1 + 7) * 0.3 + n(x * 4.3 + 11, y * 4.3 + 5) * 0.15;

  /** Colour of a finish at u,v (0..1 over the whole 16x16 picture). */
  function finishColour(finish, material, u, v, n) {
    switch (finish) {
      case 'marble': {
        const a = fbm(n, u * 6, v * 6), m = fbm(n, u * 3 + 9, v * 3 + 5);
        let c = a < 0.42 ? [24, 70, 205] : a < 0.58 ? [222, 36, 44] : [250, 206, 52];
        c = mix(c, [255, 255, 255], Math.max(0, 0.18 - Math.abs(a - 0.5)) * 1.8);
        if (m > 0.64) c = mix(c, [14, 22, 92], 0.7);
        return c;
      }
      case 'fade': {
        const t = v * 0.85 + u * 0.35 + (fbm(n, u * 5, v * 5) - 0.5) * 0.15;
        return t < 0.45 ? mix([255, 226, 92], [255, 84, 170], t / 0.45) : mix([255, 84, 170], [96, 80, 255], (t - 0.45) / 0.55);
      }
      case 'doppler': {
        const a = fbm(n, u * 5 + Math.sin(v * 11) * 0.7, v * 5);
        let c = a < 0.45 ? mix([16, 8, 36], [110, 34, 210], a / 0.45) : mix([110, 34, 210], [56, 170, 255], (a - 0.45) / 0.55);
        // a few bright specks in the coating
        if (n(u * 90, v * 90) > 0.93) c = mix(c, [255, 255, 255], 0.7);
        return c;
      }
      case 'tiger': {
        const s = Math.sin((v * 22 + u * 9 + fbm(n, u * 7, v * 7) * 3.2) * 2.0);
        return s > 0.3 ? mix([30, 16, 6], [10, 6, 2], (s - 0.3) * 2) : mix([255, 138, 18], [255, 196, 74], fbm(n, u * 8, v * 8));
      }
      case 'crimson': {
        const w = Math.abs(fbm(n, u * 8, v * 8) - 0.5) < 0.022 || Math.abs(fbm(n, u * 8 + 4, v * 8 + 7) - 0.5) < 0.018;
        return w ? [16, 4, 8] : mix([128, 8, 20], [222, 34, 48], fbm(n, u * 3, v * 3));
      }
      case 'damascus': {
        // folded steel: bright and dark layers waving through the blade
        const s = Math.sin((v * 46 + u * 14 + fbm(n, u * 4, v * 4) * 9) * 1.3);
        return s > 0 ? mix([150, 156, 166], [228, 232, 240], s) : mix([58, 62, 70], [120, 126, 136], s + 1);
      }
      case 'chrome': {
        // a mirror: sky above the horizon line, ground below, with a sharp edge between
        const h = 0.52 + (u - 0.5) * 0.25 + (n(u * 3, v * 3) - 0.5) * 0.05;
        return v > h ? mix([200, 228, 255], [96, 150, 220], (v - h) * 3) : mix([86, 72, 64], [26, 22, 22], (h - v) * 3);
      }
      case 'carbon': {
        // woven carbon fibre: alternating diagonal bundles
        const a = Math.floor((u + v) * 40), b = Math.floor((u - v) * 40);
        const weave = ((a + b) & 1) === 0;
        const f = ((u + v) * 40) % 1;
        return mix(weave ? [26, 28, 32] : [52, 56, 64], [80, 86, 96], weave ? f * 0.4 : (1 - f) * 0.5);
      }
      case 'night': {
        return mix([22, 24, 30], [64, 68, 80], fbm(n, u * 10, v * 10) * 0.8);
      }
      default: {
        // plain steel tinted by the sword's material
        const [base, light, edge] = MATERIAL[material].map(hex);
        const t = u * 1.5 - 0.25 + (fbm(n, u * 12, v * 3) - 0.5) * 0.12;
        return t < 0.5 ? mix(edge, base, t * 2) : mix(base, light, (t - 0.5) * 2);
      }
    }
  }

  /** A canvas filled with a finish, to be clipped into a blade outline. */
  function finishLayer(finish, material, seed) {
    const c = document.createElement('canvas');
    c.width = c.height = S;
    const ctx = c.getContext('2d');
    const img = ctx.createImageData(S, S);
    const n = makeNoise(seed);
    for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
      const col = finishColour(finish, material, x / S, 1 - y / S, n);
      img.data.set([col[0], col[1], col[2], 255], (y * S + x) * 4);
    }
    ctx.putImageData(img, 0, 0);
    return c;
  }

  /** Brushed steel: fine horizontal grain over a gradient. */
  function steel(ctx, x1, y1, x2, y2, dark, light, seed) {
    const g = ctx.createLinearGradient(X(x1), 0, X(x2), 0);
    g.addColorStop(0, dark);
    g.addColorStop(0.45, light);
    g.addColorStop(1, dark);
    ctx.fillStyle = g;
    ctx.fillRect(X(x1), Y(y2), X(x2) - X(x1), Y(y1) - Y(y2));
    const r = rnd(seed);
    ctx.globalAlpha = 0.12;
    for (let i = 0; i < 90; i++) {
      ctx.fillStyle = r() > 0.5 ? '#FFFFFF' : '#000000';
      ctx.fillRect(X(x1), Y(y2) + r() * (Y(y1) - Y(y2)), X(x2) - X(x1), 1);
    }
    ctx.globalAlpha = 1;
  }

  /** A path in model units (y up). cmds: ['M', x, y], ['L', x, y], ['Q', cx, cy, x, y], ['C', ...] */
  function trace(ctx, cmds) {
    ctx.beginPath();
    for (const c of cmds) {
      if (c[0] === 'M') ctx.moveTo(X(c[1]), Y(c[2]));
      else if (c[0] === 'L') ctx.lineTo(X(c[1]), Y(c[2]));
      else if (c[0] === 'Q') ctx.quadraticCurveTo(X(c[1]), Y(c[2]), X(c[3]), Y(c[4]));
      else if (c[0] === 'C') ctx.bezierCurveTo(X(c[1]), Y(c[2]), X(c[3]), Y(c[4]), X(c[5]), Y(c[6]));
      else if (c[0] === 'Z') ctx.closePath();
    }
  }

  function hole(ctx, cmds) {
    ctx.save();
    ctx.globalCompositeOperation = 'destination-out';
    trace(ctx, cmds);
    ctx.fill();
    ctx.restore();
    // a dark rim around the opening reads as depth
    ctx.save();
    ctx.strokeStyle = 'rgba(0,0,0,0.55)';
    ctx.lineWidth = 2;
    trace(ctx, cmds);
    ctx.stroke();
    ctx.restore();
  }

  function circle(x, y, r) {
    const k = 0.5523 * r;
    return [['M', x + r, y], ['C', x + r, y + k, x + k, y + r, x, y + r], ['C', x - k, y + r, x - r, y + k, x - r, y], ['C', x - r, y - k, x - k, y - r, x, y - r],
      ['C', x + k, y - r, x + r, y - k, x + r, y], ['Z']];
  }

  function roundRect(x1, y1, x2, y2, r) {
    return [['M', x1 + r, y1], ['L', x2 - r, y1], ['Q', x2, y1, x2, y1 + r], ['L', x2, y2 - r], ['Q', x2, y2, x2 - r, y2], ['L', x1 + r, y2], ['Q', x1, y2, x1, y2 - r],
      ['L', x1, y1 + r], ['Q', x1, y1, x1 + r, y1], ['Z']];
  }

  /** A screw or pin head: a small domed disc with a slot. */
  function screw(ctx, x, y, r) {
    const g = ctx.createRadialGradient(X(x - r * 0.3), Y(y + r * 0.3), 1, X(x), Y(y), r * U);
    g.addColorStop(0, '#FFFFFF');
    g.addColorStop(0.35, '#C9CED6');
    g.addColorStop(1, '#4A4F58');
    ctx.fillStyle = g;
    trace(ctx, circle(x, y, r));
    ctx.fill();
    ctx.strokeStyle = 'rgba(0,0,0,0.6)';
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(X(x - r * 0.6), Y(y - r * 0.2));
    ctx.lineTo(X(x + r * 0.6), Y(y + r * 0.2));
    ctx.strokeStyle = 'rgba(20,20,24,0.8)';
    ctx.lineWidth = 2;
    ctx.stroke();
  }

  /**
   * A blade: the finish inside the outline, a lighter grind bevel along the edge, a polished edge
   * line, a darker spine, soft highlights, and a crisp outline.
   */
  function blade(ctx, outline, bevel, edge, spine, finish, material, seed) {
    ctx.save();
    trace(ctx, outline);
    ctx.clip();
    ctx.drawImage(finishLayer(finish, material, seed), 0, 0);
    // across the blade: darker at the spine, brighter towards the edge
    ctx.fillStyle = 'rgba(0,0,0,0.0)';
    // grind bevel
    ctx.save();
    trace(ctx, bevel);
    ctx.clip();
    ctx.fillStyle = 'rgba(255,255,255,0.22)';
    ctx.fillRect(0, 0, S, S);
    ctx.restore();
    // diagonal reflections
    const g = ctx.createLinearGradient(0, 0, S, S);
    g.addColorStop(0.0, 'rgba(255,255,255,0)');
    g.addColorStop(0.38, 'rgba(255,255,255,0)');
    g.addColorStop(0.44, 'rgba(255,255,255,0.28)');
    g.addColorStop(0.5, 'rgba(255,255,255,0)');
    g.addColorStop(0.62, 'rgba(255,255,255,0)');
    g.addColorStop(0.66, 'rgba(255,255,255,0.16)');
    g.addColorStop(0.7, 'rgba(255,255,255,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, S, S);
    ctx.restore();
    // bevel line, polished edge and spine
    ctx.save();
    ctx.lineJoin = 'round';
    ctx.strokeStyle = 'rgba(0,0,0,0.28)';
    ctx.lineWidth = 1.5;
    trace(ctx, bevel);
    ctx.stroke();
    ctx.strokeStyle = 'rgba(255,255,255,0.85)';
    ctx.lineWidth = 2.2;
    trace(ctx, edge);
    ctx.stroke();
    ctx.strokeStyle = 'rgba(0,0,0,0.45)';
    ctx.lineWidth = 2.5;
    trace(ctx, spine);
    ctx.stroke();
    ctx.strokeStyle = 'rgba(8,8,12,0.75)';
    ctx.lineWidth = 1.5;
    trace(ctx, outline);
    ctx.stroke();
    ctx.restore();
  }

  /** Pixels are either solid or gone, so the game builds clean 3D edges from the picture. */
  function harden(c) {
    const ctx = c.getContext('2d');
    const img = ctx.getImageData(0, 0, S, S);
    for (let i = 3; i < img.data.length; i += 4) img.data[i] = img.data[i] < 110 ? 0 : 255;
    ctx.putImageData(img, 0, 0);
    return c.toDataURL('image/png');
  }

  function canvas() {
    const c = document.createElement('canvas');
    c.width = c.height = S;
    return c;
  }

  // ───────── butterfly (balisong): blade plus two skeleton handles, pins at (5.85, 7.0) and (8.15, 7.0) ─────────
  function butterflyHandle(side) {
    const c = canvas(), ctx = c.getContext('2d');
    const x1 = side === 'a' ? 5.0 : 7.3, x2 = side === 'a' ? 6.7 : 9.0, pin = side === 'a' ? 5.85 : 8.15;
    ctx.save();
    trace(ctx, roundRect(x1, 0.15, x2, 7.55, 0.65));
    ctx.clip();
    steel(ctx, x1, 0.15, x2, 7.55, '#2A2E36', '#9BA3B0', side === 'a' ? 11 : 17);
    // a darker inner channel where the blade folds into
    ctx.fillStyle = 'rgba(10,12,16,0.35)';
    ctx.fillRect(X(x1 + 0.35), Y(7.0), X(x2 - 0.35) - X(x1 + 0.35), Y(0.6) - Y(7.0));
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, roundRect(x1, 0.15, x2, 7.55, 0.65));
    ctx.stroke();
    // skeleton cut-outs
    const mid = (x1 + x2) / 2;
    for (const [a, b] of [[0.9, 2.5], [2.9, 4.5], [4.9, 6.1]]) hole(ctx, roundRect(mid - 0.32, a, mid + 0.32, b, 0.3));
    // pivot pin and a second pin near the end
    screw(ctx, pin, 7.0, 0.36);
    screw(ctx, mid, 0.55, 0.22);
    if (side === 'b') {
      // the latch that holds the knife closed
      ctx.fillStyle = '#C9CED6';
      trace(ctx, roundRect(6.8, 0.2, 7.45, 0.75, 0.2));
      ctx.fill();
      ctx.strokeStyle = 'rgba(8,8,12,0.8)';
      ctx.lineWidth = 1.5;
      ctx.stroke();
    }
    return c;
  }

  function butterflyBlade(finish, material) {
    const c = canvas(), ctx = c.getContext('2d');
    // ricasso just above the handles, a clip point with a swedge, slight belly on the edge
    const outline = [['M', 6.0, 7.45], ['L', 5.92, 9.5], ['C', 5.8, 11.5, 5.85, 13.4, 6.25, 14.6], ['Q', 6.6, 15.5, 7.12, 16.0], ['Q', 7.55, 15.2, 7.85, 14.3],
      ['Q', 7.98, 13.6, 8.05, 12.8], ['L', 8.05, 7.45], ['Z']];
    const bevel = [['M', 6.0, 9.1], ['C', 5.86, 11.5, 5.9, 13.4, 6.3, 14.6], ['Q', 6.62, 15.45, 7.12, 15.95], ['Q', 6.95, 14.8, 6.75, 13.6], ['C', 6.55, 12.2, 6.55, 10.6, 6.65, 9.1], ['Z']];
    const edge = [['M', 5.94, 9.4], ['C', 5.82, 11.5, 5.87, 13.4, 6.27, 14.6], ['Q', 6.6, 15.48, 7.1, 15.97]];
    const spine = [['M', 8.03, 7.6], ['L', 8.03, 12.8], ['Q', 7.95, 13.6, 7.83, 14.3]];
    blade(ctx, outline, bevel, edge, spine, finish, material, 5);
    // the kicker below the ricasso, between the handles
    ctx.fillStyle = '#8E949E';
    trace(ctx, roundRect(6.75, 6.85, 7.3, 7.5, 0.15));
    ctx.fill();
    // a lightening hole and a maker's line in the ricasso
    hole(ctx, circle(7.4, 8.15, 0.22));
    ctx.fillStyle = 'rgba(0,0,0,0.35)';
    ctx.fillRect(X(6.25), Y(8.75), X(7.1) - X(6.25), 2);
    return c;
  }

  // ───────── karambit: finger ring at (6.25, 2.25), curved claw blade ─────────
  function karambit(finish, material) {
    const c = canvas(), ctx = c.getContext('2d');
    // ring and handle in one steel piece with grip scales on top
    const body = [['M', 5.25, 3.55], ['C', 4.95, 5.5, 4.95, 7.6, 5.2, 9.25], ['L', 7.4, 9.25], ['C', 7.65, 7.6, 7.65, 5.5, 7.3, 3.65], ['Z']];
    ctx.save();
    trace(ctx, circle(6.25, 2.25, 1.78));
    ctx.clip();
    steel(ctx, 4.4, 0.4, 8.1, 4.1, '#30343C', '#B2B9C4', 23);
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, circle(6.25, 2.25, 1.78));
    ctx.stroke();
    // grip scales: dark textured G10
    ctx.save();
    trace(ctx, body);
    ctx.clip();
    ctx.fillStyle = '#16181D';
    ctx.fillRect(0, 0, S, S);
    const r = rnd(41);
    for (let i = 0; i < 260; i++) {
      ctx.fillStyle = r() > 0.5 ? 'rgba(255,255,255,0.07)' : 'rgba(0,0,0,0.3)';
      ctx.fillRect(r() * S, r() * S, 2, 2);
    }
    // finger grooves
    for (const y of [5.0, 6.3, 7.6]) {
      ctx.fillStyle = 'rgba(0,0,0,0.45)';
      ctx.fillRect(X(4.9), Y(y), X(5.4) - X(4.9), 5);
    }
    // the steel liner shows along the edges
    ctx.strokeStyle = '#8E949E';
    ctx.lineWidth = 3;
    trace(ctx, body);
    ctx.stroke();
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, body);
    ctx.stroke();
    hole(ctx, circle(6.25, 2.25, 1.02));
    screw(ctx, 6.3, 4.6, 0.24);
    screw(ctx, 6.3, 8.2, 0.24);
    // bolster
    ctx.save();
    trace(ctx, roundRect(5.05, 9.2, 7.6, 9.9, 0.2));
    ctx.clip();
    steel(ctx, 5.05, 9.2, 7.6, 9.9, '#3A3F48', '#D4D8DE', 29);
    ctx.restore();
    // hawkbill blade: convex spine outside, sharpened concave edge inside
    const outline = [['M', 5.15, 9.85], ['C', 5.4, 11.6, 5.1, 13.2, 3.1, 15.7], ['C', 4.9, 15.4, 6.8, 14.4, 7.45, 12.4], ['Q', 7.65, 11.1, 7.5, 9.85], ['Z']];
    const bevel = [['M', 5.15, 9.95], ['C', 5.4, 11.6, 5.1, 13.2, 3.15, 15.65], ['C', 4.35, 14.9, 5.55, 13.6, 5.95, 12.2], ['Q', 6.15, 11.1, 5.95, 9.95], ['Z']];
    const edge = [['M', 5.2, 10.1], ['C', 5.42, 11.6, 5.12, 13.2, 3.15, 15.65]];
    const spine = [['M', 7.48, 10.0], ['Q', 7.64, 11.1, 7.44, 12.4], ['C', 6.8, 14.4, 4.9, 15.35, 3.2, 15.68]];
    blade(ctx, outline, bevel, edge, spine, finish, material, 9);
    // jimping on the spine for the thumb
    ctx.strokeStyle = 'rgba(0,0,0,0.55)';
    ctx.lineWidth = 1.5;
    for (let i = 0; i < 6; i++) {
      const t = 10.3 + i * 0.32;
      ctx.beginPath();
      ctx.moveTo(X(7.25), Y(t));
      ctx.lineTo(X(7.55), Y(t + 0.08));
      ctx.stroke();
    }
    return c;
  }

  // ───────── bayonet: pommel, ribbed grip, cross guard with muzzle ring, clip-point blade with fuller and saw back ─────────
  function bayonet(finish, material) {
    const c = canvas(), ctx = c.getContext('2d');
    // pommel
    ctx.save();
    trace(ctx, roundRect(6.05, 0.05, 7.95, 0.95, 0.35));
    ctx.clip();
    steel(ctx, 6.05, 0.05, 7.95, 0.95, '#2E323A', '#C2C8D2', 31);
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, roundRect(6.05, 0.05, 7.95, 0.95, 0.35));
    ctx.stroke();
    // grip: rubber with ribs
    const grip = [['M', 6.2, 0.95], ['C', 6.0, 2.5, 6.0, 4.5, 6.2, 6.05], ['L', 7.8, 6.05], ['C', 8.0, 4.5, 8.0, 2.5, 7.8, 0.95], ['Z']];
    ctx.save();
    trace(ctx, grip);
    ctx.clip();
    const gg = ctx.createLinearGradient(X(6.0), 0, X(8.0), 0);
    gg.addColorStop(0, '#0E0F12');
    gg.addColorStop(0.5, '#34373E');
    gg.addColorStop(1, '#0E0F12');
    ctx.fillStyle = gg;
    ctx.fillRect(0, 0, S, S);
    for (let y = 1.3; y < 5.8; y += 0.42) {
      ctx.fillStyle = 'rgba(0,0,0,0.5)';
      ctx.fillRect(X(6.0), Y(y), X(8.0) - X(6.0), 3);
      ctx.fillStyle = 'rgba(255,255,255,0.08)';
      ctx.fillRect(X(6.0), Y(y) - 3, X(8.0) - X(6.0), 2);
    }
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, grip);
    ctx.stroke();
    // cross guard with a muzzle ring on the spine side
    const guard = [['M', 4.75, 6.25], ['Q', 4.7, 6.75, 5.1, 6.85], ['L', 8.0, 6.85], ['C', 8.6, 7.05, 9.3, 6.95, 9.3, 6.4], ['C', 9.3, 5.85, 8.6, 5.75, 8.0, 6.0], ['L', 5.1, 6.0],
      ['Q', 4.7, 5.95, 4.75, 6.25], ['Z']];
    ctx.save();
    trace(ctx, guard);
    ctx.clip();
    steel(ctx, 4.7, 5.7, 9.35, 7.1, '#3A3F48', '#DDE1E7', 37);
    ctx.restore();
    ctx.strokeStyle = 'rgba(8,8,12,0.85)';
    ctx.lineWidth = 2;
    trace(ctx, guard);
    ctx.stroke();
    hole(ctx, circle(8.75, 6.42, 0.32));
    // blade
    const outline = [['M', 6.2, 6.85], ['L', 6.15, 13.4], ['Q', 6.25, 15.1, 7.15, 16.0], ['Q', 7.55, 15.1, 7.85, 14.0], ['L', 7.85, 6.85], ['Z']];
    const bevel = [['M', 6.2, 8.6], ['L', 6.17, 13.4], ['Q', 6.27, 15.05, 7.15, 15.95], ['Q', 6.85, 14.9, 6.75, 13.4], ['L', 6.8, 8.6], ['Z']];
    const edge = [['M', 6.18, 8.8], ['L', 6.16, 13.4], ['Q', 6.26, 15.08, 7.13, 15.97]];
    const spine = [['M', 7.83, 7.0], ['L', 7.83, 14.0], ['Q', 7.55, 15.08, 7.17, 15.95]];
    blade(ctx, outline, bevel, edge, spine, finish, material, 13);
    // fuller groove
    ctx.strokeStyle = 'rgba(0,0,0,0.45)';
    ctx.lineWidth = 4;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(X(7.3), Y(7.5));
    ctx.lineTo(X(7.3), Y(12.6));
    ctx.stroke();
    ctx.strokeStyle = 'rgba(255,255,255,0.35)';
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.moveTo(X(7.4), Y(7.5));
    ctx.lineTo(X(7.4), Y(12.6));
    ctx.stroke();
    // saw teeth along the spine
    ctx.fillStyle = '#AEB4BE';
    ctx.strokeStyle = 'rgba(8,8,12,0.8)';
    ctx.lineWidth = 1.2;
    for (let y = 7.4; y < 10.8; y += 0.45) {
      ctx.beginPath();
      ctx.moveTo(X(7.83), Y(y));
      ctx.lineTo(X(8.12), Y(y + 0.18));
      ctx.lineTo(X(7.83), Y(y + 0.42));
      ctx.closePath();
      ctx.fill();
      ctx.stroke();
    }
    return c;
  }

  const materials = Object.keys(MATERIAL);
  for (const finish of FINISHES) {
    const mats = finish === 'material' ? materials : ['all'];
    for (const m of mats) {
      const mat = m === 'all' ? 'iron' : m;
      out[`butterfly/blade/${finish}/${m}`] = harden(butterflyBlade(finish, mat));
      out[`karambit/blade/${finish}/${m}`] = harden(karambit(finish, mat));
      out[`bayonet/blade/${finish}/${m}`] = harden(bayonet(finish, mat));
    }
  }
  out['butterfly/a/handle/all'] = harden(butterflyHandle('a'));
  out['butterfly/b/handle/all'] = harden(butterflyHandle('b'));
  return out;
}

/** How the whole knife sits in the hand, on the ground, in frames and in the inventory (other players, hotbar). */
const DISPLAY = {
  thirdperson_righthand: { rotation: [0, -90, 55], translation: [0, 5, 1], scale: [1.2, 1.2, 1.2] },
  thirdperson_lefthand: { rotation: [0, 90, -55], translation: [0, 5, 1], scale: [1.2, 1.2, 1.2] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 2.4, 1.13], scale: [1.25, 1.25, 1.25] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 2.4, 1.13], scale: [1.25, 1.25, 1.25] },
  gui: { rotation: [0, 0, -40], translation: [-1.5, -1, 0], scale: [1.5, 1.5, 1.5] },
  ground: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.5, 0.5, 0.5] },
  fixed: { rotation: [0, 180, -40], translation: [1, -0.5, 0], scale: [1, 1, 1] },
  head: { rotation: [0, 180, 0], translation: [0, 13, 7], scale: [1, 1, 1] },
};
const ID = { rotation: [0, 0, 0], translation: [0, 0, 0], scale: [1, 1, 1] };
/** The parts the mod draws itself carry no transform at all. */
const RAW = Object.fromEntries(Object.keys(DISPLAY).map((k) => [k, ID]));

app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  const win = new BrowserWindow({ show: false, webPreferences: { offscreen: true } });
  await win.loadURL('data:text/html,<html><body></body></html>');
  const images = await win.webContents.executeJavaScript(`(${draw.toString()})(${JSON.stringify(PARTS)}, ${JSON.stringify(MATERIAL)}, ${JSON.stringify(FINISHES)})`);
  const write = (file, data) => {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, typeof data === 'string' ? data : data);
  };
  const json = (o) => JSON.stringify(o, null, 1);
  const png = (url) => Buffer.from(url.split(',')[1], 'base64');

  for (const d of fs.readdirSync(packs)) if (d.startsWith('knife_')) fs.rmSync(path.join(packs, d), { recursive: true, force: true });

  let count = 0;
  for (const shape of Object.keys(PARTS)) {
    for (const finish of FINISHES) {
      const dir = path.join(packs, `knife_${shape}_${finish}`);
      const A = path.join(dir, 'assets');
      write(path.join(dir, 'pack.mcmeta'), json({ pack: { description: `Air Client - ${shape} knife, ${finish} finish`, pack_format: 46, supported_formats: [1, 9999], min_format: 1, max_format: 9999 } }));
      // textures: blade per finish (per material for the plain finish), handles shared
      const mats = finish === 'material' ? SWORDS : ['all'];
      for (const m of mats) write(path.join(A, 'airclient', 'textures', 'item', `knife_blade_${m}.png`), png(images[`${shape}/blade/${finish}/${m}`]));
      for (const part of PARTS[shape]) if (part !== 'blade') write(path.join(A, 'airclient', 'textures', 'item', `knife_${part}.png`), png(images[`${shape}/${part}/handle/all`]));
      for (const sword of SWORDS) {
        const composite = [];
        for (const part of PARTS[shape]) {
          const tex = part === 'blade' ? `airclient:item/knife_blade_${finish === 'material' ? sword : 'all'}` : `airclient:item/knife_${part}`;
          // the part the mod animates itself, without any transform
          write(path.join(A, 'airclient', 'models', 'item', `knife_${part}_${sword}.json`), json({ parent: 'minecraft:item/generated', textures: { layer0: tex }, display: RAW }));
          write(path.join(A, 'airclient', 'items', `knife_${part}_${sword}.json`), json({ model: { type: 'minecraft:model', model: `airclient:item/knife_${part}_${sword}` } }));
          // the same part placed like a held knife, for the whole item everywhere else
          write(path.join(A, 'airclient', 'models', 'item', `knife_held_${part}_${sword}.json`), json({ parent: 'minecraft:item/generated', textures: { layer0: tex }, display: DISPLAY }));
          composite.push({ type: 'minecraft:model', model: `airclient:item/knife_held_${part}_${sword}` });
        }
        write(path.join(A, 'minecraft', 'items', `${sword}_sword.json`), json({ model: composite.length === 1 ? composite[0] : { type: 'minecraft:composite', models: composite } }));
      }
      count++;
    }
  }
  console.log('wrote', count, 'knife packs');
  app.quit();
});
