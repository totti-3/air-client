import React, { useEffect, useRef } from 'react';
import { TYPE_LABEL, call, fmtBytes, useData, useStore } from '../api';
import { Icon } from '../components/ui';
import { PlayButton } from './Home';

export function Play() {
  const s = useStore();
  const inst = s.selected;
  const [info] = useData(() => (inst ? call('instances:info', inst.id) : Promise.resolve(null)), [inst?.id, inst?.lastPlayed], ['content:changed']);
  const lines = [...(s.logs._ || []), ...((inst && s.logs[inst.id]) || [])];
  const logRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = logRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [lines.length]);

  if (!inst) {
    return (
      <div className="empty">
        <p>No installation selected.</p>
        <button className="btn primary" style={{ marginTop: 12 }} onClick={() => s.go('installations', { create: true })}>
          <Icon name="plus" size={15} /> {s.t('New installation')}
        </button>
      </div>
    );
  }
  const st = s.launch[inst.id];
  const airMissing = inst.type === 'air' && !s.info.airBundled[inst.mc];
  const jobs = s.jobs.filter((j) => j.state === 'running' || j.state === 'queued');
  const total = jobs.reduce((a, j) => a + j.totalBytes, 0);
  const done = jobs.reduce((a, j) => a + j.doneBytes, 0);

  return (
    <div className="col" style={{ gap: 16, height: '100%' }}>
      <div className="page-head" style={{ marginBottom: 0 }}>
        <div>
          <h1>{inst.name}</h1>
          <div className="sub">
            {TYPE_LABEL[inst.type]} · Minecraft {inst.mc} · {(inst.ramMb / 1024).toFixed(1)} GB RAM
            {inst.loaderVersion ? ` · loader ${inst.loaderVersion}` : ''}
          </div>
        </div>
        <div className="row">
          <select value={inst.id} onChange={(e) => call('instances:select', e.target.value)}>
            {s.instances.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name}
              </option>
            ))}
          </select>
          <button className="btn" onClick={() => call('shell:openInstance', inst.id)}>
            <Icon name="folder" size={15} /> {s.t('Open folder')}
          </button>
        </div>
      </div>

      {!s.activeAccount && (
        <div className="notice">
          <Icon name="warn" />
          <div className="grow">You are not signed in. A Microsoft account that owns Minecraft: Java Edition is required to play.</div>
          <button className="btn sm" onClick={() => s.go('accounts')}>
            {s.t('Accounts')}
          </button>
        </div>
      )}
      {airMissing && (
        <div className="notice error">
          <Icon name="warn" />
          <div>This launcher build does not contain the Air Client mod for Minecraft {inst.mc}, so this installation cannot be started.</div>
        </div>
      )}

      <div className="card row" style={{ gap: 22, padding: 20 }}>
        <PlayButton />
        <div className="grow col" style={{ gap: 7 }}>
          <div style={{ fontWeight: 600 }}>{st?.state === 'running' ? 'Minecraft is running' : st?.status || 'Ready to launch'}</div>
          {st?.state === 'preparing' && jobs.length > 0 && (
            <>
              <div className="bar">
                <div style={{ width: `${total ? (done / total) * 100 : 0}%` }} />
              </div>
              <div className="small muted">
                {fmtBytes(done)} / {fmtBytes(total)} · {fmtBytes(jobs.reduce((a, j) => a + j.speed, 0))}/s
              </div>
            </>
          )}
        </div>
        {info && (
          <div className="row" style={{ gap: 20 }}>
            <div className="stat">
              <b>{info.mods}</b>
              <span>Mods</span>
            </div>
            <div className="stat">
              <b>{info.resourcePacks}</b>
              <span>Packs</span>
            </div>
            <div className="stat">
              <b>{info.worlds}</b>
              <span>Worlds</span>
            </div>
            <div className="stat">
              <b>{fmtBytes(info.sizeBytes)}</b>
              <span>Size</span>
            </div>
          </div>
        )}
      </div>

      <div className="row" style={{ justifyContent: 'space-between' }}>
        <h2>Game log</h2>
        <div className="row">
          <button className="btn sm" onClick={() => call('logs:latest', inst.id).then((t: string) => call('clipboard:write', t || lines.join('\n')).then(() => s.toast('Log copied', 'ok')))}>
            <Icon name="copy" size={13} /> Copy
          </button>
          <button className="btn sm" onClick={() => call('shell:openLogs', inst.id)}>
            <Icon name="folder" size={13} /> Logs folder
          </button>
        </div>
      </div>
      <div className="log grow" ref={logRef} style={{ minHeight: 220 }}>
        {lines.length === 0 && <span className="muted">Output appears here once the game starts.</span>}
        {lines.map((l, i) => (
          <div key={i} className={/ERROR|Exception|FATAL/.test(l) ? 'err' : /WARN/.test(l) ? 'warnl' : /^\[air\]|\[installer\]|AirClient/.test(l) ? 'air' : ''}>
            {l}
          </div>
        ))}
      </div>
    </div>
  );
}
