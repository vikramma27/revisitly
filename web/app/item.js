import { store, files } from './store.js';
import { el, icon, bird, button, round, say, choose, sheet, grow, inDays, ago, dateOf, count, quiet } from './ui.js';
import { stateOf, topicsOf, untilOf, kin } from '../core/library.js';
import { recall, DAY, LATER } from '../core/schedule.js';
import { site, questionFrom, words, keywords } from '../core/text.js';
import { sort, NAMES, placeOf, canOpen, clockOf } from '../core/kinds.js';
import { open, outside, openLabel, player, marksList, inside, reading } from './viewer.js';
import { cover, look, onLook } from './looks.js';
import { cutPath, rim } from './rim.js';
import { INK, ON } from './cover.js';
import { play as fold } from './sound.js';
import { row, nameOf } from './today.js';
import { daysTo, wide } from './scene.js';
import { state } from './library.js';
import { visit } from './visit.js';
import { mind } from './mind.js';
import { ridgeDays } from './days.js';
import { dayBefore } from './catch.js';

export function item(id, nav) { // one thing is a sheet: in front what it is, on its back why it was kept
  if (!store.item(id)) return null; const node = el('main'); let writing = 0, play = null, back = false, turning = false, gone = false;
  const edit = patch => { writing = Date.now(); store.edit(id, patch); };
  /** Turns the sheet over. first: the field that waits for words. */
  async function turn(first) {
    if (turning) return; turning = true; back = !back; play?.stop(); fold('crease'); const leaf = node.querySelector('.leaf'), half = back ? -90 : 90;
    if (!quiet()) await leaf.animate([{ transform: 'rotateY(0)' }, { transform: `rotateY(${half}deg)`, filter: 'brightness(.78)' }], { duration: 230, easing: 'cubic-bezier(.5,0,.9,.6)' }).finished.catch(() => {});
    draw(); document.getElementById('stage').scrollTo({ top: 0 }); if (!quiet()) node.querySelector('.leaf').animate([{ transform: `rotateY(${-half}deg)`, filter: 'brightness(.78)' }, { transform: `rotateY(${half * .06}deg)`, offset: .72 }, { transform: 'rotateY(0)' }], { duration: 430, easing: 'cubic-bezier(.2,.7,.3,1)' }); turning = false;
    (back ? node.querySelector(`[aria-label="${first ?? 'Why you keep it'}"]`) ?? node.querySelector('textarea') : node.querySelector('.turn-over'))?.focus({ preventScroll: true });
  }
  // Nothing is drawn anew under somebody's fingers: what came from elsewhere waits until the field is left.
  let late = false; const inUse = () => { const a = document.activeElement; return node.contains(a) && a.matches('input,textarea'); }; node.addEventListener('focusout', () => setTimeout(() => { if (late && !inUse() && node.isConnected) draw(); }, 500));
  const draw = why => {
    const i = store.item(id); if (!i) { if (!gone) nav.back('library'); gone = true; return; } if (why && inUse()) { if (Date.now() - writing > 400) late = true; return; } late = false;
    const t = store.topic(i.topic); node.className = 'page item p' + (t?.paper ?? 7); if (!back && play && node.querySelector('.stage-of')?.contains(play.node)) node.querySelector('.inner').replaceWith(front(i, t, true)); // a film that is running goes on
    else node.replaceChildren(el('header.sky', null, el('div.tools', null, round('back', 'Back', () => back ? turn() : nav.back(t ? 'topic/' + t.id : 'library')), round('more', 'More', menu))), back ? behind(i, t) : front(i, t));
    node.querySelectorAll('textarea').forEach(grow); requestAnimationFrame(() => node.querySelectorAll('textarea').forEach(grow));
  };
  const area = (i, f, label, hint, more) => { const a = el('textarea', { rows: 1, value: i[f], placeholder: hint, 'aria-label': label, oninput: e => { grow(e.target); edit({ [f]: e.target.value }); } }); return el('label.field', null, el('span', null, label), a, more); };
  function front(i, t, inner) {
    titled = isTitled(i); const m = stateOf(i, untilOf(store.lib, i)), title = el('textarea.title.own', { rows: 1, value: i.title, 'aria-label': 'Title', placeholder: 'Title', oninput: e => { grow(e.target); edit({ title: e.target.value.replace(/\n/g, ' ') }); }, onkeydown: e => { if (e.key === 'Enter') { e.preventDefault(); e.target.blur(); } } });
    const kind = sort(i), L = look(id), plays = kind === 'video' || kind === 'audio'; if (!play && plays) play = player(i); if (!plays) play = null;
    const thought = i.kind === 'note', apart = isApart(i), stage = inner || apart ? null : titled ? el('div.stage-of.titled', { class: ON[t?.paper ?? 7] === INK ? '' : 'light' }, cover(i, Math.min(innerWidth, 560), { stage: true }), title) : el('div.stage-of', { class: 'k-' + kind }, thought ? el('div.thought', null, title) : play ? play.node : el('button.face-of', { type: 'button', 'aria-label': openLabel(i), onclick: () => open(store.item(id)) }, cover(i, Math.min(innerWidth, 560), { bare: true }))); if (stage) stage.style.clipPath = cutPath(Math.min(innerWidth, 560), 31);
    facts = el('p.quiet.facts'); tellFacts(i, L);
    const near = kin(store.lib, i, x => new Set([...x.tags.map(t => '#' + t.toLowerCase()), ...keywords(x.title + ' ' + x.note + ' ' + x.gist, 9)]), 3);
    const opener = thought ? null : plays ? (i.url ? button(placeOf(i.url) ? 'Open on ' + placeOf(i.url) : 'Open the web page', () => outside(i), { sign: 'out' }) : null) : button(openLabel(i), () => open(store.item(id)), { kind: 'main' });
    const words = [!thought && i.note, i.ask].filter(Boolean), over = el('button.turn-over', { type: 'button', onclick: () => turn() }, el('small', null, 'On the back'), words.length ? words.map(w => el('b', null, w.length > 150 ? w.slice(0, 150).replace(/\s\S*$/, '') + ' …' : w)) : el('b.empty', null, thought ? 'A question for next time?' : 'Why do you keep it? What should it ask you next time?'));
    const sheet = el('div.inner', null, el('div.line', null, el('button.topic', { type: 'button', onclick: move, 'aria-label': 'Topic: ' + (t?.name ?? 'none') + '. Change' }, bird(t?.paper ?? 7, i.still ? 'flat' : 'fly', 26), t?.name ?? 'No topic'), el('small', null, 'saved ' + ago(i.at))), !thought && !titled && title, facts, thought && area(i, 'note', 'The rest of it', 'Write on …'),
      plays ? el('div.row-of', null, play.timed && button('Mark this moment', () => markNow(), { sign: 'mark' }), opener) : opener, marksList(i, w => play ? play.seek(+w.slice(1)) : open(store.item(id), w)), over,
      flight(i, m), el('div.row-of', null, i.still ? button('Let it return again', () => store.edit(id, { still: false, returnAt: Date.now() + DAY }), { sign: 'today' }) : [button('Revisit now', () => visit([id], nav, { extra: true }), { sign: 'eye' }), button('Another day', when, { sign: 'clock' })]),
      near.length ? el('section.block', null, el('h2', null, 'Goes well with'), el('ul.rows', null, near.map(x => row(x, nav, state(x))))) : null); return inner ? sheet : el('section.leaf', { class: apart ? 'alone' : '' }, apart ? rim({ seed: 31 }) : stage, sheet);
  }
  function behind(i, t) {
    const help = el('button.text', { type: 'button', onclick: async e => { const b = e.currentTarget; b.disabled = true; b.textContent = 'Thinking …'; const n = store.item(id), was = { ask: n.ask, answer: n.answer }, q = (store.prefs.helper ? await mind.question(n) : null) ?? questionFrom([n.note, n.gist].join(' '), n.title) ?? (n.kind === 'note' ? questionFrom(n.title) : null); b.disabled = false; b.textContent = 'Suggest a question'; const now = store.item(id); if (!now || now.ask !== was.ask || now.answer !== was.answer) return; /* written by hand meanwhile */ if (!q) return say('Write a sentence or two in your note first. The question comes from your own words.'); store.edit(id, q); draw(); say('A suggestion. Change it as you like.', () => { store.edit(id, was); draw(); }); } }, 'Suggest a question');
    const tags = el('input', { type: 'text', value: i.tags.join(', '), placeholder: 'Separate them with commas', 'aria-label': 'Tags', onchange: e => edit({ tags: [...new Set(e.target.value.split(',').map(x => x.trim().replace(/^#/, '')).filter(Boolean))].slice(0, 20) }) });
    const older = i.older.length ? el('details.older', null, el('summary', null, 'Earlier words from another device'), i.older.slice().reverse().map(o => el('div', null, el('small', null, `${{ title: 'Title', note: 'Note', ask: 'Question', answer: 'Answer' }[o.f]}, ${dateOf(o.at)}`), el('p', null, o.v), button('Use this again', () => { store.edit(id, { [o.f]: o.v }); draw(); })))) : null;
    return el('section.leaf.behind', null, rim({ seed: 31, tone: t?.paper ?? 7 }), el('div.inner', null, el('div.line', null, el('p.of', null, nameOf(i)), button('Turn it back', () => turn(), { sign: 'undo' })),
      i.kind !== 'note' && area(i, 'note', 'Why you keep it', 'What is worth keeping, in your own words?'), area(i, 'ask', 'Question for next time', 'Ask yourself something', el('span.under', null, help)), i.ask || i.answer ? area(i, 'answer', 'Answer', 'The answer') : null, i.gist ? area(i, 'gist', 'In short', '') : null, el('label.field', null, el('span', null, 'Tags'), tags), older));
  }
  /** A page without a picture: its own title is the picture. */
  function isTitled(i) { return ['page', 'post'].includes(sort(i)) && !look(id)?.cover && !look(id)?.pages; }
  /** On a wide screen what there is to look at stands large in front of the mountains, and beside it is written what it is. */
  function isApart(i) { return wide() && i.kind !== 'note' && !isTitled(i); }
  let titled = false, large = null, last = ''; function beside() { const i = store.item(id); if (!i || !isApart(i)) return large = null; const w = innerWidth - 96 - Math.min(560, innerWidth * .46), size = Math.round(Math.min(w - 90, innerHeight - 110, 820)), key = [size, i.topic, !!play].join(); if (key !== last || !large) { last = key; large = el('div.standing', { class: 'p' + (store.topic(i.topic)?.paper ?? 7) + (play ? ' plays' : ''), style: { '--w': (play ? Math.min(w - 70, (innerHeight - 200) * 1.6) : size) + 'px' } }, play ? play.node : el('button.face-of', { type: 'button', 'aria-label': openLabel(i), onclick: () => open(store.item(id)) }, cover(i, size, { bare: true }))); } return large; }
  let facts = null; const tellFacts = (i, L) => { facts.textContent = [i.kind === 'note' ? '' : i.url ? placeOf(i.url) || site(i.url) : NAMES[sort(i)][0].replace(/^./, c => c.toUpperCase()), i.by, L?.pages && count(L.pages, 'page'), L?.secs && clockOf(L.secs), L?.rows && count(L.rows, 'row'), !L?.secs && !L?.pages && i.mins > 1 && `about ${i.mins} minutes`, L?.cut && 'so long that the search knows only its first part'].filter(Boolean).join(' · '); facts.hidden = !facts.textContent; };
  const deaf = onLook(x => { if (x !== id || !facts?.isConnected) return; const i = store.item(id); if (i && !back && titled !== isTitled(i)) { draw('look'); nav.again?.(); } else tellFacts(i, look(id)); });
  /** Remembers the second at which the video or the recording is now. */
  function markNow() { const t = Math.floor(play.now()), i = store.item(id); writing = 0; store.edit(id, { marks: [...(i.marks ?? []), [Date.now(), 't' + t, '']] }); draw(); say(`Marked ${clockOf(t)}. Tap the mark to jump there.`); }
  async function move() { const i = store.item(id), g = await choose('Move to', topicsOf(store.lib).map(t => ({ label: t.name, bird: t.paper, value: t.id, on: t.id === i.topic }))); if (g) store.edit(id, { topic: g }); }
  function when() {
    const i = store.item(id), paper = () => store.topic(i.topic)?.paper ?? 7; sheet('When should it come back?', close => { const days = ridgeDays({ back: 1, paper }); return [days, button('Let it fly', () => { const b = days.back, n = Date.now(); close(); if (b === 0) return store.edit(id, { still: true }); const at = b.on ?? n + b * DAY; store.edit(id, { returnAt: at, still: false }); fold('hazy'); say(`Comes back ${inDays(b.on ? Math.ceil((at - n) / DAY) : b, at)}.`, () => store.edit(id, dayBefore(i))); }, { kind: 'main' }), button('Already today', () => { close(); store.edit(id, { returnAt: Date.now(), still: false }); }, { kind: 'text' })]; });
  }
  async function menu() { const i = store.item(id), g = await choose('This page', [navigator.share && i.url && { label: 'Share', sign: 'share', value: 'share' }, i.url && { label: 'Copy the link', sign: 'link', value: 'copy' }, !i.still && { label: 'Just keep it', text: 'It never returns by itself.', sign: 'still', value: 'still' }, { label: 'Delete', text: 'You can bring it back for 30 days.', sign: 'trash', value: 'del', bad: true }].filter(Boolean));
    if (g === 'share') navigator.share({ title: i.title, url: i.url }).catch(() => {}); if (g === 'copy') navigator.clipboard.writeText(i.url).then(() => say('Copied.')); if (g === 'still') store.edit(id, { still: true }); if (g === 'del') { gone = true; nav.back('library'); store.edit(id, { del: Date.now() }); say('Deleted.', () => store.edit(id, { del: 0 })); } }
  draw(); return { node, redraw: draw, beside, leave: () => { play?.stop(); deaf(); }, tab: 'library', title: store.item(id).title, focus: () => [id] };
}

/** The flight of one memory: it sinks as time passes, every look lifts it, and each time it sinks more slowly. */
function flight(i, m) {
  const now = Date.now(), log = i.log.filter(e => e[1] !== LATER), end = Math.max(m.due, now + DAY / 2), from = log.length ? log[0][0] : i.at, W = 640, H = 150, x = t => 20 + Math.sqrt(Math.max(0, t - from) / (end - from || 1)) * (W - 28), y = r => 16 + (1 - r) / .55 * (H - 34);
  const NS = 'http://www.w3.org/2000/svg', s = document.createElementNS(NS, 'svg'), put = (n, a) => { const e = document.createElementNS(NS, n); for (const k in a) e.setAttribute(k, a[k]); s.append(e); return e; }; s.setAttribute('viewBox', `0 0 ${W} ${H}`); s.setAttribute('role', 'img'); s.classList.add('flight');
  const n = daysTo(i), words = i.still ? 'It stays here and does not return.' : (m.visits ? `Seen ${count(m.visits, 'time')}. ` : 'Not looked at yet. ') + (n <= 0 ? 'It is back today.' : `It returns ${inDays(n, now + n * DAY)}.`); s.setAttribute('aria-label', words);
  if (m.visits) {
    let past = '', next = ''; log.sort((a, b) => a[0] - b[0]).forEach((e, k) => { const st = stateOf({ ...i, log: log.slice(0, k + 1) }).s, till = log[k + 1]?.[0] ?? end; for (let q = 0; q <= 40; q++) { const t = e[0] + (till - e[0]) * q / 40, p = `${x(t).toFixed(1)} ${y(Math.max(.45, recall((t - e[0]) / DAY, st))).toFixed(1)}`; if (t <= now) past += (past ? 'L' : 'M') + p; if (t >= now - (till - e[0]) / 40) next += (next ? 'L' : 'M') + p; } });
    put('path', { d: `M8 ${H - 14}H${W - 8}`, class: 'ground' }); put('path', { d: next, class: 'next' }); put('path', { d: past, class: 'past' }); for (const e of log) put('rect', { x: x(e[0]) - 5, y: y(1) - 5, width: 10, height: 10, transform: `rotate(45 ${x(e[0])} ${y(1)})`, class: 'look' });
    if (!i.still) put('path', { d: `M${x(end)} ${y(1) - 4}V${H - 14}`, class: 'due' });
  }
  return el('figure', null, m.visits ? [el('figcaption', null, el('small', null, 'How clearly you probably know it')), s, el('div.days', null, el('small', null, 'first look ' + dateOf(log[0][0])), !i.still && el('small', null, n <= 0 ? 'back today' : 'back ' + dateOf(now + n * DAY)))] : null, el('figcaption', null, words));
}
