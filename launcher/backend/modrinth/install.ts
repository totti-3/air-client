import fs from 'node:fs';
import path from 'node:path';
import AdmZip from 'adm-zip';
import * as api from './api';
import { P, readJson, resolveInside, safeName, writeJson } from '../paths';
import { FileSpec } from '../net';
import { downloads } from '../downloads';
import { Instance, createInstance, gameDir, getInstance, instanceDir, updateInstance } from '../instances';
import { InstanceType, modrinthLoader } from '../minecraft/loaders';
import { emit } from '../events';

export class IncompatibleError extends Error {
  code = 'incompatible';
}

export interface ContentRecord {
  projectId: string;
  versionId: string;
  versionNumber: string;
  title: string;
  iconUrl?: string;
  type: api.ProjectType;
}

/** Per-installation index of what Modrinth Hub installed: relative file -> record. */
export function contentIndexFile(inst: Instance): string {
  return path.join(gameDir(inst), '.air', 'content.json');
}

export function readIndex(inst: Instance): Record<string, ContentRecord> {
  return readJson(contentIndexFile(inst), {});
}

export function writeIndex(inst: Instance, idx: Record<string, ContentRecord>) {
  writeJson(contentIndexFile(inst), idx);
}

export function folderFor(type: api.ProjectType, inst: Instance, world?: string): string {
  const dir = gameDir(inst);
  switch (type) {
    case 'mod':
      return path.join(dir, 'mods');
    case 'resourcepack':
      return path.join(dir, 'resourcepacks');
    case 'shader':
      return path.join(dir, 'shaderpacks');
    case 'datapack':
      if (!world) throw new Error('Select a world to install this datapack into.');
      return path.join(resolveInside(path.join(dir, 'saves'), world), 'datapacks');
    default:
      throw new Error(`${type} projects cannot be installed into an installation`);
  }
}

/** Loaders a file must be built for to run in this installation. */
export function acceptedLoaders(type: api.ProjectType, instType: InstanceType): string[] | null {
  if (type === 'resourcepack') return ['minecraft'];
  if (type === 'datapack') return ['datapack'];
  if (type === 'shader') return null; // Iris / OptiFine / vanilla packs share one folder
  const l = modrinthLoader(instType);
  if (!l) return [];
  return l === 'quilt' ? ['quilt', 'fabric'] : [l]; // Quilt loads Fabric mods
}

function compatible(v: any, mc: string, loaders: string[] | null): boolean {
  if (!v.game_versions.includes(mc)) return false;
  return loaders === null || v.loaders.some((l: string) => loaders.includes(l));
}

function describe(loaders: string[] | null, mc: string) {
  return `${loaders && loaders.length ? loaders[0] + ' ' : ''}${mc}`;
}

async function pickVersion(projectId: string, mc: string, loaders: string[] | null, title: string): Promise<any> {
  const list: any[] = await api.versions(projectId, { gameVersions: [mc], loaders: loaders ?? undefined });
  const ok = list.filter((v) => compatible(v, mc, loaders));
  if (!ok.length) throw new IncompatibleError(`${title} has no release for ${describe(loaders, mc)}.`);
  return ok.find((v) => v.version_type === 'release') || ok[0];
}

export interface InstallPlanItem {
  projectId: string;
  title: string;
  iconUrl?: string;
  type: api.ProjectType;
  version: any;
  reason: 'requested' | 'dependency';
  /** file of an older version of the same project that will be replaced */
  replaces?: string;
}

export interface InstallPlan {
  items: InstallPlanItem[];
  alreadyInstalled: string[];
  conflicts: string[];
  optional: Array<{ projectId: string; title: string }>;
}

/**
 * Steps 1-4 of an install: identify the installation, check game-version and
 * loader compatibility and resolve required dependencies recursively.
 * Throws IncompatibleError instead of ever picking an incompatible file.
 */
export interface InstallOptions {
  instanceId: string;
  projectId: string;
  versionId?: string;
  world?: string;
  /** install a multi-format project (e.g. mod + datapack) as this kind */
  as?: api.ProjectType;
}

export async function planInstall(opts: InstallOptions): Promise<InstallPlan> {
  const inst = getInstance(opts.instanceId);
  const index = readIndex(inst);
  const installedProjects = new Map(Object.entries(index).map(([file, r]) => [r.projectId, { file, r }]));
  const root = await api.project(opts.projectId);
  const rootType = opts.as || normalizeType(root);
  if (rootType === 'modpack') throw new Error('Modpacks are installed as their own installation.');
  if (rootType === 'plugin') throw new Error('Server plugins run on servers and cannot be installed into a client installation.');
  if (rootType === 'mod' && inst.type === 'vanilla') {
    throw new IncompatibleError(`"${inst.name}" is a Vanilla installation and cannot load mods. Pick a Fabric, Forge, NeoForge, Quilt or Air Client installation.`);
  }

  const plan: InstallPlan = { items: [], alreadyInstalled: [], conflicts: [], optional: [] };
  const visited = new Set<string>();

  const visit = async (proj: any, versionId: string | undefined, reason: 'requested' | 'dependency') => {
    if (visited.has(proj.id)) return;
    visited.add(proj.id);
    const type = reason === 'requested' && opts.as ? opts.as : normalizeType(proj);
    const loaders = acceptedLoaders(type, inst.type);
    let v: any;
    if (versionId) {
      v = await api.version(versionId);
      if (!compatible(v, inst.mc, loaders)) {
        throw new IncompatibleError(
          `${proj.title} ${v.version_number} is built for ${v.loaders.join('/')} ${v.game_versions.slice(-3).join(', ')} and is not compatible with "${inst.name}" (${describe(loaders, inst.mc)}).`,
        );
      }
    } else {
      v = await pickVersion(proj.id, inst.mc, loaders, proj.title);
    }
    const existing = installedProjects.get(proj.id);
    if (existing && existing.r.versionId === v.id && fs.existsSync(path.join(gameDir(inst), existing.file))) {
      plan.alreadyInstalled.push(proj.title);
    } else {
      plan.items.push({ projectId: proj.id, title: proj.title, iconUrl: proj.icon_url || undefined, type, version: v, reason, replaces: existing?.file });
    }
    const deps: any[] = v.dependencies || [];
    const depProjects: any[] = await api.projects([...new Set(deps.map((d) => d.project_id).filter(Boolean))]);
    const byId = new Map(depProjects.map((p) => [p.id, p]));
    for (const d of deps) {
      const dp = d.project_id ? byId.get(d.project_id) : null;
      if (d.dependency_type === 'required') {
        if (!dp) continue; // dependency not hosted on Modrinth - reported by the mod manager
        await visit(dp, d.version_id || undefined, 'dependency');
      } else if (d.dependency_type === 'incompatible' && dp && installedProjects.has(dp.id)) {
        plan.conflicts.push(`${proj.title} is incompatible with installed ${dp.title}`);
      } else if (d.dependency_type === 'optional' && dp && !installedProjects.has(dp.id)) {
        plan.optional.push({ projectId: dp.id, title: dp.title });
      }
    }
  };
  await visit(root, opts.versionId, 'requested');
  return plan;
}

function normalizeType(proj: any): api.ProjectType {
  const loaders: string[] = proj.loaders || [];
  if (proj.project_type === 'mod' && loaders.length && loaders.every((l) => l === 'datapack')) return 'datapack';
  const serverOnly = ['bukkit', 'spigot', 'paper', 'purpur', 'folia', 'velocity', 'bungeecord', 'waterfall', 'sponge'];
  if (proj.project_type === 'mod' && loaders.length && loaders.every((l) => serverOnly.includes(l))) return 'plugin';
  return proj.project_type;
}

/** Steps 5-9: download with real progress, verify sha512, place files, record them. */
export async function installProject(opts: InstallOptions) {
  const inst = getInstance(opts.instanceId);
  const plan = await planInstall(opts);
  if (plan.conflicts.length) throw new IncompatibleError(plan.conflicts.join('\n'));
  if (!plan.items.length) return { installed: [], alreadyInstalled: plan.alreadyInstalled, optional: plan.optional };
  const dir = gameDir(inst);
  const specs: FileSpec[] = [];
  const placed: Array<{ item: InstallPlanItem; rel: string }> = [];
  for (const item of plan.items) {
    const f = api.primaryFile(item.version);
    const folder = folderFor(item.type, inst, opts.world);
    const dest = resolveInside(folder, path.basename(f.filename));
    specs.push({ url: f.url, dest, sha512: f.hashes.sha512, size: f.size });
    placed.push({ item, rel: path.relative(dir, dest).replace(/\\/g, '/') });
  }
  const title = plan.items.length === 1 ? plan.items[0].title : `${plan.items[0].title} + ${plan.items.length - 1} dependencies`;
  await downloads.start(title, 'content', specs, 'hash').done();

  const index = readIndex(inst);
  for (const { item, rel } of placed) {
    if (item.replaces && item.replaces !== rel) {
      fs.rmSync(path.join(dir, item.replaces), { force: true });
      fs.rmSync(path.join(dir, `${item.replaces}.disabled`), { force: true });
      delete index[item.replaces];
    }
    index[rel] = {
      projectId: item.projectId,
      versionId: item.version.id,
      versionNumber: item.version.version_number,
      title: item.title,
      iconUrl: item.iconUrl,
      type: item.type,
    };
  }
  writeIndex(inst, index);
  emit('content:changed', { instanceId: inst.id });
  return {
    installed: placed.map((p) => ({ title: p.item.title, file: p.rel, version: p.item.version.version_number, reason: p.item.reason })),
    alreadyInstalled: plan.alreadyInstalled,
    optional: plan.optional,
  };
}

const MRPACK_HOSTS = new Set(['cdn.modrinth.com', 'github.com', 'raw.githubusercontent.com', 'gitlab.com']);

/** Installs a Modrinth modpack (.mrpack) as its own, separate installation. */
export async function installModpack(opts: { projectId: string; versionId?: string; name?: string }): Promise<Instance> {
  const proj = await api.project(opts.projectId);
  if (proj.project_type !== 'modpack') throw new Error(`${proj.title} is not a modpack`);
  const all: any[] = await api.versions(proj.id);
  const v = opts.versionId ? await api.version(opts.versionId) : all.find((x) => x.version_type === 'release') || all[0];
  if (!v) throw new Error(`${proj.title} has no downloadable versions`);
  const f = api.primaryFile(v);
  const pack = path.join(P.cache, 'modpacks', `${v.id}.mrpack`);
  await downloads.start(`${proj.title} (modpack)`, 'modpack', [{ url: f.url, dest: pack, sha512: f.hashes.sha512, size: f.size }], 'hash').done();

  const zip = new AdmZip(pack);
  const idxEntry = zip.getEntry('modrinth.index.json');
  if (!idxEntry) throw new Error('Invalid modpack: modrinth.index.json missing');
  const idx = JSON.parse(idxEntry.getData().toString('utf8'));
  if (idx.game !== 'minecraft') throw new Error(`Unsupported modpack game: ${idx.game}`);
  const deps = idx.dependencies || {};
  const mc: string = deps.minecraft;
  let type: InstanceType = 'vanilla';
  let loaderVersion: string | null = null;
  if (deps['fabric-loader']) [type, loaderVersion] = ['fabric', deps['fabric-loader']];
  else if (deps['quilt-loader']) [type, loaderVersion] = ['quilt', deps['quilt-loader']];
  else if (deps.neoforge) [type, loaderVersion] = ['neoforge', deps.neoforge];
  else if (deps.forge) [type, loaderVersion] = ['forge', `${mc}-${deps.forge}`];
  if (!mc) throw new Error('Invalid modpack: no Minecraft version declared');

  const inst = createInstance({ name: safeName(opts.name || proj.title), type, mc, loaderVersion });
  try {
    const dir = instanceDir(inst.id);
    const specs: FileSpec[] = [];
    const index: Record<string, ContentRecord> = {};
    for (const file of idx.files || []) {
      if (file.env?.client === 'unsupported') continue;
      const url: string = file.downloads?.[0];
      if (!url || !MRPACK_HOSTS.has(new URL(url).hostname)) throw new Error(`Modpack references a file from a disallowed host: ${url}`);
      specs.push({ url, dest: resolveInside(dir, file.path), sha512: file.hashes?.sha512, sha1: file.hashes?.sha1, size: file.fileSize });
    }
    if (specs.length) await downloads.start(`${proj.title} - ${specs.length} files`, 'modpack', specs, 'hash').done();
    for (const prefix of ['overrides/', 'client-overrides/']) {
      for (const e of zip.getEntries()) {
        if (e.isDirectory || !e.entryName.startsWith(prefix)) continue;
        const dest = resolveInside(dir, e.entryName.slice(prefix.length));
        fs.mkdirSync(path.dirname(dest), { recursive: true });
        fs.writeFileSync(dest, e.getData());
      }
    }
    writeIndex(inst, index);
    return updateInstance(inst.id, { modpack: { projectId: proj.id, versionId: v.id, name: `${proj.title} ${v.version_number}` } });
  } catch (e) {
    // A half-installed pack must not linger as a broken installation.
    fs.rmSync(instanceDir(inst.id), { recursive: true, force: true });
    emit('instances:changed', null);
    throw e;
  }
}

/** Saves a project file (e.g. a server plugin) to a folder the user picked. */
export async function downloadTo(versionId: string, folder: string): Promise<string> {
  const v = await api.version(versionId);
  const f = api.primaryFile(v);
  const dest = resolveInside(folder, path.basename(f.filename));
  await downloads.start(f.filename, 'content', [{ url: f.url, dest, sha512: f.hashes.sha512, size: f.size }], 'hash').done();
  return dest;
}
