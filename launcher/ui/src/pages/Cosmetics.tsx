import React, { useState } from 'react';
import { call, useData, useStore } from '../api';
import { ColorInput, Icon, Spinner, Tabs } from '../components/ui';
import { FxPreview } from '../components/FxPreview';

/** Shows the outside face of a cape texture (texels 1,1 to 11,17 of the 64x32 layout). */
function CapePreview({ texture }: { texture: string }) {
  const [url] = useData<string | null>(() => call('catalog:capeImage', texture), [texture]);
  const k = 9; // preview pixels per texel
  return (
    <div className="fx-preview" style={{ display: 'grid', placeItems: 'center' }}>
      {url && <div className="cape-face" style={{ width: 10 * k, height: 16 * k, backgroundImage: `url(${url})`, backgroundSize: `${64 * k}px ${32 * k}px`, backgroundPosition: `-${k}px -${k}px` }} />}
    </div>
  );
}

/** Shows a wing texture (one wing, root at the left edge) as a mirrored pair. */
function WingsPreview({ texture }: { texture: string }) {
  const [url] = useData<string | null>(() => call('catalog:wingsImage', texture), [texture]);
  const wing = (flip: boolean): React.CSSProperties => ({
    width: 120,
    height: 120,
    backgroundImage: `url(${url})`,
    backgroundSize: 'contain',
    backgroundRepeat: 'no-repeat',
    transform: flip ? 'scaleX(-1)' : undefined,
    filter: 'drop-shadow(0 8px 18px rgba(0, 0, 0, 0.6))',
  });
  return (
    <div className="fx-preview" style={{ display: 'flex', justifyContent: 'center', alignItems: 'center' }}>
      {url && (
        <>
          <div style={wing(true)} />
          <div style={wing(false)} />
        </>
      )}
    </div>
  );
}

/** Emotes have no texture: a small stick figure in the pose stands in for the preview. */
function EmotePreview({ id }: { id: string }) {
  // [right arm, left arm, right leg, left leg] end points relative to shoulder / hip
  const poses: Record<string, number[][]> = {
    wave: [[16, -22], [-10, 20], [6, 26], [-6, 26]],
    dab: [[-14, -12], [-26, -14], [6, 26], [-6, 26]],
    clap: [[2, 14], [-2, 14], [6, 26], [-6, 26]],
    salute: [[6, -16], [-10, 20], [6, 26], [-6, 26]],
    tpose: [[26, 0], [-26, 0], [6, 26], [-6, 26]],
    jacks: [[20, -18], [-20, -18], [14, 24], [-14, 24]],
    dance: [[10, -24], [-10, -24], [12, 22], [-4, 26]],
    shrug: [[20, -8], [-20, -8], [6, 26], [-6, 26]],
    facepalm: [[-8, -18], [-10, 20], [6, 26], [-6, 26]],
    point: [[26, -2], [-10, 20], [6, 26], [-6, 26]],
    bow: [[-4, 18], [-14, 14], [6, 26], [-6, 26]],
    cheer: [[8, -26], [-8, -26], [8, 25], [-8, 25]],
    floss: [[18, 16], [8, 20], [10, 25], [-2, 26]],
    flex: [[22, -14], [-22, -14], [6, 26], [-6, 26]],
    zombie: [[24, 2], [22, 6], [8, 25], [-4, 26]],
    headbang: [[6, -26], [-10, 20], [6, 26], [-6, 26]],
    guitar: [[-2, 16], [-24, -4], [9, 25], [-9, 25]],
    think: [[-4, -14], [14, 12], [6, 26], [-6, 26]],
    robot: [[24, 0], [-10, 22], [6, 26], [-6, 26]],
    disco: [[16, -22], [-14, 14], [10, 25], [-4, 26]],
  };
  const p = poses[id.replace('emote-', '')] || poses.wave;
  return (
    <div className="fx-preview" style={{ display: 'grid', placeItems: 'center' }}>
      <svg width="120" height="130" viewBox="-60 -50 120 110" fill="none" stroke="var(--accent)" strokeWidth="5" strokeLinecap="round">
        <circle cx="0" cy="-32" r="10" />
        <path d="M0 -22 V14" />
        <path d={`M8 -14 l${p[0][0]} ${p[0][1]}`} />
        <path d={`M-8 -14 l${p[1][0]} ${p[1][1]}`} />
        <path d={`M3 14 l${p[2][0]} ${p[2][1]}`} />
        <path d={`M-3 14 l${p[3][0]} ${p[3][1]}`} />
      </svg>
    </div>
  );
}

const SLOT_LABEL: Record<string, string> = { particles: 'Particle auras', kill: 'Kill effects', cape: 'Capes', wings: 'Wings', emote: 'Emotes' };

export function Cosmetics() {
  const s = useStore();
  const airs = s.instances.filter((i) => i.type === 'air');
  const [instanceId, setInstanceId] = useState(s.selected?.type === 'air' ? s.selected.id : airs[0]?.id || '');
  const [catalog] = useData<any>(() => call('catalog:cosmetics'), []);
  const [state, reload] = useData<any>(() => (instanceId ? call('cosmetics:get', instanceId) : Promise.resolve(null)), [instanceId], ['cosmetics:changed']);
  const [slot, setSlot] = useState('particles');
  const [filter, setFilter] = useState<'all' | 'favorites' | 'equipped'>('all');

  if (!airs.length) {
    return (
      <div className="empty">
        <h2>Cosmetics need an Air Client installation</h2>
        <p style={{ margin: '8px 0 14px' }}>Cosmetics are rendered by the Air Client mod.</p>
        <button className="btn primary" onClick={() => s.go('installations', { create: true })}>
          <Icon name="plus" size={15} /> {s.t('New installation')}
        </button>
      </div>
    );
  }
  if (!catalog || !state) return <Spinner />;

  const save = async (next: any) => {
    if (await s.run(call('cosmetics:set', instanceId, next))) reload();
  };
  const equip = async (c: any) => {
    const on = state.equipped[c.slot] === c.id;
    await save({ ...state, equipped: { ...state.equipped, [c.slot]: on ? undefined : c.id } });
    if (on) return;
    const active = await call('profiles:active', instanceId);
    if (c.slot === 'particles') {
      // the aura is drawn by the Particle Cosmetics module
      await s.run(call('profiles:patchModule', instanceId, active, 'cosmetic-particles', { enabled: true }));
    } else if (c.slot === 'emote') {
      // emotes are played with the key of the Emotes module
      await s.run(call('profiles:patchModule', instanceId, active, 'emotes', { enabled: true }));
    } else if (c.applies) {
      await s.run(call('profiles:patchModule', instanceId, active, c.applies.module, { enabled: true, settings: c.applies.settings }));
    }
    s.toast(`${c.name} equipped`, 'ok');
  };
  const fav = (c: any) => save({ ...state, favorites: state.favorites.includes(c.id) ? state.favorites.filter((x: string) => x !== c.id) : [...state.favorites, c.id] });
  const list = catalog.cosmetics.filter((c: any) => c.slot === slot && (filter === 'all' || (filter === 'favorites' ? state.favorites.includes(c.id) : state.equipped[c.slot] === c.id)));

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t('Cosmetics')}</h1>
          <div className="sub">Free cosmetics can be equipped right away. Cosmetics you do not have access to are shown but cannot be activated.</div>
        </div>
        <select value={instanceId} onChange={(e) => setInstanceId(e.target.value)}>
          {airs.map((i) => (
            <option key={i.id} value={i.id}>
              {i.name} ({i.mc})
            </option>
          ))}
        </select>
      </div>
      <div className="row" style={{ justifyContent: 'space-between', marginBottom: 14 }}>
        <Tabs value={slot} onChange={setSlot} items={catalog.slots.map((x: string) => [x, SLOT_LABEL[x] || x])} />
        <Tabs value={filter} onChange={setFilter} items={[['all', 'All'], ['equipped', 'Equipped'], ['favorites', 'Favorites']]} />
      </div>
      {list.length === 0 && <div className="empty">Nothing here yet.</div>}
      <div className="grid g3">
        {list.map((c: any) => {
          const equipped = state.equipped[c.slot] === c.id;
          const mcVersion = airs.find((i) => i.id === instanceId)?.mc;
          const wrongVersion = c.versions && !c.versions.includes(mcVersion);
          const usable = c.availability === 'free' && !wrongVersion;
          const colors = { color1: c.preview.color1, color2: c.preview.color2, ...(state.colors[c.id] || {}) };
          const get = (id: string) => ({ shape: c.preview.style === 'hearts' ? 'heart' : c.slot === 'kill' ? c.applies?.settings.shape : 'circle', amount: c.slot === 'kill' ? 26 : 14, size: 1, speed: 1, duration: 1, glow: 0.8, opacity: 1, fade: true, rings: c.preview.style === 'nova' ? 3 : undefined, ...colors } as any)[id];
          const previewStyle = { orbit: 'spiral', rise: 'fountain', halo: 'shockwave', helix: 'spiral', hearts: 'fountain' }[c.preview.style as string] || c.preview.style;
          return (
            <div key={c.id} className="card col" style={{ borderColor: equipped ? 'rgba(101,207,255,.6)' : undefined, boxShadow: equipped ? 'var(--glow)' : undefined, opacity: usable ? 1 : 0.7 }}>
              {usable && c.slot === 'cape' ? (
                <CapePreview texture={c.texture} />
              ) : usable && c.slot === 'wings' ? (
                <WingsPreview texture={c.texture} />
              ) : usable && c.slot === 'emote' ? (
                <EmotePreview id={c.id} />
              ) : usable ? (
                <FxPreview get={get} style={previewStyle} gap={0} />
              ) : (
                <div className="fx-preview" style={{ display: 'grid', placeItems: 'center', color: 'var(--muted)' }}>
                  <div className="col" style={{ alignItems: 'center', gap: 6 }}>
                    <Icon name="sparkle" size={30} />
                    <span className="small">No preview available</span>
                  </div>
                </div>
              )}
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <b>{c.name}</b>
                <div className="row" style={{ gap: 6 }}>
                  <span className={`tag ${usable ? 'ok' : ''}`}>{usable ? 'Free' : wrongVersion ? c.versions.join(', ') : 'Unavailable'}</span>
                  <button className="btn ghost icon" style={{ padding: 2, color: state.favorites.includes(c.id) ? 'var(--warn)' : undefined }} aria-label="Favorite" onClick={() => fav(c)}>
                    <Icon name="star" size={15} fill={state.favorites.includes(c.id)} />
                  </button>
                </div>
              </div>
              <div className="small muted" style={{ minHeight: 34 }}>
                {c.description}
              </div>
              {usable && c.slot === 'particles' && (
                <div className="col" style={{ gap: 6 }}>
                  {(['color1', 'color2'] as const).map((k) => (
                    <div key={k} className="row" style={{ justifyContent: 'space-between' }}>
                      <span className="small muted">{k === 'color1' ? 'Primary' : 'Secondary'}</span>
                      <ColorInput value={colors[k]} onChange={(v) => save({ ...state, colors: { ...state.colors, [c.id]: { ...colors, [k]: v } } })} />
                    </div>
                  ))}
                </div>
              )}
              <button className={`btn ${equipped ? '' : 'primary'}`} disabled={!usable} onClick={() => equip(c)}>
                {wrongVersion ? `Minecraft ${c.versions.join(', ')} only for now` : !usable ? 'Not available in this build' : equipped ? 'Unequip' : 'Equip'}
              </button>
            </div>
          );
        })}
      </div>
    </>
  );
}
