import { store } from './store.js';
import { startScene, world, sitOn, sameBirds, light, setStill } from './scene.js';
import { el, icon, closeSheets, topSheet, say } from './ui.js';
import { play } from './sound.js';
import { today } from './today.js';
import { library, topic } from './library.js';
import { item } from './item.js';
import { search } from './search.js';
import { you } from './you.js';
import { start } from './start.js';
import { catchIt, catchFromAddress } from './catch.js';
import { visiting } from './visit.js';
import { autoSync } from './sync.js';

const stage = document.getElementById('stage'), bar = document.getElementById('bar');
const PAGES = { today, library, topic, item, search, you, start };
const TABS = [['today', 'Today'], ['library', 'Library'], ['', 'Save'], ['search', 'Search'], ['you', 'You']];
let page = null, depth = 0; const scrolls = new Map();

export const go = (to, { replace } = {}) => { const h = '#/' + to; if (location.hash === h) { if (page?.name === 'start') route(); return; } if (replace) { history.replaceState({ depth }, '', h); route(); } else { history.pushState({ depth: ++depth }, '', h); route(); } };
export const back = (to = 'today') => { if (depth > 0) history.back(); else go(to, { replace: true }); };

function drawBar() {
  bar.replaceChildren(el('i.mark', { 'aria-hidden': 'true' }), ...TABS.map(([id, name]) => id ? el('a.tab', { href: '#/' + id, 'data-tab': id, onclick: e => { e.preventDefault(); closeSheets(); if (page?.name === id) stage.scrollTo({ top: 0, behavior: store.prefs.still ? 'auto' : 'smooth' }); else { play('tap'); go(id); } } }, icon(id), el('span', null, name)) : el('button.tab.save', { type: 'button', onclick: () => catchIt() }, el('i', null, icon('plus', 26)), el('span', null, name))));
}
function markTab(id) { const tabs = [...bar.querySelectorAll('.tab')]; tabs.forEach(t => t.dataset.tab === id ? t.setAttribute('aria-current', 'page') : t.removeAttribute('aria-current')); const k = TABS.findIndex(t => t[0] === id); bar.style.setProperty('--at', Math.max(0, k)); bar.classList.toggle('nowhere', k < 0); }

function route() {
  const [name, ...rest] = decodeURIComponent(location.hash.replace(/^#\/?/, '')).split('?')[0].split('/'); const want = store.prefs.started ? (PAGES[name] && name !== 'start' ? name : 'today') : 'start';
  closeSheets(); show(want, rest.join('/'));
}
/** One page goes, the next unfolds; the camera glides on behind them and never cuts. */
function show(name, arg) {
  const old = page, key = name + '/' + (arg ?? ''); if (old) { scrolls.set(old.key, stage.scrollTop); old.leave?.(); }
  const made = PAGES[name](arg ?? '', { go, back }); if (!made) return go('library', { replace: true });
  page = { name, key, arg, ...made }; const node = page.node; node.classList.add('page', name);
  old?.node.classList.add('leaving'); setTimeout(() => old?.node.remove(), 170); if (old) old.node.inert = true;
  if (old) node.classList.add('entering'); stage.append(node); stage.scrollTop = scrolls.get(key) ?? 0; world.scroll(stage.scrollTop);
  world.go(page.place ?? name); sitOn(page.perch ?? null); world.focus(page.focus?.() ?? null);
  bar.hidden = name === 'start'; markTab(page.tab ?? name); document.title = (page.title ? page.title + ' · ' : '') + 'Revisitly';
  if (old) stage.focus({ preventScroll: true });
}
/** The library changed: draw the page again where it is, unless somebody is writing on it. */
function again(why) { if (!page || visiting()) return; sameBirds(); if (why === 'typing') return; if (page.redraw) { page.redraw(why); world.focus(page.focus?.() ?? null); return; } }

async function begin() {
  await store.start(); setStill(); await startScene(document.getElementById('world')); document.documentElement.classList.toggle('still', store.prefs.still);
  sameBirds(); drawBar(); const plan = catchFromAddress(); history.replaceState({ depth: 0 }, '', location.hash || '#/today'); route();
  store.on(why => { if (why === 'prefs') light(); again(why); }); addEventListener('popstate', e => { if (topSheet()) { closeSheets(); } depth = e.state?.depth ?? 0; route(); });
  stage.addEventListener('scroll', () => world.scroll(stage.scrollTop), { passive: true });
  stage.addEventListener('pointerdown', e => { if (!e.target.closest('.paper,button,a,input,textarea')) { const id = world.pick(e.clientX, e.clientY); if (id && store.item(id) && page.name !== 'start') go('item/' + id); else world.startle(e.clientX, e.clientY); } });
  addEventListener('keydown', e => { if (e.target.closest?.('input,textarea,select,[contenteditable]') || e.ctrlKey || e.metaKey || e.altKey || topSheet() || visiting() || !store.prefs.started) return; const k = e.key.toLowerCase(); if (k === 'n') { e.preventDefault(); catchIt(); } else if (k === '/') { e.preventDefault(); go('search'); } else if (k === 'escape' && !TABS.some(t => t[0] === page.name)) back('library'); else if ('1234'.includes(k)) go(['today', 'library', 'search', 'you'][k - 1]); });
  addEventListener('paste', e => { if (e.target.closest?.('input,textarea') || !store.prefs.started || topSheet()) return; const t = e.clipboardData.getData('text'); if (t.trim()) catchIt({ text: t }); });
  if (store.broken) say(store.broken); if (plan && store.prefs.started) catchIt(plan);
  autoSync(); if ('serviceWorker' in navigator && isSecureContext) navigator.serviceWorker.register('sw.js').catch(() => {});
  navigator.setAppBadge && setTimeout(() => badge(), 1500); window.ready = true;
}
async function badge() { const { today: due } = await import('../core/library.js'); const n = due(store.lib, Date.now(), new Date().getTimezoneOffset(), store.prefs.limit).items.length; (n ? navigator.setAppBadge(n) : navigator.clearAppBadge()).catch?.(() => {}); }
begin();
