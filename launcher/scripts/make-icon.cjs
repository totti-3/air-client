// Renders the Air Client app icon (resources/icon.png, 512px) from the logo.
//   npx electron scripts/make-icon.cjs
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const SIZE = 512;
const svg = `
<svg xmlns="http://www.w3.org/2000/svg" width="${SIZE}" height="${SIZE}" viewBox="0 0 64 64">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="64" y2="64" gradientUnits="userSpaceOnUse">
      <stop stop-color="#171C26"/><stop offset="1" stop-color="#090B10"/>
    </linearGradient>
    <linearGradient id="g" x1="12" y1="14" x2="54" y2="50" gradientUnits="userSpaceOnUse">
      <stop stop-color="#65CFFF"/><stop offset="1" stop-color="#8A9FFF"/>
    </linearGradient>
  </defs>
  <rect x="2" y="2" width="60" height="60" rx="15" fill="url(#bg)"/>
  <rect x="2.75" y="2.75" width="58.5" height="58.5" rx="14.25" fill="none" stroke="#65CFFF" stroke-opacity=".35" stroke-width="1.5"/>
  <g transform="translate(8 8)" fill="none" stroke="url(#g)" stroke-width="4.6" stroke-linecap="round">
    <path d="M5 15h22c5.500 0 8-3 8-6.200 0-3-2.300-5.300-5.300-5.300-2.600 0-4.700 1.800-5.200 4.200"/>
    <path d="M5 24.500h31c4.400 0 7 2.700 7 6 0 3.200-2.500 5.700-5.600 5.700-2.700 0-4.900-1.800-5.500-4.300"/>
    <path d="M5 34h15c3.600 0 5.800 2.300 5.800 5 0 2.600-2 4.600-4.600 4.600-2.100 0-3.900-1.400-4.400-3.300"/>
  </g>
</svg>`;

app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  const win = new BrowserWindow({ width: SIZE, height: SIZE, show: false, frame: false, transparent: true, useContentSize: true, webPreferences: { offscreen: true } });
  const html = `<html><body style="margin:0;background:transparent;overflow:hidden">${svg}</body></html>`;
  await win.loadURL('data:text/html;charset=utf-8,' + encodeURIComponent(html));
  await new Promise((r) => setTimeout(r, 400));
  const image = (await win.webContents.capturePage()).resize({ width: SIZE, height: SIZE });
  const out = path.join(__dirname, '..', 'resources', 'icon.png');
  fs.writeFileSync(out, image.toPNG());
  console.log('wrote', out, image.getSize());
  app.quit();
});
