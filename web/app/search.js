import { store, words as kept } from './store.js';
import { el, icon, count, dateOf } from './ui.js';
import { itemsOf } from '../core/library.js';
import { search as find, wish } from '../core/text.js';
import { sort, NAMES } from '../core/kinds.js';
import { row } from './today.js';
import { state } from './library.js';
import { world, wide } from './scene.js';
import { rim } from './rim.js';
let said = '', only = '', inside = null;
export function search(_, nav) {
  const node = el('main'), edge = rim({ seed: 23 }), all = () => itemsOf(store.lib), list = el('ul.rows'), told = el('p.quiet', { role: 'status' }), kinds = el('div.chips', { role: 'radiogroup', 'aria-label': 'Kind' }); let hits = [];
  const input = el('input', { type: 'search', placeholder: 'A word, or “PDF from May”', 'aria-label': 'Search', value: said, enterKeyHint: 'search', autocomplete: 'off', spellcheck: false, oninput: () => { said = input.value; look(); } });
  // What is written inside PDFs, documents, tables and kept pages is searched as well. It is read once, when somebody searches.
  kept.all().then(m => { inside = m; look(); }).catch(() => {});
  const look = () => { const q = said.trim(), items = all(), w = q ? wish(q, Date.now()) : null, k = only || w?.kind, keep = i => (!k || sort(i) === k || (k === 'page' && sort(i) === 'text')) && (!w?.to || i.at >= w.from && i.at < w.to), text = w ? w.q : q;
    hits = !q && !only ? [] : text ? find(text, items, id => store.lib.topics[id]?.name ?? '', id => inside?.get(id), keep) : items.filter(keep); if (w && text && !hits.length && !only) hits = find(q, items, id => store.lib.topics[id]?.name ?? '', id => inside?.get(id)); world.focus(q || only ? hits.map(i => i.id) : null);
    const have = [...new Set(items.map(sort))]; if (only && !have.includes(only)) only = ''; kinds.replaceChildren(...(have.length < 2 ? [] : have.sort().map(n => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(n === only), onclick: () => { only = only === n ? '' : n; look(); } }, NAMES[n][1].replace(/^./, c => c.toUpperCase())))));
    told.textContent = !q && !only ? 'Everything is searched: titles, your notes, and what is written inside PDFs, documents, tables and kept pages.' : (hits.length ? count(hits.length, 'match', 'matches') + '.' : (w && (w.kind || w.to) ? 'Nothing found:' : 'No match. Try fewer or other words.')) + (w && (w.kind || w.to) ? ` ${[w.kind && NAMES[w.kind][1], w.to && 'saved ' + dateOf(w.from) + ' to ' + dateOf(w.to - 1)].filter(Boolean).join(', ').replace(/^./, c => c.toUpperCase())}${w.q ? `, about “${w.q}”` : ''}.` : ''); list.replaceChildren(...hits.slice(0, 80).map(i => row(i, nav, found(i, text) ?? state(i)))); };
  /** The place in the text where it was found, when neither title nor note say so. */
  const found = (i, q) => { const t = inside?.get(i.id), w = q.toLowerCase().split(/\s+/)[0]; if (!t || !w || (i.title + i.note).toLowerCase().includes(w)) return null; const k = t.toLowerCase().indexOf(w); return k < 0 ? null : '… ' + t.slice(Math.max(0, k - 34), k + 74).replace(/\s+/g, ' ').trim() + ' …'; };
  node.append(el('header.sky', null, el('h1.cut', null, 'Search')), el('section.leaf', null, edge, el('div.inner', null, el('div.seek', null, icon('search'), input), kinds, told, list))); look(); setTimeout(() => { if (!said && matchMedia('(pointer: fine)').matches) input.focus({ preventScroll: true }); }, 450);
  return { node, redraw: look, title: 'Search', focus: () => said.trim() || only ? hits.map(i => i.id) : null, perch: () => { if (!edge.isConnected || !(said.trim() || only)) return []; const r = edge.getBoundingClientRect(), n = Math.min(hits.length, 5), s = wide() ? 66 : 54, w = r.width - 60; return hits.slice(0, n).map((i, k) => { const x = 30 + s * .4 + (n > 1 ? k * (w - s * .8) / 4 : 0); return { id: i.id, x: r.x + x, y: r.y + edge.crest(x) + 2, size: s }; }); } };
}
