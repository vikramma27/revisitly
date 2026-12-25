import { store } from './store.js';
import { el, count } from './ui.js';
import { itemsOf } from '../core/library.js';
import { search as find } from '../core/text.js';
import { row } from './today.js';
import { state } from './library.js';
import { world } from './scene.js';
let kept = '';
export function search(_, nav) {
  const node = el('main'), all = () => itemsOf(store.lib), list = el('ul.rows'), told = el('p.lead', { role: 'status' }), input = el('input', { type: 'search', placeholder: 'What are you looking for?', 'aria-label': 'Search', value: kept, enterKeyHint: 'search', autocomplete: 'off', spellcheck: false, oninput: () => { kept = input.value; look(); } }); let hits = [];
  const look = () => { const q = kept.trim(); hits = q ? find(q, all(), id => store.lib.topics[id]?.name ?? '') : []; world.focus(q ? hits.map(i => i.id) : null); told.textContent = !q ? 'Titles, notes, tags and topics. Small typing slips are fine.' : hits.length ? count(hits.length, 'match', 'matches') + '.' : 'No match. Try fewer or other words.'; list.replaceChildren(...hits.slice(0, 80).map(i => row(i, nav, state(i)))); };
  node.append(el('header.sky', null, el('h1.cut', null, 'Search'), told), el('section.paper', null, el('div.seek', null, input), list)); look(); setTimeout(() => { if (!kept && matchMedia('(pointer: fine)').matches) input.focus({ preventScroll: true }); }, 200);
  return { node, redraw: look, title: 'Search', focus: () => kept.trim() ? hits.map(i => i.id) : null };
}
