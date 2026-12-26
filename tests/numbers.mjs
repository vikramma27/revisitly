// Is the counting added up rightly?   node tests/numbers.mjs
import assert from 'node:assert/strict';
import { reading } from '../tools/numbers.mjs';
import { figures, sentences, sum, top } from '../web/numbers.js';
const rel = (tag, o) => ({ tag_name: tag, assets: Object.entries(o).map(([name, download_count]) => ({ name, download_count })) }), at = s => new Date(s + 'Z');
let o = reading(null, [rel('v2.0.0', { 'revisitly.apk': 7, SHA256SUMS: 9 }), rel('v2.0.0-beta.1', { 'revisitly.apk': 6 }), rel('videos', { 'a.mp4': 50 }), rel('count', { 'android-day.json': 3, 'web-new.json': 1, 'test-day.json': 99 })], at('2026-12-27T00:10'));
assert.deepEqual([o.total.apk, o.total.android.day, o.total.web.new], [2, 3, 1], 'own tests, videos and test files are left out');
o = reading(o, [rel('v2.0.0', { 'revisitly.apk': 8 }), rel('v2.1.0', { 'revisitly.apk': 4 }), rel('count', { 'android-day.json': 2, 'web-new.json': 1 })], at('2026-12-28T00:10'));
assert.deepEqual([o.total.apk, o.total.android.day], [7, 5], 'a file that was replaced begins anew, the sum goes on');
o = reading(o, [rel('count', { 'android-day.json': 12, 'android-week.json': 4, 'android-month.json': 6, 'web-new.json': 1 })], at('2026-12-28T18:10'));
const f = figures(o); assert.deepEqual([sum(f.day), sum(f.yesterday), sum(f.week), sum(f.month), f.lastWeek && sum(f.lastWeek)], [10, 5, 4, 6, 0], 'day, week and month'); assert.deepEqual(f.list.map(x => x.d), ['2026-12-27', '2026-12-28']);
o = reading(o, [rel('count', { 'android-day.json': 20 })], at('2026-12-31T00:10')); assert.deepEqual(figures(o).list.map(x => x.active && sum(x.active)), [5, null, null, null, 0], 'days that nobody read are not guessed');
assert.deepEqual(reading(o, [rel('count', {})], at('2027-01-01T07:00')).days['2027-01-01'].android.day, 23);
const none = figures(reading(null, [rel('count', {})], at('2026-12-27T00:10'))); assert.deepEqual(sentences(none), [], 'nothing is claimed about zero'); assert.equal(sentences(f)[1], 'At least 6 devices used Revisitly in December.');
assert.deepEqual([0, 3, 5, 9, 11, 99, 130, 1000].map(top), [4, 4, 6, 10, 20, 100, 200, 1000]); console.log('all right: the numbers add up');
