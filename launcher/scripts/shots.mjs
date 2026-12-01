// Dev check: starts the built launcher, walks through its pages over the Chrome
// DevTools protocol and saves a screenshot of each.   node scripts/shots.mjs [outDir]
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..');
const out = path.resolve(process.argv[2] || path.join(root, 'dist', 'shots'));
fs.mkdirSync(out, { recursive: true });
const electron = createRequire(import.meta.url)('electron');
const port = 9333;
// AIR_EXE=<path to a packaged Air Client.exe> checks the packaged build instead of the dev build
const exe = process.env.AIR_EXE;
const child = spawn(exe || electron, exe ? [`--remote-debugging-port=${port}`] : ['.', `--remote-debugging-port=${port}`], { cwd: root, env: { ...process.env }, stdio: 'ignore' });

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function target() {
  for (let i = 0; i < 60; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
      const page = list.find((t) => t.type === 'page');
      if (page) return page.webSocketDebuggerUrl;
    } catch {
      /* not up yet */
    }
    await sleep(500);
  }
  throw new Error('launcher window did not appear');
}

let failed = false;
try {
  const ws = new WebSocket(await target());
  await new Promise((r) => (ws.onopen = r));
  let id = 0;
  const pending = new Map();
  const errors = [];
  ws.onmessage = (ev) => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) pending.get(m.id)(m.result || m);
    if (m.method === 'Runtime.exceptionThrown') errors.push(m.params.exceptionDetails.exception?.description || m.params.exceptionDetails.text);
    if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') errors.push(m.params.args.map((a) => a.value || a.description).join(' '));
  };
  // a closed or hidden window must fail the run, not hang it
  const send = (method, params = {}) =>
    new Promise((res, rej) => {
      const timer = setTimeout(() => rej(new Error(`no answer to ${method} - was the launcher window closed?`)), 20000);
      pending.set(++id, (v) => (clearTimeout(timer), res(v)));
      ws.send(JSON.stringify({ id, method, params }));
    });
  const evalJs = async (expression) => (await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.value;
  const shot = async (name) => {
    const r = await send('Page.captureScreenshot', { format: 'png' });
    fs.writeFileSync(path.join(out, `${name}.png`), Buffer.from(r.data, 'base64'));
  };
  await send('Runtime.enable');
  await sleep(3500);
  const pages = await evalJs(`[...document.querySelectorAll('.nav-item')].map(b => b.textContent.trim())`);
  if (!pages?.length) throw new Error('navigation did not render');
  const only = process.env.AIR_SHOT_ONLY; // e.g. "Accounts" to visit a single page
  for (let i = 0; i < pages.length; i++) {
    if (only && pages[i] !== only) continue;
    await evalJs(`document.querySelectorAll('.nav-item')[${i}].click()`);
    await sleep(i === 0 || /Modrinth/.test(pages[i]) ? 3500 : 1600);
    await shot(`${String(i + 1).padStart(2, '0')}-${pages[i].toLowerCase().replace(/\W+/g, '-')}`);
    const extra = process.env.AIR_SHOT_STEPS ? JSON.parse(process.env.AIR_SHOT_STEPS)[pages[i]] : null;
    for (const [n, js] of Object.entries(extra || {})) {
      await evalJs(js);
      await sleep(1800);
      await shot(`${String(i + 1).padStart(2, '0')}-${pages[i].toLowerCase().replace(/\W+/g, '-')}-${n}`);
      await evalJs(`document.querySelector('.modal-head .btn')?.click()`);
      await sleep(300);
    }
  }
  console.log(`pages: ${pages.join(', ')}`);
  console.log(errors.length ? `console errors (${errors.length}):\n${[...new Set(errors)].slice(0, 12).join('\n')}` : 'no console errors');
  failed = errors.length > 0;
  ws.close();
} catch (e) {
  console.error('FAILED', e.message);
  failed = true;
} finally {
  child.kill();
}
process.exit(failed ? 1 : 0);
