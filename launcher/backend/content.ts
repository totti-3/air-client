import fs from 'node:fs';
import path from 'node:path';
import AdmZip from 'adm-zip';
import * as api from './modrinth/api';
import { ContentRecord, acceptedLoaders, folderFor, installProject, readIndex, writeIndex } from './modrinth/install';
import { Instance, gameDir, getInstance } from './instances';
import { hashFile } from './net';
import { resolveInside } from './paths';
import { modrinthLoader } from './minecraft/loaders';
import { emit } from './events';

export type ContentKind = 'mod' | 'resourcepack' | 'shader' | 'datapack';

export interface ContentItem {
  file: string;
  rel: string;
  name: string;
  description: string;
  version: string;
  icon?: string;
  enabled: boolean;
  sizeBytes: number;
  modId?: string;
  loaders: string[];
  depends: string[];
  modrinth?: ContentRecord;
  issues: string[];
  /** resource packs / shaders: currently selected in the game options */
  active?: boolean;
  packFormat?: number;
}

function dataUrl(buf: Buffer | null | undefined): string | undefined {
  if (!buf || buf.length > 512 * 1024) return undefined;
  return `data:image/png;base64,${buf.toString('base64')}`;
}

const IMPLICIT_DEPS = new Set(['minecraft', 'java', 'fabricloader', 'fabric-loader', 'quilt_loader', 'forge', 'neoforge', 'fabric']);

function readModJar(file: string): Partial<ContentItem> {
  const out: Partial<ContentItem> = { loaders: [], depends: [] };
  let zip: AdmZip;
  try {
    zip = new AdmZip(file);
  } catch {
    return { ...out, issues: ['File is not a readable jar'] };
  }
  const text = (name: string) => zip.getEntry(name)?.getData().toString('utf8');
  const fabric = text('fabric.mod.json');
  const quilt = text('quilt.mod.json');
  const forgeToml = text('META-INF/mods.toml');
  const neoToml = text('META-INF/neoforge.mods.toml');
  if (fabric) {
    try {
      // some mods ship raw newlines inside JSON strings
      const j = JSON.parse(fabric.replace(/[\r\n\t]+/g, ' '));
      out.loaders!.push('fabric');
      out.modId = j.id;
      out.name = j.name || j.id;
      out.description = j.description || '';
      out.version = j.version;
      out.depends = Object.keys(j.depends || {}).filter((d) => !IMPLICIT_DEPS.has(d));
      const icon = typeof j.icon === 'string' ? j.icon : j.icon && Object.values<string>(j.icon).pop();
      if (icon) out.icon = dataUrl(zip.getEntry(icon.replace(/^\.?\//, ''))?.getData());
    } catch {
      out.issues = ['fabric.mod.json could not be parsed'];
    }
  }
  if (quilt) {
    try {
      const q = JSON.parse(quilt).quilt_loader;
      out.loaders!.push('quilt');
      out.modId ??= q.id;
      out.name ??= q.metadata?.name || q.id;
      out.description ??= q.metadata?.description || '';
      out.version ??= q.version;
      if (!fabric) {
        out.depends = (q.depends || []).map((d: any) => (typeof d === 'string' ? d : d.id)).filter((d: string) => d && !IMPLICIT_DEPS.has(d));
        const icon = typeof q.metadata?.icon === 'string' ? q.metadata.icon : null;
        if (icon) out.icon = dataUrl(zip.getEntry(icon)?.getData());
      }
    } catch {
      /* ignore broken quilt metadata when fabric metadata exists */
    }
  }
  for (const [toml, loader] of [
    [forgeToml, 'forge'],
    [neoToml, 'neoforge'],
  ] as const) {
    if (!toml) continue;
    out.loaders!.push(loader);
    const pick = (key: string) => new RegExp(`^\\s*${key}\\s*=\\s*(?:"([^"]*)"|'''([\\s\\S]*?)''')`, 'm').exec(toml);
    const val = (key: string) => {
      const m = pick(key);
      return m ? (m[1] ?? m[2] ?? '').trim() : undefined;
    };
    out.modId ??= val('modId');
    out.name ??= val('displayName') || out.modId;
    out.description ??= val('description') || '';
    const ver = val('version');
    out.version ??= ver && !ver.includes('${') ? ver : undefined;
    const logo = val('logoFile');
    if (logo && !out.icon) out.icon = dataUrl(zip.getEntry(logo)?.getData());
    if (!out.depends!.length) {
      const deps = [...toml.matchAll(/\[\[dependencies\.[^\]]+\]\][\s\S]*?modId\s*=\s*"([^"]+)"[\s\S]*?(?:mandatory\s*=\s*(true|false)|type\s*=\s*"(\w+)")/g)];
      out.depends = deps.filter((m) => m[2] === 'true' || m[3] === 'required').map((m) => m[1]).filter((d) => !IMPLICIT_DEPS.has(d));
    }
  }
  if (!out.version) {
    const mf = text('META-INF/MANIFEST.MF');
    out.version = mf ? /Implementation-Version:\s*(.+)/.exec(mf)?.[1]?.trim() : undefined;
  }
  return out;
}

function readPack(file: string, isDir: boolean): Partial<ContentItem> {
  try {
    let mcmeta: string | undefined;
    let png: Buffer | undefined;
    if (isDir) {
      const m = path.join(file, 'pack.mcmeta');
      if (fs.existsSync(m)) mcmeta = fs.readFileSync(m, 'utf8');
      const p = path.join(file, 'pack.png');
      if (fs.existsSync(p)) png = fs.readFileSync(p);
    } else {
      const zip = new AdmZip(file);
      mcmeta = zip.getEntry('pack.mcmeta')?.getData().toString('utf8');
      png = zip.getEntry('pack.png')?.getData();
    }
    if (!mcmeta) return {};
    const j = JSON.parse(mcmeta.replace(/^﻿/, ''));
    const d = j.pack?.description;
    const flatten = (x: any): string => (typeof x === 'string' ? x : Array.isArray(x) ? x.map(flatten).join('') : x?.text ? x.text + flatten(x.extra || []) : '');
    return { description: flatten(d).replace(/§./g, ''), packFormat: j.pack?.pack_format ?? j.pack?.min_format, icon: dataUrl(png) };
  } catch {
    return {};
  }
}

function folder(inst: Instance, kind: ContentKind, world?: string): string {
  return folderFor(kind, inst, world);
}

function readOptions(inst: Instance): string[] {
  try {
    return fs.readFileSync(path.join(gameDir(inst), 'options.txt'), 'utf8').split(/\r?\n/);
  } catch {
    return [];
  }
}

function activeResourcePacks(inst: Instance): string[] {
  const line = readOptions(inst).find((l) => l.startsWith('resourcePacks:'));
  if (!line) return [];
  try {
    return (JSON.parse(line.slice('resourcePacks:'.length)) as string[]).filter((p) => p.startsWith('file/')).map((p) => p.slice(5));
  } catch {
    return [];
  }
}

function activeShader(inst: Instance): string | null {
  try {
    const props = fs.readFileSync(path.join(gameDir(inst), 'config', 'iris.properties'), 'utf8');
    const enabled = /^enableShaders=(.*)$/m.exec(props)?.[1]?.trim() !== 'false';
    const pack = /^shaderPack=(.*)$/m.exec(props)?.[1]?.trim();
    return enabled && pack ? pack : null;
  } catch {
    return null;
  }
}

export async function listContent(instanceId: string, kind: ContentKind, world?: string): Promise<ContentItem[]> {
  const inst = getInstance(instanceId);
  let dir: string;
  try {
    dir = folder(inst, kind, world);
  } catch {
    return [];
  }
  if (!fs.existsSync(dir)) return [];
  const index = readIndex(inst);
  const root = gameDir(inst);
  const activePacks = kind === 'resourcepack' ? activeResourcePacks(inst) : [];
  const shader = kind === 'shader' ? activeShader(inst) : null;
  const items: ContentItem[] = [];
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    if (e.name.startsWith('.')) continue;
    const abs = path.join(dir, e.name);
    const disabled = e.name.endsWith('.disabled');
    const base = disabled ? e.name.slice(0, -'.disabled'.length) : e.name;
    if (kind === 'mod' && !(e.isFile() && base.endsWith('.jar'))) continue;
    if (kind !== 'mod' && !(e.isDirectory() || base.endsWith('.zip'))) continue;
    if (kind === 'shader' && e.isFile() && !base.endsWith('.zip')) continue;
    const rel = path.relative(root, path.join(dir, base)).replace(/\\/g, '/');
    const rec = index[rel];
    const meta = kind === 'mod' ? readModJar(abs) : readPack(abs, e.isDirectory());
    items.push({
      file: e.name,
      rel,
      name: meta.name || rec?.title || base.replace(/\.(jar|zip)$/, ''),
      description: meta.description || '',
      version: meta.version || rec?.versionNumber || '',
      icon: meta.icon || rec?.iconUrl,
      enabled: !disabled,
      sizeBytes: e.isFile() ? fs.statSync(abs).size : 0,
      modId: meta.modId,
      loaders: meta.loaders || [],
      depends: meta.depends || [],
      modrinth: rec,
      issues: [...(meta.issues || [])],
      active: kind === 'resourcepack' ? activePacks.includes(base) : kind === 'shader' ? shader === base : undefined,
      packFormat: meta.packFormat,
    });
  }
  if (kind === 'mod') diagnose(inst, items);
  return items.sort((a, b) => a.name.localeCompare(b.name));
}

/** Duplicate ids, wrong-loader jars and missing required dependencies. */
function diagnose(inst: Instance, items: ContentItem[]) {
  const enabled = items.filter((i) => i.enabled);
  const byId = new Map<string, ContentItem[]>();
  for (const i of enabled) if (i.modId) byId.set(i.modId, [...(byId.get(i.modId) || []), i]);
  const accepted = acceptedLoaders('mod', inst.type) || [];
  for (const i of items) {
    if (inst.type === 'vanilla') i.issues.push('Vanilla installations do not load mods');
    else if (i.loaders.length && !i.loaders.some((l) => accepted.includes(l))) {
      i.issues.push(`Built for ${i.loaders.join('/')} - this installation uses ${modrinthLoader(inst.type)}`);
    }
    if (!i.enabled) continue;
    if (i.modId && (byId.get(i.modId)?.length || 0) > 1) {
      i.issues.push(`Duplicate: ${byId.get(i.modId)!.filter((x) => x !== i).map((x) => x.file).join(', ')} provides the same mod`);
    }
    for (const dep of i.depends) {
      const alias = dep === 'fabric-api' ? ['fabric-api', 'fabric'] : [dep];
      if (!alias.some((a) => byId.has(a)) && !/^fabric-.*-v\d+$/.test(dep)) i.issues.push(`Missing dependency: ${dep}`);
      else if (/^fabric-.*-v\d+$/.test(dep) && !byId.has('fabric-api') && !byId.has(dep)) i.issues.push('Missing dependency: fabric-api');
    }
    i.issues = [...new Set(i.issues)];
  }
}

function locate(instanceId: string, kind: ContentKind, file: string, world?: string) {
  const inst = getInstance(instanceId);
  const dir = folder(inst, kind, world);
  return { inst, dir, abs: resolveInside(dir, file) };
}

export function setContentEnabled(instanceId: string, kind: ContentKind, file: string, enabled: boolean, world?: string) {
  const { inst, dir, abs } = locate(instanceId, kind, file, world);
  const isDisabled = file.endsWith('.disabled');
  if (enabled === !isDisabled) return;
  const target = enabled ? resolveInside(dir, file.slice(0, -'.disabled'.length)) : `${abs}.disabled`;
  fs.renameSync(abs, target);
  emit('content:changed', { instanceId: inst.id });
}

export function removeContent(instanceId: string, kind: ContentKind, file: string, world?: string) {
  const { inst, dir, abs } = locate(instanceId, kind, file, world);
  fs.rmSync(abs, { recursive: true, force: true });
  const base = file.endsWith('.disabled') ? file.slice(0, -'.disabled'.length) : file;
  const rel = path.relative(gameDir(inst), path.join(dir, base)).replace(/\\/g, '/');
  const index = readIndex(inst);
  if (index[rel]) {
    delete index[rel];
    writeIndex(inst, index);
  }
  emit('content:changed', { instanceId: inst.id });
}

export interface UpdateInfo {
  file: string;
  title: string;
  current: string;
  latest: string;
  projectId: string;
  versionId: string;
}

/** Asks Modrinth (by file hash) which installed files have a newer compatible version. */
export async function checkUpdates(instanceId: string, kind: ContentKind, world?: string): Promise<UpdateInfo[]> {
  const inst = getInstance(instanceId);
  const dir = folder(inst, kind, world);
  if (!fs.existsSync(dir)) return [];
  const files = fs.readdirSync(dir, { withFileTypes: true }).filter((e) => e.isFile() && /\.(jar|zip)(\.disabled)?$/.test(e.name));
  const hashes = new Map<string, string>();
  for (const f of files) hashes.set(await hashFile(path.join(dir, f.name), 'sha1'), f.name);
  const loaders = acceptedLoaders(kind, inst.type) ?? ['iris', 'optifine', 'canvas', 'vanilla', 'minecraft'];
  if (!loaders.length) return [];
  const [current, latest] = await Promise.all([
    api.versionsByHashes([...hashes.keys()]),
    api.latestByHashes([...hashes.keys()], loaders, [inst.mc]),
  ]);
  // Adopt files that were dropped in manually so they can be managed from now on.
  const index = readIndex(inst);
  const projectIds = [...new Set(Object.values<any>(current).map((v) => v.project_id))];
  const projs = new Map((await api.projects(projectIds)).map((p: any) => [p.id, p]));
  let adopted = false;
  const out: UpdateInfo[] = [];
  for (const [hash, name] of hashes) {
    const cur = current[hash];
    if (!cur) continue;
    const base = name.replace(/\.disabled$/, '');
    const rel = path.relative(gameDir(inst), path.join(dir, base)).replace(/\\/g, '/');
    const proj: any = projs.get(cur.project_id);
    if (!index[rel] && proj) {
      index[rel] = { projectId: cur.project_id, versionId: cur.id, versionNumber: cur.version_number, title: proj.title, iconUrl: proj.icon_url || undefined, type: kind };
      adopted = true;
    }
    const next = latest[hash];
    if (next && next.id !== cur.id && new Date(next.date_published) > new Date(cur.date_published)) {
      out.push({ file: name, title: proj?.title || base, current: cur.version_number, latest: next.version_number, projectId: cur.project_id, versionId: next.id });
    }
  }
  if (adopted) writeIndex(inst, index);
  return out;
}

export async function updateContent(instanceId: string, kind: ContentKind, update: UpdateInfo, world?: string) {
  const inst = getInstance(instanceId);
  const dir = folder(inst, kind, world);
  const wasDisabled = update.file.endsWith('.disabled');
  const res = await installProject({ instanceId, projectId: update.projectId, versionId: update.versionId, world });
  // installProject replaces the indexed file; also drop an un-indexed old file.
  const old = resolveInside(dir, update.file);
  const stillNeeded = res.installed.some((i) => path.basename(i.file) === update.file.replace(/\.disabled$/, ''));
  if (!stillNeeded) fs.rmSync(old, { force: true });
  if (wasDisabled) {
    const fresh = res.installed.find((i) => i.reason === 'requested');
    if (fresh) fs.renameSync(path.join(gameDir(inst), fresh.file), path.join(gameDir(inst), `${fresh.file}.disabled`));
  }
  emit('content:changed', { instanceId });
  return res;
}

/** Resource packs are activated the same way the game does it: the resourcePacks line in options.txt. */
export function setResourcePackActive(instanceId: string, file: string, active: boolean) {
  const inst = getInstance(instanceId);
  const optFile = path.join(gameDir(inst), 'options.txt');
  const lines = readOptions(inst).filter((l) => l.length);
  const key = 'resourcePacks:';
  let list: string[] = ['vanilla'];
  const at = lines.findIndex((l) => l.startsWith(key));
  if (at >= 0) {
    try {
      list = JSON.parse(lines[at].slice(key.length));
    } catch {
      /* keep default */
    }
  }
  const entry = `file/${file}`;
  list = list.filter((p) => p !== entry);
  if (active) list.push(entry);
  const line = key + JSON.stringify(list);
  if (at >= 0) lines[at] = line;
  else lines.push(line);
  fs.mkdirSync(path.dirname(optFile), { recursive: true });
  fs.writeFileSync(optFile, lines.join('\n') + '\n');
  emit('content:changed', { instanceId });
}

/** Whether a shader loader is installed, so the UI can say why shaders will not show up. */
export async function shaderSupport(instanceId: string): Promise<{ loader: 'iris' | 'optifine' | null }> {
  const mods = await listContent(instanceId, 'mod');
  if (mods.some((m) => m.enabled && (m.modId === 'iris' || /^iris/i.test(m.file)))) return { loader: 'iris' };
  if (mods.some((m) => m.enabled && /optifine|optifabric/i.test(m.file))) return { loader: 'optifine' };
  return { loader: null };
}

/** Selects a shader pack through Iris' own config file. */
export function setShaderActive(instanceId: string, file: string | null) {
  const inst = getInstance(instanceId);
  const cfg = path.join(gameDir(inst), 'config', 'iris.properties');
  let lines: string[] = [];
  try {
    lines = fs.readFileSync(cfg, 'utf8').split(/\r?\n/).filter((l) => l.length);
  } catch {
    /* new config */
  }
  const set = (k: string, v: string) => {
    const i = lines.findIndex((l) => l.startsWith(`${k}=`));
    if (i >= 0) lines[i] = `${k}=${v}`;
    else lines.push(`${k}=${v}`);
  };
  set('shaderPack', file ?? '');
  set('enableShaders', file ? 'true' : 'false');
  fs.mkdirSync(path.dirname(cfg), { recursive: true });
  fs.writeFileSync(cfg, lines.join('\n') + '\n');
  emit('content:changed', { instanceId });
}

/** Zips the installation's config directory into backups/. */
export function backupConfigs(instanceId: string): string {
  const inst = getInstance(instanceId);
  const dir = gameDir(inst);
  const cfg = path.join(dir, 'config');
  if (!fs.existsSync(cfg)) throw new Error('This installation has no config directory yet.');
  const zip = new AdmZip();
  zip.addLocalFolder(cfg, 'config');
  if (fs.existsSync(path.join(dir, 'options.txt'))) zip.addLocalFile(path.join(dir, 'options.txt'));
  const stamp = new Date().toISOString().replace(/[:T]/g, '-').slice(0, 19);
  const target = path.join(dir, 'backups', `config-${stamp}.zip`);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  zip.writeZip(target);
  return target;
}

export function contentFolder(instanceId: string, kind: ContentKind, world?: string): string {
  const dir = folder(getInstance(instanceId), kind, world);
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}
