// Above the ridges: the sky was pulled down, the camera stands higher, and every bird sits on the ridge of its return, the earliest on the left.
import { store } from './store.js';
import { el, round, count, inDays, topSheet } from './ui.js';
import { itemsOf, stateOf, untilOf, ridgeOf } from '../core/library.js';
import { DAY } from '../core/schedule.js';
import { world, wide, daysTo, onPicture } from './scene.js';
import { nameOf, asked, ridges } from './today.js';
import { play } from './sound.js';

const due = i => stateOf(i, untilOf(store.lib, i)).due, ridge = i => Math.max(0, ridgeOf(daysTo(i)));
/** Where everybody sits: id → [ridge, 0 to 1 across the picture], and how large they are there. */
export function seats(from = wide() ? .5 : .3, to = wide() ? .95 : .95) {
  const rows = [[], [], [], [], []], out = new Map(), px = []; for (const i of itemsOf(store.lib)) if (!i.still) rows[ridge(i)].push([due(i), i.id]);
  rows.forEach((r, k) => { r.sort((a, b) => a[0] - b[0]); const gap = (to - from) / Math.max(r.length, 3); r.forEach((x, n) => out.set(x[1], [k, from + gap * (n + .5)])); px.push(Math.max(13, Math.min([54, 44, 36, 29, 24][k] * Math.min(1, innerHeight / 640), gap * innerWidth * 1.7))); });
  return { map: out, px };
}
/** The name of the bird under the finger, on a flag beside it. */
export function flag(nav) {
  const name = el('b'), when = el('small'), node = el('a.flag', { hidden: true, onclick: e => { e.preventDefault(); nav.go('item/' + node.of); } }, name, when); node.of = null;
  node.show = id => { const i = id && store.item(id); if (!i) { if (node.of) { node.of = null; node.hidden = true; world.point(null); } return; } if (id === node.of) return; node.of = id; const n = daysTo(i); name.replaceChildren(...[n <= 0 ? asked(i) : nameOf(i)].flat()); when.textContent = n <= 0 ? 'back today' : 'returns ' + inDays(n, Date.now() + n * DAY); node.href = '#/item/' + id; node.className = 'flag p' + (store.topic(i.topic)?.paper ?? 7); node.hidden = false; world.point(id); node.place(); };
  node.place = () => { if (node.hidden) return; const p = world.where(node.of); if (!p) return node.show(null); const w = node.offsetWidth, h = node.offsetHeight, x = Math.max(10, Math.min(innerWidth - w - 10, p.x - w * .3)), up = p.y - p.r - h - 14; node.style.transform = `translate(${x.toFixed(1)}px,${Math.max(8, up).toFixed(1)}px)`; node.style.setProperty('--foot-x', (p.x - x).toFixed(1) + 'px'); };
  return node;
}
export function above(_, nav) {
  const node = el('main'), all = itemsOf(store.lib).filter(i => !i.still), tag = flag(nav); let signs, down = false;
  const mine = () => seats(wide() ? .14 : .3, .95), order = () => [...mine().map.keys()];
  const at = e => { const id = world.pick(e.clientX, e.clientY, e.pointerType === 'mouse' ? 30 : 54); if (id && id !== tag.of) play('tap'); if (id || e.type === 'pointerdown') tag.show(id); };
  const draw = () => {
    signs = ridges(nav, [.02, .02, .02, .02, .02]); node.replaceChildren(el('header.sky', null, el('div.tools', null, round('back', 'Back down', () => nav.back('today'))), el('h1.cut', null, 'On their way'), el('p.lead', null, all.length ? `${count(all.length, 'thing')}. The nearest ridge is ${all.some(i => daysTo(i) <= 0) ? 'today' : 'tomorrow'}. Touch a bird.` : 'Nobody is on the way yet.')), signs); document.body.append(tag);
  };
  // The land is wider than the page: the finger is felt everywhere.
  const free = e => !e.target.closest?.('button,a,#bar,.pop,.veil'), on = { pointerdown: e => { if (free(e)) { down = true; at(e); } }, pointermove: e => { if (down || e.pointerType === 'mouse' && free(e)) at(e); }, pointerup: () => down = false, pointercancel: () => down = false, dblclick: () => tag.of && nav.go('item/' + tag.of) };
  const keys = e => { if (topSheet() || e.target.closest?.('input,textarea,.pop')) return; const d = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key]; if (d) { e.preventDefault(); const l = order(), n = l.indexOf(tag.of); tag.show(l[(n + d + l.length) % l.length]); tag.focus({ preventScroll: true }); } }; on.keydown = keys; for (const n in on) addEventListener(n, on[n]);
  draw(); onPicture(() => { if (signs.isConnected) { signs.place(innerHeight - (innerHeight < 480 ? 74 : 130)); tag.place(); } });
  return { node, tab: 'today', title: 'On their way', seats: mine, leave: () => { onPicture(null); for (const n in on) removeEventListener(n, on[n]); world.point(null); tag.remove(); } };
}
/** The sky of Today is pulled down like a blind: the paper sinks, the camera rises. */
export function pullable(sky, leaf, nav) {
  let y0 = 0, x0 = 0, on = false, k = 0; const stage = document.getElementById('stage');
  sky.addEventListener('touchstart', e => { y0 = e.touches[0].clientY; x0 = e.touches[0].clientX; on = false; k = 0; }, { passive: true });
  sky.addEventListener('touchmove', e => { const dy = e.touches[0].clientY - y0, dx = e.touches[0].clientX - x0; if (!on) { if (dy < 8 || Math.abs(dx) > dy || stage.scrollTop > 0) return; on = true; play('crease'); } e.preventDefault(); k = Math.min(1, dy / (innerHeight * .34)); leaf.style.translate = `0 ${dy * .8}px`; world.lean('above', k * .8); }, { passive: false });
  const end = () => { if (!on) return; on = false; if (k > .42) nav.go('above'); else { leaf.animate([{ translate: leaf.style.translate }, { translate: '0 0' }], { duration: 320, easing: 'cubic-bezier(.2,.8,.2,1)' }); leaf.style.translate = ''; world.lean('above', 0); } }; sky.addEventListener('touchend', end); sky.addEventListener('touchcancel', end);
}
