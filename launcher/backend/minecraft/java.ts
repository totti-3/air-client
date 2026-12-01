import fs from 'node:fs';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { P } from '../paths';
import { FileSpec, getJson } from '../net';
import { downloads } from '../downloads';

/** Mojang's own runtime index - the same runtimes the official launcher installs. */
const RUNTIME_INDEX =
  'https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';

const PLATFORM =
  process.platform === 'win32'
    ? process.arch === 'arm64'
      ? 'windows-arm64'
      : process.arch === 'ia32'
        ? 'windows-x86'
        : 'windows-x64'
    : process.platform === 'darwin'
      ? process.arch === 'arm64'
        ? 'mac-os-arm64'
        : 'mac-os'
      : 'linux';

const EXE = process.platform === 'win32' ? 'javaw.exe' : 'java';

export interface JavaInstall {
  path: string;
  version: string;
  major: number;
  source: 'managed' | 'system';
}

function javaBin(home: string): string | null {
  for (const rel of [path.join('bin', EXE), path.join('jre.bundle', 'Contents', 'Home', 'bin', EXE)]) {
    const f = path.join(home, rel);
    if (fs.existsSync(f)) return f;
  }
  return null;
}

/** Installs (or re-verifies) a Mojang runtime component such as `java-runtime-epsilon`. */
export async function ensureRuntime(component: string, verify: 'fast' | 'hash' = 'fast'): Promise<string> {
  const home = path.join(P.runtime, component);
  const marker = path.join(home, '.air-complete');
  if (verify === 'fast' && fs.existsSync(marker)) {
    const bin = javaBin(home);
    if (bin) return bin;
  }
  const index = await getJson(RUNTIME_INDEX);
  const entry = index[PLATFORM]?.[component]?.[0];
  if (!entry) throw new Error(`No ${component} runtime is published for ${PLATFORM}. Select a Java installation manually.`);
  const man = await getJson(entry.manifest.url);
  const files: FileSpec[] = [];
  const executables: string[] = [];
  for (const [rel, f] of Object.entries<any>(man.files)) {
    const dest = path.join(home, rel);
    if (f.type === 'directory') {
      fs.mkdirSync(dest, { recursive: true });
    } else if (f.type === 'file') {
      const raw = f.downloads.raw;
      files.push({ url: raw.url, dest, sha1: raw.sha1, size: raw.size });
      if (f.executable) executables.push(dest);
    }
  }
  fs.rmSync(marker, { force: true });
  await downloads.start(`Java runtime (${entry.version.name})`, 'java', files, verify).done();
  if (process.platform !== 'win32') for (const e of executables) fs.chmodSync(e, 0o755);
  fs.writeFileSync(marker, entry.version.name);
  const bin = javaBin(home);
  if (!bin) throw new Error(`Runtime ${component} installed but no Java binary was found`);
  return bin;
}

function probe(bin: string): Promise<{ version: string; major: number } | null> {
  const exe = bin.replace(/javaw(\.exe)?$/i, 'java$1');
  return new Promise((resolve) => {
    execFile(fs.existsSync(exe) ? exe : bin, ['-version'], { timeout: 8000, windowsHide: true }, (err, _out, stderr) => {
      if (err) return resolve(null);
      const m = /version "([^"]+)"/.exec(String(stderr));
      if (!m) return resolve(null);
      const parts = m[1].split(/[._]/);
      const major = parts[0] === '1' ? Number(parts[1]) : Number(parts[0]);
      resolve({ version: m[1], major });
    });
  });
}

/** Finds Java installations on this machine so the user can pick one per installation. */
export async function detectJava(): Promise<JavaInstall[]> {
  const candidates = new Map<string, 'managed' | 'system'>();
  const add = (home: string, source: 'managed' | 'system') => {
    const bin = javaBin(home);
    if (bin) candidates.set(bin, source);
  };
  if (fs.existsSync(P.runtime)) for (const d of fs.readdirSync(P.runtime)) add(path.join(P.runtime, d), 'managed');
  if (process.env.JAVA_HOME) add(process.env.JAVA_HOME, 'system');
  const roots =
    process.platform === 'win32'
      ? ['Java', 'Eclipse Adoptium', 'Microsoft', 'Zulu', 'Amazon Corretto', 'BellSoft'].flatMap((v) =>
          [process.env.ProgramFiles, process.env['ProgramFiles(x86)']].filter(Boolean).map((pf) => path.join(pf!, v)),
        )
      : ['/usr/lib/jvm', '/Library/Java/JavaVirtualMachines'];
  for (const r of roots) {
    if (!fs.existsSync(r)) continue;
    for (const d of fs.readdirSync(r)) {
      add(path.join(r, d), 'system');
      add(path.join(r, d, 'Contents', 'Home'), 'system');
    }
  }
  const out: JavaInstall[] = [];
  for (const [bin, source] of candidates) {
    const info = await probe(bin);
    if (info) out.push({ path: bin, source, ...info });
  }
  return out.sort((a, b) => b.major - a.major);
}

export async function checkJava(bin: string): Promise<JavaInstall | null> {
  if (!fs.existsSync(bin)) return null;
  const info = await probe(bin);
  return info ? { path: bin, source: 'system', ...info } : null;
}
