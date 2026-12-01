import React, { useEffect, useMemo, useState } from 'react';
import { TYPE_LABEL, call, fmtBytes, fmtNum, useData, useStore } from '../api';
import { Field, Icon, Modal, Spinner, Tabs, Toggle } from '../components/ui';
import { ProjectCard } from './Home';

type PType = 'mod' | 'resourcepack' | 'shader' | 'datapack' | 'modpack' | 'plugin';
const TYPES: Array<[PType, string]> = [
  ['mod', 'Mods'],
  ['resourcepack', 'Resource Packs'],
  ['shader', 'Shaders'],
  ['datapack', 'Datapacks'],
  ['modpack', 'Modpacks'],
  ['plugin', 'Plugins'],
];
const SORTS: Array<[string, string]> = [
  ['relevance', 'Featured'],
  ['downloads', 'Most downloaded'],
  ['follows', 'Trending (most followed)'],
  ['updated', 'Recently updated'],
  ['newest', 'Newest'],
];
const MOD_LOADERS = ['fabric', 'forge', 'neoforge', 'quilt'];

/** Minimal, safe Markdown rendering: escapes everything, then applies a few inline rules. */
function Markdown({ text }: { text: string }) {
  const html = useMemo(() => {
    const esc = (s: string) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    // drop raw HTML blocks authors embed; keep their text
    const src = text.replace(/<[^>]+>/g, ' ');
    return esc(src)
      .replace(/^#{1,6}\s+(.+)$/gm, '<h3>$1</h3>')
      .replace(/!\[[^\]]*\]\((https:\/\/[^)\s]+)\)/g, '<img src="$1" alt="" loading="lazy" />')
      .replace(/\[([^\]]+)\]\((https:\/\/[^)\s]+)\)/g, '<a href="$2" target="_blank" rel="noreferrer">$1</a>')
      .replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>')
      .replace(/`([^`]+)`/g, '<code>$1</code>')
      .replace(/^\s*[-*]\s+(.+)$/gm, '• $1')
      .replace(/\n{2,}/g, '</p><p>')
      .replace(/\n/g, '<br/>');
  }, [text]);
  return <div className="markdown" dangerouslySetInnerHTML={{ __html: `<p>${html}</p>` }} />;
}

function Project({ id, type, onClose }: { id: string; type?: PType; onClose: () => void }) {
  const s = useStore();
  const [data, , loading, error] = useData<any>(() => call('modrinth:project', id), [id]);
  const [versions] = useData<any[]>(() => call('modrinth:versions', id), [id]);
  const [tab, setTab] = useState<'about' | 'versions' | 'gallery' | 'deps'>('about');
  const [instanceId, setInstanceId] = useState(s.selected?.id || '');
  const [world, setWorld] = useState('');
  const [busy, setBusy] = useState(false);
  const [plan, setPlan] = useState<any>(null);
  const [planErr, setPlanErr] = useState<string | null>(null);
  const p = data?.project;
  const loaders: string[] = p?.loaders || [];
  const kind: PType = type || (p?.project_type === 'mod' && loaders.every((l) => l === 'datapack') ? 'datapack' : p?.project_type) || 'mod';
  const asKind = kind === 'datapack' ? 'datapack' : undefined;
  const [worlds] = useData<string[]>(() => (instanceId && kind === 'datapack' ? call('instances:worlds', instanceId) : Promise.resolve([])), [instanceId, kind]);
  const [installed] = useData<any>(() => (instanceId ? call('modrinth:installed', instanceId) : Promise.resolve({})), [instanceId], ['content:changed']);
  const have = Object.values<any>(installed || {}).find((r) => r.projectId === p?.id);
  const depIds = useMemo(() => [...new Set((versions?.[0]?.dependencies || []).map((d: any) => d.project_id).filter(Boolean))] as string[], [versions]);
  const [deps] = useData<any[]>(() => call('modrinth:projects', depIds), [depIds.join(',')]);

  // steps 1-4: compatibility + dependency resolution, shown before anything is downloaded
  useEffect(() => {
    setPlan(null);
    setPlanErr(null);
    if (!p || !instanceId || kind === 'modpack' || kind === 'plugin') return;
    let live = true;
    call('modrinth:plan', { instanceId, projectId: p.id, as: asKind })
      .then((pl) => live && setPlan(pl))
      .catch((e) => live && setPlanErr(e.message));
    return () => {
      live = false;
    };
  }, [p?.id, instanceId, kind]);

  const install = async (versionId?: string) => {
    setBusy(true);
    if (kind === 'modpack') {
      const inst = await s.run(call('modrinth:installModpack', { projectId: p.id, versionId }));
      if (inst?.id) {
        await call('instances:select', inst.id);
        s.toast(`${p.title} installed as its own installation`, 'ok');
        onClose();
      }
    } else if (kind === 'plugin') {
      const v = versionId || versions?.[0]?.id;
      const folder = await call('dialog:pickFolder', 'Save plugin to (e.g. your server plugins folder)');
      if (folder && v) {
        const file = await s.run(call('modrinth:downloadTo', v, folder));
        if (file) s.toast(`Saved and verified: ${file}`, 'ok');
      }
    } else {
      const res = await s.run(call('modrinth:install', { instanceId, projectId: p.id, versionId, world: world || undefined, as: asKind }));
      if (res && res !== true) {
        const names = res.installed.map((i: any) => `${i.title} ${i.version}`).join(', ');
        s.toast(res.installed.length ? `Installed and verified: ${names}` : 'Already installed and up to date', 'ok');
      }
    }
    setBusy(false);
  };

  return (
    <Modal wide title={p ? p.title : 'Project'} onClose={onClose}>
      {loading && <Spinner />}
      {error && <div className="notice error">{error}</div>}
      {p && (
        <>
          <div className="row" style={{ alignItems: 'flex-start', gap: 16 }}>
            <div className="icon-box lg">{p.icon_url ? <img src={p.icon_url} alt="" /> : <Icon name="puzzle" size={26} />}</div>
            <div className="grow col" style={{ gap: 6 }}>
              <div className="muted">{p.description}</div>
              <div className="row wrap small muted" style={{ gap: 14 }}>
                <span>by {(data.members || []).map((m: any) => m.user.username).slice(0, 3).join(', ') || 'unknown'}</span>
                <span className="row" style={{ gap: 4 }}>
                  <Icon name="download" size={12} /> {fmtNum(p.downloads)}
                </span>
                <span>♥ {fmtNum(p.followers)}</span>
                <span>License: {p.license?.name || p.license?.id || 'unknown'}</span>
                <a onClick={() => call('shell:openExternal', `https://modrinth.com/project/${p.slug}`)}>
                  modrinth.com <Icon name="ext" size={11} />
                </a>
              </div>
              <div className="row wrap" style={{ gap: 5 }}>
                {p.categories.slice(0, 6).map((c: string) => (
                  <span key={c} className="tag">
                    {c}
                  </span>
                ))}
                {loaders.map((l) => (
                  <span key={l} className="tag accent">
                    {l}
                  </span>
                ))}
              </div>
              <div className="small muted">Versions: {p.game_versions.slice(-8).join(', ')}{p.game_versions.length > 8 ? ` (+${p.game_versions.length - 8} older)` : ''}</div>
            </div>
          </div>

          <div className="card col">
            {kind === 'modpack' ? (
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <span>Modpacks are installed as a new, separate installation with all their mods and settings.</span>
                <button className="btn primary" disabled={busy} onClick={() => install()}>
                  {busy ? <div className="spin" /> : <Icon name="download" size={15} />} {s.t('Install')} modpack
                </button>
              </div>
            ) : kind === 'plugin' ? (
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <span>Server plugins run on Bukkit/Paper-style servers, not in the client. You can download the file for your server.</span>
                <button className="btn primary" disabled={busy || !versions?.length} onClick={() => install()}>
                  <Icon name="download" size={15} /> Download latest
                </button>
              </div>
            ) : s.instances.length === 0 ? (
              <div className="notice">Create an installation first to install this project.</div>
            ) : (
              <>
                <div className="row wrap">
                  <Field label="Install into">
                    <select value={instanceId} onChange={(e) => setInstanceId(e.target.value)}>
                      {s.instances.map((i) => (
                        <option key={i.id} value={i.id}>
                          {i.name} ({TYPE_LABEL[i.type]} {i.mc})
                        </option>
                      ))}
                    </select>
                  </Field>
                  {kind === 'datapack' && (
                    <Field label="World">
                      <select value={world} onChange={(e) => setWorld(e.target.value)}>
                        <option value="">Select a world…</option>
                        {(worlds || []).map((w) => (
                          <option key={w}>{w}</option>
                        ))}
                      </select>
                    </Field>
                  )}
                  <div className="grow" />
                  <button className="btn primary" style={{ alignSelf: 'end' }} disabled={busy || !!planErr || !plan || (kind === 'datapack' && !world) || (plan && plan.items.length === 0)} onClick={() => install()}>
                    {busy ? <div className="spin" /> : <Icon name={plan && plan.items.length === 0 ? 'check' : 'download'} size={15} />}
                    {plan && plan.items.length === 0 ? s.t('Installed') : have ? s.t('Update') : s.t('Install')}
                  </button>
                </div>
                {planErr && (
                  <div className="notice error">
                    <Icon name="warn" /> <div>{planErr}</div>
                  </div>
                )}
                {kind === 'datapack' && worlds && worlds.length === 0 && <div className="notice">This installation has no worlds yet. Create a world in-game first.</div>}
                {plan && plan.items.length > 0 && (
                  <div className="small muted">
                    Will install: {plan.items.map((i: any) => `${i.title} ${i.version.version_number}${i.reason === 'dependency' ? ' (dependency)' : ''}`).join(' · ')}
                    {plan.conflicts.length > 0 && <div style={{ color: 'var(--danger)' }}>{plan.conflicts.join('; ')}</div>}
                  </div>
                )}
              </>
            )}
          </div>

          <Tabs value={tab} onChange={setTab} items={[['about', 'Description'], ['versions', 'Versions & changelog'], ['gallery', `Gallery (${p.gallery?.length || 0})`], ['deps', `Dependencies (${depIds.length})`]]} />
          {tab === 'about' && <Markdown text={p.body || ''} />}
          {tab === 'gallery' && (
            <div className="gallery">
              {(p.gallery || []).map((g: any) => (
                <img key={g.url} src={g.url} alt={g.title || ''} title={g.title || ''} />
              ))}
              {!p.gallery?.length && <div className="muted">No screenshots.</div>}
            </div>
          )}
          {tab === 'deps' && (
            <div className="col">
              {(deps || []).map((d: any) => {
                const rel = versions?.[0]?.dependencies.find((x: any) => x.project_id === d.id)?.dependency_type;
                return (
                  <div key={d.id} className="row card" style={{ padding: 10 }}>
                    <div className="icon-box">{d.icon_url ? <img src={d.icon_url} alt="" /> : <Icon name="puzzle" />}</div>
                    <div className="grow">
                      <b>{d.title}</b>
                      <div className="small muted ellipsis">{d.description}</div>
                    </div>
                    <span className={`tag ${rel === 'required' ? 'accent' : rel === 'incompatible' ? 'danger' : ''}`}>{rel}</span>
                  </div>
                );
              })}
              {depIds.length === 0 && <div className="muted">The latest version declares no dependencies.</div>}
            </div>
          )}
          {tab === 'versions' && (
            <div className="col">
              {!versions && <Spinner />}
              {(versions || []).slice(0, 40).map((v) => (
                <details key={v.id} className="card" style={{ padding: 11 }}>
                  <summary className="row" style={{ cursor: 'pointer', listStyle: 'none' }}>
                    <div className="grow">
                      <b>{v.name || v.version_number}</b> <span className={`tag ${v.version_type === 'release' ? 'ok' : 'warn'}`}>{v.version_type}</span>
                      <div className="small muted">
                        {v.loaders.join(', ')} · {v.game_versions.slice(-4).join(', ')} · {new Date(v.date_published).toLocaleDateString()} · {fmtBytes(v.files[0]?.size || 0)}
                      </div>
                    </div>
                    <button
                      className="btn sm"
                      disabled={busy}
                      onClick={(e) => {
                        e.preventDefault();
                        void install(v.id);
                      }}
                    >
                      {kind === 'plugin' ? 'Download' : s.t('Install')}
                    </button>
                  </summary>
                  <div style={{ marginTop: 10 }}>{v.changelog ? <Markdown text={v.changelog} /> : <span className="muted">No changelog provided.</span>}</div>
                </details>
              ))}
            </div>
          )}
        </>
      )}
    </Modal>
  );
}

export function Modrinth() {
  const s = useStore();
  const inst = s.selected;
  const [type, setType] = useState<PType>(s.pageArg?.type || 'mod');
  const [q, setQ] = useState('');
  const [debounced, setDebounced] = useState('');
  const [sort, setSort] = useState('relevance');
  const [matchInstance, setMatchInstance] = useState(!!inst);
  const [version, setVersion] = useState('');
  const [loader, setLoader] = useState('');
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<string | null>(s.pageArg?.project || null);
  const limit = 18;

  useEffect(() => {
    const t = setTimeout(() => setDebounced(q), 280);
    return () => clearTimeout(t);
  }, [q]);
  useEffect(() => setPage(0), [type, debounced, sort, matchInstance, version, loader, category]);
  useEffect(() => setCategory(''), [type]);

  const instLoader = inst ? (inst.type === 'air' ? 'fabric' : inst.type === 'vanilla' ? '' : inst.type) : '';
  const gameVersion = matchInstance && inst ? inst.mc : version;
  const loaders = type !== 'mod' && type !== 'modpack' ? [] : matchInstance && instLoader && type === 'mod' ? (instLoader === 'quilt' ? ['quilt', 'fabric'] : [instLoader]) : loader ? [loader] : [];
  const [mcVersions] = useData<any[]>(() => call('versions:minecraft'), []);
  const [cats] = useData<any[]>(() => call('modrinth:categories'), []);
  const projectTypeForCats = type === 'datapack' || type === 'plugin' ? 'mod' : type;
  const catList = useMemo(() => [...new Set((cats || []).filter((c) => c.project_type === projectTypeForCats).map((c) => c.name as string))], [cats, projectTypeForCats]);
  const [res, , loading, error] = useData<any>(
    () => call('modrinth:search', { query: debounced, type, gameVersion: gameVersion || undefined, loaders, categories: category ? [category] : [], index: sort, offset: page * limit, limit }),
    [debounced, type, gameVersion, loaders.join(','), category, sort, page],
  );
  const pages = res ? Math.ceil(res.total_hits / limit) : 0;

  return (
    <>
      <div className="page-head">
        <div>
          <h1>MODRINTH HUB</h1>
          <div className="sub">Mods, resource packs, shaders, datapacks, modpacks and plugins from Modrinth - checked for compatibility before every install.</div>
        </div>
        <Tabs value={type} onChange={setType} items={TYPES} />
      </div>
      <div className="row wrap" style={{ marginBottom: 14 }}>
        <div className="search" style={{ minWidth: 240 }}>
          <Icon name="search" size={15} />
          <input placeholder={`Search ${TYPES.find((t) => t[0] === type)![1].toLowerCase()}…`} value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <select value={sort} onChange={(e) => setSort(e.target.value)}>
          {SORTS.map(([id, label]) => (
            <option key={id} value={id}>
              {label}
            </option>
          ))}
        </select>
        <select value={category} onChange={(e) => setCategory(e.target.value)}>
          <option value="">All categories</option>
          {catList.map((c) => (
            <option key={c}>{c}</option>
          ))}
        </select>
        {!matchInstance && (
          <>
            <select value={version} onChange={(e) => setVersion(e.target.value)}>
              <option value="">Any version</option>
              {(mcVersions || []).filter((v) => v.type === 'release').map((v) => (
                <option key={v.id}>{v.id}</option>
              ))}
            </select>
            {(type === 'mod' || type === 'modpack') && (
              <select value={loader} onChange={(e) => setLoader(e.target.value)}>
                <option value="">Any loader</option>
                {MOD_LOADERS.map((l) => (
                  <option key={l}>{l}</option>
                ))}
              </select>
            )}
          </>
        )}
        {inst && (
          <label className="row" style={{ gap: 8 }}>
            <Toggle on={matchInstance} onChange={setMatchInstance} />
            <span className="small">
              Only compatible with <b>{inst.name}</b>
            </span>
          </label>
        )}
      </div>
      {error && <div className="notice error">Modrinth could not be reached: {error}</div>}
      {loading && !res && <Spinner text="Searching Modrinth…" />}
      {res && res.hits.length === 0 && <div className="empty">No projects match these filters.</div>}
      <div className="grid auto" style={{ opacity: loading ? 0.6 : 1, transition: 'opacity .15s' }}>
        {res?.hits.map((h: any) => <ProjectCard key={h.project_id} hit={h} onClick={() => setOpen(h.project_id)} />)}
      </div>
      {pages > 1 && (
        <div className="row" style={{ justifyContent: 'center', marginTop: 18 }}>
          <button className="btn sm" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous
          </button>
          <span className="muted small">
            Page {page + 1} of {fmtNum(pages)} · {fmtNum(res.total_hits)} projects
          </span>
          <button className="btn sm" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>
            Next
          </button>
        </div>
      )}
      {open && <Project id={open} type={type === 'datapack' || type === 'plugin' ? type : undefined} onClose={() => setOpen(null)} />}
    </>
  );
}
