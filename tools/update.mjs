// Writes update.json, the small file by which the Android app learns of a new version:  node tools/update.mjs v2.3.0 out/revisitly.apk update-package.bin > out/update.json
import { createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

/** Number, name and oldest Android, as they stand in the build file. */
export function version(gradle) { const one = r => r.exec(gradle)?.[1] ?? (() => { throw new Error(`The build file does not say ${r}.`); })(); return { code: +one(/versionCode = [^;]*?\?: (\d+)/), version: one(/versionName = [^;}]*?\?: "([^"]+)"/), sdk: +one(/minSdk = (\d+)/) }; }
/** The points of the release notes, without their marks: what a person reads in the app. */
export const news = notes => notes.split(/\r?\n/).filter(l => l.startsWith('- ')).map(l => l.slice(2).replace(/\*\*|`/g, '').replace(/\[([^\]]+)\]\([^)]+\)/g, '$1').trim()).slice(0, 8);
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [tag, apk, file, as, code] = process.argv.slice(2), v = version(await readFile(new URL('../android/app/build.gradle.kts', import.meta.url), 'utf8')); if (as) Object.assign(v, { version: as, code: +code });
  if (!as && tag !== 'v' + v.version) throw new Error(`The tag is ${tag}, but the app calls itself ${v.version}.`);
  const b = await readFile(apk), notes = await readFile(new URL(`../docs/releases/${as ? 'v' + version(await readFile(new URL('../android/app/build.gradle.kts', import.meta.url), 'utf8')).version : tag}.md`, import.meta.url), 'utf8').catch(() => '');
  console.log(JSON.stringify({ version: v.version, code: v.code, tag, file, size: b.length, sha256: createHash('sha256').update(b).digest('hex'), sdk: v.sdk, news: news(notes) }, null, 1));
}
