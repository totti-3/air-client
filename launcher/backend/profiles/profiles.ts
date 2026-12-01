import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { P, readJson, resolveInside, safeName, writeJson } from '../paths';
import { Instance, gameDir, getInstance } from '../instances';
import { emit } from '../events';

/**
 * Air Profiles live inside each Air installation under config/airclient - the
 * exact files the mod reads. The launcher edits them directly, so the mod never
 * depends on the launcher being open, and edits made here are hot-reloaded
 * in-game.
 */
export interface ModuleState {
  enabled?: boolean;
  /** GLFW key code, 0 = unbound */
  key?: number;
  settings?: Record<string, unknown>;
  hud?: { x?: number; y?: number; scale?: number; opacity?: number; rotation?: number };
}

export interface Profile {
  format: 1;
  name: string;
  description?: string;
  modules: Record<string, ModuleState>;
  keybinds?: Record<string, number>;
  hud?: { snap?: boolean; grid?: number };
}

export function catalog(): any {
  return readJson(path.join(P.shared, 'modules.json'), { categories: [], modules: [] });
}

/** A bundled cape texture as a data URL, for the Cosmetics page. */
export function capeImage(name: string): string | null {
  if (!/^[a-z0-9_-]+$/.test(name)) return null;
  try {
    return `data:image/png;base64,${fs.readFileSync(path.join(P.shared, 'capes', `${name}.png`)).toString('base64')}`;
  } catch {
    return null;
  }
}

/** A bundled wings texture as a data URL, for the Cosmetics page. */
export function wingsImage(name: string): string | null {
  if (!/^[a-z0-9_-]+$/.test(name)) return null;
  try {
    return `data:image/png;base64,${fs.readFileSync(path.join(P.shared, 'wings', `${name}.png`)).toString('base64')}`;
  } catch {
    return null;
  }
}

export function cosmeticsCatalog(): any {
  return readJson(path.join(P.shared, 'cosmetics.json'), { cosmetics: [] });
}

function configDir(inst: Instance): string {
  return path.join(gameDir(inst), 'config', 'airclient');
}

function profilesDir(inst: Instance): string {
  return path.join(configDir(inst), 'profiles');
}

function slug(name: string): string {
  return safeName(name).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') || 'profile';
}

function file(inst: Instance, id: string): string {
  return resolveInside(profilesDir(inst), `${slug(id)}.json`);
}

function airInstance(instanceId: string): Instance {
  const inst = getInstance(instanceId);
  if (inst.type !== 'air') throw new Error('Profiles and modules are only available for Air Client installations.');
  return inst;
}

/** Seeds the default profiles (Bedwars, Practice, …) the first time an Air installation is used. */
export function ensureProfiles(inst: Instance) {
  const dir = profilesDir(inst);
  fs.mkdirSync(dir, { recursive: true });
  if (fs.readdirSync(dir).some((f) => f.endsWith('.json'))) return;
  const src = path.join(P.shared, 'profiles');
  if (fs.existsSync(src)) {
    for (const f of fs.readdirSync(src)) if (f.endsWith('.json')) fs.copyFileSync(path.join(src, f), path.join(dir, f));
  }
  if (!fs.existsSync(path.join(configDir(inst), 'state.json'))) writeJson(path.join(configDir(inst), 'state.json'), { activeProfile: 'custom' });
}

function state(inst: Instance): { activeProfile: string; [k: string]: unknown } {
  return readJson(path.join(configDir(inst), 'state.json'), { activeProfile: 'custom' });
}

export function listProfiles(instanceId: string) {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const active = state(inst).activeProfile;
  const out = fs
    .readdirSync(profilesDir(inst))
    .filter((f) => f.endsWith('.json'))
    .map((f) => {
      const id = f.slice(0, -5);
      const p = readJson<Profile | null>(path.join(profilesDir(inst), f), null);
      return {
        id,
        name: p?.name || id,
        description: p?.description || '',
        active: id === active,
        enabledModules: Object.values(p?.modules || {}).filter((m) => m.enabled).length,
      };
    });
  return out.sort((a, b) => a.name.localeCompare(b.name));
}

export function getProfile(instanceId: string, id: string): Profile {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const p = readJson<Profile | null>(file(inst, id), null);
  if (!p) throw new Error(`Profile "${id}" not found`);
  p.modules ||= {};
  return p;
}

export function activeProfileId(instanceId: string): string {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const id = state(inst).activeProfile;
  if (fs.existsSync(file(inst, id))) return id;
  return listProfiles(instanceId)[0]?.id ?? 'custom';
}

export function saveProfile(instanceId: string, id: string, profile: Profile) {
  const inst = airInstance(instanceId);
  writeJson(file(inst, id), { ...profile, format: 1 });
  emit('profiles:changed', { instanceId });
}

/** Patches one module inside a profile; used by the Modules page and the HUD editor. */
export function patchModule(instanceId: string, profileId: string, moduleId: string, patch: ModuleState): Profile {
  const p = getProfile(instanceId, profileId);
  const cur = p.modules[moduleId] || {};
  p.modules[moduleId] = {
    ...cur,
    ...patch,
    settings: patch.settings ? { ...cur.settings, ...patch.settings } : cur.settings,
    hud: patch.hud ? { ...cur.hud, ...patch.hud } : cur.hud,
  };
  saveProfile(instanceId, profileId, p);
  return p;
}

export function resetModule(instanceId: string, profileId: string, moduleId: string): Profile {
  const p = getProfile(instanceId, profileId);
  const enabled = p.modules[moduleId]?.enabled;
  p.modules[moduleId] = enabled === undefined ? {} : { enabled };
  saveProfile(instanceId, profileId, p);
  return p;
}

export function setActiveProfile(instanceId: string, id: string) {
  const inst = airInstance(instanceId);
  getProfile(instanceId, id);
  writeJson(path.join(configDir(inst), 'state.json'), { ...state(inst), activeProfile: slug(id) });
  emit('profiles:changed', { instanceId });
}

function freeId(inst: Instance, name: string): string {
  const base = slug(name);
  let id = base;
  for (let i = 2; fs.existsSync(file(inst, id)); i++) id = `${base}-${i}`;
  return id;
}

export function createProfile(instanceId: string, name: string, from?: string): string {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const base: Profile = from ? getProfile(instanceId, from) : { format: 1, name, modules: {} };
  const id = freeId(inst, name);
  writeJson(file(inst, id), { ...base, name: safeName(name), format: 1 });
  emit('profiles:changed', { instanceId });
  return id;
}

export function renameProfile(instanceId: string, id: string, name: string): string {
  const inst = airInstance(instanceId);
  const p = getProfile(instanceId, id);
  const wasActive = activeProfileId(instanceId) === slug(id);
  const next = slug(name) === slug(id) ? slug(id) : freeId(inst, name);
  p.name = safeName(name);
  writeJson(file(inst, next), p);
  if (next !== slug(id)) fs.rmSync(file(inst, id), { force: true });
  if (wasActive) writeJson(path.join(configDir(inst), 'state.json'), { ...state(inst), activeProfile: next });
  emit('profiles:changed', { instanceId });
  return next;
}

export function deleteProfile(instanceId: string, id: string) {
  const inst = airInstance(instanceId);
  if (listProfiles(instanceId).length <= 1) throw new Error('At least one profile must remain.');
  const wasActive = activeProfileId(instanceId) === slug(id);
  fs.rmSync(file(inst, id), { force: true });
  if (wasActive) writeJson(path.join(configDir(inst), 'state.json'), { ...state(inst), activeProfile: listProfiles(instanceId)[0].id });
  emit('profiles:changed', { instanceId });
}

export function exportProfile(instanceId: string, id: string, target: string) {
  writeJson(target, getProfile(instanceId, id));
}

function validateProfile(raw: any): Profile {
  if (!raw || typeof raw !== 'object' || raw.format !== 1 || typeof raw.name !== 'string' || typeof raw.modules !== 'object') {
    throw new Error('This is not a valid Air Client profile.');
  }
  const known = new Set<string>(catalog().modules.map((m: any) => m.id));
  const modules: Record<string, ModuleState> = {};
  for (const [id, m] of Object.entries<any>(raw.modules)) {
    if (!known.has(id) || !m || typeof m !== 'object') continue; // ignore modules this build does not have
    modules[id] = {
      enabled: typeof m.enabled === 'boolean' ? m.enabled : undefined,
      key: Number.isInteger(m.key) ? m.key : undefined,
      settings: m.settings && typeof m.settings === 'object' ? m.settings : undefined,
      hud: m.hud && typeof m.hud === 'object' ? m.hud : undefined,
    };
  }
  return { format: 1, name: safeName(raw.name), description: typeof raw.description === 'string' ? raw.description : undefined, modules, keybinds: raw.keybinds, hud: raw.hud };
}

export function importProfile(instanceId: string, source: string): string {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const p = validateProfile(JSON.parse(fs.readFileSync(source, 'utf8')));
  const id = freeId(inst, p.name);
  writeJson(file(inst, id), p);
  emit('profiles:changed', { instanceId });
  return id;
}

const SHARE_PREFIX = 'AIR1:';

/** A profile as a compact copy-paste string for sharing with friends. */
export function shareCode(instanceId: string, id: string): string {
  const json = JSON.stringify(getProfile(instanceId, id));
  return SHARE_PREFIX + zlib.deflateRawSync(Buffer.from(json, 'utf8')).toString('base64url');
}

export function importShareCode(instanceId: string, code: string): string {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const trimmed = code.trim();
  if (!trimmed.startsWith(SHARE_PREFIX)) throw new Error('This is not an Air Client share code.');
  let raw: any;
  try {
    const buf = zlib.inflateRawSync(Buffer.from(trimmed.slice(SHARE_PREFIX.length), 'base64url'), { maxOutputLength: 2 * 1024 * 1024 });
    raw = JSON.parse(buf.toString('utf8'));
  } catch {
    throw new Error('The share code is damaged or incomplete.');
  }
  const p = validateProfile(raw);
  const id = freeId(inst, p.name);
  writeJson(file(inst, id), p);
  emit('profiles:changed', { instanceId });
  return id;
}

/** Cosmetics the player has equipped; the mod reads the same file. */
export function getCosmeticsState(instanceId: string) {
  const inst = airInstance(instanceId);
  return readJson(path.join(configDir(inst), 'cosmetics.json'), { equipped: {}, favorites: [], colors: {} });
}

export function setCosmeticsState(instanceId: string, next: any) {
  const inst = airInstance(instanceId);
  const cat = cosmeticsCatalog();
  const usable = new Set<string>(cat.cosmetics.filter((c: any) => c.availability === 'free').map((c: any) => c.id));
  const equipped: Record<string, string> = {};
  for (const [slot, id] of Object.entries<any>(next.equipped || {})) {
    if (id && !usable.has(id)) throw new Error('You do not have access to this cosmetic.');
    if (id) equipped[slot] = id;
  }
  writeJson(path.join(configDir(inst), 'cosmetics.json'), { equipped, favorites: next.favorites || [], colors: next.colors || {} });
  emit('cosmetics:changed', { instanceId });
}

export function profileFilesForSync(instanceId: string): Array<{ rel: string; abs: string }> {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const dir = profilesDir(inst);
  return fs.readdirSync(dir).filter((f) => f.endsWith('.json')).map((f) => ({ rel: `profiles/${f}`, abs: path.join(dir, f) }));
}

export function profileTarget(instanceId: string, rel: string): string {
  return resolveInside(configDir(airInstance(instanceId)), rel);
}

/** Favorites and recently used modules; shared with the in-game menu through state.json. */
export function getMenuState(instanceId: string): { favorites: string[]; recent: string[] } {
  const inst = airInstance(instanceId);
  ensureProfiles(inst);
  const s = state(inst) as any;
  return { favorites: Array.isArray(s.favorites) ? s.favorites : [], recent: Array.isArray(s.recent) ? s.recent : [] };
}

export function toggleFavorite(instanceId: string, moduleId: string) {
  const inst = airInstance(instanceId);
  const cur = getMenuState(instanceId);
  const favorites = cur.favorites.includes(moduleId) ? cur.favorites.filter((x) => x !== moduleId) : [...cur.favorites, moduleId];
  writeJson(path.join(configDir(inst), 'state.json'), { ...state(inst), favorites });
  return { ...cur, favorites };
}

export function touchRecent(instanceId: string, moduleId: string) {
  const inst = airInstance(instanceId);
  const cur = getMenuState(instanceId);
  const recent = [moduleId, ...cur.recent.filter((x) => x !== moduleId)].slice(0, 12);
  writeJson(path.join(configDir(inst), 'state.json'), { ...state(inst), recent });
  return { ...cur, recent };
}
