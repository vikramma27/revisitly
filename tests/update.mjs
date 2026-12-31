// The small file that tells the app of a new version: is it made from the right places?  node tests/update.mjs
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { news, version } from '../tools/update.mjs';
const v = version(await readFile(new URL('../android/app/build.gradle.kts', import.meta.url), 'utf8'));
assert.ok(v.code >= 24 && /^\d+\.\d+\.\d+$/.test(v.version) && v.sdk === 29, JSON.stringify(v));
assert.deepEqual(news('Intro\n\n- **One:** a `thing`.\r\n- See [the page](https://x.y).\ntext\n  - inner'), ['One: a thing.', 'See the page.']);
assert.ok(news(await readFile(new URL(`../docs/releases/v${v.version}.md`, import.meta.url), 'utf8')).length >= 3, 'the notes of this version have points to show');
console.log('update.json: right', v);
