import { HttpError, request } from '../net';

/** Official Modrinth API v2 client with rate-limit handling and a small response cache. */
const BASE = 'https://api.modrinth.com/v2';

let remaining = 300;
let resetAt = 0;
const cache = new Map<string, { at: number; value: any }>();
const TTL = 60_000;

async function gate() {
  if (remaining > 5) return;
  const wait = resetAt - Date.now();
  if (wait > 0) await new Promise((r) => setTimeout(r, Math.min(wait, 60_000)));
}

async function call(path: string, init: RequestInit = {}): Promise<any> {
  await gate();
  for (let attempt = 0; ; attempt++) {
    const r = await request(BASE + path, init);
    const rem = Number(r.headers.get('x-ratelimit-remaining'));
    const reset = Number(r.headers.get('x-ratelimit-reset'));
    if (Number.isFinite(rem) && r.headers.has('x-ratelimit-remaining')) remaining = rem;
    if (Number.isFinite(reset) && r.headers.has('x-ratelimit-reset')) resetAt = Date.now() + reset * 1000;
    if (r.status === 429 && attempt < 2) {
      await new Promise((res) => setTimeout(res, Math.min((reset || 5) * 1000, 60_000)));
      continue;
    }
    if (!r.ok) throw new HttpError(r.status, BASE + path, await r.text().catch(() => ''));
    return r.json();
  }
}

async function get(path: string, ttl = TTL): Promise<any> {
  const hit = cache.get(path);
  if (hit && Date.now() - hit.at < ttl) return hit.value;
  const value = await call(path);
  cache.set(path, { at: Date.now(), value });
  if (cache.size > 400) cache.delete(cache.keys().next().value!);
  return value;
}

export type ProjectType = 'mod' | 'resourcepack' | 'shader' | 'datapack' | 'modpack' | 'plugin';
export type SortIndex = 'relevance' | 'downloads' | 'follows' | 'newest' | 'updated';

export interface SearchQuery {
  query?: string;
  type: ProjectType;
  gameVersion?: string;
  loaders?: string[];
  categories?: string[];
  index?: SortIndex;
  offset?: number;
  limit?: number;
}

export async function search(q: SearchQuery) {
  // In the search index datapacks and plugins are "mod" projects distinguished by loader category.
  const facets: string[][] = [];
  const pluginLoaders = ['bukkit', 'spigot', 'paper', 'purpur', 'folia', 'velocity', 'bungeecord', 'waterfall', 'sponge'];
  if (q.type === 'datapack') facets.push(['project_type:mod', 'project_type:datapack'], ['categories:datapack']);
  else if (q.type === 'plugin') facets.push(['project_type:mod', 'project_type:plugin'], pluginLoaders.map((l) => `categories:${l}`));
  else facets.push([`project_type:${q.type}`]);
  if (q.gameVersion) facets.push([`versions:${q.gameVersion}`]);
  if (q.loaders?.length) facets.push(q.loaders.map((l) => `categories:${l}`));
  for (const c of q.categories || []) facets.push([`categories:${c}`]);
  const params = new URLSearchParams({
    query: q.query || '',
    facets: JSON.stringify(facets),
    index: q.index || 'relevance',
    offset: String(q.offset || 0),
    limit: String(q.limit || 20),
  });
  return get(`/search?${params}`, 30_000);
}

export const project = (id: string) => get(`/project/${encodeURIComponent(id)}`);
export const members = (id: string) => get(`/project/${encodeURIComponent(id)}/members`);
export const version = (id: string) => get(`/version/${encodeURIComponent(id)}`, 10 * 60_000);
export const projects = (ids: string[]) => (ids.length ? get(`/projects?ids=${encodeURIComponent(JSON.stringify(ids))}`) : Promise.resolve([]));

export async function versions(id: string, filter: { loaders?: string[]; gameVersions?: string[] } = {}) {
  const params = new URLSearchParams();
  if (filter.loaders?.length) params.set('loaders', JSON.stringify(filter.loaders));
  if (filter.gameVersions?.length) params.set('game_versions', JSON.stringify(filter.gameVersions));
  const qs = params.toString();
  return get(`/project/${encodeURIComponent(id)}/version${qs ? `?${qs}` : ''}`);
}

export const categories = () => get('/tag/category', 6 * 3600_000);
export const loaderTags = () => get('/tag/loader', 6 * 3600_000);

/** Identify local files by hash: { sha1: version } */
export function versionsByHashes(hashes: string[]): Promise<Record<string, any>> {
  if (!hashes.length) return Promise.resolve({});
  return call('/version_files', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ hashes, algorithm: 'sha1' }),
  });
}

/** Latest compatible version for each local file hash: { sha1: version } */
export function latestByHashes(hashes: string[], loaders: string[], gameVersions: string[]): Promise<Record<string, any>> {
  if (!hashes.length) return Promise.resolve({});
  return call('/version_files/update', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ hashes, algorithm: 'sha1', loaders, game_versions: gameVersions }),
  });
}

export function primaryFile(v: any): { url: string; filename: string; size: number; hashes: { sha1: string; sha512: string } } {
  return v.files.find((f: any) => f.primary) || v.files[0];
}
