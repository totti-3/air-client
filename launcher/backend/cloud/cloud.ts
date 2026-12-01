import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { P, readJson, writeJson } from '../paths';
import { request } from '../net';
import { getSettings, updateSettings } from '../settings';
import { listInstances } from '../instances';
import { profileFilesForSync, profileTarget } from '../profiles/profiles';
import { Encryptor } from '../auth/microsoft';
import { emit } from '../events';

/**
 * Air Cloud - optional synchronisation of HUD profiles, module settings,
 * keybinds and launcher preferences. Nothing leaves the machine unless the
 * user turns it on and picks where it goes:
 *
 *  - "folder": any directory, e.g. one that OneDrive / Dropbox / Syncthing
 *    already replicates.
 *  - "http":   a self-hosted Air Cloud endpoint (see air-cloud/server.mjs)
 *    authenticated with a bearer token kept in the OS keystore.
 *
 * Conflict rule: per file, the most recently modified side wins.
 */
interface Entry {
  key: string;
  abs: string;
}

let encryptor: Encryptor | null = null;
export function setCloudEncryptor(e: Encryptor) {
  encryptor = e;
}

const tokenFile = () => path.join(P.root, 'cloud-token.bin');

export function setCloudToken(token: string) {
  if (!token) return fs.rmSync(tokenFile(), { force: true });
  if (!encryptor?.available()) throw new Error('The operating system keystore is unavailable; the token cannot be stored securely.');
  fs.writeFileSync(tokenFile(), encryptor.encrypt(token));
}

function cloudToken(): string {
  try {
    return encryptor!.decrypt(fs.readFileSync(tokenFile(), 'utf8'));
  } catch {
    return '';
  }
}

export function hasCloudToken(): boolean {
  return fs.existsSync(tokenFile());
}

const SETTINGS_KEY = 'launcher/preferences.json';

function prefsSnapshot() {
  const s = getSettings();
  return { general: { language: s.general.language, uiScale: s.general.uiScale }, appearance: s.appearance, audio: s.audio, favoriteModules: s.favoriteModules };
}

function localEntries(): Entry[] {
  const s = getSettings().cloud;
  const out: Entry[] = [];
  if (s.syncProfiles) {
    for (const inst of listInstances().filter((i) => i.type === 'air')) {
      for (const f of profileFilesForSync(inst.id)) out.push({ key: `instances/${inst.id}/${f.rel}`, abs: f.abs });
    }
  }
  return out;
}

interface Remote {
  list(): Promise<Record<string, number>>;
  read(key: string): Promise<Buffer>;
  write(key: string, data: Buffer, mtime: number): Promise<void>;
}

function folderRemote(root: string): Remote {
  const base = path.join(root, 'AirCloud');
  const abs = (key: string) => {
    const t = path.resolve(base, key);
    if (!t.startsWith(path.resolve(base) + path.sep)) throw new Error('Unsafe cloud key');
    return t;
  };
  return {
    async list() {
      const out: Record<string, number> = {};
      const walk = (dir: string, rel: string) => {
        if (!fs.existsSync(dir)) return;
        for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
          const r = rel ? `${rel}/${e.name}` : e.name;
          if (e.isDirectory()) walk(path.join(dir, e.name), r);
          else if (e.name.endsWith('.json')) out[r] = Math.floor(fs.statSync(path.join(dir, e.name)).mtimeMs);
        }
      };
      walk(base, '');
      return out;
    },
    async read(key) {
      return fs.readFileSync(abs(key));
    },
    async write(key, data, mtime) {
      const f = abs(key);
      fs.mkdirSync(path.dirname(f), { recursive: true });
      fs.writeFileSync(f, data);
      fs.utimesSync(f, new Date(), new Date(mtime));
    },
  };
}

function httpRemote(endpoint: string, token: string): Remote {
  const base = endpoint.replace(/\/+$/, '');
  if (!/^https:\/\//i.test(base) && !/^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?/i.test(base)) {
    throw new Error('The Air Cloud endpoint must use https://');
  }
  const headers = { Authorization: `Bearer ${token}` };
  const url = (key: string) => `${base}/v1/files/${key.split('/').map(encodeURIComponent).join('/')}`;
  return {
    async list() {
      const r = await request(`${base}/v1/files`, { headers });
      if (r.status === 401) throw new Error('Air Cloud rejected the token.');
      if (!r.ok) throw new Error(`Air Cloud responded with HTTP ${r.status}`);
      return (await r.json()) as Record<string, number>;
    },
    async read(key) {
      const r = await request(url(key), { headers });
      if (!r.ok) throw new Error(`Air Cloud responded with HTTP ${r.status}`);
      return Buffer.from(await r.arrayBuffer());
    },
    async write(key, data, mtime) {
      const r = await request(url(key), { method: 'PUT', headers: { ...headers, 'Content-Type': 'application/json', 'X-Air-Mtime': String(mtime) }, body: new Uint8Array(data) });
      if (!r.ok) throw new Error(`Air Cloud responded with HTTP ${r.status}`);
    },
  };
}

function remote(): Remote {
  const s = getSettings().cloud;
  if (s.provider === 'folder') {
    if (!s.folder || !fs.existsSync(s.folder)) throw new Error('Choose an existing folder for Air Cloud first.');
    return folderRemote(s.folder);
  }
  if (!s.endpoint) throw new Error('Enter your Air Cloud endpoint first.');
  const token = cloudToken();
  if (!token) throw new Error('Enter your Air Cloud token first.');
  return httpRemote(s.endpoint, token);
}

const sha = (b: Buffer) => crypto.createHash('sha1').update(b).digest('hex');

export interface SyncResult {
  uploaded: string[];
  downloaded: string[];
  unchanged: number;
}

export async function syncNow(): Promise<SyncResult> {
  const s = getSettings().cloud;
  if (!s.enabled) throw new Error('Air Cloud is turned off.');
  const r = remote();
  const remoteList = await r.list();
  const result: SyncResult = { uploaded: [], downloaded: [], unchanged: 0 };
  const stateFile = path.join(P.root, 'cloud-state.json');
  const known = readJson<Record<string, string>>(stateFile, {});

  const locals = new Map(localEntries().map((e) => [e.key, e]));
  // remote profiles for installations that exist locally but whose file is missing
  for (const key of Object.keys(remoteList)) {
    const m = /^instances\/([^/]+)\/(profiles\/[^/]+\.json)$/.exec(key);
    if (!m || locals.has(key) || !s.syncProfiles) continue;
    if (!listInstances().some((i) => i.id === m[1] && i.type === 'air')) continue;
    locals.set(key, { key, abs: profileTarget(m[1], m[2]) });
  }

  for (const { key, abs } of locals.values()) {
    const localExists = fs.existsSync(abs);
    const lm = localExists ? Math.floor(fs.statSync(abs).mtimeMs) : 0;
    const rm = remoteList[key] ?? 0;
    const data = localExists ? fs.readFileSync(abs) : null;
    if (data && rm && known[key] === sha(data) && Math.abs(lm - rm) < 2000) {
      result.unchanged++;
      continue;
    }
    if (data && lm >= rm) {
      if (rm) {
        const remoteData = await r.read(key);
        if (sha(remoteData) === sha(data)) {
          known[key] = sha(data);
          result.unchanged++;
          continue;
        }
      }
      await r.write(key, data, lm);
      known[key] = sha(data);
      result.uploaded.push(key);
    } else if (rm) {
      const remoteData = await r.read(key);
      JSON.parse(remoteData.toString('utf8')); // never write a corrupt profile
      fs.mkdirSync(path.dirname(abs), { recursive: true });
      fs.writeFileSync(abs, remoteData);
      fs.utimesSync(abs, new Date(), new Date(rm));
      known[key] = sha(remoteData);
      result.downloaded.push(key);
    }
  }

  if (s.syncSettings) {
    const local = Buffer.from(JSON.stringify(prefsSnapshot(), null, 2));
    const rm = remoteList[SETTINGS_KEY] ?? 0;
    const localChanged = known[SETTINGS_KEY] !== sha(local);
    if (rm && !localChanged) {
      const remoteData = await r.read(SETTINGS_KEY);
      if (sha(remoteData) !== sha(local)) {
        updateSettings(JSON.parse(remoteData.toString('utf8')));
        known[SETTINGS_KEY] = sha(Buffer.from(JSON.stringify(prefsSnapshot(), null, 2)));
        result.downloaded.push(SETTINGS_KEY);
      } else result.unchanged++;
    } else if (localChanged || !rm) {
      await r.write(SETTINGS_KEY, local, Date.now());
      known[SETTINGS_KEY] = sha(local);
      result.uploaded.push(SETTINGS_KEY);
    }
  }

  writeJson(stateFile, known);
  updateSettings({ cloud: { lastSync: Date.now() } });
  if (result.downloaded.length) emit('profiles:changed', { instanceId: null });
  return result;
}
