// Every version of the web app is kept and changed as one piece. Its name comes from what is in it, so that a forgotten number can never leave old and new files side by side.
//   node tools/stamp.mjs           writes the name into web/app/sw.js
//   node tools/stamp.mjs --check   says whether it is right, and whether a file is missing from the list
import { readFile, writeFile, readdir } from 'node:fs/promises';
import { createHash } from 'node:crypto';
import { runInNewContext } from 'node:vm';
const at = 'web/app/sw.js', code = await readFile(at, 'utf8'), url = new URL('https://x.test/web/app/sw.js');
const files = runInNewContext(code + '\n;FILES', { location: url, URL, addEventListener() {}, self: {} }).map(f => f.replace(/^\//, '').replace(/\/$/, '/index.html'));
const h = createHash('sha256'); let bad = 0;
for (const f of [...files].sort()) { const b = await readFile(f).catch(() => (bad++, console.log('missing: ' + f), Buffer.alloc(0))); h.update(f + '\0').update(/\.(js|css|html|json|glsl|svg|webmanifest)$/.test(f) ? b.toString('utf8').replace(/\r\n/g, '\n') : b).update('\0'); }
for (const dir of ['web/app', 'web/core', 'web/world']) for (const f of await readdir(dir)) if (/\.(js|css|json|glsl)$/.test(f) && !['sw.js', 'signed-in.js' /* only of use with a connection */].includes(f) && !files.includes(`${dir}/${f}`)) { bad++; console.log(`not kept for use without a connection: ${dir}/${f}`); }
const name = 'revisitly-' + h.digest('hex').slice(0, 10), now = code.match(/NAME = '([^']*)'/)[1];
if (process.argv.includes('--check')) { if (now !== name) { bad++; console.log(`The app changed, its name did not. Run: node tools/stamp.mjs`); } }
else if (now !== name) { await writeFile(at, code.replace(/NAME = '[^']*'/, `NAME = '${name}'`)); }
console.log(bad ? 'WRONG' : 'all right', name); process.exit(bad ? 1 : 0);
