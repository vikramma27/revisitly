// Small pieces of paper: making elements, signs, sheets, messages.
import { el, icon, bird } from './dom.js';
import { store } from './store.js';
import { layer } from './layers.js';
export { el, icon, bird };

export const button = (label, onclick, { kind = 'plain', sign, ...more } = {}) => el('button.btn.' + kind, { type: 'button', onclick, ...more }, sign && icon(sign, 20), el('span', null, label));
/** Keeps the keyboard inside a layer, and lets Escape leave it. */
export function trap(root, leave) { root.addEventListener('keydown', e => { if (e.key === 'Escape') { e.stopPropagation(); e.preventDefault(); leave(); } if (e.key === 'Tab') { const f = [...root.querySelectorAll('button,a[href],input,textarea,select,iframe,video,[tabindex="0"]')].filter(x => !x.disabled && x.getClientRects().length); if (!f.length) return; const a = f[0], z = f.at(-1); if (e.shiftKey && document.activeElement === a) { z.focus(); e.preventDefault(); } else if (!e.shiftKey && document.activeElement === z) { a.focus(); e.preventDefault(); } } }); }
export const round = (sign, label, onclick, more) => el('button.round', { type: 'button', 'aria-label': label, title: label, onclick, ...more }, icon(sign));

// ---- a message at the bottom, with a way back
/** A message goes when the page changes, unless it was said just now. */
let gone, told = 0, held = 0, next = [], turn = 0; const clear = keep => { clearTimeout(gone); clearTimeout(turn); next = keep ?? []; held = turn = 0; document.getElementById('say').replaceChildren(); if (next.length) follow(); };
export const hush = () => { const now = performance.now(); if (now - told >= 700) clear(next.filter(n => now - n.at < 700)); };
export const unsay = () => clear();
/** Says something for a few seconds. What can still be undone or taken up again is not pushed away by the next message: that one waits until the first could be read. */
export function say(text, undo, label = 'Undo', long) {
  const now = performance.now(), one = Object.assign([text, undo, label, long], { at: now }); if (!next.length && (held <= now || !document.getElementById('say').firstChild)) return show(...one); next.push(one); turn ||= setTimeout(follow, Math.max(0, held - now));
}
function follow() { turn = 0; const n = next.shift(); if (!n) return; show(...n); if (next.length) turn = setTimeout(follow, Math.max(400, held - performance.now())); }
function show(text, undo, label, long) {
  const box = document.getElementById('say'); clearTimeout(gone); told = performance.now(); held = undo ? told + 2600 : told + 900; const m = el('div.said', null, el('span', null, text), undo && el('button', { type: 'button', onclick: () => { held = 0; m.remove(); undo(); } }, label)); box.replaceChildren(m); gone = setTimeout(() => { m.classList.add('off'); setTimeout(() => m.remove(), 250); }, long ? 14000 : undo ? 6500 : 3600);
}

// ---- sheets of paper that come up over the page
let opened = [];
const LIST = 'button,a[href],input,textarea,select,[tabindex]', nameFor = e => e.getAttribute('aria-label') ?? e.querySelector('b')?.textContent ?? e.textContent.trim();
/** Remembers which control has the keyboard. After the page was drawn anew it gives the one that took its place. */
export function marked(e, root = document) { if (!e || e === document.body || e === root) return () => null; const tag = e.tagName, name = nameFor(e), k = [...root.querySelectorAll(LIST)].indexOf(e); return () => { if (e.isConnected) return e; const l = [...root.querySelectorAll(LIST)]; return l.find(x => x.tagName === tag && nameFor(x) === name) ?? (l[k]?.tagName === tag ? l[k] : null); }; }

export function sheet(title, build, { wide, onclose } = {}) {
  const before = marked(document.activeElement); let done = false;
  const close = result => { if (done) return; done = true; off(); opened = opened.filter(o => o !== me); veil.classList.add('off'); setTimeout(() => veil.remove(), 260); document.body.classList.toggle('under', opened.length > 0); (before() ?? document.getElementById('stage'))?.focus({ preventScroll: true }); onclose?.(result); };
  const head = el('h2.cut', { id: 'sheet-title' }, title), body = el('div.sheet-body'), page = el('section.pop', { role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'sheet-title', class: wide ? 'wide' : '' }, el('header', null, head, round('close', 'Close', () => close())), body);
  const veil = el('div.veil', { onpointerdown: e => { if (e.target === veil) close(); } }, page), me = { close, page };
  body.append(...[build(close, page, head)].flat().filter(Boolean)); document.getElementById('over').append(veil); opened.push(me); const off = layer(() => close()); document.body.classList.add('under');
  trap(page, () => close());
  requestAnimationFrame(() => (page.querySelector('[autofocus]') ?? page.querySelector('input,textarea') ?? page.querySelector('button'))?.focus({ preventScroll: true })); return me;
}
export const topSheet = () => opened.at(-1);
export const closeSheets = () => [...opened].forEach(o => o.close());
export function choose(title, options, more) { return new Promise(ok => { let got; sheet(title, close => [more?.text && el('p.quiet', null, more.text), el('div.choices', null, options.map(o => el('button.choice', { type: 'button', class: o.bad ? 'bad' : '', onclick: () => { got = o.value; close(); } }, o.bird != null ? bird(o.bird, 'sit', 30) : icon(o.sign ?? 'next'), el('span', null, el('b', null, o.label), o.text && el('small', null, o.text)), o.on && icon('check'))))], { onclose: () => ok(got) }); }); }

// ---- words for time
const day = new Intl.DateTimeFormat(undefined, { weekday: 'long' }), date = new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'long' }), full = new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'long', year: 'numeric' });
export const dateOf = t => new Date(t).getFullYear() === new Date().getFullYear() ? date.format(t) : full.format(t);
export function inDays(n, t) { return n <= 0 ? 'today' : n === 1 ? 'tomorrow' : n < 7 ? 'on ' + day.format(t) : 'on ' + (n < 330 ? date.format(t) : dateOf(t)); }
export function ago(t, now = Date.now()) { const n = Math.floor((new Date(now).setHours(0, 0, 0, 0) - new Date(t).setHours(0, 0, 0, 0)) / 86400000 + .5); return n <= 0 ? 'today' : n === 1 ? 'yesterday' : n < 14 ? n + ' days ago' : 'on ' + dateOf(t); }
export const span = n => n <= 1 ? 'tomorrow' : n < 14 ? n + ' days' : n < 60 ? Math.round(n / 7) + ' weeks' : n < 360 ? Math.round(n / 30.4) + ' months' : 'a year';
export const count = (n, one, many = one + 's') => n + ' ' + (n === 1 ? one : many);
export const zone = () => new Date().getTimezoneOffset();
export const saveFile = (name, text, type) => { const a = el('a', { href: URL.createObjectURL(text instanceof Blob ? text : new Blob([text], { type })), download: name }); document.body.append(a); a.click(); a.remove(); setTimeout(() => URL.revokeObjectURL(a.href), 9000); };
export const grow = t => { t.style.height = 'auto'; t.style.height = t.scrollHeight + 2 + 'px'; };
export const quiet = () => store.prefs.still || matchMedia('(prefers-reduced-motion: reduce)').matches;
