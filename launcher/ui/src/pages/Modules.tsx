import React, { useEffect, useMemo, useRef, useState } from 'react';
import { call, useData, useStore } from '../api';
import { ColorInput, Confirm, Field, Icon, Modal, Spinner, Tabs, Toggle, argbToCss } from '../components/ui';
import { FxPreview } from '../components/FxPreview';

/** KeyboardEvent.code -> GLFW key code, the format keybinds are stored in. */
export function glfwFromEvent(e: KeyboardEvent | React.KeyboardEvent): number {
  const c = e.code;
  if (/^Key[A-Z]$/.test(c)) return c.charCodeAt(3);
  if (/^Digit\d$/.test(c)) return 48 + Number(c[5]);
  if (/^F\d{1,2}$/.test(c)) return 289 + Number(c.slice(1));
  if (/^Numpad\d$/.test(c)) return 320 + Number(c[6]);
  const map: Record<string, number> = {
    Space: 32, Quote: 39, Comma: 44, Minus: 45, Period: 46, Slash: 47, Semicolon: 59, Equal: 61, BracketLeft: 91, Backslash: 92, BracketRight: 93, Backquote: 96,
    Enter: 257, Tab: 258, Backspace: 259, Insert: 260, Delete: 261, ArrowRight: 262, ArrowLeft: 263, ArrowDown: 264, ArrowUp: 265, PageUp: 266, PageDown: 267, Home: 268,
    End: 269, CapsLock: 280, ShiftLeft: 340, ControlLeft: 341, AltLeft: 342, ShiftRight: 344, ControlRight: 345, AltRight: 346,
  };
  return map[c] || 0;
}

export function keyName(k: number): string {
  if (!k) return 'None';
  if (k >= 65 && k <= 90) return String.fromCharCode(k);
  if (k >= 48 && k <= 57) return String.fromCharCode(k);
  if (k >= 290 && k <= 314) return `F${k - 289}`;
  if (k >= 320 && k <= 329) return `Num ${k - 320}`;
  const map: Record<number, string> = {
    32: 'Space', 257: 'Enter', 258: 'Tab', 259: 'Backspace', 260: 'Insert', 261: 'Delete', 262: 'Right', 263: 'Left', 264: 'Down', 265: 'Up', 266: 'Page Up', 267: 'Page Down',
    268: 'Home', 269: 'End', 280: 'Caps Lock', 340: 'Left Shift', 341: 'Left Ctrl', 342: 'Left Alt', 344: 'Right Shift', 345: 'Right Ctrl', 346: 'Right Alt',
    39: "'", 44: ',', 45: '-', 46: '.', 47: '/', 59: ';', 61: '=', 91: '[', 92: '\\', 93: ']', 96: '`',
  };
  return map[k] || `Key ${k}`;
}

export function KeyCapture({ value, onChange, required }: { value: number; onChange: (k: number) => void; required?: boolean }) {
  const [listening, setListening] = useState(false);
  useEffect(() => {
    if (!listening) return;
    const h = (e: KeyboardEvent) => {
      e.preventDefault();
      e.stopPropagation();
      if (e.code !== 'Escape') onChange(glfwFromEvent(e));
      else if (!required) onChange(0);
      setListening(false);
    };
    window.addEventListener('keydown', h, true);
    return () => window.removeEventListener('keydown', h, true);
  }, [listening, onChange]);
  return (
    <button className={`btn sm ${listening ? 'primary' : ''}`} onClick={() => setListening((l) => !l)}>
      <Icon name="key" size={13} /> {listening ? `Press a key… (Esc ${required ? 'cancels' : 'clears'})` : keyName(value)}
    </button>
  );
}

const valueOf = (profile: any, mod: any, s: any) => profile.modules[mod.id]?.settings?.[s.id] ?? s.default;

/** 15x15 drawing grid for the custom crosshair. Click or drag to paint; the first cell decides paint or erase. */
function PixelEditor({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const N = 15;
  const rows = String(value || '').split('/');
  const grid = Array.from({ length: N }, (_, r) => Array.from({ length: N }, (_, c) => rows[r]?.[c] === '1'));
  const paint = useRef<boolean | null>(null);
  const set = (r: number, c: number) => {
    if (paint.current === null) paint.current = !grid[r][c];
    if (grid[r][c] === paint.current) return;
    grid[r][c] = paint.current;
    onChange(grid.map((row) => row.map((on) => (on ? '1' : '0')).join('')).join('/'));
  };
  useEffect(() => {
    const up = () => (paint.current = null);
    window.addEventListener('mouseup', up);
    return () => window.removeEventListener('mouseup', up);
  }, []);
  return (
    <div className="row" style={{ alignItems: 'flex-start', gap: 14 }}>
      <div className="pixel-grid" onMouseLeave={() => undefined}>
        {grid.map((row, r) =>
          row.map((on, c) => (
            <i
              key={`${r}-${c}`}
              className={`${on ? 'on' : ''} ${r === 7 || c === 7 ? 'axis' : ''}`}
              onMouseDown={(e) => (e.preventDefault(), set(r, c))}
              onMouseEnter={(e) => e.buttons === 1 && set(r, c)}
            />
          )),
        )}
      </div>
      <div className="col" style={{ gap: 8 }}>
        <div className="pixel-preview">
          {grid.map((row, r) => row.map((on, c) => on && <i key={`${r}-${c}`} style={{ left: c * 3, top: r * 3 }} />))}
        </div>
        <button className="btn sm" onClick={() => onChange(Array(N).fill('0'.repeat(N)).join('/'))}>
          Clear
        </button>
        <span className="small muted" style={{ maxWidth: 150 }}>
          Used when Shape is set to "custom".
        </span>
      </div>
    </div>
  );
}

function SettingControl({ def, value, onChange }: { def: any; value: any; onChange: (v: any) => void }) {
  switch (def.type) {
    case 'pixels':
      return <PixelEditor value={value} onChange={onChange} />;
    case 'bool':
      return <Toggle on={!!value} onChange={onChange} />;
    case 'number':
      return (
        <div className="row">
          <input type="range" min={def.min} max={def.max} step={def.step} value={value} style={{ width: 150 }} onChange={(e) => onChange(Number(e.target.value))} />
          <span style={{ width: 44, textAlign: 'right', fontVariantNumeric: 'tabular-nums' }}>{def.step >= 1 ? value : Number(value).toFixed(def.step >= 0.1 ? 1 : 2)}</span>
        </div>
      );
    case 'enum':
      return (
        <select value={value} onChange={(e) => onChange(e.target.value)}>
          {def.options.map((o: string) => (
            <option key={o}>{o}</option>
          ))}
        </select>
      );
    case 'color':
      return <ColorInput value={value} onChange={onChange} />;
    default:
      return <input value={value} style={{ width: 240 }} maxLength={96} onChange={(e) => onChange(e.target.value)} />;
  }
}

/** Approximate look of a HUD element with its current style settings. */
function HudPreview({ mod, get }: { mod: any; get: (id: string) => any }) {
  const sample: Record<string, string[]> = {
    fps: ['144 FPS'], ping: ['23 ms'], cps: ['9 | 4 CPS'], coordinates: ['X: 128', 'Y: 64', 'Z: -312'], clock: ['18:42'], 'combo-counter': ['5 Combo'],
    'reach-display': ['2.87 blocks'], memory: ['Mem: 41%'], biome: ['Biome: Plains'], direction: ['North East'], 'kill-counter': ['Kills: 7'],
    'session-stats': ['Session', 'Kills: 7', 'Hits: 96', 'Best combo: 11'], watermark: ['AIR CLIENT'], playtime: ['Playtime: 12:40'], stopwatch: ['01:23.45'],
  };
  const lines = mod.id === 'custom-text' ? [String(get('text')).replace(/\{fps\}/g, '144').replace(/\{ping\}/g, '23').replace(/\{name\}/g, 'Player')] : sample[mod.id] || [mod.name];
  const style: React.CSSProperties = {
    color: argbToCss(get('textColor')),
    background: get('background') ? argbToCss(get('bgColor')) : 'transparent',
    border: get('border') ? `1px solid ${argbToCss(get('borderColor'))}` : '1px solid transparent',
    borderRadius: Number(get('radius')) * 2,
    padding: Number(get('padding')) * 2,
    fontWeight: get('textStyle') === 'bold' ? 800 : 500,
    fontStyle: get('textStyle') === 'italic' ? 'italic' : 'normal',
    textShadow: get('shadow') ? '2px 2px 0 rgba(0,0,0,.55)' : 'none',
    fontFamily: 'Consolas, monospace',
    fontSize: 16,
    lineHeight: 1.25,
  };
  return (
    <div className="hud-canvas" style={{ aspectRatio: 'auto', height: 150, display: 'grid', placeItems: 'center' }}>
      <div className="shade" />
      <div style={{ ...style, position: 'relative' }}>
        {lines.map((l, i) => (
          <div key={i} style={i === 0 && lines.length > 1 ? { color: argbToCss(get('accentColor')) } : get('chroma') ? { color: `hsl(${(i * 40 + Date.now() / 20) % 360} 80% 70%)` } : undefined}>
            {l}
          </div>
        ))}
      </div>
    </div>
  );
}

function ModuleModal({ instanceId, profileId, mod, profile, onChange, onClose }: { instanceId: string; profileId: string; mod: any; profile: any; onChange: (p: any) => void; onClose: () => void }) {
  const s = useStore();
  const state = profile.modules[mod.id] || {};
  const get = (id: string) => valueOf(profile, mod, mod.settings.find((x: any) => x.id === id) || { id, default: undefined });
  const patch = async (p: any) => {
    const next = await s.run(call('profiles:patchModule', instanceId, profileId, mod.id, p));
    if (next) onChange(next);
  };
  const isFx = mod.settings.some((x: any) => x.id === 'shape') && mod.settings.some((x: any) => x.id === 'color1');
  return (
    <Modal
      wide
      title={
        <span className="row">
          {mod.name} <Toggle on={!!state.enabled} onChange={(v) => patch({ enabled: v })} />
        </span>
      }
      onClose={onClose}
      footer={
        <>
          <button
            className="btn danger"
            onClick={async () => {
              const next = await s.run(call('profiles:resetModule', instanceId, profileId, mod.id), 'Settings reset');
              if (next) onChange(next);
            }}
          >
            <Icon name="refresh" size={14} /> Reset settings
          </button>
          <button className="btn primary" onClick={onClose}>
            Done
          </button>
        </>
      }
    >
      <p className="muted">{mod.description}</p>
      {mod.hud ? <HudPreview mod={mod} get={get} /> : isFx ? <FxPreview get={get} style={String(get('style') ?? 'burst')} /> : null}
      <div className="set-row" style={{ borderBottom: '1px solid var(--line)' }}>
        <div>
          <div style={{ fontWeight: 600 }}>{mod.holdKey ? 'Hold key' : 'Keybind'}</div>
          <div className="small muted">{mod.holdKey ? 'Hold this key in-game to use the module.' : 'Toggles this module in-game.'}</div>
        </div>
        <KeyCapture value={state.key ?? mod.defaultKey ?? 0} onChange={(k) => patch({ key: k })} />
      </div>
      <div>
        {mod.settings.map((def: any) => (
          <div className="set-row" key={def.id} style={def.type === 'pixels' ? { alignItems: 'flex-start' } : undefined}>
            <span>{def.name}</span>
            <SettingControl def={def} value={get(def.id)} onChange={(v) => patch({ settings: { [def.id]: v } })} />
          </div>
        ))}
        {mod.settings.length === 0 && <div className="muted">This module has no settings.</div>}
      </div>
    </Modal>
  );
}

function HudEditor({ instanceId, profileId, catalog, profile, onChange }: { instanceId: string; profileId: string; catalog: any; profile: any; onChange: (p: any) => void }) {
  const s = useStore();
  // Reference GUI size: 1920x1080 at GUI scale 3.
  const GW = 640, GH = 360;
  const ref = useRef<HTMLDivElement>(null);
  const [sel, setSel] = useState<string | null>(null);
  const [snap, setSnap] = useState(profile.hud?.snap ?? true);
  const [local, setLocal] = useState<Record<string, any>>({});
  const [guides, setGuides] = useState<{ x: number | null; y: number | null }>({ x: null, y: null });
  const [width, setWidth] = useState(800);
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const ro = new ResizeObserver(() => setWidth(el.clientWidth));
    ro.observe(el);
    return () => ro.disconnect();
  }, []);
  const k = width / GW;
  const els = catalog.modules.filter((m: any) => m.hud && profile.modules[m.id]?.enabled);
  const hudOf = (m: any) => ({ x: m.hud.x, y: m.hud.y, scale: 1, opacity: 1, rotation: 0, ...(profile.modules[m.id]?.hud || {}), ...(local[m.id] || {}) });
  const sizeOf = (m: any) => {
    const h = hudOf(m);
    return { w: m.hud.w * h.scale, h: m.hud.h * h.scale };
  };
  const save = async (id: string, hud: any) => {
    const next = await s.run(call('profiles:patchModule', instanceId, profileId, id, { hud }));
    if (next) {
      onChange(next);
      setLocal((l) => ({ ...l, [id]: undefined }));
    }
  };

  const startDrag = (e: React.MouseEvent, m: any) => {
    e.preventDefault();
    setSel(m.id);
    const rect = ref.current!.getBoundingClientRect();
    const size = sizeOf(m);
    const h0 = hudOf(m);
    const startX = h0.x * (GW - size.w), startY = h0.y * (GH - size.h);
    const ox = (e.clientX - rect.left) / k - startX, oy = (e.clientY - rect.top) / k - startY;
    let last = h0;
    const others = els.filter((o: any) => o.id !== m.id).map((o: any) => {
      const so = sizeOf(o), ho = hudOf(o);
      return { x: ho.x * (GW - so.w), y: ho.y * (GH - so.h), ...so };
    });
    const snapAxis = (pos: number, len: number, screen: number, lines: number[]): [number, number | null] => {
      let best = pos, dist = 5, guide: number | null = null;
      for (const line of [0, screen / 2, screen, ...lines]) {
        for (const anchor of [0, len / 2, len]) {
          const d = Math.abs(pos + anchor - line);
          if (d < dist) [dist, best, guide] = [d, line - anchor, line];
        }
      }
      if (guide === null) best = Math.round(pos / 4) * 4;
      return [best, guide];
    };
    const move = (ev: MouseEvent) => {
      let nx = (ev.clientX - rect.left) / k - ox, ny = (ev.clientY - rect.top) / k - oy;
      let gx: number | null = null, gy: number | null = null;
      if (snap && !ev.altKey) {
        [nx, gx] = snapAxis(nx, size.w, GW, others.flatMap((o: any) => [o.x, o.x + o.w / 2, o.x + o.w]));
        [ny, gy] = snapAxis(ny, size.h, GH, others.flatMap((o: any) => [o.y, o.y + o.h / 2, o.y + o.h]));
      }
      nx = Math.max(0, Math.min(GW - size.w, nx));
      ny = Math.max(0, Math.min(GH - size.h, ny));
      last = { ...h0, x: +(nx / Math.max(1, GW - size.w)).toFixed(4), y: +(ny / Math.max(1, GH - size.h)).toFixed(4) };
      setGuides({ x: gx, y: gy });
      setLocal((l) => ({ ...l, [m.id]: last }));
    };
    const up = () => {
      window.removeEventListener('mousemove', move);
      window.removeEventListener('mouseup', up);
      setGuides({ x: null, y: null });
      void save(m.id, last);
    };
    window.addEventListener('mousemove', move);
    window.addEventListener('mouseup', up);
  };

  const selMod = els.find((m: any) => m.id === sel);
  const selHud = selMod ? hudOf(selMod) : null;
  const slider = (label: string, key: string, min: number, max: number, step: number, fmt: (v: number) => string) =>
    selMod &&
    selHud && (
      <Field label={`${label}: ${fmt(selHud[key])}`}>
        <input
          type="range"
          min={min}
          max={max}
          step={step}
          value={selHud[key]}
          onChange={(e) => setLocal((l) => ({ ...l, [selMod.id]: { ...selHud, [key]: Number(e.target.value) } }))}
          onMouseUp={() => save(selMod.id, hudOf(selMod))}
          onKeyUp={() => save(selMod.id, hudOf(selMod))}
        />
      </Field>
    );

  return (
    <div className="grid" style={{ gridTemplateColumns: 'minmax(0,1fr) 250px', alignItems: 'start' }}>
      <div className="col">
        <div className="hud-canvas" ref={ref} onMouseDown={(e) => e.target === e.currentTarget && setSel(null)}>
          <div className="shade" style={{ pointerEvents: 'none' }} />
          {snap && <div className="grid-lines" style={{ backgroundSize: `${16 * k}px ${16 * k}px`, pointerEvents: 'none' }} />}
          {guides.x !== null && <div className="hud-guide" style={{ left: guides.x * k, top: 0, bottom: 0, width: 1 }} />}
          {guides.y !== null && <div className="hud-guide" style={{ top: guides.y * k, left: 0, right: 0, height: 1 }} />}
          {els.map((m: any) => {
            const h = hudOf(m), size = sizeOf(m);
            return (
              <div
                key={m.id}
                className={`hud-el ${sel === m.id ? 'sel' : ''}`}
                onMouseDown={(e) => startDrag(e, m)}
                style={{
                  left: h.x * (GW - size.w) * k,
                  top: h.y * (GH - size.h) * k,
                  width: size.w * k,
                  height: size.h * k,
                  opacity: 0.35 + h.opacity * 0.65,
                  transform: h.rotation ? `rotate(${h.rotation}deg)` : undefined,
                  fontSize: Math.max(8, 7 * k * Math.min(1.4, h.scale)),
                }}
              >
                {m.name}
              </div>
            );
          })}
        </div>
        <div className="small muted">
          Drag elements to place them. Hold Alt to move freely. Element sizes are approximations of the in-game size at 1080p; the in-game editor (module menu → Edit HUD) shows the
          exact result.
        </div>
      </div>
      <div className="card col">
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <span>Snap to grid and guides</span>
          <Toggle
            on={snap}
            onChange={async (v) => {
              setSnap(v);
              const p = { ...profile, hud: { ...(profile.hud || {}), snap: v } };
              if (await s.run(call('profiles:save', instanceId, profileId, p))) onChange(p);
            }}
          />
        </div>
        {selMod && selHud ? (
          <>
            <h3>{selMod.name}</h3>
            {slider('Scale', 'scale', 0.5, 3, 0.05, (v) => `${v.toFixed(2)}x`)}
            {slider('Opacity', 'opacity', 0.1, 1, 0.05, (v) => `${Math.round(v * 100)}%`)}
            {slider('Rotation', 'rotation', -180, 180, 5, (v) => `${v}°`)}
            <button className="btn sm" onClick={() => save(selMod.id, { x: selMod.hud.x, y: selMod.hud.y, scale: 1, opacity: 1, rotation: 0 })}>
              Reset position
            </button>
          </>
        ) : (
          <div className="muted small">Select an element to change its scale, opacity and rotation.</div>
        )}
        {els.length === 0 && <div className="notice">No HUD modules are enabled in this profile.</div>}
      </div>
    </div>
  );
}

function Profiles({ instanceId, activeId, reload }: { instanceId: string; activeId: string; reload: () => void }) {
  const s = useStore();
  const [list, load] = useData<any[]>(() => call('profiles:list', instanceId), [instanceId], ['profiles:changed']);
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  const [rename, setRename] = useState<any>(null);
  const [del, setDel] = useState<any>(null);
  const done = () => {
    load();
    reload();
  };
  return (
    <div className="col">
      <div className="card row wrap">
        <input className="grow" placeholder="New profile name" value={name} onChange={(e) => setName(e.target.value)} />
        <button className="btn primary" disabled={!name.trim()} onClick={async () => (await s.run(call('profiles:create', instanceId, name.trim(), activeId), 'Profile created from the current one')) && (setName(''), done())}>
          <Icon name="plus" size={14} /> Create from current
        </button>
        <button className="btn" onClick={async () => (await s.run(call('profiles:import', instanceId))) && (s.toast('Profile imported', 'ok'), done())}>
          {s.t('Import')} file
        </button>
      </div>
      <div className="card row wrap">
        <input className="grow" placeholder="Paste a share code (AIR1:…)" value={code} onChange={(e) => setCode(e.target.value)} />
        <button className="btn" disabled={!code.trim()} onClick={async () => (await s.run(call('profiles:importCode', instanceId, code), 'Shared profile imported')) && (setCode(''), done())}>
          Import share code
        </button>
      </div>
      {(list || []).map((p) => (
        <div key={p.id} className="card row" style={p.active ? { borderColor: 'rgba(101,207,255,.55)' } : undefined}>
          <div className="icon-box">
            <Icon name="layers" />
          </div>
          <div className="grow">
            <div className="row">
              <b>{p.name}</b>
              {p.active && <span className="tag accent">Active</span>}
            </div>
            <div className="small muted">
              {p.description ? `${p.description} · ` : ''}
              {p.enabledModules} modules enabled
            </div>
          </div>
          {!p.active && (
            <button className="btn sm primary" onClick={async () => (await s.run(call('profiles:setActive', instanceId, p.id), `Switched to ${p.name}`)) && done()}>
              Use
            </button>
          )}
          <button className="btn sm" onClick={() => setRename({ ...p, next: p.name })}>
            {s.t('Rename')}
          </button>
          <button className="btn sm" onClick={async () => (await s.run(call('profiles:create', instanceId, `${p.name} copy`, p.id), 'Profile duplicated')) && done()}>
            {s.t('Duplicate')}
          </button>
          <button className="btn sm" onClick={async () => (await s.run(call('profiles:export', instanceId, p.id))) && s.toast('Profile exported', 'ok')}>
            {s.t('Export')}
          </button>
          <button
            className="btn sm"
            onClick={async () => {
              const c = await s.run(call('profiles:shareCode', instanceId, p.id));
              if (typeof c === 'string') {
                await call('clipboard:write', c);
                s.toast('Share code copied to the clipboard', 'ok');
              }
            }}
          >
            Share
          </button>
          <button className="btn sm danger" onClick={() => setDel(p)}>
            <Icon name="trash" size={13} />
          </button>
        </div>
      ))}
      {rename && (
        <Modal
          title="Rename profile"
          onClose={() => setRename(null)}
          footer={
            <button className="btn primary" disabled={!rename.next.trim()} onClick={async () => (await s.run(call('profiles:rename', instanceId, rename.id, rename.next.trim()))) && (setRename(null), done())}>
              {s.t('Save')}
            </button>
          }
        >
          <input autoFocus value={rename.next} onChange={(e) => setRename({ ...rename, next: e.target.value })} />
        </Modal>
      )}
      {del && <Confirm title="Delete profile" danger action={s.t('Delete')} text={<>Delete the profile <b>{del.name}</b>?</>} onConfirm={async () => (await s.run(call('profiles:delete', instanceId, del.id), 'Profile deleted')) && done()} onClose={() => setDel(null)} />}
    </div>
  );
}

export function Modules() {
  const s = useStore();
  const airs = s.instances.filter((i) => i.type === 'air');
  const [instanceId, setInstanceId] = useState<string>(s.selected?.type === 'air' ? s.selected.id : airs[0]?.id || '');
  const [tab, setTab] = useState<'modules' | 'hud' | 'profiles'>('modules');
  const [catalog] = useData<any>(() => call('catalog:modules'), []);
  const [bump, setBump] = useState(0);
  const [activeId] = useData<string>(() => (instanceId ? call('profiles:active', instanceId) : Promise.resolve('')), [instanceId, bump], ['profiles:changed']);
  const [profile, setProfile] = useState<any>(null);
  const [menu, setMenu] = useState<{ favorites: string[]; recent: string[] }>({ favorites: [], recent: [] });
  const [cat, setCat] = useState('all');
  const [q, setQ] = useState('');
  const [open, setOpen] = useState<any>(null);

  useEffect(() => {
    if (!instanceId || !activeId) return setProfile(null);
    let live = true;
    const load = () => call('profiles:get', instanceId, activeId).then((p) => live && setProfile(p)).catch(() => undefined);
    load();
    call('profiles:menuState', instanceId).then((m) => live && setMenu(m)).catch(() => undefined);
    return () => {
      live = false;
    };
  }, [instanceId, activeId, bump]);

  const mcVersion = airs.find((i) => i.id === instanceId)?.mc;
  const available = (m: any) => !m.versions || m.versions.includes(mcVersion);
  const list = useMemo(() => {
    if (!catalog || !profile) return [];
    const query = q.trim().toLowerCase();
    if (!query && cat === 'recent') return menu.recent.map((id) => catalog.modules.find((m: any) => m.id === id)).filter((m: any) => m && available(m));
    return catalog.modules.filter((m: any) => {
      if (!available(m)) return false; // not in the mod build for this Minecraft version
      if (query) return m.name.toLowerCase().includes(query) || m.description.toLowerCase().includes(query);
      if (cat === 'favorites') return menu.favorites.includes(m.id);
      if (cat === 'enabled') return profile.modules[m.id]?.enabled;
      return cat === 'all' || m.category === cat;
    });
  }, [catalog, profile, q, cat, menu, mcVersion]);

  if (!airs.length) {
    return (
      <div className="empty">
        <h2>Modules need an Air Client installation</h2>
        <p style={{ margin: '8px 0 14px' }}>Create an Air Client installation for Minecraft {s.info.airVersions.join(', ')} to configure modules, the HUD and profiles.</p>
        <button className="btn primary" onClick={() => s.go('installations', { create: true })}>
          <Icon name="plus" size={15} /> {s.t('New installation')}
        </button>
      </div>
    );
  }
  if (!catalog || !profile) return <Spinner text="Loading modules…" />;

  const toggle = async (m: any, on: boolean) => {
    const next = await s.run(call('profiles:patchModule', instanceId, activeId, m.id, { enabled: on }));
    if (next) setProfile(next);
    call('profiles:touchRecent', instanceId, m.id).then(setMenu).catch(() => undefined);
  };
  const cats: Array<[string, string]> = [['all', 'All'], ['enabled', 'Enabled'], ['favorites', 'Favorites'], ['recent', 'Recently used'], ...catalog.categories.map((c: any) => [c.id, c.name] as [string, string])];

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t('Modules')}</h1>
          <div className="sub">
            {catalog.modules.length} modules · profile <b>{profile.name}</b> · open in-game with <b>{keyName(profile.keybinds?.menu ?? catalog.defaultMenuKey)}</b>. Changes apply to a
            running game within a second.
          </div>
        </div>
        <div className="row">
          <select value={instanceId} onChange={(e) => setInstanceId(e.target.value)}>
            {airs.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name} ({i.mc})
              </option>
            ))}
          </select>
          <Tabs value={tab} onChange={setTab} items={[['modules', s.t('Modules')], ['hud', s.t('HUD Editor')], ['profiles', s.t('Profiles')]]} />
        </div>
      </div>

      {tab === 'modules' && (
        <>
          <div className="row" style={{ marginBottom: 14 }}>
            <div className="search">
              <Icon name="search" size={15} />
              <input placeholder="Search modules…" value={q} onChange={(e) => setQ(e.target.value)} />
            </div>
            <div className="tabs">
              {cats.map(([id, label]) => (
                <button key={id} className={cat === id && !q ? 'active' : ''} onClick={() => (setCat(id), setQ(''))}>
                  {label}
                </button>
              ))}
            </div>
          </div>
          {list.length === 0 && <div className="empty">{cat === 'favorites' ? 'No favorites yet. Click the star on a module.' : 'No modules found.'}</div>}
          <div className="grid auto">
            {list.map((m: any) => {
              const st = profile.modules[m.id] || {};
              const fav = menu.favorites.includes(m.id);
              return (
                <div
                  key={m.id}
                  className="card hover col"
                  style={{ gap: 8, borderColor: st.enabled ? 'rgba(101,207,255,.4)' : undefined }}
                  onClick={() => {
                    setOpen(m);
                    call('profiles:touchRecent', instanceId, m.id).then(setMenu).catch(() => undefined);
                  }}
                >
                  <div className="row" style={{ justifyContent: 'space-between' }}>
                    <b className="ellipsis">{m.name}</b>
                    <button
                      className="btn ghost icon"
                      style={{ color: fav ? 'var(--warn)' : undefined, padding: 2 }}
                      aria-label="Favorite"
                      onClick={(e) => {
                        e.stopPropagation();
                        call('profiles:toggleFavorite', instanceId, m.id).then(setMenu);
                      }}
                    >
                      <Icon name="star" size={15} fill={fav} />
                    </button>
                  </div>
                  <div className="small muted clamp2" style={{ minHeight: 34 }}>
                    {m.description}
                  </div>
                  <div className="row" style={{ justifyContent: 'space-between' }}>
                    <Toggle on={!!st.enabled} onChange={(v) => toggle(m, v)} />
                    <span className="row small muted" style={{ gap: 6 }}>
                      {(st.key ?? m.defaultKey) ? <span className="tag">{keyName(st.key ?? m.defaultKey)}</span> : null}
                      {m.hud && <span className="tag">HUD</span>}
                      <Icon name="gear" size={14} />
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        </>
      )}
      {tab === 'hud' && <HudEditor instanceId={instanceId} profileId={activeId!} catalog={catalog} profile={profile} onChange={setProfile} />}
      {tab === 'profiles' && <Profiles instanceId={instanceId} activeId={activeId!} reload={() => setBump((b) => b + 1)} />}
      {open && <ModuleModal instanceId={instanceId} profileId={activeId!} mod={open} profile={profile} onChange={setProfile} onClose={() => setOpen(null)} />}
    </>
  );
}
