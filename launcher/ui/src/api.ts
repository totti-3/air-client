import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';

declare global {
  interface Window {
    air: {
      invoke(channel: string, ...args: any[]): Promise<any>;
      on(channel: string, listener: (payload: any) => void): () => void;
    };
  }
}

/** Calls the launcher backend. Rejects with the backend's error message. */
export async function call(channel: string, ...args: any[]): Promise<any> {
  const res = await window.air.invoke(channel, ...args);
  if (res.ok) return res.value;
  const err: any = new Error(res.error);
  err.code = res.code;
  throw err;
}
export const on = (channel: string, listener: (payload: any) => void) => window.air.on(channel, listener);

export interface Instance {
  id: string;
  name: string;
  type: 'vanilla' | 'air' | 'fabric' | 'forge' | 'neoforge' | 'quilt';
  mc: string;
  loaderVersion: string | null;
  java: string;
  ramMb: number;
  jvmArgs: string;
  gameDir: string;
  width: number;
  height: number;
  created: number;
  lastPlayed: number;
  playtimeSec: number;
  modpack?: { name: string };
}

export interface Account {
  id: string;
  name: string;
  uuid: string;
  skinUrl?: string;
  active: boolean;
  needsLogin: boolean;
  capes: string[];
}

export interface Job {
  id: string;
  title: string;
  kind: string;
  state: 'queued' | 'running' | 'paused' | 'done' | 'error' | 'cancelled';
  totalFiles: number;
  doneFiles: number;
  totalBytes: number;
  doneBytes: number;
  speed: number;
  eta: number | null;
  error?: string;
}

export type LaunchState = 'idle' | 'preparing' | 'running';

export interface Store {
  info: any;
  settings: any;
  instances: Instance[];
  accounts: Account[];
  jobs: Job[];
  launch: Record<string, { state: LaunchState; status: string }>;
  logs: Record<string, string[]>;
  selected: Instance | null;
  activeAccount: Account | null;
  page: string;
  go(page: string, arg?: any): void;
  pageArg: any;
  toast(text: string, kind?: 'info' | 'error' | 'ok'): void;
  /** Runs a backend call and reports failures as a toast. Returns undefined on failure. */
  run<T = any>(p: Promise<T>, okText?: string): Promise<T | undefined>;
  setSettings(patch: any): Promise<void>;
  refresh(): Promise<void>;
  play(id?: string): Promise<void>;
  t(text: string): string;
}

export const StoreCtx = createContext<Store>(null as any);
export const useStore = () => useContext(StoreCtx);

/** Loads data from the backend and reloads when any of the given events fire. */
export function useData<T>(loader: () => Promise<T>, deps: any[], events: string[] = []): [T | undefined, () => void, boolean, string | null] {
  const [data, setData] = useState<T>();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const seq = useRef(0);
  const load = useCallback(() => {
    const id = ++seq.current;
    setLoading(true);
    loader()
      .then((d) => {
        if (id !== seq.current) return;
        setData(d);
        setError(null);
      })
      .catch((e) => id === seq.current && setError(e.message))
      .finally(() => id === seq.current && setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(() => {
    load();
    const offs = events.map((ev) => on(ev, load));
    return () => offs.forEach((off) => off());
  }, [load]);
  return [data, load, loading, error];
}

export function fmtBytes(n: number): string {
  if (!n) return '0 B';
  const u = ['B', 'KB', 'MB', 'GB'];
  const i = Math.min(u.length - 1, Math.floor(Math.log(n) / Math.log(1024)));
  return `${(n / 1024 ** i).toFixed(i === 0 ? 0 : 1)} ${u[i]}`;
}

export function fmtNum(n: number): string {
  if (n >= 1e6) return `${(n / 1e6).toFixed(1)}M`;
  if (n >= 1e3) return `${(n / 1e3).toFixed(1)}K`;
  return String(n);
}

export function fmtDuration(sec: number): string {
  if (sec < 60) return `${Math.round(sec)}s`;
  if (sec < 3600) return `${Math.floor(sec / 60)}m ${Math.round(sec % 60)}s`;
  return `${Math.floor(sec / 3600)}h ${Math.floor((sec % 3600) / 60)}m`;
}

export function ago(ts: number): string {
  if (!ts) return 'never';
  const s = (Date.now() - ts) / 1000;
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  return `${Math.floor(s / 86400)} d ago`;
}

export const TYPE_LABEL: Record<string, string> = {
  vanilla: 'Vanilla',
  air: 'Air Client',
  fabric: 'Fabric',
  forge: 'Forge',
  neoforge: 'NeoForge',
  quilt: 'Quilt',
};

export const headUrl = (uuid: string, size = 64) => `https://mc-heads.net/avatar/${uuid.replace(/-/g, '')}/${size}`;
