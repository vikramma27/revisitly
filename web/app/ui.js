// Small pieces of paper: making elements, signs, sheets, messages.
import { SIT, FLYING } from '../world/glyph.js';
import { store } from './store.js';

const SVG = 'http://www.w3.org/2000/svg';
export function el(tag, props, ...kids) {
  const [name, ...cls] = tag.split('.'), e = document.createElement(name || 'div'); if (cls.length) e.className = cls.join(' ');
  for (const [k, v] of Object.entries(props ?? {})) {
    if (v == null || v === false) continue;
    if (k.startsWith('on')) e.addEventListener(k.slice(2), v); else if (k === 'style') for (const [n, x] of Object.entries(v)) n.startsWith('--') ? e.style.setProperty(n, x) : e.style[n] = x;
    else if (k === 'class') e.classList.add(...v.split(' ').filter(Boolean)); else if (k in e && !k.includes('-') && !['list', 'form', 'role'].includes(k)) e[k] = v; else e.setAttribute(k, v === true ? '' : v);
  }
  e.append(...kids.flat(9).filter(k => k != null && k !== false && k !== '').map(k => typeof k === 'object' ? k : String(k))); return e;
}
const LINES = { // drawn with straight cuts, like everything here
  today: 'M3 17.5h18M6.5 17.5a5.5 5.5 0 0 1 11 0M12 5.5v3M4.6 9.6l2 2M19.4 9.6l-2 2M7 21h10', library: 'M4 5.5h7l2 2.5h7v12H4zM4 11.5h16M15 8v3.5', plus: 'M12 5v14M5 12h14', search: 'M10.5 4.5l4.2 1.8 1.8 4.2-1.8 4.2-4.2 1.8-4.2-1.8-1.8-4.2 1.8-4.2zM15 15l5 5', you: 'M12 4l3.4 2v3.8L12 12 8.6 9.8V6zM4.5 20l2-5 5.500-1.5 5.500 1.500 2 5z',
  back: 'M14.500 5l-7 7 7 7', next: 'M9.500 5l7 7-7 7', close: 'M6 6l12 12M18 6L6 18', check: 'M4.500 12.500l5 5 10-11', out: 'M8 16L18.500 5.500M10 5.500h8.500V14M15 18.500H5.500V9', link: 'M10 14l4-4M8.500 10.500l-3 3v3l2 2h3l3-3M15.500 13.500l3-3v-3l-2-2h-3l-3 3', note: 'M5 4.500h10l4 4v11H5zM15 4.500v4h4M8.500 12.500h7M8.500 16h5', file: 'M6 3.500h8l4.500 4.500v12.500H6zM14 3.500V8h4.500', video: 'M4 5.500h16v13H4zM10 9l5 3-5 3z', pdf: 'M6 3.500h8l4.500 4.500v12.500H6zM14 3.500V8h4.500M9 12.500h6M9 16h6', audio: 'M5 10v4M9 7v10M13 4.500v15M17 8v8M20.500 10.500v3', page: 'M4 5h16v14H4zM4 9h16M7.500 12.500h9M7.500 15.500h6',
  play: 'M7 4.500l13 7.500-13 7.500z', pause: 'M7 5v14M17 5v14', mark: 'M7 3.500h10V20l-5-4.500L7 20z', list: 'M4 6h2M9 6h11M4 12h2M9 12h11M4 18h2M9 18h11', mic: 'M9.500 4.500h5v9h-5zM5.500 11.500v2l3 4h7l3-4v-2M12 17.500V21', photo: 'M4 7h4l1.500-2.500h5L16 7h4v12H4zM12 9.500l3 1.500v3l-3 1.500-3-1.500v-3z', paste: 'M6 5.500h12V20H6zM9 3.500h6v4H9zM9 12h6M9 15.500h4', stop: 'M7 7h10v10H7z', gone: 'M4 7l6 1 2 8 2-8 6-1-6 5-2 8-2-8z', hazy: 'M3 9.500l4-2 5 2 5-2 4 2M3 14.500l4-2 5 2 5-2 4 2', clear: 'M3 18L14 7M14 7H8M14 7v6M19 3v4M17 5h4', table: 'M4 5h16v14H4zM4 9.700h16M4 14.300h16M10 5v14', filter: 'M4 6h16M7 12h10M10 18h4',
  more: 'M5 11h2v2H5zM11 11h2v2h-2zM17 11h2v2h-2z', edit: 'M5 19l1-4.500L16 4.500l3.500 3.500-10 10zM13.500 7l3.500 3.500', trash: 'M5 7h14M9.500 7V4.500h5V7M7 7l1 12.500h8L17 7', clock: 'M12 4l5.700 2.300L20 12l-2.300 5.700L12 20l-5.700-2.300L4 12l2.300-5.700zM12 8v4.500l3 1.500', sound: 'M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM15.500 9l1.500 3-1.500 3M18.500 6.500l2.500 5.500-2.500 5.500', move: 'M4 6h5l1.500 2H20v10H4zM9 13h6M12.500 10.500L15 13l-2.500 2.500', still: 'M6 4.500h12v15.500l-6-4-6 4z', down: 'M12 4v11M7 11l5 5 5-5M5 20h14', up: 'M12 16V5M7 9.500l5-5 5 5M5 20h14', sun: 'M12 8l3 1.200L16 12l-1 2.800L12 16l-3-1.200L8 12l1-2.800zM12 3v2M12 19v2M3 12h2M19 12h2M5.600 5.600L7 7M17 17l1.400 1.400M5.600 18.400L7 17M17 7l1.400-1.400', sync: 'M5 10a7.500 7.500 0 0 1 13-3l1.500 2M19.500 4.500V9H15M19 14a7.500 7.500 0 0 1-13 3l-1.500-2M4.500 19.500V15H9', spark: 'M12 3.500l2 6.500 6.500 2-6.500 2-2 6.500-2-6.500-6.500-2 6.500-2z', undo: 'M8.500 6L4.500 10l4 4M4.500 10H15l4 4v4', eye: 'M3 12l4.500-4.500h9L21 12l-4.500 4.500h-9zM12 10l2 2-2 2-2-2z', star: 'M4 18L12 5l8 13z', share: 'M12 14V4M8.500 7L12 3.500 15.500 7M6 11H5v9.500h14V11h-1' };
export function icon(name, size = 24) { const s = document.createElementNS(SVG, 'svg'); s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('width', size); s.setAttribute('height', size); s.setAttribute('aria-hidden', 'true'); s.classList.add('i'); const p = document.createElementNS(SVG, 'path'); p.setAttribute('d', LINES[name] ?? LINES.page); s.append(p); return s; }
/** The sign of a thing: a bird that flies, one that sits (it is here today), or a flat page (kept, does not return). */
export function bird(paper, pose = 'sit', size = 28) {
  const s = document.createElementNS(SVG, 'svg'); s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('width', size); s.setAttribute('height', size); s.setAttribute('aria-hidden', 'true'); s.classList.add('bird', 'p' + (paper & 7));
  const G = pose === 'flat' ? [[1, 'M5 4h14v16H5z'], [2, 'M5 4h14L5 20z']] : pose === 'fly' ? FLYING : SIT; for (const [t, d] of G) { const p = document.createElementNS(SVG, 'path'); p.setAttribute('d', d); p.setAttribute('class', 't' + t); s.append(p); } return s;
}
export const button = (label, onclick, { kind = 'plain', sign, ...more } = {}) => el('button.btn.' + kind, { type: 'button', onclick, ...more }, sign && icon(sign, 20), el('span', null, label));
/** Keeps the keyboard inside a layer, and lets Escape leave it. */
export function trap(root, leave) { root.addEventListener('keydown', e => { if (e.key === 'Escape') { e.stopPropagation(); e.preventDefault(); leave(); } if (e.key === 'Tab') { const f = [...root.querySelectorAll('button,a[href],input,textarea,select,iframe,video,[tabindex="0"]')].filter(x => !x.disabled && x.getClientRects().length); if (!f.length) return; const a = f[0], z = f.at(-1); if (e.shiftKey && document.activeElement === a) { z.focus(); e.preventDefault(); } else if (!e.shiftKey && document.activeElement === z) { a.focus(); e.preventDefault(); } } }); }
export const round = (sign, label, onclick, more) => el('button.round', { type: 'button', 'aria-label': label, title: label, onclick, ...more }, icon(sign));

// ---- a message at the bottom, with a way back
/** A message goes when the page changes, unless it was said just now. */
let gone, told = 0; export const hush = () => { if (performance.now() - told < 700) return; clearTimeout(gone); document.getElementById('say').replaceChildren(); };
export const unsay = () => { clearTimeout(gone); document.getElementById('say').replaceChildren(); };
export function say(text, undo, label = 'Undo') {
  const box = document.getElementById('say'); clearTimeout(gone); told = performance.now(); const m = el('div.said', null, el('span', null, text), undo && el('button', { type: 'button', onclick: () => { m.remove(); undo(); } }, label)); box.replaceChildren(m); gone = setTimeout(() => { m.classList.add('off'); setTimeout(() => m.remove(), 250); }, undo ? 6500 : 3600);
}

// ---- sheets of paper that come up over the page
let opened = [];
export function sheet(title, build, { wide, onclose } = {}) {
  const before = document.activeElement; let done = false;
  const close = result => { if (done) return; done = true; opened = opened.filter(o => o !== me); veil.classList.add('off'); setTimeout(() => veil.remove(), 260); document.body.classList.toggle('under', opened.length > 0); before?.focus?.({ preventScroll: true }); onclose?.(result); };
  const head = el('h2.cut', { id: 'sheet-title' }, title), body = el('div.sheet-body'), page = el('section.pop', { role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'sheet-title', class: wide ? 'wide' : '' }, el('header', null, head, round('close', 'Close', () => close())), body);
  const veil = el('div.veil', { onpointerdown: e => { if (e.target === veil) close(); } }, page), me = { close, page };
  body.append(...[build(close, page, head)].flat().filter(Boolean)); document.getElementById('over').append(veil); opened.push(me); document.body.classList.add('under');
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
