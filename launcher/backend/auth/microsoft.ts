import { P, readJson, writeJson } from '../paths';
import { request } from '../net';
import { getSettings } from '../settings';
import { emit } from '../events';

/**
 * Official Microsoft OAuth 2.0 Device Code Flow -> Xbox Live -> XSTS ->
 * Minecraft Services. The user only ever types their password on
 * microsoft.com; the launcher never sees it.
 *
 * Microsoft requires every application to bring its own Azure app
 * registration (public client, "Personal Microsoft accounts", device code
 * flow enabled) which Mojang must approve for the Minecraft API. The client
 * id is configured in Settings > Advanced or via AIR_MS_CLIENT_ID.
 */
const AUTHORITY = 'https://login.microsoftonline.com/consumers/oauth2/v2.0';
const SCOPE = 'XboxLive.signin offline_access';

export interface Encryptor {
  available(): boolean;
  encrypt(plain: string): string;
  decrypt(cipher: string): string;
}

let encryptor: Encryptor | null = null;
/** Electron's safeStorage (DPAPI / Keychain / libsecret) is injected by the main process. */
export function setEncryptor(e: Encryptor) {
  encryptor = e;
}

interface StoredAccount {
  id: string;
  name: string;
  uuid: string;
  xuid?: string;
  skinUrl?: string;
  skinModel?: string;
  capes?: string[];
  mcToken?: string;
  mcExpires: number;
  refreshToken?: string;
  /** encrypted blob holding { mcToken, refreshToken } */
  secret?: string;
  addedAt: number;
  needsLogin?: boolean;
  /** how the account signed in; decides which endpoint refreshes it */
  method?: 'device' | 'link';
}

interface AccountFile {
  active: string | null;
  accounts: StoredAccount[];
}

export interface PublicAccount {
  id: string;
  name: string;
  uuid: string;
  skinUrl?: string;
  skinModel?: string;
  capes: string[];
  active: boolean;
  needsLogin: boolean;
  expires: number;
}

function load(): AccountFile {
  const raw = readJson<AccountFile>(P.accounts, { active: null, accounts: [] });
  for (const a of raw.accounts) {
    if (!a.secret) continue;
    try {
      if (!encryptor?.available()) throw new Error('no keystore');
      const s = JSON.parse(encryptor.decrypt(a.secret));
      a.mcToken = s.mcToken;
      a.refreshToken = s.refreshToken;
    } catch {
      // Keystore changed (other Windows user, reinstall): the session is gone.
      a.mcToken = undefined;
      a.refreshToken = undefined;
      a.needsLogin = true;
    }
  }
  return raw;
}

function save(data: AccountFile) {
  if (!encryptor?.available()) {
    throw new Error('The operating system keystore is unavailable, so sign-in tokens cannot be stored securely.');
  }
  const out: AccountFile = {
    active: data.active,
    accounts: data.accounts.map((a) => {
      const { mcToken, refreshToken, secret: _old, ...rest } = a;
      const secret = mcToken || refreshToken ? encryptor!.encrypt(JSON.stringify({ mcToken, refreshToken })) : undefined;
      return { ...rest, secret };
    }),
  };
  writeJson(P.accounts, out);
  emit('accounts:changed', null);
}

/** Mojang returns skin textures as http:// addresses; the interface only loads https images. */
function secureUrl(url: string | undefined): string | undefined {
  return url ? url.replace(/^http:\/\//i, 'https://') : undefined;
}

export function listAccounts(): PublicAccount[] {
  const d = load();
  return d.accounts.map((a) => ({
    id: a.id,
    name: a.name,
    uuid: a.uuid,
    skinUrl: secureUrl(a.skinUrl),
    skinModel: a.skinModel,
    capes: a.capes || [],
    active: a.id === d.active,
    needsLogin: !!a.needsLogin || !a.refreshToken,
    expires: a.mcExpires,
  }));
}

export function setActiveAccount(id: string) {
  const d = load();
  if (!d.accounts.some((a) => a.id === id)) throw new Error('Account not found');
  d.active = id;
  save(d);
}

export function removeAccount(id: string) {
  const d = load();
  d.accounts = d.accounts.filter((a) => a.id !== id);
  if (d.active === id) d.active = d.accounts[0]?.id ?? null;
  save(d);
}

export function clientId(): string {
  return (process.env.AIR_MS_CLIENT_ID || getSettings().advanced.msClientId || '').trim();
}

export class AuthError extends Error {
  constructor(public code: string, message: string) {
    super(message);
  }
}

async function form(url: string, body: Record<string, string>) {
  const r = await request(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', Accept: 'application/json' },
    body: new URLSearchParams(body),
  });
  const json: any = await r.json().catch(() => ({}));
  return { ok: r.ok, status: r.status, json };
}

async function postJson(url: string, body: unknown, headers: Record<string, string> = {}) {
  const r = await request(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json', ...headers },
    body: JSON.stringify(body),
  });
  const json: any = await r.json().catch(() => ({}));
  return { ok: r.ok, status: r.status, json };
}

const XSTS_ERRORS: Record<string, string> = {
  '2148916227': 'This Xbox account has been banned.',
  '2148916233': 'This Microsoft account has no Xbox profile yet. Create one at xbox.com and try again.',
  '2148916235': 'Xbox Live is not available in your country/region.',
  '2148916236': 'This account needs adult verification on xbox.com.',
  '2148916237': 'This account needs adult verification on xbox.com.',
  '2148916238': 'This is a child account. It must be added to a Microsoft family by an adult.',
};

interface MinecraftSession {
  mcToken: string;
  mcExpires: number;
  name: string;
  uuid: string;
  xuid?: string;
  skinUrl?: string;
  skinModel?: string;
  capes: string[];
}

/** Microsoft access token -> verified Minecraft Java profile. */
async function minecraftSession(msAccessToken: string, method: 'device' | 'link' = 'device'): Promise<MinecraftSession> {
  // Tokens from the Entra endpoint are passed as "d=<token>", tokens from login.live.com as "t=<token>".
  const tickets = method === 'link' ? [`t=${msAccessToken}`, msAccessToken, `d=${msAccessToken}`] : [`d=${msAccessToken}`];
  let xbl = { ok: false, status: 0, json: {} as any };
  for (const RpsTicket of tickets) {
    xbl = await postJson('https://user.auth.xboxlive.com/user/authenticate', {
      Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket },
      RelyingParty: 'http://auth.xboxlive.com',
      TokenType: 'JWT',
    });
    if (xbl.ok) break;
  }
  if (!xbl.ok) throw new AuthError('xbox', `Xbox Live sign-in failed (HTTP ${xbl.status}).`);
  const xsts = await postJson('https://xsts.auth.xboxlive.com/xsts/authorize', {
    Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.json.Token] },
    RelyingParty: 'rp://api.minecraftservices.com/',
    TokenType: 'JWT',
  });
  if (!xsts.ok) {
    const msg = XSTS_ERRORS[String(xsts.json.XErr)] || `Xbox security token request failed (HTTP ${xsts.status}).`;
    throw new AuthError('xsts', msg);
  }
  const uhs = xsts.json.DisplayClaims?.xui?.[0]?.uhs;
  const mc = await postJson('https://api.minecraftservices.com/authentication/login_with_xbox', {
    identityToken: `XBL3.0 x=${uhs};${xsts.json.Token}`,
  });
  if (!mc.ok) {
    if (mc.status === 403) {
      throw new AuthError(
        'app-not-approved',
        'Minecraft Services rejected this application. The configured Microsoft client id has not been approved for the Minecraft API yet.',
      );
    }
    throw new AuthError('minecraft', `Minecraft sign-in failed (HTTP ${mc.status}).`);
  }
  const token: string = mc.json.access_token;
  const prof = await request('https://api.minecraftservices.com/minecraft/profile', {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (prof.status === 404) {
    throw new AuthError('no-game', 'This Microsoft account does not own Minecraft: Java Edition (or has no profile name yet).');
  }
  if (!prof.ok) throw new AuthError('profile', `Could not load the Minecraft profile (HTTP ${prof.status}).`);
  const pj: any = await prof.json();
  if (!pj.id || !pj.name) throw new AuthError('profile', 'Minecraft returned an incomplete profile.');
  const skin = (pj.skins || []).find((s: any) => s.state === 'ACTIVE');
  let xuid: string | undefined;
  try {
    xuid = JSON.parse(Buffer.from(token.split('.')[1], 'base64').toString('utf8')).xuid;
  } catch {
    /* token without readable claims */
  }
  return {
    mcToken: token,
    mcExpires: Date.now() + (Number(mc.json.expires_in) || 86400) * 1000,
    name: pj.name,
    uuid: String(pj.id).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/, '$1-$2-$3-$4-$5'),
    xuid,
    skinUrl: secureUrl(skin?.url),
    skinModel: skin?.variant === 'SLIM' ? 'slim' : 'classic',
    capes: (pj.capes || []).map((c: any) => c.alias).filter(Boolean),
  };
}

function store(session: MinecraftSession, refreshToken: string, makeActive: boolean, method: 'device' | 'link' = 'device'): PublicAccount {
  const d = load();
  const id = `msa-${session.uuid}`;
  const prev = d.accounts.find((a) => a.id === id);
  d.accounts = d.accounts.filter((a) => a.id !== id);
  d.accounts.push({
    id,
    name: session.name,
    uuid: session.uuid,
    xuid: session.xuid,
    skinUrl: session.skinUrl,
    skinModel: session.skinModel,
    capes: session.capes,
    mcToken: session.mcToken,
    mcExpires: session.mcExpires,
    refreshToken,
    addedAt: prev?.addedAt ?? Date.now(),
    method,
  });
  if (makeActive || !d.active) d.active = id;
  save(d);
  return listAccounts().find((a) => a.id === id)!;
}

// ── sign-in by pasted link ──────────────────────────────────────────────────
// The flow many third-party launchers use: the Microsoft page is opened with the
// public client id of the Minecraft launcher and the desktop redirect page. After
// signing in, the browser lands on an empty page whose address contains a one-time
// code; the player pastes that address here. No own Azure registration is needed.
// It relies on an application id that belongs to Mojang, so Microsoft or Mojang can
// stop it at any time - the device code flow above is the officially supported way.
const LIVE_CLIENT_ID = '00000000402b5328';
const LIVE_REDIRECT = 'https://login.live.com/oauth20_desktop.srf';
const LIVE_SCOPE = 'service::user.auth.xboxlive.com::MBI_SSL';
const LIVE_TOKEN = 'https://login.live.com/oauth20_token.srf';

export function linkLoginUrl(): string {
  const q = new URLSearchParams({ client_id: LIVE_CLIENT_ID, response_type: 'code', redirect_uri: LIVE_REDIRECT, scope: LIVE_SCOPE, prompt: 'select_account' });
  return `https://login.live.com/oauth20_authorize.srf?${q}`;
}

/** Pulls the one-time code out of the pasted address (or accepts the bare code). */
export function extractLinkCode(input: string): string {
  const text = String(input || '').trim();
  if (!text) throw new AuthError('link-empty', 'Paste the address of the empty page first.');
  let url: URL | null = null;
  try {
    url = new URL(text);
  } catch {
    /* not a URL - maybe the bare code */
  }
  if (url) {
    if (url.protocol !== 'https:' || url.hostname !== 'login.live.com') {
      throw new AuthError('link-host', 'That is not the Microsoft page. The address must start with https://login.live.com/oauth20_desktop.srf');
    }
    const err = url.searchParams.get('error_description') || url.searchParams.get('error');
    if (err) throw new AuthError('link-denied', `Microsoft reported: ${err}`);
    const code = url.searchParams.get('code');
    if (!code) throw new AuthError('link-nocode', 'This address contains no sign-in code. Copy the complete address of the empty page (…oauth20_desktop.srf?code=…).');
    return code;
  }
  if (/^[\w.!*-]{16,}$/.test(text)) return text;
  throw new AuthError('link-nocode', 'No sign-in code found. Copy the complete address of the empty page (…oauth20_desktop.srf?code=…).');
}

export async function loginWithLink(input: string): Promise<PublicAccount> {
  const code = extractLinkCode(input);
  const t = await form(LIVE_TOKEN, { client_id: LIVE_CLIENT_ID, code, grant_type: 'authorization_code', redirect_uri: LIVE_REDIRECT, scope: LIVE_SCOPE });
  if (!t.ok) {
    throw new AuthError('link-expired', `Microsoft did not accept the code - it is used up or expired. Open the sign-in page again and paste the new address. (${t.json.error_description || t.json.error || t.status})`);
  }
  const session = await minecraftSession(t.json.access_token, 'link');
  return store(session, t.json.refresh_token, true, 'link');
}

export interface DeviceLogin {
  userCode: string;
  verificationUri: string;
  expiresAt: number;
  interval: number;
  message: string;
}

let pending: { cancelled: boolean } | null = null;

export function cancelDeviceLogin() {
  if (pending) pending.cancelled = true;
  pending = null;
}

/**
 * Starts a device-code login. Returns the code to show immediately; polling
 * continues in the background and reports through `auth:status` events.
 */
export async function startDeviceLogin(): Promise<DeviceLogin> {
  const id = clientId();
  if (!id) {
    throw new AuthError(
      'no-client-id',
      'No Microsoft application (client) id is configured. Add your Azure app registration id in Settings > Advanced.',
    );
  }
  cancelDeviceLogin();
  const r = await form(`${AUTHORITY}/devicecode`, { client_id: id, scope: SCOPE });
  if (!r.ok) {
    throw new AuthError('devicecode', r.json.error_description?.split('\r\n')[0] || `Microsoft rejected the request (HTTP ${r.status}).`);
  }
  const login: DeviceLogin = {
    userCode: r.json.user_code,
    verificationUri: r.json.verification_uri,
    expiresAt: Date.now() + Number(r.json.expires_in) * 1000,
    interval: Number(r.json.interval) || 5,
    message: r.json.message,
  };
  const ticket = { cancelled: false };
  pending = ticket;
  void poll(id, r.json.device_code, login, ticket);
  return login;
}

async function poll(id: string, deviceCode: string, login: DeviceLogin, ticket: { cancelled: boolean }) {
  let interval = login.interval;
  try {
    for (;;) {
      await new Promise((res) => setTimeout(res, interval * 1000));
      if (ticket.cancelled) return;
      if (Date.now() > login.expiresAt) throw new AuthError('expired', 'The sign-in code expired. Start again to get a new code.');
      const t = await form(`${AUTHORITY}/token`, {
        grant_type: 'urn:ietf:params:oauth:grant-type:device_code',
        client_id: id,
        device_code: deviceCode,
      });
      if (ticket.cancelled) return;
      if (t.ok) {
        emit('auth:status', { state: 'verifying', text: 'Microsoft sign-in complete. Verifying Minecraft profile…' });
        const session = await minecraftSession(t.json.access_token);
        const account = store(session, t.json.refresh_token, true);
        emit('auth:status', { state: 'success', account });
        return;
      }
      const err = t.json.error;
      if (err === 'authorization_pending') continue;
      if (err === 'slow_down') {
        interval += 5;
        continue;
      }
      if (err === 'authorization_declined') throw new AuthError('declined', 'Sign-in was declined.');
      if (err === 'expired_token') throw new AuthError('expired', 'The sign-in code expired. Start again to get a new code.');
      throw new AuthError('token', t.json.error_description?.split('\r\n')[0] || `Microsoft sign-in failed (${err || t.status}).`);
    }
  } catch (e: any) {
    if (!ticket.cancelled) emit('auth:status', { state: 'error', code: e.code || 'error', text: e.message });
  } finally {
    if (pending === ticket) pending = null;
  }
}

async function refresh(a: StoredAccount): Promise<StoredAccount> {
  const method = a.method || 'device';
  const id = clientId();
  if ((method === 'device' && !id) || !a.refreshToken) throw new AuthError('expired-session', `Session for ${a.name} expired. Sign in again.`);
  const t =
    method === 'link'
      ? await form(LIVE_TOKEN, { grant_type: 'refresh_token', client_id: LIVE_CLIENT_ID, refresh_token: a.refreshToken, redirect_uri: LIVE_REDIRECT, scope: LIVE_SCOPE })
      : await form(`${AUTHORITY}/token`, { grant_type: 'refresh_token', client_id: id, refresh_token: a.refreshToken, scope: SCOPE });
  if (!t.ok) {
    const d = load();
    const stored = d.accounts.find((x) => x.id === a.id);
    if (stored && t.json.error === 'invalid_grant') {
      stored.needsLogin = true;
      stored.refreshToken = undefined;
      stored.mcToken = undefined;
      save(d);
    }
    throw new AuthError('expired-session', `Session for ${a.name} expired. Sign in again.`);
  }
  const session = await minecraftSession(t.json.access_token, method);
  store(session, t.json.refresh_token || a.refreshToken, false, method);
  return load().accounts.find((x) => x.id === a.id)!;
}

/** Returns a launch-ready session for the active account, refreshing tokens when needed. */
export async function sessionForLaunch(): Promise<{ name: string; uuid: string; accessToken: string; xuid?: string; type: 'msa' }> {
  const d = load();
  let a = d.accounts.find((x) => x.id === d.active);
  if (!a) throw new AuthError('no-account', 'No Microsoft account is signed in. Add one on the Accounts page.');
  if (!a.mcToken || a.mcExpires < Date.now() + 5 * 60_000) a = await refresh(a);
  return { name: a.name, uuid: a.uuid, accessToken: a.mcToken!, xuid: a.xuid, type: 'msa' };
}

/** Re-validates a stored account against Minecraft Services and updates name/skin. */
export async function refreshAccount(id: string): Promise<PublicAccount> {
  const a = load().accounts.find((x) => x.id === id);
  if (!a) throw new Error('Account not found');
  await refresh(a);
  return listAccounts().find((x) => x.id === id)!;
}
