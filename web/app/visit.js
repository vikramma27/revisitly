// The heart of Revisitly: a bird lands, unfolds into its page, is looked at, folds up again and flies.
import { store } from './store.js';
import { el, icon, button, round, span, say, unsay, inDays, grow, quiet, count, choose, topSheet } from './ui.js';
import { world, sitOn, sameBirds, wide, daysTo, onPicture } from './scene.js';
import { play } from './sound.js';
import { stateOf, untilOf, skips, ridgeOf } from '../core/library.js';
import { sort, placeOf, NAMES } from '../core/kinds.js';
import { site, gap } from '../core/text.js';
import { ahead, DAY, LATER, GONE, HAZY, CLEAR } from '../core/schedule.js';
import { dye, why, nameOf, ridges } from './today.js';
import { open, outside, openLabel, player, marksList, reading } from './viewer.js';
import { cover, look, veil, ready } from './looks.js';
import { faces } from './photo.js';
import { SHEET } from './cover.js';

let active = null; export const visiting = () => !!active;
const wait = ms => new Promise(r => setTimeout(r, quiet() ? Math.min(ms, 40) : ms));

/** Shows these things one after the other. `extra`: outside their turn (a whole topic before an exam). */
export async function visit(ids, nav, { extra } = {}) {
  if (active || !ids.length) return; const queue = ids.filter(id => store.item(id)); let at = 0, over = false, key = null; const flown = [], still = () => quiet() || world.none;
  const before = document.activeElement, stage = document.getElementById('stage'), bar = document.getElementById('bar');
  const place = el('div.place'), note = el('p.flown.cut', { 'aria-live': 'polite' }), left = el('span.left'), root = el('div.visit', { role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Revisit' }, el('header', null, left, round('close', 'Stop here', () => leave())), place, note);
  active = root; unsay(); document.getElementById('signs')?.classList.add('aside'); stage.inert = bar.inert = true; stage.classList.add('aside'); bar.classList.add('aside'); document.body.append(root); requestAnimationFrame(() => root.classList.add('on')); world.go('visit'); sameBirds(queue);
  // The ones that wait sit on the page that is open. When it folds away they fly up, and come down on the next one.
  sitOn(() => { const c = place.querySelector('.card.here:not(.done)'); if (!c) return []; const r = c.getBoundingClientRect(), x = root.querySelector('.round').getBoundingClientRect(), low = r.y - 50 < x.bottom, right = low ? x.x - 26 : r.right - 40, room = right - left.getBoundingClientRect().right - 30, n = low ? Math.max(0, Math.min(4, 1 + Math.floor(room / 54))) : 4; return queue.slice(at + 1, at + 1 + n).map((id, k) => ({ id, x: right - k * 54, y: r.y + 2, size: 54 })); }); // never on the button that closes
  const onkey = e => { if (topSheet()) return; if (reading()) return; if (e.key === 'Escape') { e.preventDefault(); leave(); } else if (!e.target.closest('textarea,input') && !e.ctrlKey && !e.metaKey) key?.(e); }; document.addEventListener('keydown', onkey);
  function leave() { if (over) return; over = true; key?.stop?.(); document.removeEventListener('keydown', onkey); active = null; root.classList.remove('on'); root.classList.add('off'); setTimeout(() => root.remove(), 260); faces.clear(); stage.inert = bar.inert = false; stage.classList.remove('aside'); bar.classList.remove('aside'); for (const id of queue) world.release(id); before?.isConnected && before.focus({ preventScroll: true }); onPicture(null); sameBirds(); veil.clear(); store.tell('visited'); dispatchEvent(new PopStateEvent('popstate', { state: history.state })); }

  while (at < queue.length && !over) {
    const i = store.item(queue[at]); if (!i) { at++; continue; } const quick = at > 2 && !still(); await Promise.race([ready(i.id), wait(260)]); if (over) break; veil.clear(); const as = veiled(i); if (as) veil.set(i.id, as);
    left.textContent = queue.length - at === 1 ? 'The last one' : `${queue.length - at} to go`;
    let hand = null; const done = new Promise(ok => { const c = card(i, ok, extra); key = c.key; c.node.hold = o => { const n = c.node.getBoundingClientRect(); hand = world.grab({ x: n.x, y: n.y, w: n.width, h: n.height }, i.id, { onstep: k => { if (k >= 0 && k < 5) play('crease'); if (k === 6) play('wings'); } }); if (hand) c.node.classList.add('held'); return hand; }; c.node.lay = () => { hand = null; c.node.classList.remove('held'); }; c.node.word = note; faces.set(i.id, c.node); key.stop = c.stop; place.replaceChildren(c.node); c.node.style.visibility = 'hidden'; const r = c.node.getBoundingClientRect(), rect = { x: r.x, y: r.y, w: r.width, h: r.height };
      world.unfold(i.id, rect, { rate: quick ? 1.5 : 1, onstep: k => { if (k === 0) play('open'); } }).then(() => { if (over) return; c.node.style.visibility = ''; c.node.classList.add('here'); (c.node.querySelector('[data-first]') ?? c.node).focus({ preventScroll: true }); const next = queue[at + 1]; if (next) ready(next); }); });
    let ridge = 1; const got = await done; key?.stop?.(); key = null; if (over) break; const node = place.firstElementChild, r = node.getBoundingClientRect(), rect = { x: r.x, y: r.y, w: r.width, h: r.height }, now = Date.now();
    node.classList.add('done'); node.inert = true;
    if (got === 'drop') { store.edit(i.id, { del: now }); say('Let go.', () => store.edit(i.id, { del: 0 })); note.textContent = ''; }
    else if (got === 'still') { store.edit(i.id, { still: true }); note.textContent = 'Kept. It stays here now.'; }
    else { store.answer(i.id, got, now); const now1 = store.item(i.id), n = Math.max(1, daysTo(now1)), b = world.flock?.birds?.find(b => b.id === i.id); ridge = ridgeOf(n); if (b) b.group = Math.max(0, ridge); note.textContent = 'Back ' + inDays(n, now + n * DAY); flown.push({ id: i.id, n }); }
    if (got === GONE) play('gone'); else if (got === HAZY) play('hazy'); else if (got === CLEAR) play('clear'); else play('tap'); node.style.visibility = 'hidden'; at++;
    const swift = at > 2 && at < queue.length && !still(), how = got === GONE ? 'drop' : got === HAZY ? 'waver' : got === CLEAR ? 'soar' : 'off', fly = hand ? hand.go(how) : world.fold(rect, i.id, { rate: swift ? 1.55 : 1, how, onstep: k => { if (k >= 0 && k < 5) play('crease'); if (k === 6) play('wings'); } });
    const p = !swift && world.sign(Math.max(0, ridge), .5); note.style.top = p ? Math.max(90, p.y - 86) + 'px' : ''; note.style.opacity = ''; note.classList.remove('go', 'held'); note.classList.toggle('brief', swift); if (note.textContent) { void note.offsetWidth; note.style.animationDelay = still() ? '0ms' : swift ? '200ms' : hand ? '300ms' : '900ms'; note.classList.add('go'); }
    await Promise.race([fly, wait(swift ? 440 : at < queue.length ? (hand ? 1150 : 1750) : 2300)]); if (still()) await new Promise(r => setTimeout(r, at > 2 ? 350 : 800)); faces.delete(i.id);
  }
  if (over) return; key = null; left.textContent = ''; note.classList.remove('go'); sitOn(null); play('end');
  // The end: today's birds cross the sky side by side and come down on the ridges of their days.
  const many = (f, t) => { const n = flown.filter(x => f(x.n)).length; return n && [n, t]; }, parts = [many(n => n === 1, 'tomorrow'), many(n => n > 1 && n < 7, 'this week'), many(n => n >= 7 && n < 31, 'this month'), many(n => n >= 31, 'later')].filter(Boolean), words = parts.map(([n, t], k) => (k ? n === 1 ? 'one' : NUM[n] ?? n : n === 1 ? 'One comes back' : `${(NUM[n] ?? n + '').replace(/^./, c => c.toUpperCase())} come back`) + ' ' + t).join(', ');
  const end = el('div.finish', null, el('h2.cut', null, flown.length ? 'All on their way.' : 'Done.'), words && el('p.lead', null, words + '.'), button('Back to today', leave, { kind: 'main' })), signs = ridges(nav); signs.classList.add('landing'); place.replaceChildren(end); root.append(signs); end.querySelector('button').focus({ preventScroll: true });
  const clear = end.getBoundingClientRect().bottom + 128; world.go('today', { speed: 1.4, clear }); sameBirds(flown.map(x => x.id)); onPicture(() => signs.isConnected && signs.place(innerHeight - 20)); world.parade(flown.map(x => x.id), innerWidth / 2, clear - 62, k => { signs.all[k]?.classList.add('here'); play('tap'); });
}

const NUM = ['no', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten', 'eleven', 'twelve'];
/** A thought does not come back whole. Its question stands there, or one word of it is folded away. */
const veiled = i => { if (i.kind !== 'note') return null; if (i.ask) return { ...i, title: i.ask, cue: 'Say it to yourself first.' }; const g = gap(i.title, i.log.length); return g && { ...i, title: i.title.slice(0, g[0]) + '\u0001' + i.title.slice(...g) + '\u0002' + i.title.slice(g[1]), cue: 'One word is folded away.' }; };
const WAY = { [CLEAR]: 'Clear', [HAZY]: 'Hazy', [GONE]: 'Forgotten' };
/** The page is folded with the finger: up is clear, sideways is hazy, down is forgotten. Half way there it goes by itself; before that it smooths out again. */
function flick(node, end, days) {
  let from = null, hand = null, way = 0, far = 0, was = [0, 0, 0], fast = 0; const say = () => { const n = node.word; n.textContent = way ? `${WAY[way]}, back ${days[way - 1] === 1 ? 'tomorrow' : 'in ' + span(days[way - 1])}` : ''; n.style.top = ''; n.style.opacity = way ? .35 + .65 * Math.min(1, far * 1.6) : 0; };
  const move = e => {
    if (!from || e.pointerId !== from.id) return; const dx = e.clientX - from.x, dy = e.clientY - from.y, l = Math.hypot(dx, dy), t = performance.now(); fast = Math.hypot(e.clientX - was[0], e.clientY - was[1]) / Math.max(1, t - was[2]); was = [e.clientX, e.clientY, t];
    if (!hand) { if (l < 14) return; if (from.text && Math.abs(dy) > Math.abs(dx)) { from = null; return; } hand = node.hold(); if (!hand) hand = { to() {}, none: true, back: () => Promise.resolve() }; node.setPointerCapture(e.pointerId); node.word.classList.remove('go', 'brief'); node.word.classList.add('held'); }
    way = Math.abs(dx) > Math.abs(dy) ? HAZY : dy < 0 ? CLEAR : GONE; far = Math.min(1, (l - 14) / Math.min(230, innerHeight * .27)); hand.to(far, dx * .5, dy * .5); say(); e.preventDefault();
  };
  const up = e => { if (!from) return; from = null; if (!hand) return; const h = hand; hand = null; addEventListener('click', stop, { capture: true, once: true }); setTimeout(() => removeEventListener('click', stop, true), 60); if (e.type === 'pointerup' && (far > .5 || far > .12 && fast > .7)) { if (h.none) node.lay(); return void end(way); } way = 0; say(); node.word.classList.remove('held'); h.back().then(() => node.lay()); }, stop = e => { e.stopPropagation(); e.preventDefault(); };
  node.addEventListener('pointerdown', e => { if (hand || e.button || !e.isPrimary || node.classList.contains('held') || e.target.closest('input,iframe,video,[role=slider]') || e.target.closest('textarea') && (e.pointerType === 'mouse' || document.activeElement === e.target)) return; const w = e.target.closest('.words'); from = { x: e.clientX, y: e.clientY, id: e.pointerId, text: w && w.scrollHeight > w.clientHeight + 2 }; was = [e.clientX, e.clientY, performance.now()]; far = 0; });
  node.addEventListener('pointermove', move); node.addEventListener('pointerup', up); node.addEventListener('pointercancel', up); node.addEventListener('dragstart', e => e.preventDefault()); node.classList.add('loose'); const w = node.querySelector('.words'); new ResizeObserver(() => w.classList.toggle('long', w.scrollHeight > w.clientHeight + 2)).observe(w);
}
/** One page. First what it is and why it was kept, and the question; then the thing itself, and how well it was remembered. */
function card(i, ok, extra) {
  const t = store.lib.topics[i.topic], m = stateOf(i, untilOf(store.lib, i)), kind = sort(i), fresh = i.kind !== 'note' && !i.opened && !m.visits, tired = skips(i) >= 3; let answered = false, turned = false, play1 = null; const end = g => { if (!answered) { answered = true; ok(g); } };
  const days = ahead(i.id, i.at, i.log, Date.now());
  const more = round('more', 'More', async () => { const g = await choose('This page', [{ label: 'Not now', text: 'It comes back another day.', sign: 'clock', value: LATER }, { label: 'Keep it, but do not send it back', text: 'It stays in the library and never returns by itself.', sign: 'still', value: 'still' }, { label: 'Let it go', text: 'It moves to Recently deleted.', sign: 'trash', value: 'drop', bad: true }]); if (g !== undefined) end(g); });
  const answers = () => el('div.answers', { role: 'group', 'aria-label': 'How well did you remember it?' }, [[GONE, 'Forgotten', 'gone'], [HAZY, 'Hazy', 'hazy'], [CLEAR, 'Clear', 'clear']].map(([g, n, sign], k) => el('button.answer.a' + g, { type: 'button', onclick: () => end(g) }, icon(sign, 26), el('b', null, n), el('small', null, span(days[k])))));
  const as = veiled(i), thought = i.kind === 'note', side = Math.min(innerWidth - 36, 560), art = el('div.art', null, cover(i, side, { as })), text = el('div.words'), foot = el('div.foot'), node = el('article.card', { class: dye(i) + ' k-' + kind + (thought ? ' sheet' : ''), tabindex: -1 }, art, el('div.top', null, el('span.topic', null, t?.name ?? 'No topic'), el('span', null, why(i)), more), text, foot);
  const openIt = () => { open(i).then(() => {}); if (fresh && !turned) turn(); };
  const drawn = i.kind === 'note' || (['page', 'text', 'post'].includes(kind) && !look(i.id)?.cover); // the cover already says the title
  const front = () => { text.replaceChildren(...[el('h2.cut', { class: drawn ? 'sr' : '' }, as ? as.title.replace(/\u0001.*\u0002/, '(folded away)') : nameOf(i)), el('p.ask', null, tired ? 'You have sent this away three times. It is fine to let it rest or go.' : fresh ? (i.note ? '“' + i.note.slice(0, 160) + '”' : 'You saved this and have not opened it yet.') : as?.cue ?? (i.ask || 'What do you still remember about it?'))].filter(Boolean));
    foot.replaceChildren(...(tired ? [el('div.two', null, button('Just keep it', () => end('still')), button('Let it go', () => end('drop'))), button('Show me once more', () => turn(), { kind: 'main', 'data-first': true })] : fresh ? [button(openLabel(i), openIt, { kind: 'main', 'data-first': true }), el('div.two', null, button('Not now', () => end(LATER)), button('I know it', () => turn()))] : [button(i.ask ? 'Show the answer' : as ? 'Unfold it' : 'Show it', () => turn(), { kind: 'main', 'data-first': true })])); };
  function turn() { if (turned) return; turned = true; play('open'); const n = store.item(i.id) ?? i, area = el('textarea.keep', { placeholder: 'What is worth keeping? One line is enough.', rows: 1, value: n.note, 'aria-label': 'Why you keep it', oninput: e => { grow(e.target); store.edit(i.id, { note: e.target.value }); } }), own = i.kind !== 'note' && area;
    if (thought) { if (as && !i.ask) reveal(); } else if (drawn) { node.classList.add('plain'); art.replaceChildren(cover(i, side, { bare: true })); } // the title stands in the text now, its paper stays above it
    if (kind === 'video' || kind === 'audio') { play1 = player(i); art.replaceChildren(play1.node); } else if (i.kind !== 'note') { const c = art.firstChild; art.replaceChildren(el('button.face-of', { type: 'button', 'aria-label': openLabel(i), onclick: () => open(store.item(i.id) ?? i) }, c, el('span.go.small', null, icon('out', 22)))); }
    text.replaceChildren(...[thought ? i.ask && el('p.answer-text', null, n.answer || n.title) : i.ask ? el('p.asked', null, i.ask) : el('h2.cut.low', null, nameOf(i)), thought ? i.ask && n.answer && el('p.note', null, n.title) : n.answer && el('p.answer-text', null, n.answer), n.note && own, n.gist && el('p.gist', null, n.gist.length > 230 ? n.gist.slice(0, 230).replace(/\s\S*$/, '') + ' …' : n.gist), i.kind === 'note' && n.note ? el('p.note', null, n.note) : null, drawn && i.kind !== 'note' && el('div.row-of', null, button(openLabel(i), () => open(store.item(i.id) ?? i))), marksList(i, w => play1 ? play1.seek(+w.slice(1)) : open(store.item(i.id), w)), !n.note && own].filter(Boolean)); foot.replaceChildren(el('p.quiet', null, fresh ? 'How well do you know it now?' : 'How well did you remember it?', !store.prefs.flicked && !world.none && !quiet() && ' Or push the page: up if clear, down if forgotten.'), answers()); flick(node, g => turned && !answered && !topSheet() && !reading() ? (store.prefs.flicked || store.pref({ flicked: true }), end(g)) : null, days); node.classList.add('turned'); requestAnimationFrame(() => { grow(area); foot.querySelector('.a2').focus({ preventScroll: true }); }); }
  /** The flap opens upwards, and the word stands there. */
  function reveal() {
    const c = art.firstChild, f = c.flap, r = c.getBoundingClientRect(), k = Math.max(r.width, r.height), now = cover(i, side, { as, open: true }); art.replaceChildren(now); if (!f || quiet()) return;
    const lid = el('i.lid', { 'aria-hidden': 'true' }); Object.assign(lid.style, { left: f[0] * k - (k - r.width) / 2 + 'px', top: f[1] * k + 'px', width: f[2] * k + 'px', height: f[3] * k + 'px', background: SHEET[(store.lib.topics[i.topic]?.paper ?? 7) & 7] }); art.append(lid); lid.addEventListener('animationend', () => lid.remove());
  }
  front(); if (thought && !as && !i.note && !tired) requestAnimationFrame(turn); return { node, stop: () => play1?.stop(), key: Object.assign(e => { if (!turned && (e.key === ' ' || e.key === 'Enter') && !e.target.closest('button')) { e.preventDefault(); turn(); } else if (turned && '123'.includes(e.key)) { e.preventDefault(); end(+e.key); } }, {}) };
}
