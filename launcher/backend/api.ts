import path from 'node:path';
import fs from 'node:fs';
import os from 'node:os';
import { P } from './paths';
import { APP_VERSION } from './net';
import { downloads } from './downloads';
import { getSettings, resetSettings, updateSettings } from './settings';
import * as inst from './instances';
import * as loaders from './minecraft/loaders';
import { listVersions } from './minecraft/versions';
import { detectJava } from './minecraft/java';
import * as launch from './minecraft/launch';
import * as auth from './auth/microsoft';
import * as mr from './modrinth/api';
import * as mrInstall from './modrinth/install';
import * as content from './content';
import * as profiles from './profiles/profiles';
import * as cloud from './cloud/cloud';
import * as updater from './updater';
import { readJson } from './paths';

/**
 * Everything the UI can ask the backend to do. Kept free of Electron imports
 * so the same surface can be exercised headlessly by the self-test.
 */
export const api = {
  // app
  'app:info': () => ({
    version: APP_VERSION,
    dataDir: P.root,
    platform: process.platform,
    totalRamMb: Math.round(os.totalmem() / 1048576),
    airVersions: loaders.AIR_SUPPORTED_VERSIONS,
    airBundled: launch.airAvailability(),
    msClientConfigured: !!auth.clientId(),
  }),
  'app:news': () => readJson(path.join(P.shared, 'news.json'), { announcements: [], changelog: [] }),
  'app:debug': () => ({
    version: APP_VERSION,
    electron: process.versions.electron,
    node: process.versions.node,
    os: `${os.type()} ${os.release()} ${os.arch()}`,
    cpu: os.cpus()[0]?.model,
    ramMb: Math.round(os.totalmem() / 1048576),
    dataDir: P.root,
    instances: inst.listInstances().length,
    running: launch.runningInstances(),
  }),

  // settings
  'settings:get': () => getSettings(),
  'settings:update': (patch: any) => updateSettings(patch),
  'settings:reset': (section?: any) => resetSettings(section),

  // installations
  'instances:list': () => inst.listInstances(),
  'instances:create': (input: inst.CreateInput) => inst.createInstance(input),
  'instances:update': (id: string, patch: any) => inst.updateInstance(id, patch),
  'instances:delete': (id: string) => inst.deleteInstance(id),
  'instances:duplicate': (id: string, name?: string) => inst.duplicateInstance(id, name),
  'instances:info': (id: string) => inst.instanceInfo(id),
  'instances:select': (id: string) => inst.selectInstance(id),
  'instances:worlds': (id: string) => inst.listWorlds(id),
  'instances:repair': (id: string) => launch.repairInstance(id),

  // versions and loaders
  'versions:minecraft': async () => (await listVersions()).map((v) => ({ id: v.id, type: v.type, releaseTime: v.releaseTime })),
  'versions:supported': (type: loaders.InstanceType) => loaders.supportedGameVersions(type),
  'versions:loader': (type: loaders.InstanceType, mc: string) => loaders.loaderVersions(type, mc),
  'java:detect': () => detectJava(),

  // launching
  'launch:start': (id: string) => launch.launchInstance(id),
  'launch:stop': (id: string) => launch.stopInstance(id),
  'launch:running': () => launch.runningInstances(),

  // accounts
  'auth:list': () => auth.listAccounts(),
  'auth:start': () => auth.startDeviceLogin(),
  'auth:linkUrl': () => auth.linkLoginUrl(),
  'auth:linkLogin': (input: string) => auth.loginWithLink(input),
  'auth:cancel': () => auth.cancelDeviceLogin(),
  'auth:setActive': (id: string) => auth.setActiveAccount(id),
  'auth:remove': (id: string) => auth.removeAccount(id),
  'auth:refresh': (id: string) => auth.refreshAccount(id),

  // modrinth
  'modrinth:search': (q: mr.SearchQuery) => mr.search(q),
  'modrinth:project': async (id: string) => {
    const [project, members] = await Promise.all([mr.project(id), mr.members(id).catch(() => [])]);
    return { project, members };
  },
  'modrinth:versions': (id: string, filter?: any) => mr.versions(id, filter),
  'modrinth:projects': (ids: string[]) => mr.projects(ids),
  'modrinth:categories': () => mr.categories(),
  'modrinth:plan': (opts: any) => mrInstall.planInstall(opts),
  'modrinth:install': (opts: any) => mrInstall.installProject(opts),
  'modrinth:installModpack': (opts: any) => mrInstall.installModpack(opts),
  'modrinth:downloadTo': (versionId: string, folder: string) => mrInstall.downloadTo(versionId, folder),
  'modrinth:installed': (instanceId: string) => mrInstall.readIndex(inst.getInstance(instanceId)),

  // content managers
  'content:list': (id: string, kind: content.ContentKind, world?: string) => content.listContent(id, kind, world),
  'content:setEnabled': (id: string, kind: content.ContentKind, file: string, on: boolean, world?: string) =>
    content.setContentEnabled(id, kind, file, on, world),
  'content:remove': (id: string, kind: content.ContentKind, file: string, world?: string) => content.removeContent(id, kind, file, world),
  'content:checkUpdates': (id: string, kind: content.ContentKind, world?: string) => content.checkUpdates(id, kind, world),
  'content:update': (id: string, kind: content.ContentKind, u: content.UpdateInfo, world?: string) => content.updateContent(id, kind, u, world),
  'content:setPackActive': (id: string, file: string, on: boolean) => content.setResourcePackActive(id, file, on),
  'content:setShaderActive': (id: string, file: string | null) => content.setShaderActive(id, file),
  'content:shaderSupport': (id: string) => content.shaderSupport(id),
  'content:backupConfigs': (id: string) => content.backupConfigs(id),
  'content:folder': (id: string, kind: content.ContentKind, world?: string) => content.contentFolder(id, kind, world),

  // modules, profiles, cosmetics
  'catalog:modules': () => profiles.catalog(),
  'catalog:cosmetics': () => profiles.cosmeticsCatalog(),
  'catalog:capeImage': (name: string) => profiles.capeImage(name),
  'catalog:wingsImage': (name: string) => profiles.wingsImage(name),
  'profiles:list': (id: string) => profiles.listProfiles(id),
  'profiles:get': (id: string, pid: string) => profiles.getProfile(id, pid),
  'profiles:active': (id: string) => profiles.activeProfileId(id),
  'profiles:setActive': (id: string, pid: string) => profiles.setActiveProfile(id, pid),
  'profiles:save': (id: string, pid: string, p: profiles.Profile) => profiles.saveProfile(id, pid, p),
  'profiles:patchModule': (id: string, pid: string, mid: string, patch: profiles.ModuleState) => profiles.patchModule(id, pid, mid, patch),
  'profiles:resetModule': (id: string, pid: string, mid: string) => profiles.resetModule(id, pid, mid),
  'profiles:create': (id: string, name: string, from?: string) => profiles.createProfile(id, name, from),
  'profiles:rename': (id: string, pid: string, name: string) => profiles.renameProfile(id, pid, name),
  'profiles:delete': (id: string, pid: string) => profiles.deleteProfile(id, pid),
  'profiles:shareCode': (id: string, pid: string) => profiles.shareCode(id, pid),
  'profiles:importCode': (id: string, code: string) => profiles.importShareCode(id, code),
  'profiles:menuState': (id: string) => profiles.getMenuState(id),
  'profiles:toggleFavorite': (id: string, mid: string) => profiles.toggleFavorite(id, mid),
  'profiles:touchRecent': (id: string, mid: string) => profiles.touchRecent(id, mid),
  'cosmetics:get': (id: string) => profiles.getCosmeticsState(id),
  'cosmetics:set': (id: string, state: any) => profiles.setCosmeticsState(id, state),

  // downloads
  'downloads:list': () => downloads.list(),
  'downloads:pause': (id: string) => downloads.pause(id),
  'downloads:resume': (id: string) => downloads.resume(id),
  'downloads:cancel': (id: string) => downloads.cancel(id),
  'downloads:clear': () => downloads.clearFinished(),

  // cloud + updates
  'cloud:sync': () => cloud.syncNow(),
  'cloud:setToken': (token: string) => cloud.setCloudToken(token),
  'cloud:hasToken': () => cloud.hasCloudToken(),
  'update:check': () => updater.checkForUpdate(),

  // logs
  'logs:latest': (id: string) => {
    const f = path.join(inst.gameDir(inst.getInstance(id)), 'logs', 'latest.log');
    try {
      const text = fs.readFileSync(f, 'utf8');
      return text.length > 200_000 ? text.slice(-200_000) : text;
    } catch {
      return '';
    }
  },
} satisfies Record<string, (...args: any[]) => any>;

export type Api = typeof api;
