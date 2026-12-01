import { contextBridge, ipcRenderer } from 'electron';

type Listener = (payload: any) => void;
const listeners = new Map<string, Set<Listener>>();

ipcRenderer.on('air:event', (_e, channel: string, payload: unknown) => {
  for (const l of listeners.get(channel) || []) l(payload);
});

contextBridge.exposeInMainWorld('air', {
  // Returns { ok, value } or { ok: false, error, code }: custom error fields do not survive
  // being thrown across the context bridge, so the page turns this into an Error itself.
  invoke(channel: string, ...args: unknown[]) {
    return ipcRenderer.invoke('air:invoke', channel, args);
  },
  on(channel: string, listener: Listener) {
    if (!listeners.has(channel)) listeners.set(channel, new Set());
    listeners.get(channel)!.add(listener);
    return () => listeners.get(channel)?.delete(listener);
  },
});
