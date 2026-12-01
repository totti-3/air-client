import fs from 'node:fs';
import path from 'node:path';
import { ChildProcess, spawn } from 'node:child_process';
import { P } from '../paths';
import { emit } from '../events';
import { getSettings, updateSettings } from '../settings';
import { Instance, gameDir, getInstance, markPlayed, updateInstance } from '../instances';
import { AIR_SUPPORTED_VERSIONS, installLoader, isAirSupported } from './loaders';
import { buildArgs, prepareVersion, resolveVersion } from './versions';
import { checkJava, ensureRuntime } from './java';
import { sessionForLaunch } from '../auth/microsoft';
import { hashFile, VerifyMode } from '../net';
import * as modrinth from '../modrinth/api';
import { installProject, readIndex } from '../modrinth/install';
import { ensureProfiles } from '../profiles/profiles';

interface Running {
  child: ChildProcess;
  startedAt: number;
}

const running = new Map<string, Running>();
const preparing = new Set<string>();

export function runningInstances(): string[] {
  return [...running.keys()];
}

function status(instanceId: string, text: string) {
  emit('launch:status', { instanceId, text });
}

function log(instanceId: string, line: string) {
  emit('launch:log', { instanceId, line });
}

/** Path of the bundled Air Client mod jar for a Minecraft version, or null when this build does not ship one. */
export function airModJar(mc: string): string | null {
  const file = path.join(P.resources, 'airclient', `airclient-${mc}.jar`);
  return fs.existsSync(file) ? file : null;
}

export function airAvailability(): Record<string, boolean> {
  return Object.fromEntries(AIR_SUPPORTED_VERSIONS.map((v) => [v, airModJar(v) !== null]));
}

/**
 * Puts the Air Client mod (and Fabric API, which it requires) into an Air
 * installation. Refuses unsupported versions and never touches non-Air
 * installations.
 */
async function ensureAirMod(inst: Instance) {
  if (!isAirSupported(inst.mc)) {
    throw new Error(`Air Client does not support Minecraft ${inst.mc}. Supported versions: ${AIR_SUPPORTED_VERSIONS.join(', ')}.`);
  }
  const jar = airModJar(inst.mc);
  if (!jar) {
    throw new Error(
      `This launcher build does not include the Air Client mod for Minecraft ${inst.mc}. Build it with minecraft-client/build-all and copy the jar to launcher/resources/airclient.`,
    );
  }
  const mods = path.join(gameDir(inst), 'mods');
  fs.mkdirSync(mods, { recursive: true });
  const target = path.join(mods, path.basename(jar));
  for (const f of fs.readdirSync(mods)) {
    if (/^airclient-.*\.jar(\.disabled)?$/.test(f) && f !== path.basename(jar)) fs.rmSync(path.join(mods, f), { force: true });
  }
  if (!fs.existsSync(target) || (await hashFile(target, 'sha1')) !== (await hashFile(jar, 'sha1'))) fs.copyFileSync(jar, target);

  const index = readIndex(inst);
  const hasFabricApi = Object.entries(index).some(([rel, r]) => r.projectId === FABRIC_API && fs.existsSync(path.join(gameDir(inst), rel)));
  if (!hasFabricApi) {
    status(inst.id, 'Installing Fabric API…');
    await installProject({ instanceId: inst.id, projectId: FABRIC_API });
  }
  ensureProfiles(inst);
}

const FABRIC_API = 'P7dR8mSH';

async function resolveJava(inst: Instance, ver: any, verify: VerifyMode): Promise<string> {
  const custom = inst.java || getSettings().advanced.defaultJava;
  if (custom) {
    const info = await checkJava(custom);
    if (!info) throw new Error(`The selected Java installation was not found or does not start: ${custom}`);
    const need = ver.javaVersion?.majorVersion;
    if (need && info.major < need) {
      throw new Error(`Minecraft ${inst.mc} needs Java ${need} or newer, but the selected Java is ${info.version}.`);
    }
    return custom;
  }
  status(inst.id, 'Checking Java runtime…');
  return ensureRuntime(ver.javaVersion?.component || 'jre-legacy', verify);
}

function splitArgs(s: string): string[] {
  const out: string[] = [];
  const re = /"([^"]*)"|'([^']*)'|(\S+)/g;
  let m: RegExpExecArray | null;
  while ((m = re.exec(s))) out.push(m[1] ?? m[2] ?? m[3]);
  return out;
}

async function prepare(inst: Instance, verify: VerifyMode) {
  status(inst.id, 'Resolving version…');
  const base = await resolveVersion(inst.mc);
  const javaOnce = (() => {
    let p: Promise<string> | null = null;
    return () => (p ??= resolveJava(inst, base, verify));
  })();
  status(inst.id, inst.type === 'vanilla' ? 'Preparing Minecraft…' : 'Installing mod loader…');
  const loader = await installLoader(inst.type, inst.mc, inst.loaderVersion, javaOnce);
  if (inst.resolvedVersionId !== loader.versionId) updateInstance(inst.id, { resolvedVersionId: loader.versionId });
  status(inst.id, 'Downloading game files…');
  const prepared = await prepareVersion(loader.versionId, verify);
  const java = await javaOnce();
  if (inst.type === 'air') await ensureAirMod(inst);
  return { loader, prepared, java };
}

/** Re-downloads and re-verifies (by checksum) everything an installation needs. */
export async function repairInstance(id: string) {
  const inst = getInstance(id);
  if (running.has(id)) throw new Error('Close the game before repairing this installation.');
  if (preparing.has(id)) throw new Error('This installation is already being prepared.');
  preparing.add(id);
  try {
    // Drop cached loader profile so it is fetched again.
    updateInstance(id, { resolvedVersionId: undefined });
    await prepare(getInstance(id), 'hash');
    status(id, 'Repair complete');
    return { ok: true };
  } finally {
    preparing.delete(id);
    emit('launch:state', { instanceId: id, state: 'idle' });
  }
}

export async function launchInstance(id: string) {
  const inst = getInstance(id);
  if (running.has(id)) throw new Error(`"${inst.name}" is already running.`);
  if (preparing.has(id)) throw new Error(`"${inst.name}" is already starting.`);
  preparing.add(id);
  emit('launch:state', { instanceId: id, state: 'preparing' });
  try {
    status(id, 'Signing in…');
    const account = await sessionForLaunch();
    const { loader, prepared, java } = await prepare(inst, 'fast');
    const dir = gameDir(inst);
    fs.mkdirSync(dir, { recursive: true });
    const { jvm, game, mainClass } = buildArgs(prepared.ver, {
      versionId: loader.versionId,
      gameDir: dir,
      nativesDir: prepared.nativesDir,
      classpath: prepared.classpath,
      account,
      width: inst.width || undefined,
      height: inst.height || undefined,
    });
    const s = getSettings();
    const userJvm = splitArgs(inst.jvmArgs || s.advanced.defaultJvmArgs);
    const args = [
      `-Xmx${inst.ramMb}M`,
      `-Xms${Math.min(inst.ramMb, 1024)}M`,
      ...userJvm,
      ...jvm,
      mainClass,
      ...game,
    ];
    status(id, 'Starting Minecraft…');
    log(id, `[air] Java: ${java}`);
    log(id, `[air] Version: ${loader.versionId} | Directory: ${dir}`);
    const child = spawn(java, args, { cwd: dir, windowsHide: false, env: { ...process.env, AIR_LAUNCHER: '1' } });
    const startedAt = Date.now();
    running.set(id, { child, startedAt });
    const token = account.accessToken;
    const feed = (d: Buffer) => {
      for (const line of d.toString().split(/\r?\n/)) if (line) log(id, line.split(token).join('<token>'));
    };
    child.stdout?.on('data', feed);
    child.stderr?.on('data', feed);
    child.on('error', (e) => {
      running.delete(id);
      emit('launch:state', { instanceId: id, state: 'idle', error: e.message });
    });
    child.on('exit', (code) => {
      running.delete(id);
      markPlayed(id, (Date.now() - startedAt) / 1000);
      log(id, `[air] Minecraft exited with code ${code}`);
      emit('launch:state', { instanceId: id, state: 'idle', exitCode: code });
    });
    updateSettings({ recentInstances: [id, ...s.recentInstances.filter((x) => x !== id)].slice(0, 8) });
    emit('launch:state', { instanceId: id, state: 'running' });
    return { ok: true };
  } catch (e: any) {
    emit('launch:state', { instanceId: id, state: 'idle', error: e.message });
    throw e;
  } finally {
    preparing.delete(id);
  }
}

export function stopInstance(id: string) {
  running.get(id)?.child.kill();
}

/** Fabric API version used for dev checks. */
export async function fabricApiFor(mc: string): Promise<string | null> {
  const v = await modrinth.versions(FABRIC_API, { gameVersions: [mc], loaders: ['fabric'] });
  return v[0]?.version_number ?? null;
}
