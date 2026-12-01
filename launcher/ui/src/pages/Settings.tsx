import React, { ReactNode, useState } from 'react';
import { call, useData, useStore } from '../api';
import { Icon, Tabs, Toggle } from '../components/ui';
import { KeyCapture, keyName } from './Modules';

function Row({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <div className="set-row">
      <div>
        <div style={{ fontWeight: 600 }}>{title}</div>
        {hint && <div className="small muted">{hint}</div>}
      </div>
      <div className="row">{children}</div>
    </div>
  );
}

const Slider = ({ value, onChange, min = 0, max = 1, step = 0.05, fmt = (v: number) => `${Math.round(v * 100)}%` }: any) => (
  <>
    <input type="range" min={min} max={max} step={step} value={value} style={{ width: 170 }} onChange={(e) => onChange(Number(e.target.value))} />
    <span style={{ width: 54, textAlign: 'right' }}>{fmt(value)}</span>
  </>
);

type Tab = 'general' | 'appearance' | 'pvp' | 'performance' | 'audio' | 'controls' | 'account' | 'cloud' | 'advanced';

export function Settings() {
  const s = useStore();
  const st = s.settings;
  const set = s.setSettings;
  const [tab, setTab] = useState<Tab>(s.pageArg?.tab || 'general');
  const [update, setUpdate] = useState<any>(null);
  const [token, setToken] = useState('');
  const [debug] = useData<any>(() => call('app:debug'), [tab === 'advanced']);
  const [hasToken, reloadToken] = useData<boolean>(() => call('cloud:hasToken'), []);
  const airs = s.instances.filter((i) => i.type === 'air');
  const air = s.selected?.type === 'air' ? s.selected : airs[0];
  const [catalog] = useData<any>(() => call('catalog:modules'), []);
  const [profile, reloadProfile] = useData<any>(async () => (air ? call('profiles:get', air.id, await call('profiles:active', air.id)) : null), [air?.id, tab], ['profiles:changed']);

  const tabs: Array<[Tab, string]> = [
    ['general', s.t('General')], ['appearance', s.t('Appearance')], ['pvp', 'PvP'], ['performance', s.t('Performance')], ['audio', s.t('Audio')], ['controls', s.t('Controls')],
    ['account', s.t('Account')], ['cloud', 'Air Cloud'], ['advanced', s.t('Advanced')],
  ];
  const patchModule = async (id: string, patch: any) => {
    if (!air) return;
    const active = await call('profiles:active', air.id);
    if (await s.run(call('profiles:patchModule', air.id, active, id, patch))) reloadProfile();
  };
  const modVal = (id: string, key: string) => {
    const def = catalog?.modules.find((m: any) => m.id === id)?.settings.find((x: any) => x.id === key)?.default;
    return profile?.modules[id]?.settings?.[key] ?? def;
  };
  const needAir = !air && <div className="notice">These settings belong to the Air Client mod. Create an Air Client installation to change them.</div>;

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t('Settings')}</h1>
          <div className="sub">Everything is saved automatically.</div>
        </div>
      </div>
      <div style={{ marginBottom: 16 }}>
        <Tabs value={tab} onChange={setTab} items={tabs} />
      </div>
      <div className="card" style={{ maxWidth: 860 }}>
        {tab === 'general' && (
          <>
            <Row title={s.t('Language')}>
              <select value={st.general.language} onChange={(e) => set({ general: { language: e.target.value } })}>
                <option value="en">English</option>
                <option value="de">Deutsch</option>
              </select>
            </Row>
            <Row title="UI scaling">
              <Slider value={st.general.uiScale} min={0.8} max={1.4} step={0.05} onChange={(v: number) => set({ general: { uiScale: v } })} />
            </Row>
            <Row title="Start page" hint="The page shown when the launcher opens.">
              <select value={st.general.startPage} onChange={(e) => set({ general: { startPage: e.target.value } })}>
                <option value="home">Home</option>
                <option value="play">Play</option>
                <option value="last">Last opened page</option>
              </select>
            </Row>
            <Row title="When the game starts">
              <select value={st.general.afterLaunch} onChange={(e) => set({ general: { afterLaunch: e.target.value } })}>
                <option value="keep">Keep the launcher open</option>
                <option value="minimize">Minimize the launcher</option>
                <option value="close">Close the launcher</option>
              </select>
            </Row>
            <Row title="Notifications">
              <Toggle on={st.general.notifications} onChange={(v) => set({ general: { notifications: v } })} />
            </Row>
            <Row title="Check for updates automatically" hint="Uses the update feed below. Updates are verified by SHA-256 before they are run.">
              <Toggle on={st.general.autoUpdate} onChange={(v) => set({ general: { autoUpdate: v } })} />
            </Row>
            <Row title="Update feed URL" hint="https URL of the Air Client update feed (JSON with version, url, sha256, notes).">
              <input style={{ width: 300 }} placeholder="https://…/latest.json" value={st.general.updateFeedUrl} onChange={(e) => set({ general: { updateFeedUrl: e.target.value } })} />
              <button className="btn" onClick={async () => setUpdate((await s.run(call('update:check'))) || null)}>
                Check now
              </button>
            </Row>
            {update && (
              <div className={`notice ${update.available ? 'info' : ''}`} style={{ marginTop: 10 }}>
                <div className="grow">
                  {!update.configured ? 'No update feed is configured, so there is nothing to check against.' : update.available ? (
                    <>
                      <b>Air Client {update.latest} is available</b> (installed: {update.current})
                      {update.notes && <div className="small" style={{ whiteSpace: 'pre-wrap' }}>{update.notes}</div>}
                    </>
                  ) : `You are up to date (${update.current}).`}
                </div>
                {update.available && (
                  <button className="btn primary sm" onClick={() => s.run(call('update:install'))}>
                    Download, verify and install
                  </button>
                )}
              </div>
            )}
          </>
        )}
        {tab === 'appearance' && (
          <>
            <Row title="Theme">
              <select value={st.appearance.theme} onChange={(e) => set({ appearance: { theme: e.target.value } })}>
                <option value="air-dark">Air Dark</option>
                <option value="midnight">Midnight</option>
                <option value="custom">Custom</option>
              </select>
            </Row>
            {st.appearance.theme === 'custom' &&
              (['bg', 'bg2', 'card'] as const).map((k) => (
                <Row key={k} title={{ bg: 'Background', bg2: 'Secondary background', card: 'Card background' }[k]}>
                  <input type="color" value={st.appearance.customTheme[k]} onChange={(e) => set({ appearance: { customTheme: { [k]: e.target.value } } })} />
                </Row>
              ))}
            <Row title="Accent color">
              <input type="color" value={st.appearance.accent} onChange={(e) => set({ appearance: { accent: e.target.value } })} />
              <input type="color" value={st.appearance.accent2} onChange={(e) => set({ appearance: { accent2: e.target.value } })} />
              <button className="btn sm" onClick={() => set({ appearance: { accent: '#65CFFF', accent2: '#8A9FFF' } })}>
                Air default
              </button>
            </Row>
            <Row title="Background effects" hint="Animated airflow behind the pages.">
              <Toggle on={st.appearance.backgroundEffects} onChange={(v) => set({ appearance: { backgroundEffects: v } })} />
            </Row>
            <Row title="Blur" hint="Glass effect on panels.">
              <Toggle on={st.appearance.blur} onChange={(v) => set({ appearance: { blur: v } })} />
            </Row>
            <Row title="Animations">
              <Toggle on={st.appearance.animations} onChange={(v) => set({ appearance: { animations: v } })} />
            </Row>
          </>
        )}
        {tab === 'pvp' && (
          <>
            {needAir}
            {air && catalog && profile && (
              <>
                <div className="small muted" style={{ marginBottom: 6 }}>
                  Applies to <b>{air.name}</b>, profile <b>{profile.name}</b>.
                </div>
                <Row title="Module settings" hint="All PvP, HUD and visual modules.">
                  <button className="btn" onClick={() => s.go('modules')}>
                    Open Modules
                  </button>
                </Row>
                <Row title="Visual effects density" hint="Global multiplier for Air Client particles.">
                  <Slider value={modVal('particle-customizer', 'density')} min={0.1} max={2} onChange={(v: number) => patchModule('particle-customizer', { enabled: true, settings: { density: v } })} fmt={(v: number) => `${v.toFixed(2)}x`} />
                </Row>
                <Row title="Visual effects performance mode" hint="Disables glow layers and halves ring detail.">
                  <Toggle on={!!profile.modules['particle-customizer']?.enabled && !!modVal('particle-customizer', 'performanceMode')} onChange={(v) => patchModule('particle-customizer', { enabled: true, settings: { performanceMode: v } })} />
                </Row>
                <Row title="Particle limit">
                  <Slider value={modVal('particle-customizer', 'maxParticles')} min={100} max={4000} step={50} onChange={(v: number) => patchModule('particle-customizer', { enabled: true, settings: { maxParticles: v } })} fmt={(v: number) => String(v)} />
                </Row>
                <Row title="HUD snapping" hint="Snap HUD elements to the grid and to each other in the editors.">
                  <Toggle on={profile.hud?.snap ?? true} onChange={async (v) => (await s.run(call('profiles:save', air.id, await call('profiles:active', air.id), { ...profile, hud: { ...(profile.hud || {}), snap: v } }))) && reloadProfile()} />
                </Row>
              </>
            )}
          </>
        )}
        {tab === 'performance' && (
          <>
            <Row title="Default memory for new installations" hint={`This computer has ${(s.info.totalRamMb / 1024).toFixed(0)} GB.`}>
              <Slider value={st.performance.defaultRamMb} min={1024} max={Math.max(2048, Math.floor(s.info.totalRamMb / 512) * 512)} step={512} onChange={(v: number) => set({ performance: { defaultRamMb: v } })} fmt={(v: number) => `${(v / 1024).toFixed(1)} GB`} />
            </Row>
            {air && profile && (
              <>
                {(['fps-optimizer', 'entity-culling', 'particle-optimizer', 'dynamic-render-distance'] as const).map((id) => {
                  const m = catalog?.modules.find((x: any) => x.id === id);
                  return (
                    m && (
                      <Row key={id} title={m.name} hint={m.description}>
                        <Toggle on={!!profile.modules[id]?.enabled} onChange={(v) => patchModule(id, { enabled: v })} />
                      </Row>
                    )
                  );
                })}
              </>
            )}
            {needAir}
          </>
        )}
        {tab === 'audio' && (
          <>
            <Row title="Master volume" hint="Scales the launcher's interface sounds.">
              <Slider value={st.audio.master} onChange={(v: number) => set({ audio: { master: v } })} />
            </Row>
            <Row title="UI sounds">
              <Slider value={st.audio.ui} onChange={(v: number) => set({ audio: { ui: v } })} />
            </Row>
            {air && profile && (
              <>
                <Row title="Hit sounds" hint="Volume of the Hit Sound module in-game.">
                  <Slider value={modVal('hit-sound', 'volume')} onChange={(v: number) => patchModule('hit-sound', { settings: { volume: v } })} />
                </Row>
                <Row title="Effect sounds" hint="Volume of kill effect sounds in-game.">
                  <Slider value={modVal('kill-effects', 'volume')} onChange={(v: number) => patchModule('kill-effects', { settings: { volume: v } })} />
                </Row>
              </>
            )}
            {needAir}
          </>
        )}
        {tab === 'controls' && (
          <>
            {needAir}
            {air && catalog && profile && (
              <>
                <Row title="Module menu (GUI key)" hint="Opens the Air Client menu in-game. Click and press the new key (Esc cancels). In game: the keyboard button next to AIR CLIENT in the menu. Saved in the active profile.">
                  <KeyCapture
                    required
                    value={profile.keybinds?.menu ?? catalog.defaultMenuKey}
                    onChange={async (k: number) => {
                      const used = catalog.modules.find((m: any) => (profile.modules[m.id]?.key ?? m.defaultKey) === k);
                      if (await s.run(call('profiles:save', air.id, await call('profiles:active', air.id), { ...profile, keybinds: { ...(profile.keybinds || {}), menu: k } }), `GUI key set to ${keyName(k)}`)) {
                        if (used) s.toast(`${keyName(k)} is also the key of ${used.name} - both will react to it.`, 'error');
                        reloadProfile();
                      }
                    }}
                  />
                  <button className="btn sm" onClick={async () => (await s.run(call('profiles:save', air.id, await call('profiles:active', air.id), { ...profile, keybinds: { ...(profile.keybinds || {}), menu: catalog.defaultMenuKey } }), 'GUI key reset to Right Shift')) && reloadProfile()}>
                    Reset
                  </button>
                </Row>
                {catalog.modules.filter((m: any) => profile.modules[m.id]?.key).map((m: any) => (
                  <Row key={m.id} title={m.name} hint="Module activation key">
                    <span className="tag">{keyName(profile.modules[m.id].key)}</span>
                    <button className="btn sm" onClick={() => patchModule(m.id, { key: 0 })}>
                      Clear
                    </button>
                  </Row>
                ))}
                <Row title="Reset keybinds" hint="Clears every module activation key in the active profile.">
                  <button
                    className="btn danger"
                    onClick={async () => {
                      const p = { ...profile, keybinds: { menu: catalog.defaultMenuKey }, modules: Object.fromEntries(Object.entries<any>(profile.modules).map(([id, m]) => [id, { ...m, key: 0 }])) };
                      if (await s.run(call('profiles:save', air.id, await call('profiles:active', air.id), p), 'Keybinds reset')) reloadProfile();
                    }}
                  >
                    Reset all keybinds
                  </button>
                </Row>
                <div className="small muted" style={{ marginTop: 8 }}>
                  Assign module keys in Modules → open a module → Keybind.
                </div>
              </>
            )}
          </>
        )}
        {tab === 'account' && (
          <>
            <Row title="Microsoft accounts" hint={`${s.accounts.length} signed in${s.activeAccount ? ` · active: ${s.activeAccount.name}` : ''}`}>
              <button className="btn" onClick={() => s.go('accounts')}>
                Manage accounts
              </button>
            </Row>
            {s.accounts.map((a) => (
              <Row key={a.id} title={a.name} hint={a.needsLogin ? 'Session expired' : a.active ? 'Active account' : 'Signed in'}>
                <button className="btn sm danger" onClick={() => s.run(call('auth:remove', a.id), 'Signed out')}>
                  {s.t('Logout')}
                </button>
              </Row>
            ))}
          </>
        )}
        {tab === 'cloud' && (
          <>
            <Row title="Air Cloud" hint="Optional. Synchronises HUD profiles, module settings, keybinds and launcher preferences. Nothing is uploaded while this is off.">
              <Toggle on={st.cloud.enabled} onChange={(v) => set({ cloud: { enabled: v } })} />
            </Row>
            <Row title="Storage" hint="A folder (e.g. inside OneDrive or Dropbox) or your own Air Cloud server.">
              <select value={st.cloud.provider} onChange={(e) => set({ cloud: { provider: e.target.value } })}>
                <option value="folder">Folder</option>
                <option value="http">Self-hosted server</option>
              </select>
            </Row>
            {st.cloud.provider === 'folder' ? (
              <Row title="Folder">
                <span className="small muted ellipsis" style={{ maxWidth: 300 }}>
                  {st.cloud.folder || 'Not chosen'}
                </span>
                <button className="btn" onClick={async () => { const f = await call('dialog:pickFolder', 'Air Cloud folder'); if (f) await set({ cloud: { folder: f } }); }}>
                  Choose
                </button>
              </Row>
            ) : (
              <>
                <Row title="Server URL" hint="Must use https.">
                  <input style={{ width: 300 }} placeholder="https://cloud.example.com" value={st.cloud.endpoint} onChange={(e) => set({ cloud: { endpoint: e.target.value } })} />
                </Row>
                <Row title="Access token" hint={hasToken ? 'A token is stored in the OS keystore.' : 'Stored encrypted in the OS keystore.'}>
                  <input type="password" style={{ width: 220 }} placeholder={hasToken ? '••••••••' : 'Token'} value={token} onChange={(e) => setToken(e.target.value)} />
                  <button className="btn" disabled={!token} onClick={async () => (await s.run(call('cloud:setToken', token), 'Token saved')) && (setToken(''), reloadToken())}>
                    {s.t('Save')}
                  </button>
                </Row>
              </>
            )}
            <Row title="Sync profiles" hint="HUD layouts, module settings and keybinds of your Air installations.">
              <Toggle on={st.cloud.syncProfiles} onChange={(v) => set({ cloud: { syncProfiles: v } })} />
            </Row>
            <Row title="Sync launcher preferences" hint="Language, appearance and audio.">
              <Toggle on={st.cloud.syncSettings} onChange={(v) => set({ cloud: { syncSettings: v } })} />
            </Row>
            <Row title="Synchronise now" hint={st.cloud.lastSync ? `Last sync: ${new Date(st.cloud.lastSync).toLocaleString()}` : 'Never synchronised'}>
              <button
                className="btn primary"
                disabled={!st.cloud.enabled}
                onClick={async () => {
                  const r = await s.run(call('cloud:sync'));
                  if (r && r !== true) s.toast(`Sync complete: ${r.uploaded.length} uploaded, ${r.downloaded.length} downloaded, ${r.unchanged} unchanged`, 'ok');
                }}
              >
                <Icon name="cloud" size={15} /> Sync
              </button>
            </Row>
          </>
        )}
        {tab === 'advanced' && (
          <>
            <Row title="Microsoft application (client) ID" hint="Your Azure app registration for Microsoft sign-in. Required by Microsoft; see documentation/microsoft-login.md.">
              <input style={{ width: 320 }} placeholder="00000000-0000-0000-0000-000000000000" value={st.advanced.msClientId} onChange={(e) => set({ advanced: { msClientId: e.target.value.trim() } }).then(s.refresh)} />
            </Row>
            <Row title="Default Java" hint="Empty = install the matching Mojang runtime automatically.">
              <input style={{ width: 300 }} placeholder="Automatic" value={st.advanced.defaultJava} onChange={(e) => set({ advanced: { defaultJava: e.target.value } })} />
              <button className="btn" onClick={async () => { const f = await call('dialog:pickJava'); if (f) await set({ advanced: { defaultJava: f } }); }}>
                Browse
              </button>
            </Row>
            <Row title="Default JVM arguments" hint="Used by installations that do not set their own.">
              <input style={{ width: 380 }} placeholder="-XX:+UseG1GC" value={st.advanced.defaultJvmArgs} onChange={(e) => set({ advanced: { defaultJvmArgs: e.target.value } })} />
            </Row>
            <Row title="Game directory" hint={s.info.dataDir}>
              <button className="btn" onClick={() => call('shell:openDataDir')}>
                <Icon name="folder" size={15} /> Open game directory
              </button>
              {s.selected && (
                <button className="btn" onClick={() => call('shell:openLogs', s.selected!.id)}>
                  Logs
                </button>
              )}
            </Row>
            <Row title="Reset launcher settings" hint="Installations, accounts and profiles are kept.">
              <button className="btn danger" onClick={() => s.run(call('settings:reset'), 'Settings reset')}>
                Reset
              </button>
            </Row>
            <h3 style={{ margin: '14px 0 8px' }}>Debug information</h3>
            <div className="log" style={{ maxHeight: 180 }}>
              {debug && Object.entries(debug).map(([k, v]) => <div key={k}>{k}: {Array.isArray(v) ? v.join(', ') || '-' : String(v)}</div>)}
              <div>air mod bundled: {Object.entries(s.info.airBundled).map(([v, ok]) => `${v}=${ok ? 'yes' : 'no'}`).join(', ')}</div>
            </div>
          </>
        )}
      </div>
    </>
  );
}
