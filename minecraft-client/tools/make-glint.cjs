// Writes one small resource pack per enchantment glint colour (Air Client's own streak texture).
//   node tools/make-glint.cjs
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const base = path.join(__dirname, '..', 'src', 'shared', 'resources', 'resourcepacks');
const crcTable = new Uint32Array(256).map((_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
const crc = (buf) => {
  let c = 0xffffffff;
  for (const b of buf) c = crcTable[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
};
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const c = Buffer.alloc(4);
  c.writeUInt32BE(crc(td));
  return Buffer.concat([len, td, c]);
}
function png(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
const hsv = (h, s, v) => {
  const f = (n) => {
    const k = (n + h * 6) % 6;
    return v - v * s * Math.max(0, Math.min(k, 4 - k, 1));
  };
  return [f(5), f(3), f(1)];
};
const colors = {
  purple: [0.62, 0.38, 1.0],
  red: [1.0, 0.25, 0.25],
  blue: [0.3, 0.55, 1.0],
  green: [0.3, 1.0, 0.45],
  gold: [1.0, 0.78, 0.25],
  white: [1.0, 1.0, 1.0],
  rainbow: null,
};
const S = 64;
for (const [name, rgb] of Object.entries(colors)) {
  const px = Buffer.alloc(S * S * 4);
  for (let y = 0; y < S; y++) {
    for (let x = 0; x < S; x++) {
      // two sets of soft diagonal streaks that tile seamlessly
      const u = x / S, v = y / S;
      const a = 0.5 + 0.5 * Math.cos((u + v) * Math.PI * 2 * 2);
      const b = 0.5 + 0.5 * Math.cos((u * 3 - v) * Math.PI * 2);
      const k = Math.min(1, Math.pow(a, 3) * 0.75 + Math.pow(b, 6) * 0.45);
      const c = rgb || hsv((u + v * 0.5) % 1, 0.75, 1);
      const i = (y * S + x) * 4;
      px[i] = Math.round(c[0] * 255 * k);
      px[i + 1] = Math.round(c[1] * 255 * k);
      px[i + 2] = Math.round(c[2] * 255 * k);
      px[i + 3] = 255;
    }
  }
  const dir = path.join(base, 'glint_' + name);
  fs.rmSync(dir, { recursive: true, force: true });
  const tex = path.join(dir, 'assets', 'minecraft', 'textures', 'misc');
  fs.mkdirSync(tex, { recursive: true });
  const meta = JSON.stringify({ texture: { blur: true } }, null, 2);
  for (const f of ['enchanted_glint_item', 'enchanted_glint_armor']) {
    fs.writeFileSync(path.join(tex, f + '.png'), png(S, S, px));
    fs.writeFileSync(path.join(tex, f + '.png.mcmeta'), meta);
  }
  const pack = { pack: { description: 'Air Client - ' + name + ' enchantment glint', pack_format: 46, supported_formats: [1, 9999], min_format: 1, max_format: 9999 } };
  fs.writeFileSync(path.join(dir, 'pack.mcmeta'), JSON.stringify(pack, null, 2));
}
console.log('glint packs written');
