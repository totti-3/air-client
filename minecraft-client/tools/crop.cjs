// Dev helper: crops and enlarges screenshots.  npx electron tools/crop.cjs <outDir> <file:x,y,w,h> ...
const { app, nativeImage } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
app.disableHardwareAcceleration();
app.whenReady().then(() => {
  const [outDir, ...jobs] = process.argv.slice(2);
  fs.mkdirSync(outDir, { recursive: true });
  for (const job of jobs) {
    const [file, rect] = job.split(':');
    const [x, y, width, height] = rect.split(',').map(Number);
    const img = nativeImage.createFromPath(path.resolve(file)).crop({ x, y, width, height }).resize({ width: width * 3, quality: 'nearest' });
    fs.writeFileSync(path.join(outDir, path.basename(file)), img.toPNG());
  }
  app.quit();
});
