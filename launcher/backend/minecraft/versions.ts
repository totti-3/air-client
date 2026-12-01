import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import AdmZip from 'adm-zip';
import { P } from '../paths';
import { FileSpec, VerifyMode, getJson, mavenPath } from '../net';
import { downloads } from '../downloads';

const MANIFEST_URL = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';

export interface ManifestEntry {
  id: string;
  type: 'release' | 'snapshot' | 'old_beta' | 'old_alpha';
  url: string;
  releaseTime: string;
}

let manifestCache: { at: number; data: { latest: { release: string; snapshot: string }; versions: ManifestEntry[] } } | null =
  null;

export async function manifest() {
  if (manifestCache && Date.now() - manifestCache.at < 10 * 60_000) return manifestCache.data;
  const file = path.join(P.cache, 'version_manifest_v2.json');
  try {
    const data = await getJson(MANIFEST_URL);
    fs.writeFileSync(file, JSON.stringify(data));
    manifestCache = { at: Date.now(), data };
  } catch (e) {
    // Offline: fall back to the last manifest we saw.
    if (!fs.existsSync(file)) throw e;
    manifestCache = { at: Date.now(), data: JSON.parse(fs.readFileSync(file, 'utf8')) };
  }
  return manifestCache!.data;
}

export async function listVersions(): Promise<ManifestEntry[]> {
  return (await manifest()).versions;
}

const OS_NAME = process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'osx' : 'linux';
const ARCH = process.arch === 'ia32' ? 'x86' : process.arch === 'arm64' ? 'arm64' : 'x64';

interface Rule {
  action: 'allow' | 'disallow';
  os?: { name?: string; arch?: string; version?: string };
  features?: Record<string, boolean>;
}

export function ruleOk(rules: Rule[] | undefined, features: Record<string, boolean> = {}): boolean {
  if (!rules) return true;
  let allow = false;
  for (const r of rules) {
    let match = true;
    if (r.os) {
      if (r.os.name && r.os.name !== OS_NAME) match = false;
      if (r.os.arch && r.os.arch !== ARCH) match = false;
      if (r.os.version && !new RegExp(r.os.version).test(os.release())) match = false;
    }
    if (r.features) {
      for (const [k, v] of Object.entries(r.features)) if (!!features[k] !== v) match = false;
    }
    if (match) allow = r.action === 'allow';
  }
  return allow;
}

export async function loadVersionJson(id: string): Promise<any> {
  const file = path.join(P.versions, id, `${id}.json`);
  if (fs.existsSync(file)) return JSON.parse(fs.readFileSync(file, 'utf8'));
  const entry = (await manifest()).versions.find((v) => v.id === id);
  if (!entry) throw new Error(`Unknown Minecraft version: ${id}`);
  const json = await getJson(entry.url);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(json));
  return json;
}

/** Loader profiles inherit from the vanilla version; flatten the chain. */
export async function resolveVersion(id: string): Promise<any> {
  const v = await loadVersionJson(id);
  if (!v.inheritsFrom) return v;
  const parent = await resolveVersion(v.inheritsFrom);
  const merged = { ...parent, ...v };
  merged.libraries = [...(v.libraries || []), ...(parent.libraries || [])];
  if (v.arguments || parent.arguments) {
    merged.arguments = {
      game: [...(parent.arguments?.game || []), ...(v.arguments?.game || [])],
      jvm: [...(parent.arguments?.jvm || []), ...(v.arguments?.jvm || [])],
    };
  }
  merged.minecraftArguments = v.minecraftArguments || parent.minecraftArguments;
  merged.jar = parent.jar || parent.id;
  merged.assetIndex = v.assetIndex || parent.assetIndex;
  merged.assets = v.assets || parent.assets;
  merged.downloads = v.downloads || parent.downloads;
  merged.javaVersion = v.javaVersion || parent.javaVersion;
  merged.logging = v.logging || parent.logging;
  return merged;
}

interface Lib {
  key: string;
  path: string;
  url?: string;
  sha1?: string;
  size?: number;
  native?: boolean;
  exclude?: string[];
}

export function normalizeLibs(ver: any): Lib[] {
  const seen = new Set<string>();
  const out: Lib[] = [];
  for (const lib of ver.libraries || []) {
    if (!ruleOk(lib.rules)) continue;
    const [g, a, , c] = String(lib.name).split('@')[0].split(':');
    const key = `${g}:${a}:${c || ''}`;
    let main: Lib | null = null;
    if (lib.downloads?.artifact) {
      const art = lib.downloads.artifact;
      main = { key, path: art.path || mavenPath(lib.name), url: art.url || undefined, sha1: art.sha1, size: art.size };
    } else if (!lib.natives) {
      const rel = mavenPath(lib.name);
      const base = (lib.url || 'https://libraries.minecraft.net/').replace(/\/?$/, '/');
      main = { key, path: rel, url: base + rel, sha1: typeof lib.sha1 === 'string' ? lib.sha1 : undefined, size: lib.size };
    }
    if (main && !seen.has(key)) {
      // the child profile (loader) is listed first and wins over vanilla
      seen.add(key);
      out.push(main);
    }
    const nativeKey = lib.natives?.[OS_NAME];
    if (nativeKey) {
      const cls = String(nativeKey).replace('${arch}', ARCH === 'x86' ? '32' : '64');
      const art = lib.downloads?.classifiers?.[cls];
      if (art) {
        out.push({
          key: `${key}:${cls}`,
          path: art.path,
          url: art.url,
          sha1: art.sha1,
          size: art.size,
          native: true,
          exclude: lib.extract?.exclude || [],
        });
      }
    }
  }
  return out;
}

export interface Prepared {
  ver: any;
  classpath: string[];
  nativesDir: string;
  clientJar: string;
}

/**
 * Makes sure everything a version needs is on disk and verified: client jar,
 * libraries, natives, asset index and asset objects. Runs through the download
 * manager so progress, speed and ETA are real.
 */
export async function prepareVersion(id: string, verify: VerifyMode = 'fast'): Promise<Prepared> {
  const ver = await resolveVersion(id);
  const baseId = ver.jar || ver.id;
  const clientJar = path.join(P.versions, baseId, `${baseId}.jar`);
  const files: FileSpec[] = [];
  if (ver.downloads?.client) {
    const c = ver.downloads.client;
    files.push({ url: c.url, dest: clientJar, sha1: c.sha1, size: c.size });
  }
  const libs = normalizeLibs(ver);
  for (const l of libs) {
    const dest = path.join(P.libraries, l.path);
    if (!l.url) {
      // produced locally by a Forge/NeoForge installer
      if (!fs.existsSync(dest)) throw new Error(`Missing loader library ${l.path} - repair the installation.`);
      continue;
    }
    files.push({ url: l.url, dest, sha1: l.sha1, size: l.size });
  }
  if (files.length) await downloads.start(`Minecraft ${id} - game files`, 'game', files, verify).done();

  const nativesDir = path.join(P.versions, id, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });
  for (const l of libs.filter((x) => x.native)) {
    const zip = new AdmZip(path.join(P.libraries, l.path));
    for (const e of zip.getEntries()) {
      if (e.isDirectory || e.entryName.startsWith('META-INF/') || l.exclude!.some((ex) => e.entryName.startsWith(ex))) continue;
      const target = path.join(nativesDir, path.basename(e.entryName));
      if (!fs.existsSync(target)) fs.writeFileSync(target, e.getData());
    }
  }

  const idx = ver.assetIndex;
  if (!idx) throw new Error(`Version ${id} has no asset index`);
  const idxFile = path.join(P.assets, 'indexes', `${idx.id}.json`);
  await downloads.start(`Minecraft ${id} - asset index`, 'game', [{ url: idx.url, dest: idxFile, sha1: idx.sha1, size: idx.size }], 'hash').done();
  const index = JSON.parse(fs.readFileSync(idxFile, 'utf8'));
  const seen = new Set<string>();
  const assetFiles: FileSpec[] = [];
  for (const o of Object.values<any>(index.objects)) {
    if (seen.has(o.hash)) continue;
    seen.add(o.hash);
    const sub = o.hash.slice(0, 2);
    assetFiles.push({
      url: `https://resources.download.minecraft.net/${sub}/${o.hash}`,
      dest: path.join(P.assets, 'objects', sub, o.hash),
      sha1: o.hash,
      size: o.size,
    });
  }
  await downloads.start(`Minecraft ${id} - assets`, 'game', assetFiles, verify).done();

  // Pre-1.7 versions read assets from a plain directory tree.
  if (index.virtual || index.map_to_resources) {
    const virt = path.join(P.assets, 'virtual', idx.id);
    for (const [name, o] of Object.entries<any>(index.objects)) {
      const target = path.join(virt, name);
      if (fs.existsSync(target)) continue;
      fs.mkdirSync(path.dirname(target), { recursive: true });
      fs.copyFileSync(path.join(P.assets, 'objects', o.hash.slice(0, 2), o.hash), target);
    }
  }

  const classpath = libs.filter((l) => !l.native).map((l) => path.join(P.libraries, l.path));
  classpath.push(clientJar);
  return { ver, classpath, nativesDir, clientJar };
}

function applyVars(str: string, vars: Record<string, string>): string {
  return str.replace(/\$\{(\w+)\}/g, (m, k) => (k in vars ? vars[k] : m));
}

function expandArgs(list: any[] | undefined, vars: Record<string, string>, features: Record<string, boolean>): string[] {
  const out: string[] = [];
  for (const a of list || []) {
    if (typeof a === 'string') {
      out.push(applyVars(a, vars));
      continue;
    }
    if (!ruleOk(a.rules, features)) continue;
    for (const v of ([] as string[]).concat(a.value)) out.push(applyVars(v, vars));
  }
  return out;
}

export interface LaunchContext {
  versionId: string;
  gameDir: string;
  nativesDir: string;
  classpath: string[];
  account: { name: string; uuid: string; accessToken: string; xuid?: string; type: 'msa' };
  width?: number;
  height?: number;
}

export function buildArgs(ver: any, ctx: LaunchContext) {
  const sep = path.delimiter;
  const customRes = !!(ctx.width && ctx.height);
  const vars: Record<string, string> = {
    auth_player_name: ctx.account.name,
    version_name: ctx.versionId,
    game_directory: ctx.gameDir,
    assets_root: P.assets,
    assets_index_name: ver.assetIndex.id,
    auth_uuid: ctx.account.uuid.replace(/-/g, ''),
    auth_access_token: ctx.account.accessToken,
    auth_session: `token:${ctx.account.accessToken}:${ctx.account.uuid.replace(/-/g, '')}`,
    clientid: '',
    auth_xuid: ctx.account.xuid || '',
    user_type: 'msa',
    version_type: 'Air Client',
    natives_directory: ctx.nativesDir,
    launcher_name: 'AirClient',
    launcher_version: '0.1.0',
    classpath: ctx.classpath.join(sep),
    classpath_separator: sep,
    library_directory: P.libraries,
    user_properties: '{}',
    game_assets: path.join(P.assets, 'virtual', ver.assetIndex.id),
    resolution_width: String(ctx.width || 1280),
    resolution_height: String(ctx.height || 720),
  };
  const features = { has_custom_resolution: customRes };
  let jvm: string[];
  let game: string[];
  if (ver.arguments) {
    jvm = expandArgs(ver.arguments.jvm, vars, features);
    game = expandArgs(ver.arguments.game, vars, features);
  } else {
    jvm = [`-Djava.library.path=${vars.natives_directory}`, '-cp', vars.classpath];
    game = String(ver.minecraftArguments || '')
      .split(' ')
      .filter(Boolean)
      .map((a) => applyVars(a, vars));
    if (customRes) game.push('--width', vars.resolution_width, '--height', vars.resolution_height);
  }
  return { jvm, game, mainClass: ver.mainClass as string };
}
