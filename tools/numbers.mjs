// Writes down how often GitHub handed out the app and the tiny files the app is counted with. Run by .github/workflows/numbers.yml; web/numbers.html shows the result.
//   gh api --paginate --slurp repos/OWNER/REPO/releases | node tools/numbers.mjs numbers.json
import { readFile, writeFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

/** Fetched by the makers and their tests before anything was counted (26 December 2026). */
export const BEFORE = { 'v2.0.0/revisitly.apk': 5, 'v2.0.0-beta.1/revisitly.apk': 6 };
export const KEYS = ['new', 'signin', 'day', 'week', 'month'];
const zero = () => ({ apk: 0, android: Object.fromEntries(KEYS.map(k => [k, 0])), web: Object.fromEntries(KEYS.map(k => [k, 0])) });

/** One reading. GitHub gives sums since a file was uploaded; if a file was replaced, its sum begins anew and ours goes on. `days` holds the sums as they stood at the first reading of each day (UTC). */
export function reading(old, releases, now = new Date()) {
  const o = structuredClone(old ?? { since: now.toISOString().slice(0, 10), total: zero(), last: {}, days: {} }), day = now.toISOString().slice(0, 10); if (!old) o.days[day] = structuredClone(o.total);
  for (const r of releases) for (const a of r.assets) {
    const key = `${r.tag_name}/${a.name}`, tiny = r.tag_name === 'count' && /^(android|web)-(new|signin|day|week|month)\.json$/.exec(a.name); if (!tiny && !a.name.endsWith('.apk')) continue;
    const last = o.last[key] ?? BEFORE[key] ?? 0, more = a.download_count >= last ? a.download_count - last : a.download_count; o.last[key] = a.download_count; if (tiny) o.total[tiny[1]][tiny[2]] += more; else o.total.apk += more;
  }
  o.days[day] ??= structuredClone(o.total); o.read = now.toISOString(); return o;
}
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  let text = ''; for await (const c of process.stdin) text += c; const releases = JSON.parse(text).flat(); if (!releases.some(r => r.tag_name === 'count')) throw new Error('The release with the tiny files is missing.');
  const at = process.argv[2], old = await readFile(at, 'utf8').then(JSON.parse, e => { if (e.code === 'ENOENT') return null; throw e; }), next = reading(old, releases); await writeFile(at, JSON.stringify(next, null, 1) + '\n'); console.log(JSON.stringify(next.total));
}
