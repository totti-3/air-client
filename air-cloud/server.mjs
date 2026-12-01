// Air Cloud reference server - a minimal self-hosted sync endpoint.
//
//   AIR_CLOUD_TOKENS="token-for-alice,token-for-bob" node air-cloud/server.mjs
//
// Every token gets its own private storage area. Put this behind an HTTPS
// reverse proxy; the launcher refuses plain http for anything but localhost.
//
// API (Authorization: Bearer <token>):
//   GET  /v1/files            -> { "<key>": <mtime ms>, ... }
//   GET  /v1/files/<key>      -> file contents
//   PUT  /v1/files/<key>      -> store (header X-Air-Mtime: <ms>), max 1 MiB, JSON only
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

const PORT = Number(process.env.PORT || 8787);
const DATA = path.resolve(process.env.AIR_CLOUD_DATA || './air-cloud-data');
const TOKENS = (process.env.AIR_CLOUD_TOKENS || '').split(',').map((t) => t.trim()).filter(Boolean);
if (!TOKENS.length) {
  console.error('Set AIR_CLOUD_TOKENS to a comma-separated list of access tokens.');
  process.exit(1);
}
const MAX = 1024 * 1024;

function userDir(req) {
  const m = /^Bearer (.+)$/.exec(req.headers.authorization || '');
  if (!m) return null;
  const given = Buffer.from(m[1]);
  for (const t of TOKENS) {
    const want = Buffer.from(t);
    if (given.length === want.length && crypto.timingSafeEqual(given, want)) {
      return path.join(DATA, crypto.createHash('sha256').update(t).digest('hex').slice(0, 32));
    }
  }
  return null;
}

function resolveKey(dir, key) {
  if (!/^[\w.\-/ ]{1,200}\.json$/.test(key) || key.includes('..')) return null;
  const abs = path.resolve(dir, key);
  return abs.startsWith(dir + path.sep) ? abs : null;
}

function list(dir, rel = '', out = {}) {
  if (!fs.existsSync(path.join(dir, rel))) return out;
  for (const e of fs.readdirSync(path.join(dir, rel), { withFileTypes: true })) {
    const r = rel ? `${rel}/${e.name}` : e.name;
    if (e.isDirectory()) list(dir, r, out);
    else out[r] = Math.floor(fs.statSync(path.join(dir, r)).mtimeMs);
  }
  return out;
}

http
  .createServer((req, res) => {
    const send = (code, body, type = 'application/json') => {
      res.writeHead(code, { 'Content-Type': type });
      res.end(typeof body === 'string' || Buffer.isBuffer(body) ? body : JSON.stringify(body));
    };
    const dir = userDir(req);
    if (!dir) return send(401, { error: 'unauthorized' });
    const url = new URL(req.url, 'http://x');
    if (req.method === 'GET' && url.pathname === '/v1/files') return send(200, list(dir));
    const m = /^\/v1\/files\/(.+)$/.exec(url.pathname);
    if (!m) return send(404, { error: 'not found' });
    const file = resolveKey(dir, decodeURIComponent(m[1]));
    if (!file) return send(400, { error: 'invalid key' });
    if (req.method === 'GET') return fs.existsSync(file) ? send(200, fs.readFileSync(file)) : send(404, { error: 'not found' });
    if (req.method !== 'PUT') return send(405, { error: 'method not allowed' });
    const chunks = [];
    let size = 0;
    req.on('data', (c) => {
      size += c.length;
      if (size > MAX) req.destroy();
      else chunks.push(c);
    });
    req.on('end', () => {
      const body = Buffer.concat(chunks);
      try {
        JSON.parse(body.toString('utf8'));
      } catch {
        return send(400, { error: 'body must be JSON' });
      }
      fs.mkdirSync(path.dirname(file), { recursive: true });
      fs.writeFileSync(file, body);
      const mtime = Number(req.headers['x-air-mtime']);
      if (Number.isFinite(mtime) && mtime > 0) fs.utimesSync(file, new Date(), new Date(mtime));
      send(200, { ok: true });
    });
  })
  .listen(PORT, () => console.log(`Air Cloud listening on :${PORT}, data in ${DATA}`));
