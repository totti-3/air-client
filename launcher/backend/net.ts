import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { pipeline } from 'node:stream/promises';
import { Readable, Transform } from 'node:stream';

export const APP_VERSION = '0.1.0';
export const UA = `AirClient/${APP_VERSION} (desktop launcher)`;

export class HttpError extends Error {
  constructor(public status: number, public url: string, public body: string) {
    super(`HTTP ${status} for ${url}`);
  }
}

export async function request(url: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  if (!headers.has('User-Agent')) headers.set('User-Agent', UA);
  return fetch(url, { ...init, headers });
}

export async function getJson<T = any>(url: string, init: RequestInit = {}): Promise<T> {
  const r = await request(url, init);
  if (!r.ok) throw new HttpError(r.status, url, await r.text().catch(() => ''));
  return (await r.json()) as T;
}

export function hashFile(file: string, algo: 'sha1' | 'sha512' | 'sha256'): Promise<string> {
  return new Promise((resolve, reject) => {
    const h = crypto.createHash(algo);
    fs.createReadStream(file)
      .on('data', (d) => h.update(d))
      .on('error', reject)
      .on('end', () => resolve(h.digest('hex')));
  });
}

export interface FileSpec {
  url: string;
  dest: string;
  sha1?: string;
  sha512?: string;
  sha256?: string;
  size?: number;
}

export type VerifyMode = 'fast' | 'hash';

/**
 * True when `spec.dest` is already present and trustworthy. `fast` accepts a
 * size match (normal launches); `hash` always re-hashes (repair).
 */
export async function isPresent(spec: FileSpec, mode: VerifyMode): Promise<boolean> {
  let st: fs.Stats;
  try {
    st = fs.statSync(spec.dest);
  } catch {
    return false;
  }
  if (!st.isFile()) return false;
  if (spec.size != null && st.size !== spec.size) return false;
  const hasHash = spec.sha1 || spec.sha512 || spec.sha256;
  if (mode === 'fast' && (spec.size != null || !hasHash)) return true;
  if (!hasHash) return true;
  return verifyHash(spec, spec.dest);
}

async function verifyHash(spec: FileSpec, file: string): Promise<boolean> {
  if (spec.sha512) return (await hashFile(file, 'sha512')) === spec.sha512.toLowerCase();
  if (spec.sha256) return (await hashFile(file, 'sha256')) === spec.sha256.toLowerCase();
  if (spec.sha1) return (await hashFile(file, 'sha1')) === spec.sha1.toLowerCase();
  return true;
}

export class CorruptDownloadError extends Error {}

/**
 * Downloads one file to `<dest>.part`, resuming a previous partial download
 * with a Range request when the server allows it, verifies size and hash and
 * only then moves it into place.
 */
export async function downloadFile(
  spec: FileSpec,
  opts: { signal?: AbortSignal; onBytes?: (delta: number) => void } = {},
): Promise<void> {
  fs.mkdirSync(path.dirname(spec.dest), { recursive: true });
  const part = `${spec.dest}.part`;
  let have = 0;
  try {
    have = fs.statSync(part).size;
  } catch {
    /* no partial file */
  }
  if (spec.size != null && have >= spec.size) {
    fs.rmSync(part, { force: true });
    have = 0;
  }
  const headers: Record<string, string> = {};
  if (have > 0) headers.Range = `bytes=${have}-`;
  const r = await request(spec.url, { headers, signal: opts.signal });
  if (r.status === 416) {
    fs.rmSync(part, { force: true });
    throw new CorruptDownloadError(`Range not satisfiable for ${spec.url}`);
  }
  if (!r.ok || !r.body) throw new HttpError(r.status, spec.url, '');
  const resumed = r.status === 206 && have > 0;
  if (resumed) opts.onBytes?.(have);
  const counter = new Transform({
    transform(chunk, _enc, cb) {
      opts.onBytes?.(chunk.length);
      cb(null, chunk);
    },
  });
  await pipeline(Readable.fromWeb(r.body as any), counter, fs.createWriteStream(part, { flags: resumed ? 'a' : 'w' }), {
    signal: opts.signal,
  });
  const size = fs.statSync(part).size;
  if (spec.size != null && size !== spec.size) {
    fs.rmSync(part, { force: true });
    throw new CorruptDownloadError(`Size mismatch for ${path.basename(spec.dest)} (${size} != ${spec.size})`);
  }
  if (!(await verifyHash(spec, part))) {
    fs.rmSync(part, { force: true });
    throw new CorruptDownloadError(`Checksum mismatch for ${path.basename(spec.dest)}`);
  }
  fs.rmSync(spec.dest, { force: true });
  fs.renameSync(part, spec.dest);
}

export async function pool<T>(items: T[], limit: number, worker: (item: T) => Promise<void>): Promise<void> {
  let i = 0;
  const runners = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (i < items.length) {
      const item = items[i++];
      await worker(item);
    }
  });
  await Promise.all(runners);
}

/** `group:artifact:version[:classifier][@ext]` -> relative maven path. */
export function mavenPath(name: string): string {
  let ext = 'jar';
  let coords = name;
  const at = name.indexOf('@');
  if (at >= 0) {
    ext = name.slice(at + 1);
    coords = name.slice(0, at);
  }
  const [g, a, v, c] = coords.split(':');
  return `${g.replace(/\./g, '/')}/${a}/${v}/${a}-${v}${c ? '-' + c : ''}.${ext}`;
}
