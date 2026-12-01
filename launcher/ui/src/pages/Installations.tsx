import React, { useEffect, useMemo, useState } from 'react';
import { Instance, TYPE_LABEL, ago, call, fmtBytes, fmtDuration, useData, useStore } from '../api';
import { Confirm, Field, Icon, Modal, Toggle } from '../components/ui';
import { PlayButton } from './Home';

const TYPES: Array<[Instance['type'], string]> = [
  ['air', 'Air Client mod, modules, HUD and PvP visuals'],
  ['vanilla', 'Official Minecraft, no modifications'],
  ['fabric', 'Fabric loader for Fabric mods'],
  ['forge', 'Forge loader for Forge mods'],
  ['neoforge', 'NeoForge loader'],
  ['quilt', 'Quilt loader (also runs Fabric mods)'],
];

function Editor({ existing, onClose }: { existing?: Instance; onClose: () => void }) {
  const s = useStore();
  const [type, setType] = useState<Instance['type']>(existing?.type || 'air');
  const [mc, setMc] = useState(existing?.mc || '');
  const [name, setName] = useState(existing?.name || '');
  const [loaderVersion, setLoaderVersion] = useState(existing?.loaderVersion || '');
  const [ram, setRam] = useState(existing?.ramMb || s.settings.performance.defaultRamMb);
  const [java, setJava] = useState(existing?.java || '');
  const [jvmArgs, setJvmArgs] = useState(existing?.jvmArgs || '');
  const [gameDir, setGameDir] = useState(existing?.gameDir || '');
  const [width, setWidth] = useState(existing?.width || 0);
  const [height, setHeight] = useState(existing?.height || 0);
  const [snapshots, setSnapshots] = useState(false);
  const [busy, setBusy] = useState(false);

  const [all] = useData<any[]>(() => call('versions:minecraft'), []);
  const [supported, , supLoading, supErr] = useData<string[] | null>(() => call('versions:supported', type), [type]);
  const [javas] = useData<any[]>(() => call('java:detect'), []);
  const [loaderList] = useData<string[]>(() => (mc && type !== 'vanilla' ? call('versions:loader', type, mc).catch(() => []) : Promise.resolve([])), [type, mc]);

  const versions = useMemo(() => {
    if (!all) return [];
    const ok = supported ? new Set(supported) : null;
    return all.filter((v) => (ok ? ok.has(v.id) : true) && (type === 'air' || snapshots || v.type === 'release' || v.id === mc));
  }, [all, supported, snapshots, type, mc]);

  // keep the selected version valid for the chosen type
  useEffect(() => {
    if (!versions.length) return;
    if (!versions.some((v) => v.id === mc)) setMc(versions[0].id);
  }, [versions, mc]);

  const maxRam = Math.max(2048, Math.floor(s.info.totalRamMb / 512) * 512);
  const save = async () => {
    setBusy(true);
    const payload = { name: name.trim() || `${TYPE_LABEL[type]} ${mc}`, type, mc, loaderVersion: loaderVersion || null, java, ramMb: ram, jvmArgs, gameDir, width, height };
    const res = existing ? await s.run(call('instances:update', existing.id, payload), 'Installation saved') : await s.run(call('instances:create', payload), 'Installation created');
    setBusy(false);
    if (res) {
      if (!existing) await call('instances:select', res.id);
      onClose();
    }
  };

  return (
    <Modal
      wide
      title={existing ? `Edit ${existing.name}` : s.t('New installation')}
      onClose={onClose}
      footer={
        <>
          <button className="btn" onClick={onClose}>
            {s.t('Cancel')}
          </button>
          <button className="btn primary" disabled={busy || !mc} onClick={save}>
            {existing ? s.t('Save') : s.t('Create')}
          </button>
        </>
      }
    >
      <div className="type-pick">
        {TYPES.map(([id, desc]) => (
          <button key={id} className={type === id ? 'active' : ''} onClick={() => setType(id)}>
            <div style={{ fontWeight: 650 }}>{TYPE_LABEL[id]}</div>
            <div className="small muted">{desc}</div>
          </button>
        ))}
      </div>
      {type === 'air' && (
        <div className="notice info">
          <Icon name="sparkle" />
          <div>
            The Air Client modification supports Minecraft {s.info.airVersions.join(', ')} only. For any other version create a Vanilla, Fabric, Forge, NeoForge or Quilt
            installation.
          </div>
        </div>
      )}
      {supErr && <div className="notice error">Could not load the versions this loader supports: {supErr}</div>}
      <div className="grid g2">
        <Field label="Name">
          <input value={name} placeholder={`${TYPE_LABEL[type]} ${mc}`} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Field label="Minecraft version">
          <select value={mc} onChange={(e) => setMc(e.target.value)} disabled={supLoading}>
            {versions.map((v) => (
              <option key={v.id} value={v.id}>
                {v.id}
                {v.type !== 'release' ? ` (${v.type})` : ''}
              </option>
            ))}
          </select>
        </Field>
        {type !== 'vanilla' && (
          <Field label={`${type === 'air' ? 'Fabric' : TYPE_LABEL[type]} loader version`}>
            <select value={loaderVersion} onChange={(e) => setLoaderVersion(e.target.value)}>
              <option value="">Recommended</option>
              {(loaderList || []).slice(0, 60).map((v) => (
                <option key={v} value={v}>
                  {v}
                </option>
              ))}
            </select>
          </Field>
        )}
        {type !== 'air' && (
          <div className="row" style={{ alignSelf: 'end', height: 36 }}>
            <Toggle on={snapshots} onChange={setSnapshots} />
            <span>Show snapshots and old versions</span>
          </div>
        )}
      </div>
      <Field label={`Memory: ${(ram / 1024).toFixed(1)} GB of ${(s.info.totalRamMb / 1024).toFixed(0)} GB`}>
        <input type="range" min={1024} max={maxRam} step={512} value={ram} onChange={(e) => setRam(Number(e.target.value))} />
      </Field>
      <div className="grid g2">
        <Field label="Java" hint="Automatic installs the runtime Mojang ships for this version.">
          <div className="row">
            <select className="grow" value={java} onChange={(e) => setJava(e.target.value)}>
              <option value="">Automatic</option>
              {java && !(javas || []).some((j) => j.path === java) && <option value={java}>{java}</option>}
              {(javas || []).map((j) => (
                <option key={j.path} value={j.path}>
                  Java {j.major} ({j.version}) - {j.source}
                </option>
              ))}
            </select>
            <button className="btn" onClick={async () => setJava((await call('dialog:pickJava')) || java)}>
              Browse
            </button>
          </div>
        </Field>
        <Field label="Game directory" hint="Empty keeps everything inside this installation's own folder.">
          <div className="row">
            <input className="grow" value={gameDir} placeholder="Own directory (recommended)" onChange={(e) => setGameDir(e.target.value)} />
            <button className="btn" onClick={async () => setGameDir((await call('dialog:pickFolder', 'Game directory')) || gameDir)}>
              Browse
            </button>
          </div>
        </Field>
        <Field label="JVM arguments">
          <input value={jvmArgs} placeholder="-XX:+UseG1GC" onChange={(e) => setJvmArgs(e.target.value)} />
        </Field>
        <Field label="Window size (0 = default)">
          <div className="row">
            <input type="number" min={0} value={width} style={{ width: 100 }} onChange={(e) => setWidth(Number(e.target.value))} />
            <span className="muted">×</span>
            <input type="number" min={0} value={height} style={{ width: 100 }} onChange={(e) => setHeight(Number(e.target.value))} />
          </div>
        </Field>
      </div>
    </Modal>
  );
}

function InfoModal({ inst, onClose }: { inst: Instance; onClose: () => void }) {
  const [info] = useData<any>(() => call('instances:info', inst.id), [inst.id]);
  const rows: Array<[string, React.ReactNode]> = info
    ? [
        ['Type', TYPE_LABEL[inst.type]],
        ['Minecraft', inst.mc],
        ['Loader version', inst.loaderVersion || (inst.type === 'vanilla' ? '-' : 'Recommended')],
        ['Directory', <span className="selectable">{info.directory}</span>],
        ['Size on disk', fmtBytes(info.sizeBytes)],
        ['Mods', `${info.mods} enabled, ${info.disabledMods} disabled`],
        ['Resource packs', info.resourcePacks],
        ['Shader packs', info.shaderPacks],
        ['Worlds', info.worlds],
        ['Memory', `${inst.ramMb} MB`],
        ['Java', inst.java || 'Automatic'],
        ['Created', new Date(inst.created).toLocaleString()],
        ['Last played', ago(inst.lastPlayed)],
        ['Playtime', fmtDuration(inst.playtimeSec)],
      ]
    : [];
  return (
    <Modal title={inst.name} onClose={onClose}>
      {rows.map(([k, v]) => (
        <div key={k} className="row" style={{ justifyContent: 'space-between', gap: 20 }}>
          <span className="muted">{k}</span>
          <span style={{ textAlign: 'right', overflowWrap: 'anywhere' }}>{v}</span>
        </div>
      ))}
    </Modal>
  );
}

export function Installations() {
  const s = useStore();
  const [editor, setEditor] = useState<{ existing?: Instance } | null>(s.pageArg?.create ? {} : null);
  const [info, setInfo] = useState<Instance | null>(null);
  const [del, setDel] = useState<Instance | null>(null);
  const [exp, setExp] = useState<Instance | null>(null);
  const [saves, setSaves] = useState(true);
  const [rename, setRename] = useState<Instance | null>(null);
  const [newName, setNewName] = useState('');

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t('Installations')}</h1>
          <div className="sub">Every installation has its own mods, settings, resource packs and worlds.</div>
        </div>
        <div className="row">
          <button className="btn" onClick={async () => (await s.run(call('instances:import'))) && s.toast('Installation imported', 'ok')}>
            <Icon name="download" size={15} /> {s.t('Import')}
          </button>
          <button className="btn primary" onClick={() => setEditor({})}>
            <Icon name="plus" size={15} /> {s.t('New installation')}
          </button>
        </div>
      </div>
      {s.instances.length === 0 && <div className="empty">No installations yet. Create your first one to start playing.</div>}
      <div className="col">
        {s.instances.map((i) => {
          const sel = s.selected?.id === i.id;
          const st = s.launch[i.id];
          return (
            <div key={i.id} className="card" style={sel ? { borderColor: 'rgba(101,207,255,.55)', boxShadow: 'var(--glow)' } : undefined}>
              <div className="row">
                <div className="icon-box">
                  <Icon name={i.type === 'air' ? 'sparkle' : 'box'} size={20} />
                </div>
                <div className="grow" style={{ cursor: 'pointer' }} onClick={() => call('instances:select', i.id)}>
                  <div className="row" style={{ gap: 8 }}>
                    <span className="ellipsis" style={{ fontWeight: 650, fontSize: 15 }}>
                      {i.name}
                    </span>
                    {sel && <span className="tag accent">Selected</span>}
                    {st?.state === 'running' && <span className="tag ok">Running</span>}
                    {i.modpack && <span className="tag">{i.modpack.name}</span>}
                  </div>
                  <div className="small muted">
                    {TYPE_LABEL[i.type]} · Minecraft {i.mc} · {(i.ramMb / 1024).toFixed(1)} GB · played {ago(i.lastPlayed)}
                    {st?.state === 'preparing' ? ` · ${st.status}` : ''}
                  </div>
                </div>
                <PlayButton id={i.id} big={false} />
              </div>
              <div className="row wrap" style={{ marginTop: 12, gap: 6 }}>
                <button className="btn sm" onClick={() => setEditor({ existing: i })}>
                  <Icon name="edit" size={13} /> Edit
                </button>
                <button
                  className="btn sm"
                  onClick={() => {
                    setRename(i);
                    setNewName(i.name);
                  }}
                >
                  {s.t('Rename')}
                </button>
                <button className="btn sm" onClick={() => s.run(call('instances:duplicate', i.id), 'Installation duplicated')}>
                  <Icon name="copy" size={13} /> {s.t('Duplicate')}
                </button>
                <button className="btn sm" onClick={() => setExp(i)}>
                  {s.t('Export')}
                </button>
                <button className="btn sm" onClick={() => call('shell:openInstance', i.id)}>
                  <Icon name="folder" size={13} /> {s.t('Open folder')}
                </button>
                <button className="btn sm" disabled={!!st && st.state !== 'idle'} onClick={() => s.run(call('instances:repair', i.id), 'Repair complete: all files verified')}>
                  <Icon name="wrench" size={13} /> {s.t('Repair')}
                </button>
                <button className="btn sm" onClick={() => setInfo(i)}>
                  Info
                </button>
                <button className="btn sm danger" disabled={st?.state === 'running'} onClick={() => setDel(i)}>
                  <Icon name="trash" size={13} /> {s.t('Delete')}
                </button>
              </div>
            </div>
          );
        })}
      </div>
      {editor && <Editor existing={editor.existing} onClose={() => setEditor(null)} />}
      {info && <InfoModal inst={info} onClose={() => setInfo(null)} />}
      {del && (
        <Confirm
          title="Delete installation"
          danger
          action={s.t('Delete')}
          text={
            <>
              Delete <b>{del.name}</b> with all of its worlds, mods and settings? This cannot be undone.
            </>
          }
          onConfirm={() => s.run(call('instances:delete', del.id), 'Installation deleted')}
          onClose={() => setDel(null)}
        />
      )}
      {exp && (
        <Modal
          title={`Export ${exp.name}`}
          onClose={() => setExp(null)}
          footer={
            <button
              className="btn primary"
              onClick={async () => {
                const file = await s.run(call('instances:export', exp.id, saves));
                if (typeof file === 'string') s.toast(`Exported to ${file}`, 'ok');
                setExp(null);
              }}
            >
              {s.t('Export')}
            </button>
          }
        >
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <span>Include worlds (saves)</span>
            <Toggle on={saves} onChange={setSaves} />
          </div>
          <div className="small muted">Creates a single .airinstance file you can import on another computer.</div>
        </Modal>
      )}
      {rename && (
        <Modal
          title="Rename installation"
          onClose={() => setRename(null)}
          footer={
            <button
              className="btn primary"
              disabled={!newName.trim()}
              onClick={async () => {
                await s.run(call('instances:update', rename.id, { name: newName }));
                setRename(null);
              }}
            >
              {s.t('Save')}
            </button>
          }
        >
          <input autoFocus value={newName} onChange={(e) => setNewName(e.target.value)} />
        </Modal>
      )}
    </>
  );
}
