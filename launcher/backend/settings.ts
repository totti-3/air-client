import { P, readJson, writeJson } from './paths';
import { emit } from './events';

export interface Settings {
  general: {
    language: 'en' | 'de';
    uiScale: number;
    startPage: 'home' | 'play' | 'last';
    lastPage: string;
    afterLaunch: 'keep' | 'minimize' | 'close';
    notifications: boolean;
    autoUpdate: boolean;
    updateFeedUrl: string;
  };
  appearance: {
    theme: 'air-dark' | 'midnight' | 'custom';
    accent: string;
    accent2: string;
    backgroundEffects: boolean;
    blur: boolean;
    animations: boolean;
    customTheme: { bg: string; bg2: string; card: string };
  };
  performance: {
    defaultRamMb: number;
    parallelDownloads: number;
    closeLogOnExit: boolean;
  };
  audio: { master: number; ui: number; hit: number; effects: number };
  advanced: {
    defaultJvmArgs: string;
    defaultJava: string;
    msClientId: string;
    keepLauncherLogs: boolean;
  };
  cloud: {
    enabled: boolean;
    provider: 'folder' | 'http';
    folder: string;
    endpoint: string;
    syncProfiles: boolean;
    syncSettings: boolean;
    lastSync: number;
  };
  selectedInstance: string | null;
  recentInstances: string[];
  favoriteModules: string[];
  recentModules: string[];
}

export const DEFAULT_SETTINGS: Settings = {
  general: {
    language: 'en',
    uiScale: 1,
    startPage: 'home',
    lastPage: 'home',
    afterLaunch: 'keep',
    notifications: true,
    autoUpdate: true,
    updateFeedUrl: '',
  },
  appearance: {
    theme: 'air-dark',
    accent: '#65CFFF',
    accent2: '#8A9FFF',
    backgroundEffects: true,
    blur: true,
    animations: true,
    customTheme: { bg: '#090B10', bg2: '#11151D', card: '#171C26' },
  },
  performance: { defaultRamMb: 4096, parallelDownloads: 10, closeLogOnExit: false },
  audio: { master: 0.8, ui: 0.5, hit: 0.8, effects: 0.8 },
  advanced: { defaultJvmArgs: '', defaultJava: '', msClientId: '', keepLauncherLogs: true },
  cloud: { enabled: false, provider: 'folder', folder: '', endpoint: '', syncProfiles: true, syncSettings: true, lastSync: 0 },
  selectedInstance: null,
  recentInstances: [],
  favoriteModules: [],
  recentModules: [],
};

function merge<T>(base: T, over: any): T {
  if (over == null || typeof base !== 'object' || base === null || Array.isArray(base)) return over === undefined ? base : over;
  const out: any = { ...base };
  for (const k of Object.keys(base as any)) out[k] = merge((base as any)[k], over[k]);
  return out;
}

let current: Settings | null = null;

export function getSettings(): Settings {
  if (!current) current = merge(DEFAULT_SETTINGS, readJson<any>(P.settings, {}));
  return current!;
}

/** Deep-merges a partial update and persists immediately. */
export function updateSettings(patch: any): Settings {
  const apply = (target: any, src: any) => {
    for (const [k, v] of Object.entries(src)) {
      if (v && typeof v === 'object' && !Array.isArray(v) && typeof target[k] === 'object' && target[k] && !Array.isArray(target[k])) {
        apply(target[k], v);
      } else {
        target[k] = v;
      }
    }
  };
  const s = getSettings();
  apply(s, patch);
  current = merge(DEFAULT_SETTINGS, s);
  writeJson(P.settings, current);
  emit('settings:changed', current);
  return current!;
}

export function resetSettings(section?: keyof Settings): Settings {
  const s = getSettings() as any;
  if (section) s[section] = JSON.parse(JSON.stringify((DEFAULT_SETTINGS as any)[section]));
  else current = JSON.parse(JSON.stringify({ ...DEFAULT_SETTINGS, selectedInstance: s.selectedInstance, recentInstances: s.recentInstances }));
  writeJson(P.settings, current);
  emit('settings:changed', current);
  return current!;
}
