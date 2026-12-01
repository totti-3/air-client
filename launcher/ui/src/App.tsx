import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Account, Instance, Job, Store, StoreCtx, call, fmtBytes, fmtDuration, on } from './api';
import { Icon, Logo } from './components/ui';
import { translate } from './i18n';
import { Home } from './pages/Home';
import { Play } from './pages/Play';
import { Installations } from './pages/Installations';
import { Modules } from './pages/Modules';
import { Modrinth } from './pages/Modrinth';
import { Content } from './pages/Content';
import { Cosmetics } from './pages/Cosmetics';
import { Accounts } from './pages/Accounts';
import { Settings } from './pages/Settings';

const NAV: Array<[string, string, string] | null> = [
  ['home', 'Home', 'home'],
  ['play', 'Play', 'play'],
  ['installations', 'Installations', 'box'],
  ['modules', 'Modules', 'modules'],
  null,
  ['modrinth', 'Modrinth', 'store'],
  ['mods', 'Mods', 'puzzle'],
  ['resourcepacks', 'Resource Packs', 'image'],
  ['shaders', 'Shaders', 'sun'],
  ['datapacks', 'Datapacks', 'data'],
  null,
  ['cosmetics', 'Cosmetics', 'sparkle'],
  ['accounts', 'Accounts', 'user'],
  ['settings', 'Settings', 'gear'],
];

export function SkinHead({ account, size = 40 }: { account: Account | null; size?: number }) {
  // Crops the face (8,8)-(16,16) out of the 64x64 skin texture served by Mojang.
  const style: React.CSSProperties = { width: size, height: size };
  if (account?.skinUrl) {
    Object.assign(style, { backgroundImage: `url(${account.skinUrl})`, backgroundSize: `${size * 8}px`, backgroundPosition: `-${size}px -${size}px` });
  }
  return (
    <div className="skin-head" style={{ ...style, display: 'grid', placeItems: 'center', color: 'var(--muted)' }}>
      {!account?.skinUrl && <Icon name="user" size={size * 0.5} />}
    </div>
  );
}

export function App() {
  const [info, setInfo] = useState<any>(null);
  const [settings, setSettingsState] = useState<any>(null);
  const [instances, setInstances] = useState<Instance[]>([]);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [jobs, setJobs] = useState<Job[]>([]);
  const [launch, setLaunch] = useState<Store['launch']>({});
  const [logs, setLogs] = useState<Record<string, string[]>>({});
  const [page, setPage] = useState('home');
  const [pageArg, setPageArg] = useState<any>(null);
  const [toasts, setToasts] = useState<Array<{ id: number; text: string; kind: string }>>([]);
  const [drawer, setDrawer] = useState(false);
  const [maximized, setMaximized] = useState(false);
  const toastId = useRef(0);

  const toast = useCallback((text: string, kind: 'info' | 'error' | 'ok' = 'info') => {
    const id = ++toastId.current;
    setToasts((t) => [...t.slice(-3), { id, text, kind }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), kind === 'error' ? 8000 : 4000);
  }, []);

  const refresh = useCallback(async () => {
    const [i, s, inst, acc] = await Promise.all([call('app:info'), call('settings:get'), call('instances:list'), call('auth:list')]);
    setInfo(i);
    setSettingsState(s);
    setInstances(inst);
    setAccounts(acc);
  }, []);

  useEffect(() => {
    refresh().then(async () => {
      const s = await call('settings:get');
      setPage(s.general.startPage === 'last' ? s.general.lastPage || 'home' : s.general.startPage);
      setJobs(await call('downloads:list'));
      const running: string[] = await call('launch:running');
      setLaunch(Object.fromEntries(running.map((id) => [id, { state: 'running' as const, status: 'Running' }])));
    });
    const offs = [
      on('instances:changed', () => call('instances:list').then(setInstances)),
      on('accounts:changed', () => Promise.all([call('auth:list'), call('app:info')]).then(([a, i]) => (setAccounts(a), setInfo(i)))),
      on('settings:changed', (s) => setSettingsState(s)),
      on('downloads:update', (job: Job) => setJobs((list) => (list.some((j) => j.id === job.id) ? list.map((j) => (j.id === job.id ? job : j)) : [...list, job]))),
      on('downloads:reset', (list: Job[]) => setJobs(list)),
      on('launch:status', ({ instanceId, text }) => {
        if (!instanceId) return;
        setLaunch((l) => ({ ...l, [instanceId]: { state: l[instanceId]?.state || 'preparing', status: text } }));
      }),
      on('launch:state', ({ instanceId, state, error, exitCode }) => {
        setLaunch((l) => ({ ...l, [instanceId]: { state, status: state === 'running' ? 'Running' : '' } }));
        if (state === 'idle') call('instances:list').then(setInstances);
        if (exitCode != null && exitCode !== 0 && exitCode !== null) toast(`Minecraft exited with code ${exitCode}. Open the log on the Play page for details.`, 'error');
        if (error) void error;
      }),
      on('launch:log', ({ instanceId, line }) => {
        const key = instanceId || '_';
        setLogs((l) => ({ ...l, [key]: [...(l[key] || []).slice(-800), line] }));
      }),
      on('window:maximized', setMaximized),
    ];
    return () => offs.forEach((off) => off());
  }, [refresh, toast]);

  // appearance settings -> CSS
  useEffect(() => {
    if (!settings) return;
    const a = settings.appearance;
    const root = document.documentElement.style;
    root.setProperty('--accent', a.accent);
    root.setProperty('--accent2', a.accent2);
    const theme = a.theme === 'midnight' ? { bg: '#05060A', bg2: '#0B0E15', card: '#12161F' } : a.theme === 'custom' ? a.customTheme : { bg: '#090B10', bg2: '#11151D', card: '#171C26' };
    root.setProperty('--bg', theme.bg);
    root.setProperty('--bg2', theme.bg2);
    root.setProperty('--card', theme.card);
    document.body.classList.toggle('no-anim', !a.animations);
    document.body.classList.toggle('no-blur', !a.blur);
    (document.body.style as any).zoom = String(settings.general.uiScale);
    document.documentElement.lang = settings.general.language;
  }, [settings]);

  const go = useCallback((p: string, arg: any = null) => {
    setPage(p);
    setPageArg(arg);
    void call('settings:update', { general: { lastPage: p } });
  }, []);

  const run = useCallback(
    async (p: Promise<any>, okText?: string) => {
      try {
        const v = await p;
        if (okText) toast(okText, 'ok');
        return v === undefined ? true : v;
      } catch (e: any) {
        toast(e.message || String(e), 'error');
        return undefined;
      }
    },
    [toast],
  );

  const selected = useMemo(() => instances.find((i) => i.id === settings?.selectedInstance) || instances[0] || null, [instances, settings]);
  const activeAccount = accounts.find((a) => a.active) || null;

  const play = useCallback(
    async (id?: string) => {
      const target = id || selected?.id;
      if (!target) return toast('Create an installation first.', 'error');
      const st = launch[target]?.state;
      if (st === 'running') {
        await call('launch:stop', target);
        return;
      }
      if (st === 'preparing') return;
      setLogs((l) => ({ ...l, [target]: [] }));
      try {
        await call('launch:start', target);
        const s = await call('settings:get');
        if (s.general.afterLaunch === 'minimize') void call('window:minimize');
        if (s.general.afterLaunch === 'close') void call('window:close');
      } catch (e: any) {
        toast(e.message, 'error');
        if (e.code === 'no-account' || e.code === 'expired-session') go('accounts');
      }
    },
    [selected, launch, toast, go],
  );

  if (!settings || !info) return null;
  const t = (text: string) => translate(settings.general.language, text);
  const store: Store = {
    info,
    settings,
    instances,
    accounts,
    jobs,
    launch,
    logs,
    selected,
    activeAccount,
    page,
    pageArg,
    go,
    toast,
    run,
    refresh,
    play,
    t,
    setSettings: async (patch) => setSettingsState(await call('settings:update', patch)),
  };
  const activeJobs = jobs.filter((j) => j.state === 'running' || j.state === 'queued' || j.state === 'paused');
  const totalSpeed = activeJobs.reduce((s, j) => s + j.speed, 0);

  let body: React.ReactNode;
  switch (page) {
    case 'play':
      body = <Play />;
      break;
    case 'installations':
      body = <Installations />;
      break;
    case 'modules':
      body = <Modules />;
      break;
    case 'modrinth':
      body = <Modrinth />;
      break;
    case 'mods':
      body = <Content kind="mod" />;
      break;
    case 'resourcepacks':
      body = <Content kind="resourcepack" />;
      break;
    case 'shaders':
      body = <Content kind="shader" />;
      break;
    case 'datapacks':
      body = <Content kind="datapack" />;
      break;
    case 'cosmetics':
      body = <Cosmetics />;
      break;
    case 'accounts':
      body = <Accounts />;
      break;
    case 'settings':
      body = <Settings />;
      break;
    default:
      body = <Home />;
  }

  return (
    <StoreCtx.Provider value={store}>
      <div className="app">
        <div className="titlebar">
          <span className="tb-title">
            <b>AIR</b> CLIENT <i>/</i> {t((NAV.find((n) => n && n[0] === page) || ['', 'Home'])[1] as string)}
          </span>
          <button className={`tb-dl ${activeJobs.length ? 'active' : ''}`} onClick={() => setDrawer((d) => !d)} title={t('Downloads')}>
            <Icon name="download" size={15} />
            {activeJobs.length > 0 && <span>{activeJobs.length} · {fmtBytes(totalSpeed)}/s</span>}
          </button>
          <button onClick={() => call('window:minimize')} aria-label="Minimize">
            <Icon name="min" size={15} />
          </button>
          <button onClick={() => call('window:maximize')} aria-label="Maximize">
            <Icon name={maximized ? 'layers' : 'max'} size={13} />
          </button>
          <button className="close" onClick={() => call('window:close')} aria-label="Close">
            <Icon name="x" size={15} />
          </button>
        </div>
        <nav className="sidebar">
          <div className="brand" title="Air Client">
            <Logo size={34} />
          </div>
          {NAV.map((n, i) =>
            n ? (
              <button key={n[0]} className={`nav-item ${page === n[0] ? 'active' : ''}`} onClick={() => go(n[0])} aria-label={t(n[1])}>
                <Icon name={n[2]} size={19} />
                <span className="nav-tip">{t(n[1])}</span>
              </button>
            ) : (
              <div key={i} className="nav-sep" />
            ),
          )}
          <div className="side-account" onClick={() => go('accounts')} title={activeAccount ? activeAccount.name : t('Not signed in')}>
            <SkinHead account={activeAccount} size={34} />
            <span className={`dot ${activeAccount ? 'on' : ''}`} />
          </div>
        </nav>
        <main className="main">
          <div className="aurora" aria-hidden>
            <i />
            <i />
            <i />
          </div>
          {settings.appearance.backgroundEffects && (
            <div className="airflow">
              {[12, 27, 44, 61, 78, 90].map((top, i) => (
                <i key={i} style={{ top: `${top}%`, animationDuration: `${9 + i * 2.300}s`, animationDelay: `${i * 1.700}s` }} />
              ))}
            </div>
          )}
          <div className="page" key={page}>
            {body}
          </div>
        </main>
        {drawer && <Downloads jobs={jobs} onClose={() => setDrawer(false)} />}
        <div className="toasts">
          {toasts.map((x) => (
            <div key={x.id} className={`toast ${x.kind}`}>
              {x.text}
            </div>
          ))}
        </div>
      </div>
    </StoreCtx.Provider>
  );
}

function Downloads({ jobs, onClose }: { jobs: Job[]; onClose: () => void }) {
  const list = [...jobs].reverse();
  return (
    <div className="drawer">
      <div className="modal-head">
        <h2>Downloads</h2>
        <div className="row">
          <button className="btn sm ghost" onClick={() => call('downloads:clear')}>
            Clear finished
          </button>
          <button className="btn ghost icon" onClick={onClose} aria-label="Close">
            <Icon name="x" />
          </button>
        </div>
      </div>
      <div className="modal-body">
        {list.length === 0 && <div className="empty">No downloads yet.</div>}
        {list.map((j) => {
          const pct = j.totalBytes > 0 ? (j.doneBytes / j.totalBytes) * 100 : j.totalFiles ? (j.doneFiles / j.totalFiles) * 100 : 0;
          const active = j.state === 'running';
          return (
            <div key={j.id} className="card" style={{ padding: 12 }}>
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <div className="grow ellipsis" style={{ fontWeight: 600 }}>
                  {j.title}
                </div>
                <span className={`tag ${j.state === 'done' ? 'ok' : j.state === 'error' ? 'danger' : j.state === 'paused' ? 'warn' : 'accent'}`}>{j.state}</span>
              </div>
              <div className="bar" style={{ margin: '9px 0 7px' }}>
                <div style={{ width: `${j.state === 'done' ? 100 : Math.min(100, pct)}%` }} />
              </div>
              <div className="row small muted" style={{ justifyContent: 'space-between' }}>
                <span>
                  {fmtBytes(j.doneBytes)}
                  {j.totalBytes > 0 && ` / ${fmtBytes(j.totalBytes)}`} · {j.doneFiles}/{j.totalFiles} files
                </span>
                <span>{active ? `${fmtBytes(j.speed)}/s${j.eta != null ? ` · ${fmtDuration(j.eta)} left` : ''}` : ''}</span>
              </div>
              {j.error && <div className="small" style={{ color: 'var(--danger)', marginTop: 6 }}>{j.error}</div>}
              {j.state !== 'done' && j.state !== 'cancelled' && (
                <div className="row" style={{ marginTop: 9 }}>
                  {(j.state === 'running' || j.state === 'queued') && (
                    <button className="btn sm" onClick={() => call('downloads:pause', j.id)}>
                      <Icon name="pause" size={13} /> Pause
                    </button>
                  )}
                  {(j.state === 'paused' || j.state === 'error') && (
                    <button className="btn sm" onClick={() => call('downloads:resume', j.id)}>
                      <Icon name="refresh" size={13} /> {j.state === 'error' ? 'Retry' : 'Resume'}
                    </button>
                  )}
                  <button className="btn sm danger" onClick={() => call('downloads:cancel', j.id)}>
                    Cancel
                  </button>
                </div>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
}
