import fs from 'node:fs';
import path from 'node:path';

/**
 * All launcher data lives under one root. `meta` is laid out like a `.minecraft`
 * directory (versions / libraries / assets) so official loader installers work
 * against it; every installation gets its own directory under `instances`.
 */
let root = '';
let resources = '';
let shared = '';

export function initPaths(opts: { root: string; resources: string; shared: string }) {
  root = opts.root;
  resources = opts.resources;
  shared = opts.shared;
  for (const d of [P.meta, P.versions, P.libraries, P.assets, P.runtime, P.instances, P.cache, P.logs]) {
    fs.mkdirSync(d, { recursive: true });
  }
}

export const P = {
  get root() { return root; },
  /** Bundled read-only resources (Air Client mod jars). */
  get resources() { return resources; },
  /** Catalogues shared between launcher and mod (modules, profiles, cosmetics). */
  get shared() { return shared; },
  get meta() { return path.join(root, 'meta'); },
  get versions() { return path.join(root, 'meta', 'versions'); },
  get libraries() { return path.join(root, 'meta', 'libraries'); },
  get assets() { return path.join(root, 'meta', 'assets'); },
  get runtime() { return path.join(root, 'runtime'); },
  get instances() { return path.join(root, 'instances'); },
  get cache() { return path.join(root, 'cache'); },
  get logs() { return path.join(root, 'logs'); },
  get settings() { return path.join(root, 'settings.json'); },
  get accounts() { return path.join(root, 'accounts.json'); },
};

export function readJson<T>(file: string, fallback: T): T {
  try {
    return JSON.parse(fs.readFileSync(file, 'utf8')) as T;
  } catch {
    return fallback;
  }
}

/** Atomic write: a crash mid-write never leaves a truncated config behind. */
export function writeJson(file: string, data: unknown) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const tmp = `${file}.${process.pid}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2));
  fs.renameSync(tmp, file);
}

export function safeName(name: string): string {
  const s = name.replace(/[<>:"/\\|?*\x00-\x1f]/g, '').replace(/\s+/g, ' ').trim().replace(/[. ]+$/, '');
  return s.slice(0, 64) || 'unnamed';
}

/** Refuses paths that escape `base` (zip-slip, crafted file names from the network). */
export function resolveInside(base: string, rel: string): string {
  const target = path.resolve(base, rel);
  const b = path.resolve(base);
  if (target !== b && !target.startsWith(b + path.sep)) throw new Error(`Unsafe path: ${rel}`);
  return target;
}
