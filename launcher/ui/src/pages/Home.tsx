import React from 'react';
import { TYPE_LABEL, ago, call, fmtDuration, fmtNum, useData, useStore } from '../api';
import { Icon, Logo } from '../components/ui';
import { SkinHead } from '../App';
import { HeroScene } from '../components/HeroScene';

export function PlayButton({ id, big = true }: { id?: string; big?: boolean }) {
  const s = useStore();
  const target = id || s.selected?.id;
  const st = target ? s.launch[target]?.state || 'idle' : 'idle';
  const label = st === 'running' ? s.t('STOP') : st === 'preparing' ? s.t('STARTING…') : s.t('PLAY');
  if (!big) {
    return (
      <button className={`btn ${st === 'running' ? 'danger' : 'primary'}`} disabled={st === 'preparing' || !target} onClick={() => s.play(target)}>
        <Icon name={st === 'running' ? 'stop' : 'play'} size={14} fill /> {label}
      </button>
    );
  }
  return (
    <button className={`play-btn ${st === 'running' ? 'running' : ''}`} disabled={st === 'preparing' || !target} onClick={() => s.play(target)}>
      <Icon name={st === 'running' ? 'stop' : 'play'} size={20} fill />
      {label}
    </button>
  );
}

export function ProjectCard({ hit, onClick }: { hit: any; onClick: () => void }) {
  return (
    <div className="card hover row" style={{ alignItems: 'flex-start', padding: 13 }} onClick={onClick}>
      <div className="icon-box">{hit.icon_url ? <img src={hit.icon_url} alt="" /> : <Icon name="puzzle" />}</div>
      <div className="grow">
        <div className="ellipsis" style={{ fontWeight: 650 }}>
          {hit.title}
        </div>
        <div className="small muted clamp2">{hit.description}</div>
        <div className="row small muted" style={{ marginTop: 5, gap: 12 }}>
          <span className="row" style={{ gap: 4 }}>
            <Icon name="download" size={12} /> {fmtNum(hit.downloads)}
          </span>
          <span className="ellipsis">by {hit.author}</span>
        </div>
      </div>
    </div>
  );
}

export function Home() {
  const s = useStore();
  const inst = s.selected;
  const acc = s.activeAccount;
  const [news] = useData(() => call('app:news'), []);
  const version = inst?.mc;
  const [featured, , , featErr] = useData(() => call('modrinth:search', { type: 'mod', index: 'relevance', limit: 6, gameVersion: version }), [version]);
  const [trending] = useData(() => call('modrinth:search', { type: 'mod', index: 'follows', limit: 6, gameVersion: version }), [version]);
  const recent = s.settings.recentInstances.map((id: string) => s.instances.find((i) => i.id === id)).filter(Boolean).slice(0, 4);
  const status = inst ? s.launch[inst.id]?.status : '';

  return (
    <div className="col" style={{ gap: 18 }}>
      <div className="hero hero-v2">
        <HeroScene accent={s.settings.appearance.accent} accent2={s.settings.appearance.accent2} animate={s.settings.appearance.animations && s.settings.appearance.backgroundEffects} />
        <div className="hero-shade" />
        <div className="hero-top">
          <div className="row" style={{ gap: 16 }}>
            <Logo size={62} />
            <div>
              <h1 className="hero-title">
                AIR <span className="grad-text">CLIENT</span>
              </h1>
              <div className="hero-slogan">PLAY FREELY.</div>
            </div>
          </div>
          <div className="hero-user">
            <SkinHead account={acc} size={38} />
            <div>
              <div style={{ fontWeight: 650 }}>{acc ? `${s.t('Welcome back')}, ${acc.name}` : s.t('Welcome')}</div>
              {acc ? (
                <div className="small muted">Microsoft · Java Edition</div>
              ) : (
                <a className="small" onClick={() => s.go('accounts')}>
                  Sign in with Microsoft to play
                </a>
              )}
            </div>
          </div>
        </div>
        <div className="hero-bottom">
          {inst ? (
            <>
              <div className="hero-launch">
                <PlayButton />
                <button className="inst-chip" onClick={() => s.go('installations')} title={s.t('Change')}>
                  <Icon name={inst.type === 'air' ? 'sparkle' : 'box'} size={16} />
                  <div className="col" style={{ gap: 0, alignItems: 'flex-start' }}>
                    <b className="ellipsis" style={{ maxWidth: 190 }}>{inst.name}</b>
                    <span className="small muted">
                      {TYPE_LABEL[inst.type]} {inst.mc} · {ago(inst.lastPlayed)}
                    </span>
                  </div>
                  <Icon name="chevron" size={14} />
                </button>
                {status && <div className="small muted hero-status">{status}</div>}
              </div>
              <div className="hero-stats">
                <div className="stat">
                  <b>{inst.mc}</b>
                  <span>{s.t('Version')}</span>
                </div>
                <div className="stat">
                  <b>{TYPE_LABEL[inst.type]}</b>
                  <span>{s.t('Loader')}</span>
                </div>
                <div className="stat">
                  <b>{(inst.ramMb / 1024).toFixed(1)} GB</b>
                  <span>{s.t('Memory')}</span>
                </div>
                <div className="stat">
                  <b>{fmtDuration(inst.playtimeSec)}</b>
                  <span>Playtime</span>
                </div>
              </div>
            </>
          ) : (
            <div className="hero-launch">
              <button className="play-btn" onClick={() => s.go('installations', { create: true })}>
                <Icon name="plus" size={18} /> {s.t('New installation')}
              </button>
              <div className="muted">No installation yet. Create one to start playing.</div>
            </div>
          )}
        </div>
      </div>

      {recent.length > 0 && (
        <section className="col">
          <h2>{s.t('Recently played')}</h2>
          <div className="grid auto">
            {recent.map((i: any) => (
              <div key={i.id} className="card hover row" onClick={() => call('instances:select', i.id)}>
                <div className="icon-box">
                  <Icon name={i.type === 'air' ? 'sparkle' : 'box'} />
                </div>
                <div className="grow">
                  <div className="ellipsis" style={{ fontWeight: 600 }}>
                    {i.name}
                  </div>
                  <div className="small muted">
                    {TYPE_LABEL[i.type]} {i.mc} · {ago(i.lastPlayed)}
                  </div>
                </div>
                <PlayButton id={i.id} big={false} />
              </div>
            ))}
          </div>
        </section>
      )}

      <div className="grid g2" style={{ alignItems: 'start' }}>
        <section className="col">
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <h2>{s.t('Featured projects')}</h2>
            <a className="small" onClick={() => s.go('modrinth')}>
              Open Modrinth Hub
            </a>
          </div>
          {featErr && <div className="notice">Modrinth is not reachable right now: {featErr}</div>}
          <div className="col">{featured?.hits.map((h: any) => <ProjectCard key={h.project_id} hit={h} onClick={() => s.go('modrinth', { project: h.project_id })} />)}</div>
        </section>
        <section className="col">
          <h2>{s.t('Trending on Modrinth')}</h2>
          <div className="col">{trending?.hits.map((h: any) => <ProjectCard key={h.project_id} hit={h} onClick={() => s.go('modrinth', { project: h.project_id })} />)}</div>
        </section>
      </div>

      <div className="grid g2" style={{ alignItems: 'start' }}>
        <section className="col">
          <h2>{s.t('Announcements')}</h2>
          {news?.announcements.map((a: any, i: number) => (
            <div key={i} className="card">
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <h3>{a.title}</h3>
                <span className="small muted">{a.date}</span>
              </div>
              <p className="muted" style={{ marginTop: 6 }}>
                {a.body}
              </p>
            </div>
          ))}
        </section>
        <section className="col">
          <h2>{s.t('Changelog')}</h2>
          {news?.changelog.map((c: any) => (
            <div key={c.version} className="card">
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <h3>
                  <span className="tag accent">v{c.version}</span>
                </h3>
                <span className="small muted">{c.date}</span>
              </div>
              <ul className="muted" style={{ margin: '8px 0 0', paddingLeft: 18 }}>
                {c.changes.map((x: string, i: number) => (
                  <li key={i}>{x}</li>
                ))}
              </ul>
            </div>
          ))}
        </section>
      </div>
    </div>
  );
}
