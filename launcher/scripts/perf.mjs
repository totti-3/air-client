// Dev check: starts the built launcher, opens Cosmetics and measures how smooth the
// "Particle auras" and "Kill effects" tabs run (frames per second and slow frames).
//   node scripts/perf.mjs
import { spawn } from 'node:child_process';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const electron = createRequire(import.meta.url)('electron');
const port = 9334;
const child = spawn(electron, ['.', `--remote-debugging-port=${port}`], { cwd: root, stdio: 'ignore' });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function target() {
  for (let i = 0; i < 60; i++) {
    try {
      const page = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find((t) => t.type === 'page');
      if (page) return page.webSocketDebuggerUrl;
    } catch {
      /* not up yet */
    }
    await sleep(500);
  }
  throw new Error('launcher window did not appear');
}

let code = 0;
try {
  const ws = new WebSocket(await target());
  await new Promise((r) => (ws.onopen = r));
  let id = 0;
  const pending = new Map();
  ws.onmessage = (ev) => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) pending.get(m.id)(m.result || m);
  };
  const send = (method, params = {}) => new Promise((res) => (pending.set(++id, res), ws.send(JSON.stringify({ id, method, params }))));
  const evalJs = async (expression) => (await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.value;
  // frames over 4 s, and how many took longer than 25 ms (visible stutter)
  const measure = `new Promise((done) => { let n = 0, slow = 0, last = performance.now(); const start = last;
    const f = (t) => { n++; if (t - last > 25) slow++; last = t; if (t - start < 4000) requestAnimationFrame(f); else done({ fps: Math.round(n / ((t - start) / 1000)), slow }); };
    requestAnimationFrame(f); })`;
  await sleep(3500);
  await evalJs(`[...document.querySelectorAll('.nav-item')].find((b) => b.getAttribute('aria-label') === 'Settings').click()`);
  await sleep(3000);
  const base = await evalJs(measure);
  console.log(`Settings (no previews): ${base.fps} fps, ${base.slow} slow frames`);
  await evalJs(`[...document.querySelectorAll('.nav-item')].find((b) => b.getAttribute('aria-label') === 'Cosmetics' || b.textContent.trim() === 'Cosmetics').click()`);
  await sleep(1500);
  for (const tab of ['Particle auras', 'Kill effects']) {
    await evalJs(`[...document.querySelectorAll('.tabs button')].find((b) => b.textContent.trim() === '${tab}')?.click()`);
    await sleep(3000);
    const cards = await evalJs(`document.querySelectorAll('canvas.fx-preview').length`);
    if (process.env.PROFILE && tab === 'Kill effects') { await send('Profiler.enable'); await send('Profiler.start'); }
    const r = await evalJs(measure);
    if (process.env.PROFILE && tab === 'Kill effects') {
      const prof = (await send('Profiler.stop')).profile;
      const self = new Map(); const dt = prof.timeDeltas; const byId = new Map(prof.nodes.map((n) => [n.id, n]));
      prof.samples.forEach((sid, i) => { const n = byId.get(sid); const k = n.callFrame.functionName + ' ' + (n.callFrame.url.split('/').pop()) + ':' + n.callFrame.lineNumber; self.set(k, (self.get(k) || 0) + (dt[i] || 0)); });
      console.log([...self.entries()].sort((a, b) => b[1] - a[1]).slice(0, 12).map(([k, v]) => (v / 1000).toFixed(0) + ' ms ' + k).join(' | '));
    }
    console.log(`${tab}: ${r.fps} fps, ${r.slow} slow frames, ${cards} previews`);
  }
  ws.close();
} catch (e) {
  console.error('FAILED', e.message);
  code = 1;
} finally {
  child.kill();
}
process.exit(code);
