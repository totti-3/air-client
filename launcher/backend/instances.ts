import fs from 'node:fs';
import path from 'node:path';
import AdmZip from 'adm-zip';
import { P, readJson, resolveInside, safeName, writeJson } from './paths';
import { getSettings, updateSettings } from './settings';
import { AIR_SUPPORTED_VERSIONS, InstanceType, isAirSupported, LOADER_LABEL } from './minecraft/loaders';
import { emit } from './events';

export interface Instance {
  id: string;
  name: string;
  type: InstanceType;
  mc: string;
  /** null = recommended build, resolved at launch */
  loaderVersion: string | null;
  /** '' = automatic (Mojang runtime matching the game version) */
  java: string;
  ramMb: number;
  jvmArgs: string;
  /** '' = the installation's own directory */
  gameDir: string;
  width: number;
  height: number;
  created: number;
  lastPlayed: number;
  playtimeSec: number;
  /** id of the launch profile produced by the last successful loader install */
  resolvedVersionId?: string;
  modpack?: { projectId: string; versionId: string; name: string };
}

const FILE = 'instance.json';

export function instanceDir(id: string): string {
  return resolveInside(P.instances, id);
}

/** Where Minecraft actually runs: saves, mods, config, resourcepacks all live here. */
export function gameDir(inst: Instance): string {
  return inst.gameDir ? inst.gameDir : instanceDir(inst.id);
}

export function listInstances(): Instance[] {
  if (!fs.existsSync(P.instances)) return [];
  const out: Instance[] = [];
  for (const d of fs.readdirSync(P.instances)) {
    const inst = readJson<Instance | null>(path.join(P.instances, d, FILE), null);
    if (inst && inst.id === d) out.push(inst);
  }
  return out.sort((a, b) => (b.lastPlayed || b.created) - (a.lastPlayed || a.created));
}

export function getInstance(id: string): Instance {
  const inst = readJson<Instance | null>(path.join(instanceDir(id), FILE), null);
  if (!inst) throw new Error('Installation not found');
  return inst;
}

function save(inst: Instance) {
  writeJson(path.join(instanceDir(inst.id), FILE), inst);
  emit('instances:changed', null);
}

function uniqueId(name: string): string {
  const base = safeName(name).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') || 'installation';
  let id = base;
  for (let i = 2; fs.existsSync(path.join(P.instances, id)); i++) id = `${base}-${i}`;
  return id;
}

function validate(type: InstanceType, mc: string) {
  if (!LOADER_LABEL[type]) throw new Error(`Unknown installation type: ${type}`);
  if (!mc) throw new Error('Select a Minecraft version');
  if (type === 'air' && !isAirSupported(mc)) {
    throw new Error(`Air Client is only available for Minecraft ${AIR_SUPPORTED_VERSIONS.join(', ')}.`);
  }
}

export interface CreateInput {
  name: string;
  type: InstanceType;
  mc: string;
  loaderVersion?: string | null;
  java?: string;
  ramMb?: number;
  jvmArgs?: string;
  gameDir?: string;
}

export function createInstance(input: CreateInput): Instance {
  validate(input.type, input.mc);
  const s = getSettings();
  const name = safeName(input.name || `${LOADER_LABEL[input.type]} ${input.mc}`);
  const inst: Instance = {
    id: uniqueId(name),
    name,
    type: input.type,
    mc: input.mc,
    loaderVersion: input.loaderVersion || null,
    java: input.java || '',
    ramMb: clampRam(input.ramMb ?? s.performance.defaultRamMb),
    jvmArgs: input.jvmArgs ?? '',
    gameDir: input.gameDir || '',
    width: 0,
    height: 0,
    created: Date.now(),
    lastPlayed: 0,
    playtimeSec: 0,
  };
  fs.mkdirSync(instanceDir(inst.id), { recursive: true });
  save(inst);
  if (!s.selectedInstance) updateSettings({ selectedInstance: inst.id });
  return inst;
}

function clampRam(mb: number): number {
  return Math.max(1024, Math.min(65536, Math.round(Number(mb) || 4096)));
}

export function updateInstance(id: string, patch: Partial<Instance>): Instance {
  const inst = getInstance(id);
  const next: Instance = { ...inst };
  if (patch.name != null) next.name = safeName(patch.name);
  if (patch.mc != null || patch.type != null) {
    next.type = patch.type ?? inst.type;
    next.mc = patch.mc ?? inst.mc;
    validate(next.type, next.mc);
    if (next.type !== inst.type || next.mc !== inst.mc) {
      next.resolvedVersionId = undefined;
      if (patch.loaderVersion === undefined) next.loaderVersion = null;
    }
  }
  if (patch.loaderVersion !== undefined) {
    next.loaderVersion = patch.loaderVersion || null;
    next.resolvedVersionId = undefined;
  }
  if (patch.java != null) next.java = patch.java;
  if (patch.ramMb != null) next.ramMb = clampRam(patch.ramMb);
  if (patch.jvmArgs != null) next.jvmArgs = patch.jvmArgs;
  if (patch.gameDir != null) next.gameDir = patch.gameDir;
  if (patch.width != null) next.width = Math.max(0, Math.round(patch.width));
  if (patch.height != null) next.height = Math.max(0, Math.round(patch.height));
  if (patch.resolvedVersionId !== undefined) next.resolvedVersionId = patch.resolvedVersionId;
  if (patch.lastPlayed != null) next.lastPlayed = patch.lastPlayed;
  if (patch.playtimeSec != null) next.playtimeSec = patch.playtimeSec;
  if (patch.modpack !== undefined) next.modpack = patch.modpack;
  save(next);
  return next;
}

export function deleteInstance(id: string) {
  const dir = instanceDir(id);
  if (!fs.existsSync(path.join(dir, FILE))) throw new Error('Installation not found');
  fs.rmSync(dir, { recursive: true, force: true });
  const s = getSettings();
  const remaining = listInstances();
  updateSettings({
    selectedInstance: s.selectedInstance === id ? (remaining[0]?.id ?? null) : s.selectedInstance,
    recentInstances: s.recentInstances.filter((x) => x !== id),
  });
  emit('instances:changed', null);
}

const SKIP_ON_COPY = new Set(['logs', 'crash-reports', '.air-cache']);

function copyDir(from: string, to: string, skipTop: Set<string>) {
  fs.mkdirSync(to, { recursive: true });
  for (const e of fs.readdirSync(from, { withFileTypes: true })) {
    if (skipTop.has(e.name)) continue;
    const a = path.join(from, e.name);
    const b = path.join(to, e.name);
    if (e.isDirectory()) copyDir(a, b, new Set());
    else if (e.isFile()) fs.copyFileSync(a, b);
  }
}

export function duplicateInstance(id: string, newName?: string): Instance {
  const src = getInstance(id);
  const name = safeName(newName || `${src.name} (copy)`);
  const copy: Instance = { ...src, id: uniqueId(name), name, created: Date.now(), lastPlayed: 0, playtimeSec: 0, gameDir: '' };
  copyDir(gameDir(src), instanceDir(copy.id), new Set([...SKIP_ON_COPY, FILE]));
  save(copy);
  return copy;
}

/** Packs an installation (metadata + game directory) into a single `.airinstance` zip. */
export function exportInstance(id: string, target: string, opts: { includeSaves: boolean }) {
  const inst = getInstance(id);
  const zip = new AdmZip();
  const { resolvedVersionId: _r, lastPlayed: _l, playtimeSec: _p, gameDir: _g, ...meta } = inst;
  zip.addFile('air-instance.json', Buffer.from(JSON.stringify({ format: 1, instance: meta }, null, 2)));
  const root = gameDir(inst);
  const skip = new Set([...SKIP_ON_COPY, FILE, ...(opts.includeSaves ? [] : ['saves'])]);
  const walk = (dir: string, rel: string) => {
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
      if (!rel && skip.has(e.name)) continue;
      const abs = path.join(dir, e.name);
      const r = rel ? `${rel}/${e.name}` : e.name;
      if (e.isDirectory()) walk(abs, r);
      else if (e.isFile()) zip.addLocalFile(abs, rel ? `files/${rel}` : 'files');
    }
  };
  if (fs.existsSync(root)) walk(root, '');
  zip.writeZip(target);
}

export function importInstance(file: string): Instance {
  const zip = new AdmZip(file);
  const metaEntry = zip.getEntry('air-instance.json');
  if (!metaEntry) throw new Error('Not an Air Client installation export (air-instance.json missing)');
  const meta = JSON.parse(metaEntry.getData().toString('utf8'));
  if (meta.format !== 1 || !meta.instance) throw new Error('Unsupported export format');
  const src = meta.instance as Instance;
  validate(src.type, src.mc);
  const name = safeName(src.name);
  const inst: Instance = {
    ...src,
    id: uniqueId(name),
    name,
    java: '',
    gameDir: '',
    created: Date.now(),
    lastPlayed: 0,
    playtimeSec: 0,
    ramMb: clampRam(src.ramMb),
  };
  const dir = instanceDir(inst.id);
  fs.mkdirSync(dir, { recursive: true });
  for (const e of zip.getEntries()) {
    if (e.isDirectory || !e.entryName.startsWith('files/')) continue;
    const dest = resolveInside(dir, e.entryName.slice('files/'.length));
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    fs.writeFileSync(dest, e.getData());
  }
  save(inst);
  return inst;
}

function dirSize(dir: string): number {
  let total = 0;
  try {
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
      const abs = path.join(dir, e.name);
      if (e.isDirectory()) total += dirSize(abs);
      else if (e.isFile()) total += fs.statSync(abs).size;
    }
  } catch {
    /* unreadable directory */
  }
  return total;
}

function count(dir: string, filter: (name: string) => boolean): number {
  try {
    return fs.readdirSync(dir).filter(filter).length;
  } catch {
    return 0;
  }
}

export function instanceInfo(id: string) {
  const inst = getInstance(id);
  const dir = gameDir(inst);
  return {
    instance: inst,
    directory: dir,
    sizeBytes: dirSize(dir),
    mods: count(path.join(dir, 'mods'), (n) => n.endsWith('.jar')),
    disabledMods: count(path.join(dir, 'mods'), (n) => n.endsWith('.jar.disabled')),
    resourcePacks: count(path.join(dir, 'resourcepacks'), (n) => !n.startsWith('.')),
    shaderPacks: count(path.join(dir, 'shaderpacks'), (n) => !n.startsWith('.') && !n.endsWith('.txt')),
    worlds: count(path.join(dir, 'saves'), (n) => fs.existsSync(path.join(dir, 'saves', n, 'level.dat'))),
    airSupported: inst.type === 'air' ? isAirSupported(inst.mc) : null,
  };
}

export function listWorlds(id: string): string[] {
  const saves = path.join(gameDir(getInstance(id)), 'saves');
  try {
    return fs.readdirSync(saves).filter((n) => fs.existsSync(path.join(saves, n, 'level.dat')));
  } catch {
    return [];
  }
}

export function markPlayed(id: string, seconds: number) {
  const inst = getInstance(id);
  updateInstance(id, { lastPlayed: Date.now(), playtimeSec: inst.playtimeSec + Math.max(0, Math.round(seconds)) });
}

export function selectInstance(id: string) {
  getInstance(id);
  const s = getSettings();
  updateSettings({ selectedInstance: id, recentInstances: [id, ...s.recentInstances.filter((x) => x !== id)].slice(0, 8) });
}
