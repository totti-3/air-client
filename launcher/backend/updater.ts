import path from 'node:path';
import { P } from './paths';
import { APP_VERSION, getJson } from './net';
import { getSettings } from './settings';
import { downloads } from './downloads';

/**
 * Launcher self-update. The update feed is a small JSON document:
 *   { "version": "0.2.0", "notes": "…", "url": "https://…/AirClient-0.2.0.exe", "sha256": "…" }
 * The download is verified against sha256 before it is ever executed. User
 * data lives outside the application directory, so updates never touch
 * installations, accounts, profiles or settings.
 */
export interface UpdateCheck {
  configured: boolean;
  current: string;
  latest?: string;
  available: boolean;
  notes?: string;
  url?: string;
  sha256?: string;
}

function newer(a: string, b: string): boolean {
  const pa = a.split(/[.-]/).map((n) => parseInt(n, 10) || 0);
  const pb = b.split(/[.-]/).map((n) => parseInt(n, 10) || 0);
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
    if ((pa[i] || 0) !== (pb[i] || 0)) return (pa[i] || 0) > (pb[i] || 0);
  }
  return false;
}

export async function checkForUpdate(): Promise<UpdateCheck> {
  const feed = getSettings().general.updateFeedUrl.trim();
  if (!feed) return { configured: false, current: APP_VERSION, available: false };
  if (!/^https:\/\//i.test(feed)) throw new Error('The update feed must use https://');
  const j = await getJson(feed);
  if (typeof j.version !== 'string' || typeof j.url !== 'string' || !/^[a-f0-9]{64}$/i.test(j.sha256 || '')) {
    throw new Error('The update feed is malformed (version, url and sha256 are required).');
  }
  return { configured: true, current: APP_VERSION, latest: j.version, available: newer(j.version, APP_VERSION), notes: j.notes, url: j.url, sha256: j.sha256 };
}

/** Downloads and verifies the update; returns the path of the verified installer. */
export async function downloadUpdate(): Promise<string> {
  const u = await checkForUpdate();
  if (!u.available || !u.url || !u.sha256) throw new Error('No update available.');
  if (!/^https:\/\//i.test(u.url)) throw new Error('Update downloads must use https://');
  const name = path.basename(new URL(u.url).pathname) || `AirClient-${u.latest}.exe`;
  const dest = path.join(P.cache, 'updates', name);
  await downloads.start(`Air Client ${u.latest}`, 'update', [{ url: u.url, dest, sha256: u.sha256 }], 'hash').done();
  return dest;
}
