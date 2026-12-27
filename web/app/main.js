import { store } from './store.js';
import { voices } from './cover.js';
import { startScene, world, sitOn, clearOf, floorOf, sameBirds, light, setStill, wide } from './scene.js';
import { el, icon, button, sheet, closeSheets, topSheet, say, quiet, hush, marked } from './ui.js';
import { dayOf } from '../core/schedule.js';
import { play } from './sound.js';
import { clearOut } from './looks.js';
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
import { counting } from './count.js';
import { plan as remindPlan, watch as remindWatch } from './call.js';
import { above, flag, seats } from './above.js';
import * as layers from './layers.js';

const stage = document.getElementById('stage'), bar = document.getElementById('bar');
const PAGES = { today, above, library, topic, item, search, you, start };
const TABS = [['today', 'Today'], ['library', 'Library'], ['', 'Save'], ['search', 'Search'], ['you', 'You']];
let page = null, depth = 0, named = null; const scrolls = new Map();

export const go = (to, { replace } = {}) => { if (layers.spent()) return layers.then(() => go(to, { replace })); const h = '#/' + to; if (location.hash === h) { if (page?.name === 'start') route(); return; } if (replace) { history.replaceState({ depth }, '', h); route(); } else { history.pushState({ depth: ++depth }, '', h); route(); } };
export const back = (to = 'today') => { if (layers.spent()) return layers.then(() => back(to)); if (depth > 0) history.back(); else go(to, { replace: true }); };

/** A new version of the app that has been fetched since the last visit takes over before anything is shown. True: this page is about to load again. */
async function renewed() {
  const w = navigator.serviceWorker; if (!w?.controller) return false; const next = (await w.getRegistration().catch(() => null))?.waiting; if (!next) return false;
  return new Promise(ok => { const c = new MessageChannel(), late = setTimeout(() => ok(false), 1500); c.port1.onmessage = e => { if (!e.data) { clearTimeout(late); ok(false); } }; w.addEventListener('controllerchange', () => { clearTimeout(late); ok(true); location.reload(); }, { once: true }); next.postMessage('now', [c.port2]); });
}

function drawBar() {
  bar.replaceChildren(...TABS.map(([id, name]) => id ? el('a.tab', { href: '#/' + id, 'data-tab': id, onclick: e => { e.preventDefault(); closeSheets(); if (page?.name === id) stage.scrollTo({ top: 0, behavior: store.prefs.still ? 'auto' : 'smooth' }); else { play('tap'); go(id); } } }, icon(id), el('span', null, name)) : el('button.tab.save', { type: 'button', onclick: () => catchIt() }, el('i', null, icon('plus', 26)), el('span', null, name))));
}
function markTab(id) { const tabs = [...bar.querySelectorAll('.tab')]; tabs.forEach(t => t.dataset.tab === id ? t.setAttribute('aria-current', 'page') : t.removeAttribute('aria-current')); const k = TABS.findIndex(t => t[0] === id); bar.style.setProperty('--at', Math.max(0, k)); bar.classList.toggle('nowhere', k < 0); }

function route() {
  layers.at(location.hash); let to = location.hash.replace(/^#\/?/, ''); try { to = decodeURIComponent(to); } catch { to = ''; } const [name, ...rest] = to.split('?')[0].split('/'); const want = store.prefs.started ? (PAGES[name] && name !== 'start' ? name : 'today') : 'start';
  closeSheets(); show(want, rest.join('/'));
}
/** The tabs are neighbours on one strip of folded paper: it is pulled along, one panel folds away while the next opens. Deeper pages rise from the paper. The camera glides on behind them and never cuts. */
function show(name, arg) {
  const old = page, key = name + '/' + (arg ?? ''); if (old) { scrolls.set(old.key, stage.scrollTop); old.leave?.(); }
  if (old) hush(); const made = PAGES[name](arg ?? '', { go, back, again: () => standing() }); if (!made) return go('library', { replace: true }); const was = stage.scrollTop, i0 = TABS.findIndex(t => t[0] === old?.name), i1 = TABS.findIndex(t => t[0] === name), how = name === 'above' ? 'climb' : old?.name === 'above' ? 'land' : i0 >= 0 && i1 >= 0 ? (i1 > i0 ? 'on' : 'off') : i1 >= 0 ? 'down' : 'up';
  page = { name, key, arg, ...made }; const node = page.node; node.classList.add('page', name);
  if (old) { old.node.classList.remove('entering', 'to-on', 'to-off', 'to-up', 'to-down', 'to-climb', 'to-land'); old.node.classList.add('leaving', 'to-' + how); old.node.style.top = -was + 'px'; old.node.inert = true; setTimeout(() => old.node.remove(), quiet() ? 0 : 430); node.classList.add('entering', 'to-' + how); setTimeout(() => node.classList.remove('entering', 'to-' + how), 700); }
  stage.append(node); stage.scrollTop = scrolls.get(key) ?? 0; world.scroll(stage.scrollTop);
  world.go(page.place ?? name, { clear: clearOf(node), floor: name === 'above' ? floorOf() : 0 }); sitOn(page.perch ?? null); world.focus(page.focus?.() ?? null); world.order = seats().map; world.sitDown(page.seats?.() ?? null); named?.show(null);
  standing(); bar.hidden = name === 'start'; markTab(page.tab ?? name); document.title = (page.title ? page.title + ' · ' : '') + 'Revisitly';
  if (old) stage.focus({ preventScroll: true });
}
/** The library changed: draw the page again where it is, unless somebody is writing on it. */
function again(why) { if (!page || visiting()) return; const a = document.activeElement, seat = page.node.contains(a) ? marked(a, page.node) : null; draw(why); const e = seat?.(); if (e && e !== document.activeElement) e.focus({ preventScroll: true }); }
function draw(why) { if (page.name !== 'start') { sameBirds(); world.order = seats().map; if (page.seats) world.sitDown(page.seats()); } if (why === 'typing') return; if (page.redraw) { page.redraw(why); standing(); world.focus(page.focus?.() ?? null); return; } }
/** On a wide screen what the page is about stands large in front of the mountains, set up like a page in a pop-up book. */
function standing() { const old = document.getElementById('large'), it = wide() ? page.beside?.() ?? null : null; if (old && it && old.firstChild === it) return; if (old) { old.id = ''; old.inert = true; old.classList.add('off'); setTimeout(() => old.remove(), quiet() ? 0 : 320); } if (it) document.body.append(el('aside', { id: 'large', class: 'large' + (visiting() ? ' aside' : ''), 'aria-label': 'Large' }, it)); }
let broad = null, room = 0; addEventListener('resize', () => { clearTimeout(room); room = setTimeout(() => { const now = wide() ? innerWidth + 'x' + innerHeight : ''; if (now !== broad && page && !visiting() && (now || broad)) { if (!page.node.contains(document.activeElement) || !document.activeElement.matches('input,textarea')) draw('size'); } broad = now; }, 220); });

async function begin() {
  await Promise.all([store.start(), voices()]); if (await renewed()) return; setStill(); await startScene(document.getElementById('world'), document.getElementById('front')); document.documentElement.classList.toggle('still', store.prefs.still);
  sameBirds(); drawBar(); let given = catchFromAddress(); history.replaceState({ depth: 0 }, '', location.hash || '#/today'); route();
  store.on(why => { if (why === 'prefs') { light(); if (given && store.prefs.started) { const g = given; given = null; setTimeout(() => catchIt(g), 700); } } if (why === 'broken') noRoom(true); if (why === 'mended') { noRoom(false); say('There is room again. Everything is kept.'); } again(why); });
  addEventListener('popstate', e => { if (layers.popped()) return; if (topSheet()) closeSheets(); reading()?.close(); depth = e.state?.depth ?? 0; route(); }); addEventListener('page-again', route);
  stage.addEventListener('scroll', () => world.scroll(stage.scrollTop), { passive: true });
  // A tap on a bird opens it. A finger that only starts to pull or to scroll there does not.
  const inSky = e => page.name !== 'above' && !e.target.closest('.leaf,.first-page,button,a,input,textarea'), bird = e => { const id = page.name === 'start' ? null : world.pick(e.clientX, e.clientY); return id && store.item(id) ? id : null; }; let under = null;
  stage.addEventListener('pointerdown', e => { under = inSky(e) ? bird(e) : null; if (inSky(e) && !under) world.startle(e.clientX, e.clientY); }); stage.addEventListener('click', e => { if (under && inSky(e)) { const id = under; under = null; go('item/' + id); } });
  // Beside a wide page lies the whole land: the name of whoever is under the pointer.
  named = flag({ go }); document.body.append(named); const each = world.onframe; world.onframe = w => { each?.(w); if (named.of) named.place(); }; let last = 0; addEventListener('pointermove', e => { if (e.pointerType !== 'mouse' || page.name === 'above' || page.name === 'start' || innerWidth < 900 || e.timeStamp - last < 50) return; last = e.timeStamp; if (named.contains(e.target)) return; named.show(topSheet() || visiting() || reading() || e.target.closest?.('.leaf,button,a,.pop,.veil,#bar') ? null : world.pick(e.clientX, e.clientY, 26)); if (named.of) named.place(); }, { passive: true });
  addEventListener('keydown', e => { if (e.key === 'Escape' && topSheet()) { e.preventDefault(); closeSheets(); } }); // also in the moment before the sheet has the keyboard
  addEventListener('keydown', e => { if (e.defaultPrevented || e.target.closest?.('input,textarea,select,[contenteditable]') || e.ctrlKey || e.metaKey || e.altKey || topSheet() || visiting() || reading() || !store.prefs.started) return; const k = e.key.toLowerCase(); if (k === 'n') { e.preventDefault(); catchIt(); } else if (k === '/') { e.preventDefault(); go('search'); } else if (k === 'escape' && !TABS.some(t => t[0] === page.name)) back('library'); else if ('1234'.includes(k)) go(['today', 'library', 'search', 'you'][k - 1]); });
  addEventListener('paste', e => { if (e.target.closest?.('input,textarea') || !store.prefs.started || topSheet() || reading() || visiting()) return; const f = [...e.clipboardData.files]; if (f.length) return catchIt({ all: f }); const t = e.clipboardData.getData('text'); if (t.trim()) catchIt({ text: t }); });
  // Anything can be dropped onto the page: files, pictures, links from another window.
  const drag = on => document.body.classList.toggle('dropping', on); addEventListener('dragover', e => { if (!store.prefs.started || visiting()) return; e.preventDefault(); drag(true); }); addEventListener('dragleave', e => { if (!e.relatedTarget) drag(false); }); addEventListener('drop', e => { e.preventDefault(); drag(false); if (!store.prefs.started || visiting()) return; const f = [...e.dataTransfer.files], t = e.dataTransfer.getData('text/uri-list') || e.dataTransfer.getData('text'); closeSheets(); if (f.length) catchIt({ all: f }); else if (t.trim()) catchIt({ text: t.trim() }); });
  if (store.broken) noRoom(true); if (store.prefs.started) { const g = given ?? (t => t && { text: t })(brought()); given = null; if (g) catchIt(g); }
  setTimeout(() => clearOut().catch(() => {}), 9000);
  // A page that stays open over night shows the new day.
  let today1 = dayOf(Date.now(), new Date().getTimezoneOffset()), dawn; const watch = () => { clearTimeout(dawn); const d = dayOf(Date.now(), new Date().getTimezoneOffset()); if (d !== today1) { today1 = d; light(); badge(); again('day'); } if (document.visibilityState === 'visible') { const n = new Date(), to = new Date(n).setHours(n.getHours() < 4 ? 4 : 28, 0, 5, 0) - n; dawn = setTimeout(watch, Math.min(to, 36e5)); } }; document.addEventListener('visibilitychange', watch); addEventListener('focus', watch); watch();
  let soon; store.on(() => { clearTimeout(soon); soon = setTimeout(() => remindPlan(), 1500); }); remindPlan(); remindWatch(); autoSync(); counting(); if ('serviceWorker' in navigator && isSecureContext) navigator.serviceWorker.register('sw.js').catch(() => {});
  setTimeout(() => badge(), 1500); window.ready = true;
}
/** Stays there for as long as the newest changes are only in memory. */
function noRoom(on) {
  document.getElementById('room')?.remove(); if (!on) return;
  document.body.append(el('button', { id: 'room', type: 'button', role: 'alert', onclick: () => sheet('What to do', close => [el('p', null, store.broken), button('Take everything with you', () => { close(); go('you'); }, { kind: 'main' }), button('Try again', async () => { close(); await store.flush(); if (store.broken) say('There is still no room.'); }), el('p.quiet', null, 'Large videos and recordings take the most room. Deleted things leave it after 30 days, or at once with “Empty” under You, Recently deleted.')]) }, el('b', null, 'Not kept yet'), el('span', null, 'The browser has no room left. What to do?')));
}
async function badge() { if (!navigator.setAppBadge) return; const { today: due } = await import('../core/library.js'); const n = due(store.lib, Date.now(), new Date().getTimezoneOffset(), store.prefs.limit).items.length; (n ? navigator.setAppBadge(n) : navigator.clearAppBadge()).catch?.(() => {}); }
begin();
