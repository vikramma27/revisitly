// The world behind the pages. Without WebGL the app works just the same, in front of a painted sky.
import { World, loadWorld, PLACES } from '../world/world.js';
import { isNight, skyAt, mix, smooth, hex, mixRgb } from '../world/math.js';
import { store } from './store.js';
import { itemsOf, clarity, stateOf, untilOf, ridgeOf, rooted } from '../core/library.js';
import { dayOf } from '../core/schedule.js';
import { quiet, zone } from './ui.js';
import { print, onLook } from './looks.js';
import { photo, faces } from './photo.js';

/** The sheet in front of the pages shows what stood on the screen; the birds behind them show their covers. */
export const printer = (id, size, long) => size > 512 && faces.has(id) ? photo(faces.get(id), size) : print(id, size, long);
const nothing = new Proxy({}, { get: (_, k) => k === 'none' ? true : ['fold', 'unfold'].includes(k) ? () => Promise.resolve() : ['pick', 'sign', 'grab', 'where'].includes(k) ? () => null : () => {} });
export let world = nothing; let perch = null, files, follow = null;
const PLACE = { ...PLACES, visit: { eye: [1.2, 3.5, 0], yaw: -.03, horizon: .37 }, start: { eye: [0, 3.5, 0], yaw: 0, horizon: .47 } };

export function hourNow() { const d = new Date(), s = store.prefs.sky; return s === 'day' ? 10 : s === 'night' ? 22 : s === 'system' ? (matchMedia('(prefers-color-scheme: dark)').matches ? 22 : 10) : d.getHours() + d.getMinutes() / 60; }
/** The light of an hour, for the world and for the words that stand in the sky. When the day runs on for hours the paper goes with it: it turns dark when the sun is down, not before. */
let running = 0; export function light(hour = hourNow(), now) {
  clearTimeout(running); world.setHour(hour, now); const at = world.hourNow; if (now || world.none || quiet() || document.hidden || Math.abs(at.to - at.x) < 1.5) return paint(hour); runs(hour);
}
function runs(hour) {
  const at = world.hourNow, from = performance.now(), step = () => { if (Math.abs(at.to - at.x) < .1 || performance.now() - from > 6000) return paint(hour); paint(at.x); running = setTimeout(step, 90); }; step();
}
/** One whole day passes, and the paper goes with it. */
export function wholeDay() { if (world.none || quiet()) return; clearTimeout(running); world.wholeDay(); runs(hourNow()); }
let shown = ''; function paint(hour) {
  const key = hour.toFixed(2) + !!files + !!world.none; if (key === shown) return; shown = key; const n = isNight(hour), root = document.documentElement; root.classList.toggle('night', n); if (!world.none) world.sheetInk = n ? [.059, .145, .165] : [.988, .988, .98]; if (!files) return;
  const s = skyAt(files.sky, hour), up = mixRgb(s.mid, s.zenith, smooth(.12, .78, .33)), lin = c => c.map(v => v <= .04 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4).reduce((a, v, k) => a + v * [.2126, .7152, .0722][k], 0), behind = [.62, .2].map(k => mixRgb(s.mid, s.zenith, smooth(.12, .78, k))), reads = (ink, veil, a) => Math.min(...behind.map(c => { const l = lin(mixRgb(c, veil, a)); return ink ? (l + .05) / .0635 : 1.05 / (l + .05); }));
  // Ink or white, whichever reads better from the date down to the last line. At dusk neither does: then a breath of mist or of night lies behind the words.
  const DUSK = [.03, .11, .14], MIST = [.99, .97, .94], dark = reads(true, MIST, 0) > reads(false, DUSK, 0), mist = dark ? MIST : DUSK; let a = 0; while (a < .7 && reads(dark, mist, a) < 4.6) a += .04;
  root.style.setProperty('--sky-veil', `rgb(${mist.map(v => Math.round(v * 255)).join(' ')} / ${a.toFixed(2)})`);
  root.style.setProperty('--on-sky', dark ? '#10211F' : '#F7FBF9'); root.style.setProperty('--sky-glow', dark ? 'rgb(255 255 255 / .35)' : 'rgb(4 20 24 / .45)'); document.querySelector('meta[name=theme-color]').content = hex(up); document.body.style.background = `linear-gradient(${hex(up)}, ${hex(s.mid)} 24%, ${hex(s.horizon)} 40%, ${hex(s.far)} 41%, ${hex(s.near)} 60%)`;
}
export async function startScene(canvas, front) {
  try { files = await loadWorld('../world/'); world = new World(canvas, files, { still: quiet(), places: PLACE, front }); world.printer = printer; world.size(); } catch (e) { console.warn('Without the moving world:', e.message); canvas.remove(); front.remove(); world = nothing; }
  light(undefined, true); if (world.none) return; layout(); addEventListener('resize', layout); onLook(id => world.forget(id));
  world.under = () => { const l = document.querySelector('.visit') ? null : document.querySelector('.page:not(.leaving) .leaf'); if (!l) return null; const r = l.getBoundingClientRect(), y = Math.max(0, r.y + 34); return { x: r.x, y, w: r.width, h: innerHeight - y }; };
  world.onframe = () => { perch?.(); follow?.(); }; world.start();
  document.addEventListener('visibilitychange', () => document.hidden ? world.stop() : world.start());
  setInterval(() => { if (store.prefs.sky === 'clock' && !holdLight && !document.hidden) light(); }, 60000);
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => light()); matchMedia('(prefers-reduced-motion: reduce)').addEventListener('change', () => setStill());
  addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { world.stir(); world.tilt(e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1); } }, { passive: true });
  for (const n of ['pointerdown', 'keydown', 'wheel', 'touchmove']) addEventListener(n, () => world.heroes.length && n !== 'touchmove' ? world.hurry() : world.stir(), { passive: true, capture: true });
}
let holdLight = false; export const hold = on => holdLight = on;
export function setStill() { if (world.none) return; world.still = quiet(); world.settled = false; world.dirty = true; document.documentElement.classList.toggle('still', quiet()); }
export const wide = () => innerWidth >= 900;
// Beside a wide page the sky needs room: the mountains stand lower there.
const LOW = Object.fromEntries(Object.entries(PLACE).map(([k, p]) => [k, { ...p, ...(k === 'library' && { eye: [1, 4.4, -2], yaw: .02 }), ...(k === 'above' && { eye: [0, 8.8, 6] }), horizon: Math.min(.6, p.horizon + (k === 'start' ? 0 : k === 'above' ? .02 : k === 'today' ? .18 : .17)) }]));
/** Down to there the window belongs to the land: where the bar begins, if it lies below. */
export const floorOf = () => { const r = document.getElementById('bar').getBoundingClientRect(); return r.height && r.width > innerWidth * .6 ? r.top : innerHeight; };
function layout() { if (world.none) return; const p = world.here in world.places ? world.here : ''; world.places = wide() ? LOW : innerWidth > innerHeight ? { ...PLACE, above: LOW.above } : PLACE; if (p) world.go(p, { now: true, clear: world.clear, floor: world.floor && floorOf() }); world.offset = wide() ? .2 : 0; world.size(); world.gather(); world.dirty = true; }
/** While the page shows an edge of paper, the birds that are back sit on it. f gives [{ id, x, y, size }] or nothing. */
export function sitOn(f) { const was = perch; perch = f ? () => world.perch(f()) : null; if (!f && was) world.perch([]); if (f) world.perch(f()); }
/** Down to there words stand in the sky of a page. */
export function clearOf(node) { const sky = node.querySelector('.sky'); if (!sky?.querySelector('h1,.lead,.when')) return 0; return Math.max(...[...sky.children].filter(c => !c.matches('.signs')).map(c => c.offsetTop + c.offsetHeight)) + 22; }
/** Called with every picture of the world, for words that stand in it. */
export const onPicture = f => { follow = f; f?.(); };
export const daysTo = i => dayOf(stateOf(i, untilOf(store.lib, i)).due, zone()) - dayOf(Date.now(), zone());
/** One bird for each thing that returns, above the ridge of its day. */
export function sameBirds(extra = []) { const now = Date.now(); world.setBirds(itemsOf(store.lib).filter(i => !i.still || extra.includes(i.id)).map(i => ({ id: i.id, paper: store.lib.topics[i.topic]?.paper ?? 7, presence: clarity(i, now), group: Math.max(0, ridgeOf(daysTo(i))) }))); world.setMine(rooted(store.lib)); }
/** The sky of an hour as a background, and the ink that can be read on it. */
export function skyOf(hour) { if (!files) return { css: isNight(hour) ? '#0B2A33' : '#9FC9CF', ink: isNight(hour) ? '#F7FBF9' : '#10211F' }; const s = skyAt(files.sky, hour), mid = s.mid[0] * .3 + s.mid[1] * .59 + s.mid[2] * .11; return { css: `linear-gradient(${hex(s.zenith)}, ${hex(s.mid)} 46%, ${hex(s.horizon)} 74%, ${hex(s.far)} 74.5%, ${hex(s.near)})`, ink: mid > .5 ? '#10211F' : '#F7FBF9' }; }
