// Copies the module list from the Air Client catalogue (../shared/modules.json) into the site.
//   node scripts/sync-modules.mjs
import fs from 'node:fs';
const src = JSON.parse(fs.readFileSync(new URL('../../shared/modules.json', import.meta.url), 'utf8'));
const list = (Array.isArray(src) ? src : src.modules).map(({ id, name, category, description }) => ({ id, name, category, description }));
fs.writeFileSync(new URL('../src/data/modules.json', import.meta.url), JSON.stringify(list, null, 1) + '\n');
console.log(`wrote ${list.length} modules`);
