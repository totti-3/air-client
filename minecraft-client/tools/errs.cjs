// Dev helper: lists javac errors of a Gradle log once each, with the missing symbol.
//   node tools/errs.cjs build/c121.log [filter]
const fs = require('fs');
const lines = fs.readFileSync(process.argv[2], 'utf8').split('\n');
const filter = process.argv[3];
const seen = new Set();
for (let i = 0; i < lines.length; i++) {
  const r = /airclient[\\/](.*?\.java):(\d+): Fehler: (.*)/.exec(lines[i]);
  if (!r) continue;
  const key = r[1] + r[2] + r[3];
  if (seen.has(key)) continue;
  seen.add(key);
  let sym = '';
  for (let j = i + 1; j < i + 5 && j < lines.length; j++) {
    const m = /Symbol: *(.*)/.exec(lines[j]);
    if (m) {
      sym = m[1].trim();
      break;
    }
  }
  const file = r[1].split(/[\\/]/).pop();
  if (filter && !file.includes(filter)) continue;
  console.log(`${file}:${r[2]} ${r[3].slice(0, 80)}${sym ? ' | ' + sym : ''}`);
}
console.log(`unique errors: ${seen.size}`);
