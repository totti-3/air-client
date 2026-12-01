import fs from 'node:fs';
import { CorruptDownloadError, FileSpec, VerifyMode, downloadFile, isPresent } from './net';
import { emit } from './events';

export type JobState = 'queued' | 'running' | 'paused' | 'done' | 'error' | 'cancelled';

export interface JobInfo {
  id: string;
  title: string;
  kind: string;
  state: JobState;
  totalFiles: number;
  doneFiles: number;
  totalBytes: number;
  doneBytes: number;
  /** bytes per second, measured over a sliding window */
  speed: number;
  /** seconds remaining, or null when it cannot be estimated */
  eta: number | null;
  error?: string;
  createdAt: number;
}

const MAX_PARALLEL_JOBS = 2;
const FILES_PER_JOB = 10;
const RETRIES = 3;

class PausedSignal extends Error {}
class CancelledSignal extends Error {}

export class Job {
  info: JobInfo;
  private pending: FileSpec[];
  private controllers = new Set<AbortController>();
  private samples: Array<[number, number]> = [];
  private lastEmit = 0;
  private waiters: Array<{ resolve: () => void; reject: (e: Error) => void }> = [];
  private verify: VerifyMode;

  constructor(title: string, kind: string, files: FileSpec[], verify: VerifyMode = 'fast') {
    this.verify = verify;
    this.pending = [...files];
    this.info = {
      id: `job-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`,
      title,
      kind,
      state: 'queued',
      totalFiles: files.length,
      doneFiles: 0,
      totalBytes: files.reduce((s, f) => s + (f.size ?? 0), 0),
      doneBytes: 0,
      speed: 0,
      eta: null,
      createdAt: Date.now(),
    };
  }

  /** Resolves when every file is on disk and verified; rejects on error/cancel. */
  done(): Promise<void> {
    if (this.info.state === 'done') return Promise.resolve();
    if (this.info.state === 'error') return Promise.reject(new Error(this.info.error));
    if (this.info.state === 'cancelled') return Promise.reject(new Error('Download cancelled'));
    return new Promise((resolve, reject) => this.waiters.push({ resolve, reject }));
  }

  private addBytes(n: number, counted: boolean) {
    this.info.doneBytes += n;
    if (!counted) this.info.totalBytes += n;
    const now = Date.now();
    this.samples.push([now, this.info.doneBytes]);
    while (this.samples.length > 2 && now - this.samples[0][0] > 4000) this.samples.shift();
    this.publish(false);
  }

  publish(force: boolean) {
    const now = Date.now();
    if (!force && now - this.lastEmit < 200) return;
    this.lastEmit = now;
    const first = this.samples[0];
    if (this.info.state === 'running' && first && now - first[0] > 300) {
      this.info.speed = ((this.info.doneBytes - first[1]) * 1000) / (now - first[0]);
      const left = this.info.totalBytes - this.info.doneBytes;
      this.info.eta = this.info.speed > 1 && left > 0 ? left / this.info.speed : null;
    } else if (this.info.state !== 'running') {
      this.info.speed = 0;
      this.info.eta = null;
    }
    emit('downloads:update', { ...this.info });
  }

  async run(): Promise<void> {
    this.info.state = 'running';
    this.info.error = undefined;
    this.samples = [];
    this.publish(true);
    const queue = this.pending;
    const failed: FileSpec[] = [];
    let fatal: Error | null = null;

    const worker = async () => {
      while (queue.length && !fatal && this.info.state === 'running') {
        const spec = queue.shift()!;
        try {
          await this.fetchOne(spec);
          this.info.doneFiles++;
          this.publish(false);
        } catch (e: any) {
          if (e instanceof PausedSignal || e instanceof CancelledSignal || this.info.state !== 'running') {
            failed.push(spec);
            return;
          }
          failed.push(spec);
          fatal = e;
        }
      }
    };
    await Promise.all(Array.from({ length: FILES_PER_JOB }, worker));
    this.pending = [...failed, ...queue];

    const end = this.info.state as JobState;
    if (end === 'cancelled') {
      for (const f of this.pending) fs.rmSync(`${f.dest}.part`, { force: true });
      this.settle(new Error('Download cancelled'));
    } else if (end === 'paused') {
      // stays resumable; waiters keep waiting
    } else if (fatal) {
      this.info.state = 'error';
      this.info.error = (fatal as Error).message;
      this.settle(fatal);
    } else {
      this.info.state = 'done';
      this.settle(null);
    }
    this.publish(true);
  }

  private async fetchOne(spec: FileSpec) {
    if (await isPresent(spec, this.verify)) {
      if (spec.size != null) this.info.doneBytes += spec.size;
      return;
    }
    let lastErr: Error | null = null;
    for (let attempt = 0; attempt < RETRIES; attempt++) {
      if (this.info.state !== 'running') throw new PausedSignal();
      const ctrl = new AbortController();
      this.controllers.add(ctrl);
      let got = 0;
      try {
        await downloadFile(spec, {
          signal: ctrl.signal,
          onBytes: (n) => {
            got += n;
            this.addBytes(n, spec.size != null);
          },
        });
        return;
      } catch (e: any) {
        // Bytes of a failed attempt are either kept in the .part file (and
        // re-announced on resume) or discarded, so take them out again.
        this.info.doneBytes -= got;
        if (spec.size == null) this.info.totalBytes -= got;
        if (this.info.state !== 'running') throw new PausedSignal();
        lastErr = e;
        if (e instanceof CorruptDownloadError) fs.rmSync(`${spec.dest}.part`, { force: true });
        await new Promise((r) => setTimeout(r, 400 * (attempt + 1)));
      } finally {
        this.controllers.delete(ctrl);
      }
    }
    throw lastErr ?? new Error(`Download failed: ${spec.url}`);
  }

  private settle(err: Error | null) {
    const w = this.waiters;
    this.waiters = [];
    for (const x of w) err ? x.reject(err) : x.resolve();
  }

  private abortAll() {
    for (const c of this.controllers) c.abort();
  }

  pause() {
    if (this.info.state !== 'running' && this.info.state !== 'queued') return;
    this.info.state = 'paused';
    this.abortAll();
    this.publish(true);
  }

  cancel() {
    if (this.info.state === 'done' || this.info.state === 'cancelled') return;
    const wasIdle = this.info.state !== 'running';
    this.info.state = 'cancelled';
    this.abortAll();
    if (wasIdle) {
      for (const f of this.pending) fs.rmSync(`${f.dest}.part`, { force: true });
      this.settle(new Error('Download cancelled'));
    }
    this.publish(true);
  }

  canResume() {
    return this.info.state === 'paused' || this.info.state === 'error';
  }
}

class DownloadManager {
  private jobs = new Map<string, Job>();
  private order: string[] = [];
  private running = 0;

  /** Queues a set of files as one job and resolves once all are verified. */
  start(title: string, kind: string, files: FileSpec[], verify: VerifyMode = 'fast'): Job {
    const job = new Job(title, kind, files, verify);
    this.jobs.set(job.info.id, job);
    this.order.push(job.info.id);
    job.publish(true);
    this.pump();
    return job;
  }

  private pump() {
    for (const id of this.order) {
      if (this.running >= MAX_PARALLEL_JOBS) return;
      const job = this.jobs.get(id)!;
      if (job.info.state !== 'queued') continue;
      this.running++;
      job.info.state = 'running';
      job
        .run()
        .catch(() => undefined)
        .finally(() => {
          this.running--;
          this.pump();
        });
    }
  }

  list(): JobInfo[] {
    return this.order.map((id) => ({ ...this.jobs.get(id)!.info }));
  }

  pause(id: string) {
    this.jobs.get(id)?.pause();
  }

  resume(id: string) {
    const job = this.jobs.get(id);
    if (!job || !job.canResume()) return;
    job.info.state = 'queued';
    job.publish(true);
    this.pump();
  }

  cancel(id: string) {
    this.jobs.get(id)?.cancel();
  }

  clearFinished() {
    this.order = this.order.filter((id) => {
      const s = this.jobs.get(id)!.info.state;
      if (s === 'done' || s === 'cancelled') {
        this.jobs.delete(id);
        return false;
      }
      return true;
    });
    emit('downloads:reset', this.list());
  }
}

export const downloads = new DownloadManager();
