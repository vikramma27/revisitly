import { store } from './store.js';
import { startScene, world, sitOn, clearOf, sameBirds, light, setStill } from './scene.js';
import { el, icon, closeSheets, topSheet, say, quiet, hush } from './ui.js';
import { play } from './sound.js';
import { today } from './today.js';
import { library, topic } from './library.js';
import { item } from './item.js';
import { search } from './search.js';
import { you } from './you.js';
import { start, brought } from './start.js';
import { catchIt, catchFromAddress } from './catch.js';
import { visiting } from './visit.js';
import { reading } from './viewer.js';
import { autoSync } from './sync.js';

const stage = document.getElementById('stage'), bar = document.getElementById('bar');
const PAGES = { today, library, topic, item, search, you, start };
const TABS = [['today', 'Today'], ['library', 'Library'], ['', 'Save'], ['search', 'Search'], ['you', 'You']];
let page = null, depth = 0; const scrolls = new Map();

export const go = (to, { replace } = {}) => { const h = '#/' + to; if (location.hash === h) { if (page?.name === 'start') route(); return; } if (replace) { history.replaceState({ depth }, '', h); route(); } else { history.pushState({ depth: ++depth }, '', h); route(); } };
export const back = (to = 'today') => { if (depth > 0) history.back(); else go(to, { replace: true }); };

function drawBar() {
  bar.replaceChildren(...TABS.map(([id, name]) => id ? el('a.tab', { href: '#/' + id, 'data-tab': id, onclick: e => { e.preventDefault(); closeSheets(); if (page?.name === id) stage.scrollTo({ top: 0, behavior: store.prefs.still ? 'auto' : 'smooth' }); else { play('tap'); go(id); } } }, icon(id), el('span', null, name)) : el('button.tab.save', { type: 'button', onclick: () => catchIt() }, el('i', null, icon('plus', 26)), el('span', null, name))));
}
function markTab(id) { const tabs = [...bar.querySelectorAll('.tab')]; tabs.forEach(t => t.dataset.tab === id ? t.setAttribute('aria-current', 'page') : t.removeAttribute('aria-current')); const k = TABS.findIndex(t => t[0] === id); bar.style.setProperty('--at', Math.max(0, k)); bar.classList.toggle('nowhere', k < 0); }

function route() {
  const [name, ...rest] = decodeURIComponent(location.hash.replace(/^#\/?/, '')).split('?')[0].split('/'); const want = store.prefs.started ? (PAGES[name] && name !== 'start' ? name : 'today') : 'start';
  closeSheets(); show(want, rest.join('/'));
}
/** The tabs are neighbours on one strip of folded paper: it is pulled along, one panel folds away while the next opens. Deeper pages rise from the paper. The camera glides on behind them and never cuts. */
function show(name, arg) {
  const old = page, key = name + '/' + (arg ?? ''); if (old) { scrolls.set(old.key, stage.scrollTop); old.leave?.(); }
  if (old) hush(); const made = PAGES[name](arg ?? '', { go, back }); if (!made) return go('library', { replace: true }); const was = stage.scrollTop, i0 = TABS.findIndex(t => t[0] === old?.name), i1 = TABS.findIndex(t => t[0] === name), how = i0 >= 0 && i1 >= 0 ? (i1 > i0 ? 'on' : 'off') : i1 >= 0 ? 'down' : 'up';
  page = { name, key, arg, ...made }; const node = page.node; node.classList.add('page', name);
  if (old) { old.node.classList.remove('entering', 'to-on', 'to-off', 'to-up', 'to-down'); old.node.classList.add('leaving', 'to-' + how); old.node.style.top = -was + 'px'; old.node.inert = true; setTimeout(() => old.node.remove(), quiet() ? 0 : 430); node.classList.add('entering', 'to-' + how); setTimeout(() => node.classList.remove('entering', 'to-' + how), 700); }
  stage.append(node); stage.scrollTop = scrolls.get(key) ?? 0; world.scroll(stage.scrollTop);
  world.go(page.place ?? name, { clear: clearOf(node) }); sitOn(page.perch ?? null); world.focus(page.focus?.() ?? null);
  bar.hidden = name === 'start'; markTab(page.tab ?? name); document.title = (page.title ? page.title + ' · ' : '') + 'Revisitly';
  if (old) stage.focus({ preventScroll: true });
}
/** The library changed: draw the page again where it is, unless somebody is writing on it. */
function again(why) { if (!page || visiting()) return; if (page.name !== 'start') sameBirds(); if (why === 'typing') return; if (page.redraw) { page.redraw(why); world.focus(page.focus?.() ?? null); return; } }

async function begin() {
  await store.start(); setStill(); await startScene(document.getElementById('world'), document.getElementById('front')); document.documentElement.classList.toggle('still', store.prefs.still);
  sameBirds(); drawBar(); const plan = catchFromAddress(); history.replaceState({ depth: 0 }, '', location.hash || '#/today'); route();
  store.on(why => { if (why === 'prefs') light(); again(why); }); addEventListener('popstate', e => { if (topSheet()) closeSheets(); reading()?.close(); depth = e.state?.depth ?? 0; route(); });
  stage.addEventListener('scroll', () => world.scroll(stage.scrollTop), { passive: true });
  stage.addEventListener('pointerdown', e => { if (!e.target.closest('.leaf,.first-page,button,a,input,textarea')) { const id = world.pick(e.clientX, e.clientY); if (id && store.item(id) && page.name !== 'start') go('item/' + id); else world.startle(e.clientX, e.clientY); } });
  addEventListener('keydown', e => { if (e.target.closest?.('input,textarea,select,[contenteditable]') || e.ctrlKey || e.metaKey || e.altKey || topSheet() || visiting() || reading() || !store.prefs.started) return; const k = e.key.toLowerCase(); if (k === 'n') { e.preventDefault(); catchIt(); } else if (k === '/') { e.preventDefault(); go('search'); } else if (k === 'escape' && !TABS.some(t => t[0] === page.name)) back('library'); else if ('1234'.includes(k)) go(['today', 'library', 'search', 'you'][k - 1]); });
  addEventListener('paste', e => { if (e.target.closest?.('input,textarea') || !store.prefs.started || topSheet() || reading() || visiting()) return; const f = [...e.clipboardData.files]; if (f.length) return catchIt({ all: f }); const t = e.clipboardData.getData('text'); if (t.trim()) catchIt({ text: t }); });
  // Anything can be dropped onto the page: files, pictures, links from another window.
  const drag = on => document.body.classList.toggle('dropping', on); addEventListener('dragover', e => { if (!store.prefs.started || visiting()) return; e.preventDefault(); drag(true); }); addEventListener('dragleave', e => { if (!e.relatedTarget) drag(false); }); addEventListener('drop', e => { e.preventDefault(); drag(false); if (!store.prefs.started || visiting()) return; const f = [...e.dataTransfer.files], t = e.dataTransfer.getData('text/uri-list') || e.dataTransfer.getData('text'); closeSheets(); if (f.length) catchIt({ all: f }); else if (t.trim()) catchIt({ text: t.trim() }); });
  if (store.broken) say(store.broken); if (store.prefs.started) { const given = plan ?? (t => t && { text: t })(brought()); if (given) catchIt(given); }
  autoSync(); if ('serviceWorker' in navigator && isSecureContext) navigator.serviceWorker.register('sw.js').catch(() => {});
  navigator.setAppBadge && setTimeout(() => badge(), 1500); window.ready = true;
}
async function badge() { const { today: due } = await import('../core/library.js'); const n = due(store.lib, Date.now(), new Date().getTimezoneOffset(), store.prefs.limit).items.length; (n ? navigator.setAppBadge(n) : navigator.clearAppBadge()).catch?.(() => {}); }
begin();
