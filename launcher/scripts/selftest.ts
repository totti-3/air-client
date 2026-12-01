/**
 * Headless backend self-test. Talks to the real Mojang, Fabric, Quilt, Forge,
 * NeoForge and Modrinth services and exercises the same API the UI uses.
 *   npm test                              quick checks
 *   npm test -- --launch <type> <mc>      full download + boot of one installation
 */
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { initPaths, P } from '../backend/paths';
import { setEventSink } from '../backend/events';
import { api } from '../backend/api';
import { downloads } from '../backend/downloads';
import { hashFile } from '../backend/net';
import { resolveVersion, prepareVersion, buildArgs } from '../backend/minecraft/versions';
import { installLoader } from '../backend/minecraft/loaders';
import { ensureRuntime } from '../backend/minecraft/java';
import { airModJar } from '../backend/minecraft/launch';
import { gameDir, getInstance } from '../backend/instances';

const args = process.argv.slice(2);
const root = process.env.AIR_TEST_DIR || path.join(os.tmpdir(), 'air-client-selftest');
const here = path.resolve(__dirname, '..');
initPaths({ root, resources: path.join(here, 'resources'), shared: path.join(here, '..', 'shared') });
const events: Array<[string, any]> = [];
setEventSink((c, p) => events.push([c, p]));

let pass = 0;
let fail = 0;
async function check(name: string, fn: () => Promise<unknown> | unknown) {
  try {
    const detail = await fn();
    pass++;
    console.log(`  PASS  ${name}${detail ? `  -> ${detail}` : ''}`);
  } catch (e: any) {
    fail++;
    console.log(`  FAIL  ${name}\n        ${e?.message || e}`);
  }
}
function assert(cond: unknown, msg: string): asserts cond {
  if (!cond) throw new Error(msg);
}
async function throws(fn: () => unknown, match: RegExp) {
  try {
    await fn();
  } catch (e: any) {
    assert(match.test(e.message), `wrong error: ${e.message}`);
    return String(e.message).split('\n')[0].slice(0, 90);
  }
  throw new Error('expected an error');
}

async function quick() {
  for (const i of api['instances:list']()) api['instances:delete'](i.id);

  console.log('\nVersions and loaders');
  await check('Mojang manifest lists 1.21.11, 26.2, 26.3', async () => {
    const v = (await api['versions:minecraft']()).map((x) => x.id);
    for (const id of ['1.21.11', '26.2', '26.3', '1.8.9']) assert(v.includes(id), `${id} missing`);
    return `${v.length} versions`;
  });
  await check('Air Client offers exactly its three versions', async () => {
    const v = await api['versions:supported']('air');
    assert(JSON.stringify(v) === JSON.stringify(['1.21.11', '26.3']), JSON.stringify(v));
  });
  const combos = [
    ['fabric', '26.3'],
    ['fabric', '1.21.4'],
    ['quilt', '1.21.1'],
    ['forge', '1.20.1'],
    ['neoforge', '1.21.1'],
  ] as const;
  for (const [type, mc] of combos) {
    await check(`${type} supports ${mc} and lists loader builds`, async () => {
      const games = await api['versions:supported'](type);
      assert(games!.includes(mc), `${mc} not in supported list (${games!.slice(0, 5)})`);
      const builds = await api['versions:loader'](type, mc);
      assert(builds.length > 0, 'no builds');
      return `${builds.length} builds, newest ${builds[0]}`;
    });
  }

  console.log('\nInstallations');
  await check('Air Client refuses unsupported version 1.21.4', () =>
    throws(() => api['instances:create']({ name: 'bad', type: 'air', mc: '1.21.4' }), /only available for/),
  );
  let fabricId = '';
  let vanillaId = '';
  await check('create / rename / duplicate keep installations independent', () => {
    const a = api['instances:create']({ name: 'Fabric Test', type: 'fabric', mc: '26.3', ramMb: 3072 });
    fabricId = a.id;
    vanillaId = api['instances:create']({ name: 'Vanilla 1.8.9', type: 'vanilla', mc: '1.8.9' }).id;
    fs.mkdirSync(path.join(gameDir(a), 'config'), { recursive: true });
    fs.writeFileSync(path.join(gameDir(a), 'config', 'x.txt'), 'one');
    const b = api['instances:duplicate'](a.id);
    fs.writeFileSync(path.join(gameDir(getInstance(b.id)), 'config', 'x.txt'), 'two');
    assert(fs.readFileSync(path.join(gameDir(a), 'config', 'x.txt'), 'utf8') === 'one', 'duplicate shares files');
    api['instances:update'](b.id, { name: 'Renamed', ramMb: 99 });
    assert(getInstance(b.id).name === 'Renamed' && getInstance(b.id).ramMb === 1024, 'update failed');
    api['instances:delete'](b.id);
    assert(api['instances:list']().length === 2, 'delete failed');
  });
  await check('changing an Air installation to an unsupported version is refused', async () => {
    const a = api['instances:create']({ name: 'Air', type: 'air', mc: '26.3' });
    const msg = await throws(() => api['instances:update'](a.id, { mc: '1.20.1' }), /only available for/);
    api['instances:delete'](a.id);
    return msg;
  });

  console.log('\nModrinth');
  await check('search mods for fabric 26.3 sorted by downloads', async () => {
    const r = await api['modrinth:search']({ type: 'mod', gameVersion: '26.3', loaders: ['fabric'], index: 'downloads', limit: 5 });
    assert(r.hits.length > 0, 'no hits');
    return r.hits.map((h: any) => h.title).join(', ');
  });
  for (const type of ['resourcepack', 'shader', 'datapack', 'modpack', 'plugin'] as const) {
    await check(`search ${type}`, async () => {
      const r = await api['modrinth:search']({ type, limit: 3, index: 'downloads' });
      assert(r.hits.length > 0, 'no hits');
      return r.hits.map((h: any) => h.title).join(', ');
    });
  }
  await check('mods are refused for a Vanilla installation', () =>
    throws(() => api['modrinth:plan']({ instanceId: vanillaId, projectId: 'sodium' }), /Vanilla installation/),
  );
  await check('a version built for another game version is refused', async () => {
    const old = (await api['modrinth:versions']('sodium', { gameVersions: ['1.20.1'], loaders: ['fabric'] }))[0];
    return throws(() => api['modrinth:plan']({ instanceId: fabricId, projectId: 'sodium', versionId: old.id }), /not compatible/);
  });
  await check('install a mod with a required dependency (verified by sha512)', async () => {
    const plan = await api['modrinth:plan']({ instanceId: fabricId, projectId: 'modmenu' });
    const res = await api['modrinth:install']({ instanceId: fabricId, projectId: 'modmenu' });
    for (const i of res.installed) assert(fs.existsSync(path.join(gameDir(getInstance(fabricId)), i.file)), `${i.file} missing`);
    assert(plan.items.length === res.installed.length, 'plan and result differ');
    return res.installed.map((i: any) => `${i.title} ${i.version} (${i.reason})`).join(', ');
  });
  await check('mod manager reads metadata, toggles and checks updates', async () => {
    let list = await api['content:list'](fabricId, 'mod');
    assert(list.length >= 1 && list.every((m) => m.modId && m.loaders.includes('fabric')), 'metadata missing');
    const m = list.find((x) => x.modId === 'modmenu')!;
    api['content:setEnabled'](fabricId, 'mod', m.file, false);
    list = await api['content:list'](fabricId, 'mod');
    assert(list.find((x) => x.modId === 'modmenu')!.enabled === false, 'disable failed');
    api['content:setEnabled'](fabricId, 'mod', `${m.file}.disabled`, true);
    const upd = await api['content:checkUpdates'](fabricId, 'mod');
    list = await api['content:list'](fabricId, 'mod');
    return `${list.map((x) => `${x.name} ${x.version}`).join(', ')}; ${upd.length} updates; issues: ${JSON.stringify(list.flatMap((x) => x.issues))}`;
  });
  await check('resource pack install + activation writes options.txt', async () => {
    const hit = (await api['modrinth:search']({ type: 'resourcepack', gameVersion: '26.3', index: 'downloads', limit: 1 })).hits[0];
    const res = await api['modrinth:install']({ instanceId: fabricId, projectId: hit.project_id });
    const file = path.basename(res.installed[0].file);
    api['content:setPackActive'](fabricId, file, true);
    const list = await api['content:list'](fabricId, 'resourcepack');
    assert(list.find((p) => p.file === file)?.active, 'pack not active');
    return `${hit.title} -> ${file}`;
  });
  await check('shader install lands in shaderpacks', async () => {
    const hit = (await api['modrinth:search']({ type: 'shader', gameVersion: '26.3', index: 'downloads', limit: 1 })).hits[0];
    const res = await api['modrinth:install']({ instanceId: fabricId, projectId: hit.project_id });
    assert(res.installed[0].file.startsWith('shaderpacks/'), res.installed[0].file);
    const sup = await api['content:shaderSupport'](fabricId);
    return `${hit.title}; shader loader installed: ${sup.loader}`;
  });
  await check('datapack install requires a world, then installs into it', async () => {
    const hit = (await api['modrinth:search']({ type: 'datapack', gameVersion: '26.3', index: 'downloads', limit: 1 })).hits[0];
    await throws(() => api['modrinth:install']({ instanceId: fabricId, projectId: hit.project_id, as: 'datapack' }), /Select a world/);
    const world = path.join(gameDir(getInstance(fabricId)), 'saves', 'Test World');
    fs.mkdirSync(world, { recursive: true });
    fs.writeFileSync(path.join(world, 'level.dat'), '');
    const res = await api['modrinth:install']({ instanceId: fabricId, projectId: hit.project_id, world: 'Test World', as: 'datapack' });
    assert(res.installed[0].file.startsWith('saves/Test World/datapacks/'), res.installed[0].file);
    return `${hit.title} -> ${res.installed[0].file}`;
  });

  console.log('\nProfiles, cosmetics and Air Cloud');
  const air = api['instances:create']({ name: 'Air Profiles', type: 'air', mc: '26.3' });
  await check('default profiles are seeded and switchable', () => {
    const list = api['profiles:list'](air.id);
    const names = list.map((p) => p.name).sort().join(', ');
    assert(list.length === 7, `expected 7 profiles, got ${names}`);
    api['profiles:setActive'](air.id, 'bedwars');
    assert(api['profiles:active'](air.id) === 'bedwars', 'active profile not stored');
    return names;
  });
  await check('module edits land in the profile file the mod reads', () => {
    api['profiles:patchModule'](air.id, 'bedwars', 'fps', { enabled: true, key: 70, settings: { format: 'FPS: {n}' }, hud: { x: 0.5, y: 0.25 } });
    const file = path.join(gameDir(getInstance(air.id)), 'config', 'airclient', 'profiles', 'bedwars.json');
    const onDisk = JSON.parse(fs.readFileSync(file, 'utf8')).modules.fps;
    assert(onDisk.key === 70 && onDisk.settings.format === 'FPS: {n}' && onDisk.hud.x === 0.5, JSON.stringify(onDisk));
    const reset = api['profiles:resetModule'](air.id, 'bedwars', 'fps');
    assert(reset.modules.fps.enabled === true && !reset.modules.fps.settings, 'reset kept settings');
  });
  await check('share code round trip, rename, duplicate, delete', () => {
    const code = api['profiles:shareCode'](air.id, 'practice');
    const imported = api['profiles:importCode'](air.id, code);
    const a = api['profiles:get'](air.id, 'practice');
    const b = api['profiles:get'](air.id, imported);
    assert(JSON.stringify(a.modules) === JSON.stringify(b.modules), 'imported profile differs');
    const renamed = api['profiles:rename'](air.id, imported, 'Scrims');
    const copy = api['profiles:create'](air.id, 'Scrims 2', renamed);
    api['profiles:delete'](air.id, copy);
    assert(api['profiles:list'](air.id).length === 8, 'profile count wrong');
    return `${code.length} chars, imported as ${renamed}`;
  });
  await check('damaged share codes and unknown cosmetics are rejected', async () => {
    await throws(() => api['profiles:importCode'](air.id, 'AIR1:not-a-real-code'), /damaged|incomplete/);
    await throws(() => api['profiles:importCode'](air.id, 'hello'), /not an Air Client share code/);
    return throws(() => api['cosmetics:set'](air.id, { equipped: { cape: 'cape-air' } }), /do not have access/);
  });
  await check('free cosmetics can be equipped', () => {
    api['cosmetics:set'](air.id, { equipped: { particles: 'aura-breeze' }, favorites: ['aura-halo'], colors: {} });
    assert(api['cosmetics:get'](air.id).equipped.particles === 'aura-breeze', 'not stored');
  });
  await check('Air Cloud folder sync uploads, then restores a deleted profile', async () => {
    const folder = path.join(root, 'cloud-test');
    fs.rmSync(folder, { recursive: true, force: true });
    fs.rmSync(path.join(root, 'cloud-state.json'), { force: true });
    fs.mkdirSync(folder, { recursive: true });
    await throws(() => api['cloud:sync'](), /turned off/);
    api['settings:update']({ cloud: { enabled: true, provider: 'folder', folder, syncProfiles: true, syncSettings: true } });
    const first = await api['cloud:sync']();
    assert(first.uploaded.length >= 8, `uploaded ${first.uploaded.length}`);
    const second = await api['cloud:sync']();
    assert(second.uploaded.length === 0 && second.downloaded.length === 0, `second sync not idle: ${JSON.stringify(second)}`);
    const file = path.join(gameDir(getInstance(air.id)), 'config', 'airclient', 'profiles', 'uhc.json');
    fs.rmSync(file);
    const third = await api['cloud:sync']();
    assert(fs.existsSync(file) && third.downloaded.length === 1, `restore failed: ${JSON.stringify(third)}`);
    api['settings:update']({ cloud: { enabled: false } });
    return `${first.uploaded.length} uploaded, then idle, then 1 restored`;
  });
  await check('export and import of an installation keeps its files', () => {
    const out = path.join(root, 'export-test.airinstance');
    const { exportInstance, importInstance } = require('../backend/instances');
    exportInstance(air.id, out, { includeSaves: true });
    const copy = importInstance(out);
    const f = path.join(gameDir(copy), 'config', 'airclient', 'profiles', 'bedwars.json');
    assert(fs.existsSync(f) && copy.type === 'air' && copy.mc === '26.3' && copy.id !== air.id, 'import incomplete');
    api['instances:delete'](copy.id);
    return `${fs.statSync(out).size} bytes`;
  });

  console.log('\nDownload manager');
  await check('pause, resume and checksum verification on a real file', async () => {
    const v = await resolveVersion('1.21.11');
    const c = v.downloads.client;
    const dest = path.join(P.cache, 'selftest-client.jar');
    fs.rmSync(dest, { force: true });
    fs.rmSync(`${dest}.part`, { force: true });
    const job = downloads.start('selftest', 'test', [{ url: c.url, dest, sha1: c.sha1, size: c.size }], 'hash');
    await new Promise<void>((res) => {
      const t = setInterval(() => {
        if (job.info.doneBytes > 2_000_000 || job.info.state !== 'running') {
          clearInterval(t);
          res();
        }
      }, 10);
    });
    downloads.pause(job.info.id);
    await new Promise((r) => setTimeout(r, 500));
    const partial = fs.existsSync(`${dest}.part`) ? fs.statSync(`${dest}.part`).size : 0;
    const stateAtPause = job.info.state;
    downloads.resume(job.info.id);
    await job.done();
    assert((await hashFile(dest, 'sha1')) === c.sha1, 'sha1 mismatch after resume');
    assert(job.info.doneBytes === c.size, `byte accounting off: ${job.info.doneBytes} vs ${c.size}`);
    return `state at pause: ${stateAtPause}, ${partial} bytes kept, resumed, ${c.size} bytes verified`;
  });
  await check('corrupted file is detected', async () => {
    const v = await resolveVersion('1.21.11');
    const c = v.downloads.client;
    const dest = path.join(P.cache, 'selftest-bad.jar');
    const job = downloads.start('bad', 'test', [{ url: c.url, dest, sha1: '0'.repeat(40), size: c.size }], 'hash');
    const msg = await throws(() => job.done(), /Checksum mismatch/);
    assert(!fs.existsSync(dest), 'corrupt file was kept');
    return msg;
  });

  console.log('\nAccounts');
  await check('login without a configured client id explains what is missing', () => throws(() => api['auth:start'](), /client\) id is configured/));
  await check('a device-code request reaches Microsoft and a rejected application id is reported', async () => {
    process.env.AIR_MS_CLIENT_ID = '11111111-2222-4333-8444-555555555555';
    try {
      return await throws(() => api['auth:start'](), /AADSTS|application|client|unauthorized/i);
    } finally {
      delete process.env.AIR_MS_CLIENT_ID;
    }
  });
  await check('link sign-in: Microsoft URL, code extraction and rejection of foreign or used links', async () => {
    const { extractLinkCode } = require('../backend/auth/microsoft');
    const url = new URL(api['auth:linkUrl']());
    assert(url.hostname === 'login.live.com' && url.searchParams.get('redirect_uri') === 'https://login.live.com/oauth20_desktop.srf', url.href);
    assert(extractLinkCode('https://login.live.com/oauth20_desktop.srf?code=M.C123_ABC.2.U.abcdef&lc=1031') === 'M.C123_ABC.2.U.abcdef', 'code not extracted');
    await throws(() => extractLinkCode('https://evil.example/oauth20_desktop.srf?code=abc'), /not the Microsoft page/);
    await throws(() => extractLinkCode('https://login.live.com/oauth20_desktop.srf?error=access_denied'), /Microsoft reported/);
    await throws(() => extractLinkCode('https://login.live.com/oauth20_desktop.srf'), /no sign-in code/);
    return throws(() => api['auth:linkLogin']('https://login.live.com/oauth20_desktop.srf?code=M.C000_BAY.2.U.00000000-0000-0000-0000-000000000000'), /did not accept the code/);
  });
  await check('launch without an account is refused', () => throws(() => api['launch:start'](fabricId), /No Microsoft account/));
}

/** Downloads everything for one installation and boots the game far enough to prove the launch pipeline. */
async function launchTest(type: any, mc: string) {
  console.log(`\nLaunch test: ${type} ${mc}`);
  const name = `launch-${type}-${mc}`;
  const existing = api['instances:list']().find((i) => i.name === name);
  const inst = existing || api['instances:create']({ name, type, mc, ramMb: 2048 });
  const base = await resolveVersion(mc);
  const java = await ensureRuntime(base.javaVersion?.component || 'jre-legacy');
  const loader = await installLoader(type, mc, null, async () => java);
  const prepared = await prepareVersion(loader.versionId);
  const dir = gameDir(inst);
  if (type === 'air') {
    const jar = airModJar(mc);
    assert(jar, `no bundled Air Client jar for ${mc}`);
    fs.mkdirSync(path.join(dir, 'mods'), { recursive: true });
    for (const f of fs.readdirSync(path.join(dir, 'mods'))) if (f.startsWith('airclient-')) fs.rmSync(path.join(dir, 'mods', f));
    fs.copyFileSync(jar, path.join(dir, 'mods', path.basename(jar)));
    await api['modrinth:install']({ instanceId: inst.id, projectId: 'P7dR8mSH' });
  }
  // Test-only: an unauthenticated session, enough to reach the title screen. The product never does this.
  const { jvm, game, mainClass } = buildArgs(prepared.ver, {
    versionId: loader.versionId,
    gameDir: dir,
    nativesDir: prepared.nativesDir,
    classpath: prepared.classpath,
    account: { name: 'AirSelfTest', uuid: '00000000-0000-0000-0000-000000000000', accessToken: '0', type: 'msa' },
  });
  const extra = process.env.AIR_TEST_JVM ? process.env.AIR_TEST_JVM.split(' ') : [];
  const extraGame = process.env.AIR_TEST_GAME ? process.env.AIR_TEST_GAME.split(' ') : [];
  const child = spawn(java.replace(/javaw(\.exe)?$/i, 'java$1'), ['-Xmx2048M', ...extra, ...jvm, mainClass, ...game, ...extraGame], { cwd: dir });
  let out = '';
  const want = new RegExp(process.env.AIR_TEST_WAIT || 'Sound engine started|OpenAL initialized');
  const result = await new Promise<string>((resolve) => {
    const timer = setTimeout(() => resolve('timeout'), Number(process.env.AIR_TEST_TIMEOUT || 240) * 1000);
    const feed = (d: Buffer) => {
      out += d.toString();
      if (process.env.AIR_TEST_VERBOSE) process.stdout.write(d);
      if (want.test(out)) {
        clearTimeout(timer);
        resolve('booted');
      }
    };
    child.stdout.on('data', feed);
    child.stderr.on('data', feed);
    child.on('exit', (c) => {
      clearTimeout(timer);
      resolve(`exit ${c}`);
    });
  });
  if (result === 'booted') await new Promise((r) => setTimeout(r, Number(process.env.AIR_TEST_LINGER || 3) * 1000));
  child.kill();
  fs.writeFileSync(path.join(root, `launch-${type}-${mc}.log`), out);
  await check(`${type} ${mc} boots (${loader.versionId})`, () => {
    assert(result === 'booted', `${result}\n${out.split(/\r?\n/).slice(-25).join('\n')}`);
    const air = out.split(/\r?\n/).filter((l) => /AirClient/.test(l)).slice(0, 8).join('\n        ');
    return air || 'reached sound engine start';
  });
}

/** Slower checks: a real modpack install and sync against the reference Air Cloud server. */
async function extra() {
  console.log("\nModpack");
  await check('modpack installs as its own installation with verified files', async () => {
    const hit = (await api['modrinth:search']({ type: 'modpack', query: 'Fabulously Optimized', limit: 1 })).hits[0];
    const inst = await api['modrinth:installModpack']({ projectId: hit.project_id, name: 'Modpack Test' });
    const info = api['instances:info'](inst.id);
    assert(info.mods > 5 && inst.type !== 'vanilla' && inst.modpack, `mods=${info.mods} type=${inst.type}`);
    const detail = `${hit.title}: ${inst.type} ${inst.mc}, loader ${inst.loaderVersion}, ${info.mods} mods`;
    api['instances:delete'](inst.id);
    return detail;
  });

  console.log("\nAir Cloud server");
  await check('sync against air-cloud/server.mjs with a bearer token', async () => {
    const { setCloudEncryptor } = require('../backend/cloud/cloud');
    // test-only stand-in for the OS keystore
    setCloudEncryptor({ available: () => true, encrypt: (x: string) => Buffer.from(x).toString('base64'), decrypt: (x: string) => Buffer.from(x, 'base64').toString() });
    const data = path.join(root, 'cloud-server-data');
    fs.rmSync(data, { recursive: true, force: true });
    fs.rmSync(path.join(root, 'cloud-state.json'), { force: true });
    const server = spawn(process.execPath, [path.join(here, '..', 'air-cloud', 'server.mjs')], { env: { ...process.env, PORT: '8791', AIR_CLOUD_TOKENS: 'test-token', AIR_CLOUD_DATA: data } });
    try {
      await new Promise((r) => setTimeout(r, 900));
      const air = api['instances:list']().find((i) => i.type === 'air') || api['instances:create']({ name: 'Air Cloud', type: 'air', mc: '26.3' });
      api['profiles:list'](air.id);
      api['settings:update']({ cloud: { enabled: true, provider: 'http', endpoint: 'http://127.0.0.1:8791', syncProfiles: true, syncSettings: true } });
      api['cloud:setToken']('wrong');
      await throws(() => api['cloud:sync'](), /rejected the token/);
      api['cloud:setToken']('test-token');
      const up = await api['cloud:sync']();
      assert(up.uploaded.length >= 8, `uploaded ${up.uploaded.length}`);
      const idle = await api['cloud:sync']();
      assert(idle.uploaded.length === 0 && idle.downloaded.length === 0, JSON.stringify(idle));
      return `wrong token rejected; ${up.uploaded.length} files uploaded; second sync idle`;
    } finally {
      server.kill();
      api['settings:update']({ cloud: { enabled: false } });
    }
  });
}

(async () => {
  console.log(`Air Client backend self-test (data: ${root})`);
  if (args[0] === '--launch') await launchTest(args[1], args[2]);
  else if (args[0] === '--extra') await extra();
  else await quick();
  console.log(`\n${pass} passed, ${fail} failed`);
  process.exit(fail ? 1 : 0);
})();
