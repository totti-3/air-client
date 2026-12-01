// Builds the Windows installer (MSI) with the Air Client artwork.
//   npm run dist:msi            -> release/AirClient-<version>-setup.msi
//   node scripts/build-msi.cjs <outDir>
// WiX runs in a temporary folder, so the artwork is passed with absolute paths here.
const path = require('node:path');
const fs = require('node:fs');
const builder = require('electron-builder');

const root = path.resolve(__dirname, '..');
const art = path.join(root, 'build-installer');
for (const f of ['banner.bmp', 'dialog.bmp', 'license.rtf']) {
  if (!fs.existsSync(path.join(art, f))) {
    console.error(`missing ${f} - run: npx electron scripts/make-installer-art.cjs`);
    process.exit(1);
  }
}
const pkg = require(path.join(root, 'package.json'));
const out = process.argv[2] ? path.resolve(process.argv[2]) : path.join(root, pkg.build.directories.output);

builder
  .build({
    targets: builder.Platform.WINDOWS.createTarget('msi', builder.Arch.x64),
    config: {
      ...pkg.build,
      directories: { ...pkg.build.directories, output: out },
      msi: {
        ...pkg.build.msi,
        additionalLightArgs: [`-dWixUIBannerBmp=${path.join(art, 'banner.bmp')}`, `-dWixUIDialogBmp=${path.join(art, 'dialog.bmp')}`, `-dWixUILicenseRtf=${path.join(art, 'license.rtf')}`],
      },
    },
  })
  .then((files) => console.log('built', files.filter((f) => f.endsWith('.msi')).join(', ')))
  .catch((e) => {
    console.error(e.message);
    process.exit(1);
  });
