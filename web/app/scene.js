// The world behind the pages. Without WebGL the app works just the same, in front of a painted sky.
import { World, loadWorld, PLACES } from '../world/world.js';
import { isNight, skyAt } from '../world/math.js';
import { store } from './store.js';
import { itemsOf, clarity } from '../core/library.js';
import { quiet } from './ui.js';

const nothing = new Proxy({}, { get: (_, k) => k === 'none' ? true : ['fold', 'unfold'].includes(k) ? () => Promise.resolve() : k === 'pick' ? () => null : () => {} });
export let world = nothing; let perch = null, files;
const PLACE = { ...PLACES, visit: { eye: [0, 5.4, -4], yaw: .04, horizon: .8, centre: [0, 15, -36], spread: 1.1 } };

export function hourNow() { const d = new Date(), s = store.prefs.sky; return s === 'day' ? 10 : s === 'night' ? 22 : s === 'system' ? (matchMedia('(prefers-color-scheme: dark)').matches ? 22 : 10) : d.getHours() + d.getMinutes() / 60; }
export function light(hour = hourNow(), now) { const n = isNight(hour); document.documentElement.classList.toggle('night', n); world.setHour(hour, now); world.sheetInk = n ? [.059, .145, .165] : [.988, .988, .98]; if (files) { const s = skyAt(files.sky, hour), m = document.querySelector('meta[name=theme-color]'); const h = c => '#' + c.map(x => Math.round(x * 255).toString(16).padStart(2, '0')).join(''); m.content = h(s.zenith); document.body.style.background = `linear-gradient(${h(s.zenith)}, ${h(s.mid)} 34%, ${h(s.horizon)} 52%, ${h(s.near)})`; } }

export async function startScene(canvas) {
  try { files = await loadWorld('../world/'); world = new World(canvas, files, { still: quiet(), places: PLACE }); world.size(); } catch (e) { console.warn('Without the moving world:', e.message); canvas.remove(); world = nothing; }
  light(undefined, true); if (world.none) return; layout(); addEventListener('resize', layout);
  world.onframe = () => perch?.(); world.start();
  document.addEventListener('visibilitychange', () => document.hidden ? world.stop() : world.start());
  setInterval(() => { if (store.prefs.sky === 'clock' && !holdLight) light(); }, 60000);
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => light()); matchMedia('(prefers-reduced-motion: reduce)').addEventListener('change', () => setStill());
  addEventListener('pointermove', e => { if (e.pointerType === 'mouse') world.tilt(e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1); }, { passive: true });
}
let holdLight = false; export const hold = on => holdLight = on;
export function setStill() { if (world.none) return; world.still = quiet(); world.settled = false; world.dirty = true; document.documentElement.classList.toggle('still', quiet()); }
export const wide = () => innerWidth >= 900;
function layout() { if (world.none) return; world.offset = wide() ? .2 : 0; world.size(); world.gather(); world.dirty = true; }
/** While the page shows an edge of paper, the birds that are back sit on it. f gives [{ id, x, y, size }] or nothing. */
export function sitOn(f) { const was = perch; perch = f ? () => world.perch(f()) : null; if (!f && was) world.perch([]); if (f) world.perch(f()); }
export function sameBirds(extra = []) { const now = Date.now(); world.setBirds([...itemsOf(store.lib).filter(i => !i.still || extra.includes(i.id)).map(i => ({ id: i.id, paper: store.lib.topics[i.topic]?.paper ?? 7, presence: clarity(i, now) }))]); }
