import { app, BrowserWindow, clipboard, dialog, ipcMain, safeStorage, shell, Notification } from 'electron';
import path from 'node:path';
import fs from 'node:fs';
import { initPaths, P } from './paths';
import { setEventSink } from './events';
import { api } from './api';
import { getSettings } from './settings';
import { Encryptor, setEncryptor } from './auth/microsoft';
import { setCloudEncryptor } from './cloud/cloud';
import * as inst from './instances';
import * as profiles from './profiles/profiles';
import { downloadUpdate } from './updater';
import { spawn } from 'node:child_process';

app.setName('Air Client');
// A separate data directory (tests, portable setups) is also a separate app instance.
if (process.env.AIR_DATA_DIR) app.setPath('userData', process.env.AIR_DATA_DIR);
// Windows groups taskbar buttons and names the app by this id.
if (process.platform === 'win32') app.setAppUserModelId('gg.airclient.launcher');

let win: BrowserWindow | null = null;

function createWindow() {
  win = new BrowserWindow({
    width: 1360,
    height: 840,
    minWidth: 1080,
    minHeight: 680,
    backgroundColor: '#090B10',
    frame: false,
    show: false,
    title: 'Air Client',
    icon: path.join(app.isPackaged ? process.resourcesPath : path.join(__dirname, '..', 'resources'), 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  win.once('ready-to-show', () => win?.show());
  win.on('maximize', () => win?.webContents.send('air:event', 'window:maximized', true));
  win.on('unmaximize', () => win?.webContents.send('air:event', 'window:maximized', false));
  // The UI is local-only; anything external opens in the system browser.
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https:\/\//i.test(url)) void shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => {
    if (url !== win?.webContents.getURL()) {
      e.preventDefault();
      if (/^https:\/\//i.test(url)) void shell.openExternal(url);
    }
  });
  if (process.env.AIR_DEV_URL) void win.loadURL(process.env.AIR_DEV_URL);
  else void win.loadFile(path.join(__dirname, 'ui', 'index.html'));
}

function insideData(p: string): boolean {
  const abs = path.resolve(p);
  if (abs.startsWith(path.resolve(P.root))) return true;
  // custom game directories chosen by the user
  return inst.listInstances().some((i) => i.gameDir && abs.startsWith(path.resolve(i.gameDir)));
}

/** Handlers that need Electron (dialogs, shell, window) live here, next to the pure backend API. */
const shellApi: Record<string, (...args: any[]) => any> = {
  'window:minimize': () => win?.minimize(),
  'window:maximize': () => (win?.isMaximized() ? win.unmaximize() : win?.maximize()),
  'window:close': () => win?.close(),
  'shell:openExternal': (url: string) => {
    if (!/^https:\/\//i.test(url)) throw new Error('Only https links can be opened');
    return shell.openExternal(url);
  },
  'shell:openPath': (p: string) => {
    if (!insideData(p)) throw new Error('Path is outside the Air Client data directory');
    fs.mkdirSync(p, { recursive: true });
    return shell.openPath(p);
  },
  'shell:openInstance': (id: string) => {
    const dir = inst.gameDir(inst.getInstance(id));
    fs.mkdirSync(dir, { recursive: true });
    return shell.openPath(dir);
  },
  'shell:openDataDir': () => shell.openPath(P.root),
  'shell:openLogs': (id?: string) => {
    const dir = id ? path.join(inst.gameDir(inst.getInstance(id)), 'logs') : P.logs;
    fs.mkdirSync(dir, { recursive: true });
    return shell.openPath(dir);
  },
  'clipboard:write': (text: string) => clipboard.writeText(String(text)),
  'clipboard:read': () => clipboard.readText(),
  'dialog:pickFolder': async (title?: string) => {
    const r = await dialog.showOpenDialog(win!, { title, properties: ['openDirectory', 'createDirectory'] });
    return r.canceled ? null : r.filePaths[0];
  },
  'dialog:pickJava': async () => {
    const r = await dialog.showOpenDialog(win!, {
      title: 'Select Java executable',
      properties: ['openFile'],
      filters: process.platform === 'win32' ? [{ name: 'Java', extensions: ['exe'] }] : [],
    });
    return r.canceled ? null : r.filePaths[0];
  },
  'instances:export': async (id: string, includeSaves: boolean) => {
    const i = inst.getInstance(id);
    const r = await dialog.showSaveDialog(win!, {
      title: 'Export installation',
      defaultPath: `${i.name}.airinstance`,
      filters: [{ name: 'Air Client installation', extensions: ['airinstance'] }],
    });
    if (r.canceled || !r.filePath) return null;
    inst.exportInstance(id, r.filePath, { includeSaves });
    return r.filePath;
  },
  'instances:import': async () => {
    const r = await dialog.showOpenDialog(win!, {
      title: 'Import installation',
      properties: ['openFile'],
      filters: [{ name: 'Air Client installation', extensions: ['airinstance', 'zip'] }],
    });
    if (r.canceled) return null;
    return inst.importInstance(r.filePaths[0]);
  },
  'profiles:export': async (id: string, pid: string) => {
    const r = await dialog.showSaveDialog(win!, {
      title: 'Export profile',
      defaultPath: `${pid}.airprofile.json`,
      filters: [{ name: 'Air Client profile', extensions: ['json'] }],
    });
    if (r.canceled || !r.filePath) return null;
    profiles.exportProfile(id, pid, r.filePath);
    return r.filePath;
  },
  'profiles:import': async (id: string) => {
    const r = await dialog.showOpenDialog(win!, {
      title: 'Import profile',
      properties: ['openFile'],
      filters: [{ name: 'Air Client profile', extensions: ['json'] }],
    });
    if (r.canceled) return null;
    return profiles.importProfile(id, r.filePaths[0]);
  },
  'update:install': async () => {
    const file = await downloadUpdate();
    // The file was verified against the feed's sha256 before we get here.
    spawn(file, [], { detached: true, stdio: 'ignore' }).unref();
    app.quit();
  },
  notify: (title: string, body: string) => {
    if (getSettings().general.notifications && Notification.isSupported()) new Notification({ title, body }).show();
  },
};

function register() {
  const all: Record<string, (...args: any[]) => any> = { ...api, ...shellApi };
  ipcMain.handle('air:invoke', async (event, channel: string, args: unknown[]) => {
    if (event.sender !== win?.webContents) throw new Error('Unauthorized sender');
    const fn = Object.prototype.hasOwnProperty.call(all, channel) ? all[channel] : null;
    if (!fn) throw new Error(`Unknown API call: ${channel}`);
    try {
      return { ok: true, value: await fn(...(Array.isArray(args) ? args : [])) };
    } catch (e: any) {
      return { ok: false, error: e?.message || String(e), code: e?.code };
    }
  });
}

const encryptor: Encryptor = {
  available: () => safeStorage.isEncryptionAvailable(),
  encrypt: (s) => safeStorage.encryptString(s).toString('base64'),
  decrypt: (s) => safeStorage.decryptString(Buffer.from(s, 'base64')),
};

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (win) {
      if (win.isMinimized()) win.restore();
      win.focus();
    }
  });
  void app.whenReady().then(() => {
    const packaged = app.isPackaged;
    initPaths({
      root: process.env.AIR_DATA_DIR || app.getPath('userData'),
      resources: packaged ? process.resourcesPath : path.join(__dirname, '..', 'resources'),
      shared: packaged ? path.join(process.resourcesPath, 'shared') : path.join(__dirname, '..', '..', 'shared'),
    });
    setEncryptor(encryptor);
    setCloudEncryptor(encryptor);
    setEventSink((channel, payload) => {
      if (win && !win.isDestroyed()) win.webContents.send('air:event', channel, payload);
    });
    register();
    createWindow();
  });
  app.on('window-all-closed', () => app.quit());
}
