import React, { useEffect, useState } from 'react';
import { TYPE_LABEL, call, fmtBytes, useData, useStore } from '../api';
import { Confirm, Icon, Spinner, Toggle } from '../components/ui';

type Kind = 'mod' | 'resourcepack' | 'shader' | 'datapack';
const META: Record<Kind, { title: string; sub: string; icon: string; empty: string }> = {
  mod: { title: 'Mods', sub: 'Installed mods', icon: 'puzzle', empty: 'No mods installed.' },
  resourcepack: { title: 'Resource Packs', sub: 'Installed resource packs', icon: 'image', empty: 'No resource packs installed.' },
  shader: { title: 'Shaders', sub: 'Installed shader packs', icon: 'sun', empty: 'No shader packs installed.' },
  datapack: { title: 'Datapacks', sub: 'Datapacks of a world', icon: 'data', empty: 'No datapacks in this world.' },
};

export function Content({ kind }: { kind: Kind }) {
  const s = useStore();
  const inst = s.selected;
  const meta = META[kind];
  const [world, setWorld] = useState('');
  const [worlds] = useData<string[]>(() => (inst && kind === 'datapack' ? call('instances:worlds', inst.id) : Promise.resolve([])), [inst?.id, kind]);
  useEffect(() => {
    if (kind === 'datapack' && worlds && !worlds.includes(world)) setWorld(worlds[0] || '');
  }, [worlds, kind, world]);
  const w = kind === 'datapack' ? world : undefined;
  const ready = !!inst && (kind !== 'datapack' || !!world);
  const [items, reload, loading] = useData<any[]>(() => (ready ? call('content:list', inst!.id, kind, w) : Promise.resolve([])), [inst?.id, kind, w, ready], ['content:changed']);
  const [shader] = useData<any>(() => (inst && kind === 'shader' ? call('content:shaderSupport', inst.id) : Promise.resolve(null)), [inst?.id, kind], ['content:changed']);
  const [updates, setUpdates] = useState<any[] | null>(null);
  const [checking, setChecking] = useState(false);
  const [del, setDel] = useState<any>(null);
  useEffect(() => setUpdates(null), [inst?.id, kind, w]);

  if (!inst) return <div className="empty">Create and select an installation first.</div>;
  const check = async () => {
    setChecking(true);
    const u = await s.run(call('content:checkUpdates', inst.id, kind, w));
    setChecking(false);
    if (Array.isArray(u)) {
      setUpdates(u);
      s.toast(u.length ? `${u.length} update${u.length > 1 ? 's' : ''} available` : 'Everything is up to date', 'ok');
      reload();
    }
  };
  const update = async (u: any) => {
    if (await s.run(call('content:update', inst.id, kind, u, w), `${u.title} updated to ${u.latest}`)) setUpdates((list) => (list || []).filter((x) => x.file !== u.file));
  };
  const issues = (items || []).flatMap((i) => i.issues.map((x: string) => `${i.name}: ${x}`));

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t(meta.title)}</h1>
          <div className="sub">
            {meta.sub} in <b>{inst.name}</b> ({TYPE_LABEL[inst.type]} {inst.mc})
          </div>
        </div>
        <div className="row wrap">
          {kind === 'datapack' && (
            <select value={world} onChange={(e) => setWorld(e.target.value)}>
              {(worlds || []).length === 0 && <option value="">No worlds</option>}
              {(worlds || []).map((x) => (
                <option key={x}>{x}</option>
              ))}
            </select>
          )}
          <select value={inst.id} onChange={(e) => call('instances:select', e.target.value)}>
            {s.instances.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name}
              </option>
            ))}
          </select>
          <button className="btn" disabled={checking || !ready} onClick={check}>
            {checking ? <div className="spin" /> : <Icon name="refresh" size={15} />} {s.t('Check for updates')}
          </button>
          {kind === 'mod' && (
            <button className="btn" onClick={async () => {
              const f = await s.run(call('content:backupConfigs', inst.id));
              if (typeof f === 'string') s.toast(`Config backup saved: ${f}`, 'ok');
            }}>
              Backup configs
            </button>
          )}
          <button className="btn" disabled={!ready} onClick={async () => call('shell:openPath', await call('content:folder', inst.id, kind, w))}>
            <Icon name="folder" size={15} /> {s.t('Open folder')}
          </button>
          <button className="btn primary" onClick={() => s.go('modrinth', { type: kind })}>
            <Icon name="plus" size={15} /> Browse Modrinth
          </button>
        </div>
      </div>

      {kind === 'mod' && inst.type === 'vanilla' && <div className="notice" style={{ marginBottom: 12 }}>This is a Vanilla installation - it does not load mods. Use a Fabric, Forge, NeoForge, Quilt or Air Client installation.</div>}
      {kind === 'shader' && shader && !shader.loader && (
        <div className="notice" style={{ marginBottom: 12 }}>
          <Icon name="warn" />
          <div className="grow">No shader loader found in this installation. Shader packs need Iris (Fabric/Quilt/NeoForge) to work.</div>
          {inst.type !== 'vanilla' && (
            <button className="btn sm" onClick={() => s.go('modrinth', { project: 'iris' })}>
              Get Iris
            </button>
          )}
        </div>
      )}
      {kind === 'datapack' && (worlds || []).length === 0 && <div className="notice" style={{ marginBottom: 12 }}>This installation has no worlds yet. Datapacks are installed per world.</div>}
      {issues.length > 0 && (
        <div className="notice error" style={{ marginBottom: 12 }}>
          <Icon name="warn" />
          <div>
            <b>{issues.length} problem{issues.length > 1 ? 's' : ''} detected</b>
            {issues.slice(0, 6).map((x, i) => (
              <div key={i} className="small">
                {x}
              </div>
            ))}
          </div>
        </div>
      )}
      {(updates || []).length > 0 && (
        <div className="card col" style={{ marginBottom: 12 }}>
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <h3>Updates available</h3>
            <button className="btn sm primary" onClick={async () => { for (const u of updates!) await update(u); }}>
              Update all
            </button>
          </div>
          {updates!.map((u) => (
            <div key={u.file} className="row">
              <span className="grow">
                {u.title} <span className="muted small">{u.current} → {u.latest}</span>
              </span>
              <button className="btn sm" onClick={() => update(u)}>
                {s.t('Update')}
              </button>
            </div>
          ))}
        </div>
      )}

      {loading && !items && <Spinner />}
      {items && items.length === 0 && ready && <div className="empty">{meta.empty} Find some in the Modrinth Hub.</div>}
      <div className="col">
        {(items || []).map((it) => (
          <div key={it.file} className="card row" style={{ opacity: it.enabled ? 1 : 0.6, padding: 12 }}>
            <div className="icon-box">{it.icon ? <img src={it.icon} alt="" className={kind === 'mod' ? '' : 'pixel'} /> : <Icon name={meta.icon} />}</div>
            <div className="grow">
              <div className="row" style={{ gap: 8 }}>
                <b className="ellipsis">{it.name}</b>
                {it.version && <span className="tag">{it.version}</span>}
                {it.active && <span className="tag ok">Active</span>}
                {it.loaders.map((l: string) => (
                  <span key={l} className="tag accent">
                    {l}
                  </span>
                ))}
                {it.issues.length > 0 && <span className="tag danger">{it.issues.length} issue{it.issues.length > 1 ? 's' : ''}</span>}
              </div>
              <div className="small muted ellipsis">{it.description || it.file}</div>
              {it.issues.map((x: string, i: number) => (
                <div key={i} className="small" style={{ color: 'var(--danger)' }}>
                  {x}
                </div>
              ))}
            </div>
            <span className="small muted">{it.sizeBytes ? fmtBytes(it.sizeBytes) : 'folder'}</span>
            {kind === 'resourcepack' && it.enabled && (
              <button className="btn sm" onClick={() => s.run(call('content:setPackActive', inst.id, it.file, !it.active))}>
                {it.active ? 'Deactivate' : 'Activate'}
              </button>
            )}
            {kind === 'shader' && it.enabled && (
              <button className="btn sm" onClick={() => s.run(call('content:setShaderActive', inst.id, it.active ? null : it.file))}>
                {it.active ? 'Deactivate' : 'Activate'}
              </button>
            )}
            <Toggle on={it.enabled} onChange={(v) => s.run(call('content:setEnabled', inst.id, kind, it.file, v, w))} />
            <button className="btn ghost icon danger" aria-label="Remove" onClick={() => setDel(it)}>
              <Icon name="trash" size={15} />
            </button>
          </div>
        ))}
      </div>
      {del && <Confirm title={`${s.t('Remove')} ${del.name}`} danger action={s.t('Remove')} text={<>Delete <b>{del.file}</b> from this installation?</>} onConfirm={() => s.run(call('content:remove', inst.id, kind, del.file, w), 'Removed')} onClose={() => setDel(null)} />}
    </>
  );
}
