// Dev check: Settings > Controls > Module menu key in the built launcher. Clicks the key field,
// presses M, checks the profile, presses Esc (must cancel), then restores the original key.
//   node scripts/keytest.mjs [screenshot.png]
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const electron = createRequire(import.meta.url)('electron');
const port = 9335;
const child = spawn(electron, ['.', `--remote-debugging-port=${port}`], { cwd: root, stdio: 'ignore' });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let code = 0;
try {
  let wsUrl;
  for (let i = 0; i < 60 && !wsUrl; i++) {
    try {
      wsUrl = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find((t) => t.type === 'page')?.webSocketDebuggerUrl;
    } catch {
      /* not up yet */
    }
    if (!wsUrl) await sleep(500);
  }
  if (!wsUrl) throw new Error('launcher window did not appear');
  const ws = new WebSocket(wsUrl);
  await new Promise((r) => (ws.onopen = r));
  let id = 0;
  const pending = new Map();
  ws.onmessage = (ev) => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) pending.get(m.id)(m.result || m);
  };
  const send = (method, params = {}) => new Promise((res) => (pending.set(++id, res), ws.send(JSON.stringify({ id, method, params }))));
  const js = async (expression) => (await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.value;
  const key = async (code, k) => {
    await send('Input.dispatchKeyEvent', { type: 'keyDown', code, key: k });
    await send('Input.dispatchKeyEvent', { type: 'keyUp', code, key: k });
  };
  // reads the menu key of the active profile of the selected Air installation
  const menuKey = `(async () => { const list = await (async (...a) => (await window.air.invoke(...a)).value)('instances:list'); const s = await (async (...a) => (await window.air.invoke(...a)).value)('settings:get');
    const air = list.find((i) => i.id === s.selectedInstance && i.type === 'air') || list.find((i) => i.type === 'air');
    const pid = await (async (...a) => (await window.air.invoke(...a)).value)('profiles:active', air.id); const p = await (async (...a) => (await window.air.invoke(...a)).value)('profiles:get', air.id, pid);
    return { inst: air.id, pid, menu: p.keybinds?.menu ?? 344 }; })()`;
  await sleep(3500);
  const api = await js(`typeof window.air?.invoke`);
  if (api !== 'function') throw new Error(`renderer api not found (${api})`);
  const before = await js(menuKey);
  console.log(`before: ${before.menu}`);
  await js(`[...document.querySelectorAll('.nav-item')].find((b) => b.getAttribute('aria-label') === 'Settings').click()`);
  await sleep(1200);
  await js(`[...document.querySelectorAll('.tabs button')].find((b) => b.textContent.trim() === 'Controls').click()`);
  await sleep(1200);
  const clicked = await js(`(() => { const btn = (() => { let el = [...document.querySelectorAll('*')].find((e) => e.textContent.trim() === 'Module menu (GUI key)'); while (el && !el.querySelector('button')) el = el.parentElement; return el?.querySelector('button'); })(); btn?.click(); return btn?.textContent || null; })()`);
  await sleep(300);
  const listening = await js(`[...document.querySelectorAll('button')].some((b) => b.textContent.includes('Press a key'))`);
  if (process.argv[2]) {
    const shot = await send('Page.captureScreenshot', { format: 'png' });
    fs.writeFileSync(process.argv[2], Buffer.from(shot.data, 'base64'));
  }
  await key('KeyM', 'm');
  await sleep(800);
  const afterM = await js(menuKey);
  await js(`(() => { (() => { let el = [...document.querySelectorAll('*')].find((e) => e.textContent.trim() === 'Module menu (GUI key)'); while (el && !el.querySelector('button')) el = el.parentElement; return el?.querySelector('button'); })()?.click(); })()`);
  await sleep(300);
  await key('Escape', 'Escape');
  await sleep(800);
  const afterEsc = await js(menuKey);
  const shown = await js(`(() => { return (() => { let el = [...document.querySelectorAll('*')].find((e) => e.textContent.trim() === 'Module menu (GUI key)'); while (el && !el.querySelector('button')) el = el.parentElement; return el?.querySelector('button'); })()?.textContent; })()`);
  // restore
  await js(`(async () => { const p = await (async (...a) => (await window.air.invoke(...a)).value)('profiles:get', '${before.inst}', '${before.pid}'); p.keybinds = { ...(p.keybinds || {}), menu: ${before.menu} }; await (async (...a) => (await window.air.invoke(...a)).value)('profiles:save', '${before.inst}', '${before.pid}', p); })()`);
  const restored = await js(menuKey);
  console.log(`button: "${clicked}" | listening: ${listening} | after M: ${afterM.menu} | after Esc: ${afterEsc.menu} | shown: "${shown}" | restored: ${restored.menu}`);
  const toast = await js(`[...document.querySelectorAll('.toast')].map((t) => t.textContent).join(' / ')`);
  console.log(`toasts: ${toast}`);
  if (!(listening && afterM.menu === 77 && afterEsc.menu === 77 && restored.menu === before.menu)) code = 1;
  console.log(code ? 'FAIL' : 'PASS');
  ws.close();
} catch (e) {
  console.error('FAILED', e.message);
  code = 1;
} finally {
  child.kill();
}
process.exit(code);
