import React, { useEffect, useState } from 'react';
import { call, on, useStore } from '../api';
import { Confirm, Icon, Modal, Tabs } from '../components/ui';
import { SkinHead } from '../App';

function DeviceLogin({ onClose }: { onClose: () => void }) {
  const s = useStore();
  const [login, setLogin] = useState<any>(null);
  const [error, setError] = useState<{ code?: string; text: string } | null>(null);
  const [phase, setPhase] = useState<'requesting' | 'waiting' | 'verifying' | 'done'>('requesting');
  const [left, setLeft] = useState(0);
  const [account, setAccount] = useState<any>(null);

  const start = () => {
    setError(null);
    setPhase('requesting');
    call('auth:start')
      .then((l) => {
        setLogin(l);
        setPhase('waiting');
      })
      .catch((e) => setError({ code: e.code, text: e.message }));
  };
  useEffect(() => {
    start();
    const off = on('auth:status', (st) => {
      if (st.state === 'verifying') setPhase('verifying');
      if (st.state === 'success') {
        setAccount(st.account);
        setPhase('done');
      }
      if (st.state === 'error') setError({ code: st.code, text: st.text });
    });
    return () => {
      off();
      void call('auth:cancel');
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  useEffect(() => {
    if (!login) return;
    const t = setInterval(() => setLeft(Math.max(0, Math.round((login.expiresAt - Date.now()) / 1000))), 500);
    return () => clearInterval(t);
  }, [login]);

  const copy = (text: string, what: string) => call('clipboard:write', text).then(() => s.toast(`${what} copied`, 'ok'));

  return (
    <>
      {error ? (
        <>
          <div className="notice error">
            <Icon name="warn" />
            <div>{error.text}</div>
          </div>
          {error.code === 'no-client-id' && (
            <div className="muted">
              Microsoft only lets applications sign users in with their own Azure app registration, and Mojang has to approve that registration for the Minecraft API. Register an
              app (public client, personal Microsoft accounts, device code flow enabled), then paste its Application (client) ID under Settings → Advanced.
            </div>
          )}
          <div className="row">
            {error.code === 'no-client-id' ? (
              <button className="btn primary" onClick={() => (onClose(), s.go('settings', { tab: 'advanced' }))}>
                Open Settings
              </button>
            ) : (
              <button className="btn primary" onClick={start}>
                Try again
              </button>
            )}
          </div>
        </>
      ) : phase === 'done' && account ? (
        <div className="col" style={{ alignItems: 'center', gap: 12, padding: 10 }}>
          <SkinHead account={account} size={72} />
          <h2>Signed in as {account.name}</h2>
          <div className="muted">Minecraft: Java Edition profile verified.</div>
          <button className="btn primary" onClick={onClose}>
            Done
          </button>
        </div>
      ) : phase === 'requesting' || !login ? (
        <div className="row muted" style={{ justifyContent: 'center', padding: 30 }}>
          <div className="spin" /> Requesting a sign-in code from Microsoft…
        </div>
      ) : (
        <>
          <ol className="muted" style={{ margin: 0, paddingLeft: 18, lineHeight: 1.9 }}>
            <li>Open the Microsoft sign-in page.</li>
            <li>Enter the code below.</li>
            <li>Sign in with the Microsoft account that owns Minecraft.</li>
          </ol>
          <div className="card row" style={{ justifyContent: 'space-between' }}>
            <span className="selectable ellipsis" style={{ color: 'var(--accent)' }}>
              {login.verificationUri}
            </span>
            <div className="row">
              <button className="btn sm" onClick={() => copy(login.verificationUri, 'URL')}>
                <Icon name="copy" size={13} /> COPY URL
              </button>
              <button className="btn sm primary" onClick={() => call('shell:openExternal', login.verificationUri)}>
                <Icon name="ext" size={13} /> Open
              </button>
            </div>
          </div>
          <div className="code-box">{login.userCode}</div>
          <button className="btn" style={{ justifyContent: 'center' }} onClick={() => copy(login.userCode, 'Code')}>
            <Icon name="copy" size={14} /> COPY CODE
          </button>
          <div className="row muted" style={{ justifyContent: 'center' }}>
            <div className="spin" />
            {phase === 'verifying' ? 'Signed in. Verifying your Minecraft profile…' : `Waiting for you to sign in… code valid for ${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`}
          </div>
          <div className="small muted" style={{ textAlign: 'center' }}>
            Air Client never sees your password - you only enter it on microsoft.com.
          </div>
        </>
      )}
    </>
  );
}

function Success({ account, onClose }: { account: any; onClose: () => void }) {
  return (
    <div className="col" style={{ alignItems: 'center', gap: 12, padding: 10 }}>
      <SkinHead account={account} size={72} />
      <h2>Signed in as {account.name}</h2>
      <div className="muted">Minecraft: Java Edition profile verified.</div>
      <button className="btn primary" onClick={onClose}>
        Done
      </button>
    </div>
  );
}

/** Sign-in by pasting the address of the page Microsoft shows after logging in. */
function LinkLogin({ onClose }: { onClose: () => void }) {
  const s = useStore();
  const [link, setLink] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [account, setAccount] = useState<any>(null);
  const [opened, setOpened] = useState(false);

  const open = async () => {
    await call('shell:openExternal', await call('auth:linkUrl'));
    setOpened(true);
  };
  const submit = async (value = link) => {
    if (!value.trim()) return;
    setBusy(true);
    setError(null);
    try {
      setAccount(await call('auth:linkLogin', value));
    } catch (e: any) {
      setError(e.message);
    }
    setBusy(false);
  };
  const paste = async () => {
    const text: string = await call('clipboard:read');
    setLink(text);
    // a complete Microsoft address in the clipboard signs in right away
    if (text.includes('login.live.com/oauth20_desktop.srf') && text.includes('code=')) void submit(text);
  };

  if (account) return <Success account={account} onClose={onClose} />;
  return (
    <>
      <ol className="muted" style={{ margin: 0, paddingLeft: 18, lineHeight: 1.9 }}>
        <li>Open the Microsoft sign-in page and sign in with the account that owns Minecraft.</li>
        <li>
          You end up on an <b>empty white page</b>. Copy its complete address from the browser's address bar.
        </li>
        <li>Paste the address here.</li>
      </ol>
      <button className="btn primary" onClick={open}>
        <Icon name="ext" size={15} /> {opened ? 'Open the sign-in page again' : 'Open Microsoft sign-in'}
      </button>
      <div className="row">
        <input
          className="grow"
          placeholder="https://login.live.com/oauth20_desktop.srf?code=…"
          value={link}
          onChange={(e) => setLink(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && submit()}
        />
        <button className="btn" onClick={paste}>
          <Icon name="copy" size={14} /> Paste
        </button>
      </div>
      {error && (
        <div className="notice error">
          <Icon name="warn" />
          <div>{error}</div>
        </div>
      )}
      <button className="btn primary" disabled={busy || !link.trim()} onClick={() => submit()}>
        {busy ? <div className="spin" /> : <Icon name="check" size={15} />} {busy ? 'Signing in…' : 'Sign in'}
      </button>
      <div className="small muted">
        You type your password only on microsoft.com. The address contains a one-time code that works once and only for a few minutes - do not share it with anyone. This
        method uses the Minecraft launcher's public application id, so Microsoft or Mojang could switch it off; the code method stays available as an alternative.
      </div>
    </>
  );
}

function Login({ onClose }: { onClose: () => void }) {
  const s = useStore();
  const [mode, setMode] = useState<'link' | 'device'>('link');
  return (
    <Modal title={s.t('Login with Microsoft')} onClose={onClose}>
      <Tabs value={mode} onChange={setMode} items={[['link', 'With a link'], ['device', 'With a code']]} />
      {mode === 'link' ? <LinkLogin onClose={onClose} /> : <DeviceLogin key="device" onClose={onClose} />}
    </Modal>
  );
}

export function Accounts() {
  const s = useStore();
  const [login, setLogin] = useState(false);
  const [del, setDel] = useState<any>(null);
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{s.t('Accounts')}</h1>
          <div className="sub">Sign in with Microsoft. Tokens are stored encrypted with your operating system's keystore.</div>
        </div>
        <button className="btn primary" onClick={() => setLogin(true)}>
          <Icon name="plus" size={15} /> {s.t('Login with Microsoft')}
        </button>
      </div>
      {s.accounts.length === 0 && <div className="empty">No accounts yet. Add your Microsoft account to play.</div>}
      <div className="col">
        {s.accounts.map((a) => (
          <div key={a.id} className="card row" style={a.active ? { borderColor: 'rgba(101,207,255,.55)', boxShadow: 'var(--glow)' } : undefined}>
            <SkinHead account={a} size={48} />
            <div className="grow">
              <div className="row">
                <b style={{ fontSize: 15 }}>{a.name}</b>
                {a.active && <span className="tag accent">Active</span>}
                {a.needsLogin && <span className="tag danger">Session expired</span>}
              </div>
              <div className="small muted selectable">{a.uuid}</div>
              {a.capes.length > 0 && <div className="small muted">Capes: {a.capes.join(', ')}</div>}
            </div>
            {!a.active && (
              <button className="btn sm primary" onClick={() => s.run(call('auth:setActive', a.id), `Switched to ${a.name}`)}>
                Switch
              </button>
            )}
            {a.needsLogin ? (
              <button className="btn sm" onClick={() => setLogin(true)}>
                Sign in again
              </button>
            ) : (
              <button className="btn sm" onClick={() => s.run(call('auth:refresh', a.id), 'Session refreshed and profile verified')}>
                <Icon name="refresh" size={13} /> Refresh
              </button>
            )}
            <button className="btn sm danger" onClick={() => setDel(a)}>
              {s.t('Logout')}
            </button>
          </div>
        ))}
      </div>
      {login && <Login onClose={() => setLogin(false)} />}
      {del && <Confirm title={s.t('Logout')} danger action={s.t('Logout')} text={<>Remove <b>{del.name}</b> and delete its stored tokens from this computer?</>} onConfirm={() => s.run(call('auth:remove', del.id), 'Signed out')} onClose={() => setDel(null)} />}
    </>
  );
}
