import { store, words as kept } from './store.js';
import { el, icon, count, dateOf } from './ui.js';
import { itemsOf } from '../core/library.js';
import { search as find, wish, bag } from '../core/text.js';
import { sort, NAMES } from '../core/kinds.js';
import { row } from './today.js';
import { state, strip } from './library.js';
import { SHEET, tint, INK } from './cover.js';
import { world, wide } from './scene.js';
import { rim } from './rim.js';
/** The different words of each text, made once for as long as the app is open. The texts themselves are not held. */
let said = '', only = ''; const inside = new Map(); let read = false;
/** People rarely know the word, but they know when it was, roughly. The months are a mountain range: the more was saved, the higher. */
function recall(items, ask, nav) {
  if (!items.length) return []; const now = new Date(), months = new Map(); for (const i of items) { const d = new Date(i.at), k = d.getFullYear() * 12 + d.getMonth(); (months.get(k) ?? months.set(k, []).get(k)).push(i); }
  const last = now.getFullYear() * 12 + now.getMonth(), first = Math.max(last - 11, Math.min(...months.keys())), all = Array.from({ length: last - first + 1 }, (_, k) => first + k), most = Math.max(...all.map(k => months.get(k)?.length ?? 0)), long = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  const range = all.length < 2 ? null : el('section.block', null, el('h2', null, 'When was it, roughly?'), el('div.months', { class: all.length > 7 ? 'many' : '' }, all.map(k => { const l = months.get(k) ?? [], m = k % 12, h = l.length ? 26 + 74 * Math.sqrt(l.length / most) : 9, tally = new Map(); for (const i of l) { const p = store.lib.topics[i.topic]?.paper ?? 7; tally.set(p, (tally.get(p) ?? 0) + 1); } const p = [...tally].sort((a, b) => b[1] - a[1])[0]?.[0] ?? 7, n = el('button.month', { type: 'button', disabled: !l.length, 'aria-label': `${long[m]}, ${count(l.length, 'thing')}`, onclick: () => ask(`from ${long[m]}${k < last - 11 || Math.floor(k / 12) !== now.getFullYear() ? ' ' + Math.floor(k / 12) : ''}`) }, el('i', { style: { height: h + 'px', '--lit': l.length ? tint(SHEET[p], '#FFFFFF', .2) : 'var(--press)', '--dark': l.length ? tint(SHEET[p], INK, .16) : 'var(--line)' } }), el('span', null, long[m].slice(0, all.length > 7 ? 1 : 3))); return n; })));
  return [range, el('section.block', null, el('h2', null, 'Saved last'), strip(items, nav))].filter(Boolean);
}
export function search(_, nav) {
  const node = el('main'), edge = rim({ seed: 23 }), all = () => itemsOf(store.lib), list = el('ul.rows'), calm = el('div.recall'), told = el('p.quiet', { role: 'status' }), kinds = el('div.chips', { role: 'radiogroup', 'aria-label': 'Kind' }); let hits = [];
  const input = el('input', { type: 'search', placeholder: 'Try “PDF from May”', 'aria-label': 'Search', value: said, enterKeyHint: 'search', autocomplete: 'off', spellcheck: false, oninput: () => { said = input.value; look(); } });
  // What is written inside PDFs, documents, tables and kept pages is searched as well. It is read once, when somebody searches.
  const gather = async () => { const ids = await kept.ids(); for (const id of inside.keys()) if (!ids.includes(id)) inside.delete(id); let t = performance.now(); for (const id of ids) { if (inside.has(id)) continue; inside.set(id, bag((await kept.get(id)) ?? '')); if (performance.now() - t > 12) { await new Promise(r => setTimeout(r)); t = performance.now(); } } };
  gather().catch(() => {}).then(() => { read = true; look(); });
  let turn = 0; const look = () => { const mine = ++turn, within = id => inside.get(id), q = said.trim(), items = all(), w = q ? wish(q, Date.now()) : null, k = only || w?.kind, keep = i => (!k || sort(i) === k || (k === 'page' && sort(i) === 'text')) && (!w?.to || i.at >= w.from && i.at < w.to), text = w ? w.q : q;
    hits = !q && !only ? [] : text ? find(text, items, id => store.lib.topics[id]?.name ?? '', null, keep, within) : items.filter(keep); if (w && text && !only) hits = [...new Set([...hits, ...find(q, items, id => store.lib.topics[id]?.name ?? '', null, null, within)])]; world.focus(q || only ? hits.map(i => i.id) : null);
    const have = [...new Set(items.map(sort))]; if (only && !have.includes(only)) only = ''; kinds.replaceChildren(...(have.length < 2 ? [] : have.sort().map(n => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(n === only), onclick: () => { only = only === n ? '' : n; look(); } }, NAMES[n][1].replace(/^./, c => c.toUpperCase())))));
    calm.hidden = !!(q || only); if (!calm.hidden && !calm.childNodes.length) calm.append(...recall(items, t => { input.value = said = t; look(); }, nav));
    told.textContent = !q && !only ? 'Everything is searched: titles, your notes, and what is written inside PDFs, documents, tables and kept pages.' : (hits.length ? count(hits.length, 'match', 'matches') + '.' : !read ? 'Looking …' : (w && (w.kind || w.to) ? 'Nothing found:' : 'No match. Try fewer or other words.')) + (w && (w.kind || w.to) ? ` ${[w.kind && NAMES[w.kind][1], w.to && 'saved ' + dateOf(w.from) + ' to ' + dateOf(w.to - 1)].filter(Boolean).join(', ').replace(/^./, c => c.toUpperCase())}${w.q ? `, about “${w.q}”` : ''}.` : ''); list.replaceChildren(...hits.slice(0, 80).map(i => row(i, nav, state(i)))); if (text) setTimeout(() => places(hits.slice(0, 20), text, mine), 150); };
  /** The place in the text where it was found, when neither title nor note say so. */
  const places = async (l, q, mine) => { for (const [n, i] of l.entries()) { if (mine !== turn || !inside.get(i.id)) { if (mine !== turn) return; continue; } const s = found(i, q, await kept.get(i.id).catch(() => '')); if (s && mine === turn && list.children[n]) list.children[n].replaceWith(row(i, nav, s)); } };
  const found = (i, q, t) => { const w = q.toLowerCase().split(/\s+/)[0]; if (!t || !w || (i.title + i.note).toLowerCase().includes(w)) return null; const k = t.toLowerCase().indexOf(w); return k < 0 ? null : '… ' + t.slice(Math.max(0, k - 34), k + 74).replace(/\s+/g, ' ').trim() + ' …'; };
  node.append(el('header.sky', null, el('h1.cut', null, 'Search')), el('section.leaf', null, edge, el('div.inner', null, el('div.seek', null, icon('search'), input), kinds, calm, told, list))); look(); setTimeout(() => { if (!said && matchMedia('(pointer: fine)').matches) input.focus({ preventScroll: true }); }, 450);
  return { node, redraw: look, title: 'Search', focus: () => said.trim() || only ? hits.map(i => i.id) : null, perch: () => { if (!edge.isConnected || !(said.trim() || only)) return []; const r = edge.getBoundingClientRect(), n = Math.min(hits.length, 5), s = wide() ? 66 : 54, w = r.width - 60; return hits.slice(0, n).map((i, k) => { const x = 30 + s * .4 + (n > 1 ? k * (w - s * .8) / 4 : 0); return { id: i.id, x: r.x + x, y: r.y + edge.crest(x) + 2, size: s }; }); } };
}
