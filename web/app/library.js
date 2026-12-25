import { store } from './store.js';
import { el, icon, bird, button, round, count, say, sheet, choose, inDays, zone } from './ui.js';
import { topicsOf, itemsOf, stateOf } from '../core/library.js';
import { dayOf, DAY } from '../core/schedule.js';
import { row, dye } from './today.js';
import { visit } from './visit.js';
import { catchIt } from './catch.js';
import { sort } from '../core/text.js';
import { world } from './scene.js';

const isDue = i => !i.still && dayOf(stateOf(i).due, zone()) <= dayOf(Date.now(), zone());
export const unread = i => i.kind !== 'note' && !i.opened;
export function library(_, nav) {
  const node = el('main');
  const draw = () => {
    const topics = topicsOf(store.lib), all = itemsOf(store.lib), fresh = all.filter(unread).length, kept = all.filter(i => i.still).length, loose = all.filter(i => !store.topic(i.topic)).length;
    const line = (href, sign, name, n, text) => el('li', null, el('a.topic-row.small', { href: '#/' + href, onclick: e => { e.preventDefault(); nav.go(href); } }, icon(sign), el('b', null, name), el('span', null, n)));
    node.replaceChildren(el('header.sky', null, el('h1.cut', null, 'Library'), el('p.lead', null, all.length ? `${count(all.length, 'thing')} in ${count(topics.length, 'topic')}.` : 'Topics hold what belongs together.')),
      el('section.paper', null, el('ul.topics', null, topics.map(t => { const its = all.filter(i => i.topic === t.id), due = its.filter(isDue).length; return el('li', null, el('a.topic-row', { href: '#/topic/' + t.id, class: 'p' + t.paper, onclick: e => { e.preventDefault(); nav.go('topic/' + t.id); } }, bird(t.paper, due ? 'sit' : 'fly', 52), el('span.what', null, el('b.cut', null, t.name), el('small', null, its.length ? count(its.length, 'thing') + (due ? ` · ${due} back` : '') : 'empty')), icon('next', 20))); })),
        button('New topic', () => editTopic(null, nav), { sign: 'plus' }),
        all.length ? el('section.block', null, el('h2', null, 'Across all topics'), el('ul.topics', null, line('topic/all', 'library', 'Everything', all.length), fresh ? line('topic/unread', 'eye', 'Not opened yet', fresh) : null, kept ? line('topic/still', 'still', 'Only kept, does not return', kept) : null, loose ? line('topic/loose', 'move', 'Without a topic', loose) : null)) : null));
  };
  draw(); return { node, redraw: draw, title: 'Library' };
}

const SORTS = { new: ['Newest first', (a, b) => b.at - a.at], due: ['Next to return', (a, b) => (a.still - b.still) || stateOf(a).due - stateOf(b).due], az: ['By name', (a, b) => a.title.localeCompare(b.title)] };
let sorted = 'new';
const SPECIAL = { all: ['Everything', () => true], unread: ['Not opened yet', unread], still: ['Only kept', i => i.still], loose: ['Without a topic', i => !store.topic(i.topic)] };
export function topic(id, nav) {
  if (!SPECIAL[id] && !store.topic(id)) return null; const node = el('main'); let shown = 60;
  const mine = () => { const s = SPECIAL[id]; return itemsOf(store.lib).filter(i => s ? s[1](i) : i.topic === id).sort(SORTS[sorted][1]); };
  const draw = () => {
    const t = store.topic(id), name = SPECIAL[id]?.[0] ?? t?.name; if (!name) return nav.go('library', { replace: true }); const its = mine(), go = its.filter(i => !i.still);
    node.className = 'page topic p' + (t?.paper ?? 7);
    node.replaceChildren(el('header.sky', null, el('div.tools', null, round('back', 'Back', () => nav.back('library')), t && round('edit', 'Change this topic', () => editTopic(t, nav))), el('h1.cut', null, name), el('p.lead', null, its.length ? count(its.length, 'thing') + '.' : 'Nothing here yet.')),
      el('section.paper', null, el('div.row-of', null, its.length > 0 && go.length ? button('Revisit all now', () => visit(go.slice(0, 40).map(i => i.id), nav, { extra: true }), { kind: 'main', sign: 'eye' }) : null, t && button(its.length ? 'Add' : 'Save the first thing', () => catchIt({ topic: id }), { kind: its.length ? 'plain' : 'main', sign: 'plus' })),
        its.length > 1 ? el('div.chips', { role: 'radiogroup', 'aria-label': 'Order' }, Object.entries(SORTS).map(([k, [l]]) => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(k === sorted), onclick: () => { sorted = k; draw(); } }, l))) : null,
        el('ul.rows', null, its.slice(0, shown).map(i => row(i, nav, state(i), !SPECIAL[id]))), its.length > shown ? button(`Show ${Math.min(60, its.length - shown)} more`, () => { shown += 60; draw(); }) : null));
  };
  draw(); return { node, redraw: draw, tab: 'library', title: SPECIAL[id]?.[0] ?? store.topic(id).name, focus: () => SPECIAL[id] ? null : mine().map(i => i.id) };
}
export function state(i) { if (i.still) return 'kept, does not return'; const n = dayOf(stateOf(i).due, zone()) - dayOf(Date.now(), zone()); return (unread(i) ? 'not opened yet · ' : '') + (n <= 0 ? 'back today' : 'returns ' + inDays(n, Date.now() + n * DAY)); }

export function editTopic(t, nav) {
  let paper = t?.paper ?? store.addTopic.next ?? [0, 3, 1, 4, 2, 5, 6, 7].find(p => !topicsOf(store.lib).some(x => x.paper === p)) ?? 0;
  const NAMES = ['Vermilion', 'Marigold', 'Moss', 'Lagoon', 'Cobalt', 'Mulberry', 'Blossom', 'Slate'];
  sheet(t ? 'This topic' : 'New topic', close => {
    const name = el('input', { type: 'text', value: t?.name ?? '', placeholder: 'For example: Piping stress', maxLength: 80, 'aria-label': 'Name', autofocus: true }), papers = el('div.papers', { role: 'radiogroup', 'aria-label': 'Paper' });
    const draw = () => papers.replaceChildren(...NAMES.map((n, k) => el('button', { type: 'button', role: 'radio', 'aria-checked': String(k === paper), 'aria-label': n, title: n, class: 'p' + k, onclick: () => { paper = k; draw(); } }, bird(k, k === paper ? 'fly' : 'sit', 40)))); draw();
    const save = e => { e?.preventDefault(); const n = name.value.trim(); if (!n) return name.focus(); if (t) store.editTopic(t.id, { name: n, paper }); else { const made = store.addTopic(n, paper); close(); nav?.go('topic/' + made.id); return; } close(); };
    return el('form', { onsubmit: save }, el('label.field', null, el('span', null, 'Name'), name), el('div.field', null, el('span', null, 'Paper'), papers), button(t ? 'Done' : 'Make it', save, { kind: 'main', type: 'submit' }), t && button('Delete this topic', async () => { close(); dropTopic(t, nav); }, { kind: 'text bad', sign: 'trash' }));
  });
}
async function dropTopic(t, nav) {
  const n = itemsOf(store.lib, t.id).length, others = topicsOf(store.lib).filter(x => x.id !== t.id); let to = '';
  if (n) { to = await choose(`Delete “${t.name}”?`, [...others.slice(0, 8).map(x => ({ label: `Move everything to ${x.name}`, bird: x.paper, value: x.id })), { label: `Delete it with ${count(n, 'thing')}`, text: 'You can bring them back for 30 days.', sign: 'trash', value: 'all', bad: true }]); if (!to) return; }
  const undo = store.dropTopic(t.id, to === 'all' || !to ? null : to); nav.go('library', { replace: true }); say(`“${t.name}” is gone.`, undo);
}
