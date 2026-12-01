// Links and release facts. This is the only file you need to edit before publishing.
// Leave a URL empty ('') and the matching button is hidden.
export const config = {
  version: '0.1.0',
  // e.g. 'https://github.com/<you>/air-client/releases/latest'
  downloadUrl: 'https://github.com/totti-3/air-client/releases/latest',
  // direct file links (optional) - shown under the download button
  files: [
    { name: 'AirClient-0.1.0-setup.msi', note: 'Installer', size: '103 MB', url: 'https://github.com/totti-3/air-client/releases/latest/download/AirClient-0.1.0-setup.msi' },
    { name: 'AirClient-0.1.0-portable.exe', note: 'Portable, no install', size: '82 MB', url: 'https://github.com/totti-3/air-client/releases/latest/download/AirClient-0.1.0-portable.exe' },
  ],
  discordUrl: 'https://discord.gg/5mW5UckMF7',
  sourceUrl: 'https://github.com/totti-3/air-client',
  // the Minecraft versions the Air Client mod runs on
  versions: [
    { id: '26.3', status: 'Full build', note: 'All 136 modules, tested in game' },
    { id: '1.21.11', status: 'Full build', note: 'All 136 modules, tested in game' },
  ],
};
