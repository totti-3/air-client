import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { P } from '../paths';
import { getJson, request } from '../net';
import { downloads } from '../downloads';
import { emit } from '../events';

export type InstanceType = 'vanilla' | 'air' | 'fabric' | 'forge' | 'neoforge' | 'quilt';

export const LOADER_LABEL: Record<InstanceType, string> = {
  vanilla: 'Vanilla',
  air: 'Air Client',
  fabric: 'Fabric',
  forge: 'Forge',
  neoforge: 'NeoForge',
  quilt: 'Quilt',
};

/**
 * The only Minecraft versions the Air Client modification is built and tested
 * for. The launcher never offers or launches the mod on anything else.
 */
export const AIR_SUPPORTED_VERSIONS = ['1.21.11', '26.3'] as const;

export function isAirSupported(mc: string): boolean {
  return (AIR_SUPPORTED_VERSIONS as readonly string[]).includes(mc);
}

/** Modrinth loader id for an installation type. */
export function modrinthLoader(type: InstanceType): string | null {
  if (type === 'vanilla') return null;
  return type === 'air' ? 'fabric' : type;
}

const FABRIC_META = 'https://meta.fabricmc.net/v2';
const QUILT_META = 'https://meta.quiltmc.org/v3';
const FORGE_MAVEN = 'https://maven.minecraftforge.net/net/minecraftforge/forge';
const FORGE_META = 'https://files.minecraftforge.net/net/minecraftforge/forge/maven-metadata.json';
const NEOFORGE_API = 'https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge';

const cache = new Map<string, { at: number; value: any }>();
async function cached<T>(key: string, load: () => Promise<T>): Promise<T> {
  const hit = cache.get(key);
  if (hit && Date.now() - hit.at < 10 * 60_000) return hit.value;
  const value = await load();
  cache.set(key, { at: Date.now(), value });
  return value;
}

/** Minecraft versions a loader can be installed for (queried live from the loader's own metadata). */
export async function supportedGameVersions(type: InstanceType): Promise<string[] | null> {
  switch (type) {
    case 'vanilla':
      return null; // everything in Mojang's manifest
    case 'air':
      return [...AIR_SUPPORTED_VERSIONS];
    case 'fabric':
      return cached('fabric-games', async () => (await getJson<any[]>(`${FABRIC_META}/versions/game`)).map((v) => v.version));
    case 'quilt':
      return cached('quilt-games', async () => (await getJson<any[]>(`${QUILT_META}/versions/game`)).map((v) => v.version));
    case 'forge':
      return cached('forge-games', async () => {
        const meta = await getJson<Record<string, string[]>>(FORGE_META);
        return Object.keys(meta).reverse();
      });
    case 'neoforge':
      return cached('neoforge-games', async () => {
        const all = (await getJson<{ versions: string[] }>(NEOFORGE_API)).versions;
        const set = new Set<string>();
        for (const v of all) set.add(neoforgeGameVersion(v));
        return [...set].reverse();
      });
  }
}

/** NeoForge `21.1.x` targets Minecraft 1.21.1; `26.2.x` targets 26.2. */
function neoforgeGameVersion(v: string): string {
  const [a, b] = v.split('.');
  if (Number(a) >= 26) return `${a}.${b}`;
  return b === '0' ? `1.${a}` : `1.${a}.${b}`;
}

/** Loader builds available for one Minecraft version, newest first. */
export async function loaderVersions(type: InstanceType, mc: string): Promise<string[]> {
  switch (type) {
    case 'vanilla':
      return [];
    case 'air':
    case 'fabric':
      return (await getJson<any[]>(`${FABRIC_META}/versions/loader/${encodeURIComponent(mc)}`)).map((l) => l.loader.version);
    case 'quilt':
      return (await getJson<any[]>(`${QUILT_META}/versions/loader/${encodeURIComponent(mc)}`)).map((l) => l.loader.version);
    case 'forge': {
      const meta = await cached('forge-meta', () => getJson<Record<string, string[]>>(FORGE_META));
      return [...(meta[mc] || [])].reverse();
    }
    case 'neoforge': {
      const all = (await cached('neoforge-all', () => getJson<{ versions: string[] }>(NEOFORGE_API))).versions;
      return all.filter((v) => neoforgeGameVersion(v) === mc).reverse();
    }
  }
}

function pickStable(list: string[]): string | undefined {
  return list.find((v) => !/(alpha|beta|rc|pre|snapshot)/i.test(v)) || list[0];
}

function writeProfile(profile: any): string {
  const file = path.join(P.versions, profile.id, `${profile.id}.json`);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(profile));
  return profile.id;
}

function versionDirs(): string[] {
  if (!fs.existsSync(P.versions)) return [];
  return fs.readdirSync(P.versions).filter((d) => fs.existsSync(path.join(P.versions, d, `${d}.json`)));
}

function runInstaller(java: string, jar: string): Promise<void> {
  // The official installers expect a launcher directory with launcher_profiles.json.
  const prof = path.join(P.meta, 'launcher_profiles.json');
  if (!fs.existsSync(prof)) fs.writeFileSync(prof, JSON.stringify({ profiles: {}, version: 3 }));
  const exe = java.replace(/javaw(\.exe)?$/i, 'java$1');
  return new Promise((resolve, reject) => {
    const child = spawn(fs.existsSync(exe) ? exe : java, ['-jar', jar, '--installClient', P.meta], {
      cwd: P.meta,
      windowsHide: true,
    });
    let tail = '';
    const feed = (d: Buffer) => {
      const text = d.toString();
      tail = (tail + text).slice(-2000);
      for (const line of text.split(/\r?\n/)) if (line.trim()) emit('launch:log', { instanceId: null, line: `[installer] ${line}` });
    };
    child.stdout.on('data', feed);
    child.stderr.on('data', feed);
    child.on('error', reject);
    child.on('exit', (code) =>
      code === 0 ? resolve() : reject(new Error(`Loader installer failed (exit ${code}).\n${tail.split(/\r?\n/).slice(-6).join('\n')}`)),
    );
  });
}

async function installerBased(label: string, url: string, jarName: string, java: string, match: (id: string) => boolean) {
  const existing = versionDirs().find(match);
  if (existing) return existing;
  const jar = path.join(P.cache, 'installers', jarName);
  const head = await request(url, { method: 'HEAD' });
  if (!head.ok) throw new Error(`${label} installer not found (${head.status}). This loader version may not exist.`);
  await downloads.start(`${label} installer`, 'loader', [{ url, dest: jar }]).done();
  emit('launch:status', { instanceId: null, text: `Running ${label} installer…` });
  await runInstaller(java, jar);
  const found = versionDirs().find(match);
  if (!found) throw new Error(`${label} installer finished but no version profile was created`);
  return found;
}

export interface LoaderResult {
  /** id of the version profile to launch */
  versionId: string;
  loaderVersion: string | null;
}

/**
 * Installs the loader for an installation and returns the profile to launch.
 * `java` is only needed for the installer-based loaders (Forge, NeoForge).
 */
export async function installLoader(
  type: InstanceType,
  mc: string,
  wanted: string | null | undefined,
  java: () => Promise<string>,
): Promise<LoaderResult> {
  if (type === 'vanilla') return { versionId: mc, loaderVersion: null };
  if (type === 'air' && !isAirSupported(mc)) {
    throw new Error(`Air Client does not support Minecraft ${mc}. Supported: ${AIR_SUPPORTED_VERSIONS.join(', ')}.`);
  }
  const available = await loaderVersions(type, mc).catch(() => [] as string[]);
  if (!available.length) throw new Error(`${LOADER_LABEL[type]} is not available for Minecraft ${mc}.`);
  const version = wanted && available.includes(wanted) ? wanted : pickStable(available)!;

  if (type === 'fabric' || type === 'air' || type === 'quilt') {
    const base = type === 'quilt' ? QUILT_META : FABRIC_META;
    const id = `${type === 'quilt' ? 'quilt-loader' : 'fabric-loader'}-${version}-${mc}`;
    if (!versionDirs().includes(id)) {
      const profile = await getJson(`${base}/versions/loader/${encodeURIComponent(mc)}/${encodeURIComponent(version)}/profile/json`);
      writeProfile(profile);
      return { versionId: profile.id, loaderVersion: version };
    }
    return { versionId: id, loaderVersion: version };
  }
  if (type === 'forge') {
    const full = version.includes(mc) ? version : `${mc}-${version}`;
    const build = full.slice(mc.length + 1);
    const versionId = await installerBased(
      `Forge ${full}`,
      `${FORGE_MAVEN}/${full}/forge-${full}-installer.jar`,
      `forge-${full}-installer.jar`,
      await java(),
      (d) => /forge/i.test(d) && !/neoforge/i.test(d) && d.includes(mc) && d.includes(build),
    );
    return { versionId, loaderVersion: version };
  }
  const versionId = await installerBased(
    `NeoForge ${version}`,
    `https://maven.neoforged.net/releases/net/neoforged/neoforge/${version}/neoforge-${version}-installer.jar`,
    `neoforge-${version}-installer.jar`,
    await java(),
    (d) => /neoforge/i.test(d) && d.includes(version),
  );
  return { versionId, loaderVersion: version };
}
