import { store } from './store.js';
import { el, icon, bird, button, round, count, say, sheet, choose, inDays, dateOf } from './ui.js';
import { topicsOf, itemsOf, stateOf } from '../core/library.js';
import { DAY } from '../core/schedule.js';
import { row, nameOf } from './today.js';
import { visit } from './visit.js';
import { catchIt } from './catch.js';
import { daysTo } from './scene.js';
import { cover } from './looks.js';
import { rim } from './rim.js';

const isDue = i => !i.still && daysTo(i) <= 0;
export const unread = i => i.kind !== 'note' && !i.opened;
/** A topic as a strip of folded paper: every pleat is one thing. The pleat under the finger opens. */
export function strip(its, nav, size = 132, most = 14) {
  const box = el('div.strip', { tabindex: -1, style: { '--p': size + 'px' } }, its.slice(0, most).map((i, k) => el('a.pleat', { href: '#/item/' + i.id, 'aria-label': nameOf(i), title: nameOf(i), onclick: e => { e.preventDefault(); if (moved) return; nav.go('item/' + i.id); } }, cover(i, size, { least: 13.2 / size })))); let moved = false, x0 = 0;
  const over = e => { const p = document.elementFromPoint(e.clientX, e.clientY)?.closest?.('.pleat'); box.querySelectorAll('.open').forEach(o => o !== p && o.classList.remove('open')); p?.classList.add('open'); };
  box.addEventListener('pointermove', e => { if (Math.abs(e.clientX - x0) > 8) moved = e.pointerType !== 'mouse'; over(e); }); box.addEventListener('pointerdown', e => { moved = false; x0 = e.clientX; over(e); }); for (const n of ['pointerleave', 'pointercancel', 'pointerup']) box.addEventListener(n, () => setTimeout(() => box.querySelectorAll('.open').forEach(o => o.classList.remove('open')), n === 'pointerleave' ? 0 : 500)); return box;
}
export function library(_, nav) {
  const node = el('main');
  const draw = () => {
    const topics = topicsOf(store.lib), all = itemsOf(store.lib), fresh = all.filter(unread).length, kept = all.filter(i => i.still).length, loose = all.filter(i => !store.topic(i.topic)).length;
    const line = (href, sign, name, n) => el('li', null, el('a.line-row', { href: '#/' + href, onclick: e => { e.preventDefault(); nav.go(href); } }, icon(sign), el('b', null, name), el('span', null, n)));
    node.replaceChildren(el('header.sky', null, el('h1.cut', null, 'Library'), el('p.lead', null, all.length ? `${count(all.length, 'thing')} in ${count(topics.length, 'topic')}.` : 'Topics hold what belongs together.')),
      el('section.leaf', null, rim({ seed: 11 }), el('div.inner', null, topics.map(t => { const its = all.filter(i => i.topic === t.id), due = its.filter(isDue).length; return el('section.topic', { class: 'p' + t.paper }, el('a.topic-head', { href: '#/topic/' + t.id, onclick: e => { e.preventDefault(); nav.go('topic/' + t.id); } }, el('b.own', null, t.name), el('small', null, (its.length ? count(its.length, 'thing') + (due ? `, ${due === 1 ? 'one is' : due + ' are'} back today` : '') : 'empty') + (t.until > Date.now() ? ' · ready by ' + dateOf(t.until) : ''))), its.length ? strip(its, nav) : el('button.empty-strip', { type: 'button', onclick: () => catchIt({ topic: t.id }) }, 'Save the first thing here')); }),
        button('New topic', () => editTopic(null, nav), { sign: 'plus' }),
        all.length ? el('section.block', null, el('h2', null, 'Across all topics'), el('ul.lines', null, line('topic/all', 'library', 'Everything', all.length), fresh ? line('topic/unread', 'eye', 'Not opened yet', fresh) : null, kept ? line('topic/still', 'still', 'Only kept, does not return', kept) : null, loose ? line('topic/loose', 'move', 'Without a topic', loose) : null)) : null)));
  };
  draw(); return { node, redraw: draw, title: 'Library' };
}

const SORTS = { new: ['Newest first', (a, b) => b.at - a.at], due: ['Next to return', (a, b) => (a.still - b.still) || stateOf(a).due - stateOf(b).due], az: ['By name', (a, b) => a.title.localeCompare(b.title)] };
let sorted = 'new';
const SPECIAL = { all: ['Everything', () => true], unread: ['Not opened yet', unread], still: ['Only kept', i => i.still], loose: ['Without a topic', i => !store.topic(i.topic)] };
export function topic(id, nav) {
  if (!SPECIAL[id] && !store.topic(id)) return null; const node = el('main'); let shown = 60;
  let large = null, last = ''; // on a wide screen the topic stands unfolded in front of the mountains
  const beside = () => { const its = mine(), size = Math.round(Math.max(190, Math.min(innerHeight * .4, innerWidth * .2, 380))), key = [size, sorted, ...its.slice(0, 24).map(i => i.id + i.title + i.topic)].join(); if (its.length < 2) return large = null; if (key !== last || !large) { last = key; large = el('div.unfolded', { class: 'p' + (store.topic(id)?.paper ?? 7) }, strip(its, nav, size, 24)); const s = large.firstChild; s.addEventListener('wheel', e => { if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) { s.scrollLeft += e.deltaY; e.preventDefault(); } }, { passive: false }); } return large; };
  const mine = () => { const s = SPECIAL[id]; return itemsOf(store.lib).filter(i => s ? s[1](i) : i.topic === id).sort(SORTS[sorted][1]); };
  const draw = () => {
    const t = store.topic(id), name = SPECIAL[id]?.[0] ?? t?.name; if (!name) return nav.go('library', { replace: true }); const its = mine(), go = its.filter(i => !i.still);
    node.className = 'page topic-page p' + (t?.paper ?? 7);
    node.replaceChildren(el('header.sky', null, el('div.tools', null, round('back', 'Back', () => nav.back('library')), t && round('edit', 'Change this topic', () => editTopic(t, nav))), el('h1.own', null, name), el('p.lead', null, (its.length ? count(its.length, 'thing') + '.' : 'Nothing here yet.') + (t?.until > Date.now() ? ` Ready by ${dateOf(t.until)}.` : ''))),
      el('section.leaf', null, rim({ seed: 17 + (t?.paper ?? 7), back: t ? t.paper : -1 }), el('div.inner', null, el('div.row-of', null, its.length > 0 && go.length ? button(go.length > 40 ? 'Revisit 40 of them' : 'Revisit all', () => visit(go.slice(0, 40).map(i => i.id), nav, { extra: true }), { kind: 'main' }) : null, t && button(its.length ? 'Add' : 'Save the first thing', () => catchIt({ topic: id }), { kind: its.length ? 'plain' : 'main', sign: 'plus' })),
        its.length > 1 ? el('div.chips', { role: 'radiogroup', 'aria-label': 'Order' }, Object.entries(SORTS).map(([k, [l]]) => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(k === sorted), onclick: () => { sorted = k; draw(); } }, l))) : null,
        el('ul.rows', null, its.slice(0, shown).map(i => row(i, nav, state(i), !SPECIAL[id]))), its.length > shown ? button(`Show ${Math.min(60, its.length - shown)} more`, () => { shown += 60; draw(); }) : null)));
  };
  draw(); return { node, redraw: draw, beside, tab: 'library', title: SPECIAL[id]?.[0] ?? store.topic(id).name, place: 'topic', focus: () => SPECIAL[id] ? null : mine().map(i => i.id) };
}
export function state(i) { if (i.still) return 'kept, does not return'; const n = daysTo(i); return (unread(i) ? 'not opened yet · ' : '') + (n <= 0 ? 'back today' : 'returns ' + inDays(n, Date.now() + n * DAY)); }

export function editTopic(t, nav) {
  let paper = t?.paper ?? store.addTopic.next ?? [0, 3, 1, 4, 2, 5, 6, 7].find(p => !topicsOf(store.lib).some(x => x.paper === p)) ?? 0;
  const NAMES = ['Vermilion', 'Marigold', 'Moss', 'Lagoon', 'Cobalt', 'Mulberry', 'Blossom', 'Slate'];
  sheet(t ? 'This topic' : 'New topic', close => {
    const name = el('input', { type: 'text', value: t?.name ?? '', placeholder: 'For example: Piping stress', maxLength: 80, 'aria-label': 'Name', autofocus: true }), papers = el('div.papers', { role: 'radiogroup', 'aria-label': 'Paper' }), until = el('input', { type: 'date', 'aria-label': 'Ready by', value: t?.until ? new Date(t.until - new Date(t.until).getTimezoneOffset() * 60000).toISOString().slice(0, 10) : '', min: new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10) }), day = () => until.value ? new Date(until.value + 'T09:00').getTime() : 0;
    const draw = () => papers.replaceChildren(...NAMES.map((n, k) => el('button', { type: 'button', role: 'radio', 'aria-checked': String(k === paper), 'aria-label': n, title: n, class: 'p' + k, onclick: () => { paper = k; draw(); } }, bird(k, k === paper ? 'fly' : 'sit', 40)))); draw();
    const save = e => { e?.preventDefault(); const n = name.value.trim(); if (!n) return name.focus(); if (t) store.editTopic(t.id, { name: n, paper, until: day() }); else { const made = store.addTopic(n, paper); if (day()) store.editTopic(made.id, { until: day() }); close(); nav?.go('topic/' + made.id); return; } close(); };
    return el('form', { onsubmit: save }, el('label.field', null, el('span', null, 'Name'), name), el('div.field', null, el('span', null, 'Paper'), papers), el('label.field', null, el('span', null, 'Ready by (an exam, a trip, a talk)'), until, el('small', null, 'Until then everything in it returns more often.')), button(t ? 'Done' : 'Make it', save, { kind: 'main', type: 'submit' }), t && button('Delete this topic', async () => { close(); dropTopic(t, nav); }, { kind: 'text bad', sign: 'trash' }));
  });
}
async function dropTopic(t, nav) {
  const n = itemsOf(store.lib, t.id).length, others = topicsOf(store.lib).filter(x => x.id !== t.id); let to = '';
  if (n) { to = await choose(`Delete “${t.name}”?`, [...others.map(x => ({ label: `Move everything to ${x.name}`, bird: x.paper, value: x.id })), { label: `Delete it with ${count(n, 'thing')}`, text: 'You can bring them back for 30 days.', sign: 'trash', value: 'all', bad: true }]); if (!to) return; }
  const undo = store.dropTopic(t.id, to === 'all' || !to ? null : to); nav.go('library', { replace: true }); say(`“${t.name}” is gone.`, undo);
}
