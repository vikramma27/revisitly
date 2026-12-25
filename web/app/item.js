import { store, files } from './store.js';
import { el, icon, bird, button, round, say, choose, grow, inDays, ago, dateOf, span, count, zone } from './ui.js';
import { stateOf, topicsOf } from '../core/library.js';
import { recall, dayOf, DAY, LATER } from '../core/schedule.js';
import { site, sort, questionFrom, keywords } from '../core/text.js';
import { openThing, kindName } from './open.js';
import { state } from './library.js';
import { visit } from './visit.js';
import { mind } from './mind.js';

export function item(id, nav) {
  if (!store.item(id)) return null; const node = el('main'); let writing = 0;
  const edit = patch => { writing = Date.now(); store.edit(id, patch); };
  const draw = why => {
    const i = store.item(id); if (!i) return nav.back('library'); if (why && node.contains(document.activeElement) && document.activeElement.matches('input,textarea') && Date.now() - writing < 1500) return;
    const t = store.topic(i.topic), m = stateOf(i); node.className = 'page item p' + (t?.paper ?? 7);
    const title = el('textarea.title.cut', { rows: 1, value: i.title, 'aria-label': 'Title', placeholder: 'Title', oninput: e => { grow(e.target); edit({ title: e.target.value.replace(/\n/g, ' ') }); }, onkeydown: e => { if (e.key === 'Enter') { e.preventDefault(); e.target.blur(); } } });
    const area = (f, label, hint, more) => { const a = el('textarea', { rows: 1, value: i[f], placeholder: hint, 'aria-label': label, oninput: e => { grow(e.target); edit({ [f]: e.target.value }); } }); return el('label.field', null, el('span', null, label), a, more); };
    const help = el('button.text', { type: 'button', onclick: async e => { const b = e.currentTarget; b.disabled = true; b.textContent = 'Thinking …'; const n = store.item(id), q = await mind.question(n) ?? questionFrom([n.note, n.gist].join(' '), n.title); b.disabled = false; b.textContent = 'Suggest a question'; if (!q) return say('Write a sentence or two in your note first. The question comes from your own words.'); const was = { ask: n.ask, answer: n.answer }; store.edit(id, q); draw(); say('A suggestion. Change it as you like.', () => { store.edit(id, was); draw(); }); } }, 'Suggest a question');
    const tags = el('input', { type: 'text', value: i.tags.join(', '), placeholder: 'loops, supports, week 3', 'aria-label': 'Tags', onchange: e => edit({ tags: [...new Set(e.target.value.split(',').map(x => x.trim().replace(/^#/, '')).filter(Boolean))].slice(0, 20) }) });
    const older = i.older.length ? el('details.older', null, el('summary', null, 'Earlier words from another device'), i.older.slice().reverse().map(o => el('div', null, el('small', null, `${{ title: 'Title', note: 'Note', ask: 'Question', answer: 'Answer' }[o.f]}, ${dateOf(o.at)}`), el('p', null, o.v), button('Use this again', () => { store.edit(id, { [o.f]: o.v }); draw(); })))) : null;
    node.replaceChildren(el('header.sky', null, el('div.tools', null, round('back', 'Back', () => nav.back(t ? 'topic/' + t.id : 'library')), round('more', 'More', menu))),
      el('section.paper', null, el('div.line', null, el('button.topic', { type: 'button', onclick: move, 'aria-label': 'Topic: ' + (t?.name ?? 'none') + '. Change' }, bird(t?.paper ?? 7, i.still ? 'flat' : 'fly', 26), t?.name ?? 'No topic'), el('small', null, [i.url ? site(i.url) : i.kind === 'note' ? 'a thought' : i.file, 'saved ' + ago(i.at)].join(' · '))), title,
        i.url || i.file ? button('Open ' + kindName(i), () => { openThing(i); if (!i.opened) store.edit(id, { opened: Date.now() }); }, { kind: 'main', sign: 'out' }) : null,
        flight(i, m), el('div.row-of', null, i.still ? button('Let it return again', () => store.edit(id, { still: false, returnAt: Date.now() + DAY }), { sign: 'today' }) : [button('Look at it now', () => visit([id], nav, { extra: true }), { sign: 'eye' }), button('Change the day', when, { sign: 'clock' })]),
        i.gist ? area('gist', 'In short', '') : null, area('note', 'Your note', 'What is worth keeping, in your own words?'), area('ask', 'Question for next time', 'Ask yourself something', el('span.under', null, help)), i.ask || i.answer ? area('answer', 'Answer', 'The answer') : null, el('label.field', null, el('span', null, 'Tags'), tags), older));
    node.querySelectorAll('textarea').forEach(grow); requestAnimationFrame(() => node.querySelectorAll('textarea').forEach(grow));
  };
  async function move() { const i = store.item(id), g = await choose('Move to', topicsOf(store.lib).map(t => ({ label: t.name, bird: t.paper, value: t.id, on: t.id === i.topic }))); if (g) store.edit(id, { topic: g }); }
  async function when() { const n = Date.now(), g = await choose('When should it come back?', [[0, 'Today'], [1, 'Tomorrow'], [3, 'In 3 days'], [7, 'In a week'], [30, 'In a month']].map(([d, l]) => ({ label: l, text: d > 1 ? inDays(d, n + d * DAY).replace(/^on /, '') : '', sign: 'clock', value: d + 1 })).concat({ label: 'Not any more, just keep it', sign: 'still', value: -1 })); if (!g) return; if (g < 0) store.edit(id, { still: true }); else store.edit(id, { returnAt: n + (g - 1) * DAY, still: false }); }
  async function menu() { const i = store.item(id), g = await choose('This page', [navigator.share && i.url && { label: 'Share', sign: 'share', value: 'share' }, i.url && { label: 'Copy the link', sign: 'link', value: 'copy' }, !i.still && { label: 'Just keep it', text: 'It never returns by itself.', sign: 'still', value: 'still' }, { label: 'Delete', text: 'You can bring it back for 30 days.', sign: 'trash', value: 'del', bad: true }].filter(Boolean));
    if (g === 'share') navigator.share({ title: i.title, url: i.url }).catch(() => {}); if (g === 'copy') navigator.clipboard.writeText(i.url).then(() => say('Copied.')); if (g === 'still') store.edit(id, { still: true }); if (g === 'del') { nav.back('library'); store.edit(id, { del: Date.now() }); say('Deleted.', () => store.edit(id, { del: 0 })); } }
  draw(); return { node, redraw: draw, tab: 'library', title: store.item(id).title, focus: () => [id] };
}

/** The flight of one memory: it sinks as time passes, every look lifts it, and each time it sinks more slowly. */
function flight(i, m) {
  const now = Date.now(), log = i.log.filter(e => e[1] !== LATER), end = Math.max(m.due, now + DAY / 2), from = log.length ? log[0][0] - Math.max(DAY / 2, (end - log[0][0]) * .06) : i.at, W = 640, H = 150, x = t => 8 + (t - from) / (end - from || 1) * (W - 16), y = r => 16 + (1 - r) / .55 * (H - 34);
  const NS = 'http://www.w3.org/2000/svg', s = document.createElementNS(NS, 'svg'), put = (n, a) => { const e = document.createElementNS(NS, n); for (const k in a) e.setAttribute(k, a[k]); s.append(e); return e; }; s.setAttribute('viewBox', `0 0 ${W} ${H}`); s.setAttribute('role', 'img'); s.classList.add('flight');
  const n = dayOf(m.due, zone()) - dayOf(now, zone()), words = i.still ? 'It stays here and does not return.' : (m.visits ? `Seen ${count(m.visits, 'time')}. ` : 'Not looked at yet. ') + (n <= 0 ? 'It is back today.' : `It returns ${inDays(n, now + n * DAY)}.`); s.setAttribute('aria-label', words);
  if (m.visits) {
    let past = '', next = ''; log.sort((a, b) => a[0] - b[0]).forEach((e, k) => { const st = stateOf({ ...i, log: log.slice(0, k + 1) }).s, till = log[k + 1]?.[0] ?? end; for (let q = 0; q <= 40; q++) { const t = e[0] + (till - e[0]) * q / 40, p = `${x(t).toFixed(1)} ${y(Math.max(.45, recall((t - e[0]) / DAY, st))).toFixed(1)}`; if (t <= now) past += (past ? 'L' : 'M') + p; if (t >= now - (till - e[0]) / 40) next += (next ? 'L' : 'M') + p; } });
    put('path', { d: `M8 ${H - 14}H${W - 8}`, class: 'ground' }); put('path', { d: next, class: 'next' }); put('path', { d: past, class: 'past' }); for (const e of log) put('rect', { x: x(e[0]) - 5, y: y(1) - 5, width: 10, height: 10, transform: `rotate(45 ${x(e[0])} ${y(1)})`, class: 'look' });
    if (!i.still) put('path', { d: `M${x(end)} ${y(1) - 4}V${H - 14}`, class: 'due' });
  }
  return el('figure', null, m.visits ? s : null, el('figcaption', null, words));
}
