import { store } from './store.js';
import { el, icon, bird, button, count, inDays, ago, zone, dateOf } from './ui.js';
import { today as due, coming, stateOf, itemsOf } from '../core/library.js';
import { DAY } from '../core/schedule.js';
import { visit } from './visit.js';
import { catchIt } from './catch.js';
import { wide } from './scene.js';

let more = 0, moreOn = '';
export const dueNow = () => { const d = new Date().toDateString(); if (moreOn !== d) { moreOn = d; more = 0; } return due(store.lib, Date.now(), zone(), store.prefs.limit ? store.prefs.limit + more : 0); };
const NUM = ['Nothing', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten', 'Eleven', 'Twelve'];
export const dye = i => 'p' + (store.lib.topics[i.topic]?.paper ?? 7);
export function why(i) { const m = stateOf(i); if (i.returnAt && !m.visits && (i.t.returnAt ?? 0) > 0) return i.opened || i.kind === 'note' ? 'you asked for it today' : 'not opened yet'; if (!m.visits) return i.kind === 'link' && !i.opened ? 'saved ' + ago(i.at) + ', not opened yet' : 'saved ' + ago(i.at); return 'last seen ' + ago(m.last); }
export const row = (i, { go }, text, alone) => el('li', null, el('a.row', { href: '#/item/' + i.id, class: dye(i), onclick: e => { e.preventDefault(); go('item/' + i.id); } }, bird(store.lib.topics[i.topic]?.paper ?? 7, i.still ? 'flat' : text === undefined ? 'sit' : 'fly', 34), el('span.what', null, el('b', null, i.title || i.note.slice(0, 90) || i.url), el('small', null, [!alone && store.lib.topics[i.topic]?.name, text ?? why(i)].filter(Boolean).join(' · '))), icon('next', 20)));

export function today(_, nav) {
  const node = el('main'); let list, edge;
  const draw = () => {
    const { items, waiting, done } = dueNow(), all = itemsOf(store.lib), next = coming(store.lib, Date.now(), zone(), 60), first = next.findIndex(d => d.length); list = items;
    const says = !all.length ? 'Save something. It will come back.' : items.length ? (NUM[items.length] ?? items.length) + ' came back.' : done ? 'All seen for today.' : first < 0 ? 'Nobody is due.' : 'All quiet today.';
    const below = !all.length ? 'A page, a video, a thought: it folds into a bird, flies off, and returns just before you would forget it.' : items.length ? '' : first < 0 ? 'Everything here is kept, nothing is set to return.' : `The next ${next[first].length === 1 ? 'one returns' : next[first].length + ' return'} ${inDays(first + 1, Date.now() + (first + 1) * DAY)}.`;
    edge = el('section.paper', null,
      items.length ? [button(items.length === 1 ? 'Unfold it' : 'Unfold the first', () => visit(items.map(i => i.id), nav), { kind: 'main', sign: 'eye' }), el('ul.rows', null, items.map(i => row(i, nav))), waiting ? el('p.quiet.pad', null, count(waiting, 'more is', 'more are') + ' waiting and will come over the next days. ', el('button.text', { type: 'button', onclick: () => { more += Math.min(waiting, 5); store.tell('more'); } }, 'Let them in now')) : null]
        : !all.length ? [button('Save the first thing', () => catchIt(), { kind: 'main', sign: 'plus' }), el('p.quiet.pad', null, 'Tip: on a computer, just paste a link anywhere on this page.')]
          : [button('Save something new', () => catchIt(), { kind: 'main', sign: 'plus' })],
      all.length ? horizon(next, nav) : null);
    node.replaceChildren(el('header.sky', null, el('p.when', null, new Intl.DateTimeFormat(undefined, { weekday: 'long', day: 'numeric', month: 'long' }).format()), el('h1.cut', null, says), below && el('p.lead', null, below)), edge);
  };
  draw();
  return { node, redraw: draw, perch: () => { if (!edge?.isConnected) return []; const r = edge.getBoundingClientRect(), n = Math.min(list.length, 6), s = wide() ? 66 : 52, w = Math.min(r.width - 70, (n - 1) * s * 1.2 + s); return list.slice(0, n).map((i, k) => ({ id: i.id, x: r.x + 24 + s / 2 + (n > 1 ? k * (w - s) / (n - 1) : w * .12), y: r.y + 2, size: s })); } };
}

/** The next two weeks as a horizon with the birds that are on their way. */
function horizon(days, nav) {
  const two = days.slice(0, 14), top = Math.max(1, ...two.map(d => d.length)), out = el('div.day-list'), D = new Intl.DateTimeFormat(undefined, { weekday: 'narrow' }); let chosen = -1;
  const pick = (k, b) => { chosen = chosen === k ? -1 : k; bar.querySelectorAll('button').forEach(x => x.setAttribute('aria-expanded', String(x === b && chosen >= 0))); out.replaceChildren(...(chosen < 0 ? [] : [el('ul.rows', null, two[k].map(i => row(i, nav, 'returns ' + inDays(k + 1, Date.now() + (k + 1) * DAY))))])); };
  const bar = el('div.horizon', null, two.map((d, k) => { const t = Date.now() + (k + 1) * DAY, b = el('button', { type: 'button', disabled: !d.length, 'aria-expanded': 'false', 'aria-label': `${inDays(k + 1, t)}: ${d.length}`, onclick: () => pick(k, b) }, el('span.up', { style: { '--n': d.length / top } }, d.length ? bird(store.lib.topics[d[0].topic]?.paper ?? 7, 'fly', 22) : null, d.length > 1 ? el('b', null, d.length) : null), el('small', null, D.format(t))); return b; }));
  const later = days.slice(14).reduce((n, d) => n + d.length, 0);
  return el('section.block', null, el('h2', null, 'On their way'), bar, out, el('p.quiet', null, two.every(d => !d.length) ? (later ? count(later, 'thing returns', 'things return') + ' after that.' : 'Nobody returns in the next two weeks.') : later ? count(later, 'more returns', 'more return') + ' in the weeks after.' : 'Two weeks, starting tomorrow. Tap a day to see who comes.'));
}
