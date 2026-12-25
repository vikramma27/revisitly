import { store } from './store.js';
import { el, icon, bird, button, count, inDays, ago, zone, dateOf, sheet } from './ui.js';
import { today as due, coming, stateOf, itemsOf, ridgeOf, fitting, untilOf } from '../core/library.js';
import { DAY, hash } from '../core/schedule.js';
import { NAMES, sort } from '../core/kinds.js';
import { site } from '../core/text.js';
import { visit } from './visit.js';
import { catchIt } from './catch.js';
import { play } from './sound.js';
import { wide, world, daysTo, onPicture } from './scene.js';
import { cover, veiled } from './looks.js';
import { callMe } from './call.js';
import { pullable } from './above.js';
import { rim } from './rim.js';

let more = 0, moreOn = '', time = 0;
export const dueNow = () => { const d = new Date().toDateString(); if (moreOn !== d) { moreOn = d; more = 0; time = 0; } return due(store.lib, Date.now(), zone(), store.prefs.limit ? store.prefs.limit + more : 0); };
const NUM = ['Nothing', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten', 'Eleven', 'Twelve'];
export const dye = i => 'p' + (store.lib.topics[i.topic]?.paper ?? 7);
export function why(i) { const m = stateOf(i, untilOf(store.lib, i)); if (i.returnAt && !m.visits && (i.t.returnAt ?? 0) > 0) return i.opened || i.kind === 'note' ? 'you asked for it today' : 'not opened yet'; if (!m.visits) return i.kind !== 'note' && !i.opened ? 'not opened yet' : 'saved ' + ago(i.at); return 'last seen ' + ago(m.last); }
export const nameOf = i => i.title || i.note.slice(0, 90) || site(i.url) || i.file;
/** One thing in a list: a pleat of paper with its cover. */
/** A thing that is back today does not give its answer away: its question stands there, or the word that is folded away stays under its flap. */
export function asked(i) { const as = veiled(i); if (!as) return nameOf(i); const [a, b] = [as.title.indexOf('\u0001'), as.title.indexOf('\u0002')]; return a < 0 ? as.title : [as.title.slice(0, a), el('i.folded', { role: 'img', 'aria-label': 'one word is covered', style: { width: Math.max(1.6, (b - a - 1) * .53) + 'em' } }), as.title.slice(b + 1)]; }
/** On a quiet day somebody comes who was not called: something the person once wrote, without a question and without an answer to give. */
const ownWords = i => (i.kind === 'note' ? i.title + (i.note && !i.note.startsWith(i.title.slice(0, 20)) ? '\n' + i.note : '') : i.note).trim();
export function guest(all, now = Date.now()) { const day = new Date(now).toDateString(), l = all.filter(i => now - i.at > 14 * DAY && ownWords(i).length > 11 && (i.still || daysTo(i) > 1)); return l.length ? l.sort((a, b) => hash(day + a.id) - hash(day + b.id))[0] : null; }
const wrote = i => { const n = (Date.now() - i.at) / DAY, d = new Date(i.at); return n < 45 ? `You wrote this ${ago(i.at)}.` : `You wrote this in ${new Intl.DateTimeFormat('en', { month: 'long', ...(d.getFullYear() !== new Date().getFullYear() && { year: 'numeric' }) }).format(d)}.`; };
export const row = (i, { go }, text, alone, name) => el('li', null, el('a.row', { href: '#/item/' + i.id, class: dye(i), onclick: e => { e.preventDefault(); go('item/' + i.id); } }, cover(i, 68, { bare: true }), el('span.what', null, el('b', null, name ?? nameOf(i)), el('small', null, [!alone && store.lib.topics[i.topic]?.name, text ?? why(i)].filter(Boolean).join(' · ')))));
export const RIDGE = ['tomorrow', 'this week', 'this month', 'this season', 'later'];

/** How long it takes to look at it again: what was seen before needs a moment, what is new its whole length. */
const minsOf = i => i.kind === 'note' || i.opened || stateOf(i).visits ? 1 : i.mins || 3, fits = (items, t) => { const ids = new Set(fitting(items.map(i => ({ id: i.id, mins: minsOf(i) })), t).map(i => i.id)); return items.filter(i => ids.has(i.id)); };
/** What stands on the ridges: how many are on their way, and until when. */
export function ridges(nav, places) {
  const groups = [[], [], [], [], []], back = []; for (const i of itemsOf(store.lib)) { if (i.still) continue; const r = ridgeOf(daysTo(i)); if (r >= 0) groups[r].push(i); else if (places) back.push(i); } // seen from above, what is back today sits on the nearest ridge too
  const box = el('div.signs'), at = places ?? [.70, .10, .60, .12, .56], signs = groups.map((g, k) => { const here = k ? 0 : back.length; if (!g.length && !here || world.none || !places && !wide() && innerHeight < 700 && groups.slice(0, k).filter(x => x.length).length > 1) return null; /* on a small phone only the two nearest */ g = here ? [...back, ...g] : g; g.sort((a, b) => stateOf(a).due - stateOf(b).due); const b = el('button.sign', { type: 'button', 'aria-label': here ? `${count(here, 'thing')} back today${g.length > here ? `, ${g.length - here} tomorrow` : ''}` : `${count(g.length, 'thing')} ${k < 4 ? 'return' : 'return later'} ${k < 4 ? RIDGE[k] : ''}`, onpointerenter: () => { world.call = k; world.dirty = true; world.wake(.4); }, onpointerleave: () => { world.call = -1; world.dirty = true; world.wake(.4); }, onclick: () => sheet((here ? 'today' : RIDGE[k]).replace(/^./, c => c.toUpperCase()), close => el('ul.rows', null, g.slice(0, 80).map(i => row(i, { go: to => { close(); nav.go(to); } }, daysTo(i) <= 0 ? 'back today' : 'returns ' + inDays(daysTo(i), Date.now() + daysTo(i) * DAY))))) }, here ? [el('b', null, here), ' today', g.length > here && [', ', el('b', null, g.length - here), ' tomorrow']] : [el('b', null, g.length), ' ' + RIDGE[k]]); box.append(b); return b; }); let was = '';
  box.place = floor => { const r = box.getBoundingClientRect(); box.classList.toggle('off', r.top < -24); const key = [world.eye?.map(v => v.toFixed(2)), world.cam?.horizon.x.toFixed(3), r.width | 0, r.top | 0].join(); if (key === was) return; was = key; const set = []; signs.forEach((b, k) => { if (!b) return; const p = world.sign(k, wide() ? (places ? .02 : .5 + at[k] * .42) : at[k]); if (!p) return; const X = Math.max(8, Math.min(p.x - r.x, r.width - b.offsetWidth - (wide() ? 40 : 8))); let Y = Math.min(p.y - r.y + 7, (floor || 1e4) - 40); for (const o of set) if (X < o.x + o.w + 6 && X + b.offsetWidth + 6 > o.x && Y > o.y - 33) Y = o.y - 33; set.push({ x: X, y: Y, w: b.offsetWidth }); b.style.transform = `translate(${X.toFixed(1)}px,${Y.toFixed(1)}px)`; }); }; box.all = signs; return box;
}

export function today(_, nav) {
  const node = el('main'); let list = [], edge, top, signs, friend = null;
  const draw = () => {
    const { items, waiting, done } = dueNow(), all = itemsOf(store.lib), next = coming(store.lib, Date.now(), zone(), 400), first = next.findIndex(d => d.length), all0 = items.reduce((n, i) => n + minsOf(i), 0); list = time ? fits(items, time) : items; const n = list.length, rest = items.length - n;
    const says = !all.length ? 'Save something. It will come back.' : n ? (time ? (n === 1 ? 'thing fits.' : 'things fit.') : n === 1 ? 'thing came back.' : 'things came back.') : done ? 'All seen for today.' : first < 0 ? 'Nobody is due.' : 'All quiet today.';
    const below = !all.length ? 'A video, a PDF, a photo, a thought: it folds into a bird, flies off, and returns just before you would forget it.' : items.length ? '' : first < 0 ? 'Everything here is kept, nothing is set to return.' : `The next ${next[first].length === 1 ? 'one returns' : next[first].length + ' return'} ${inDays(first + 1, Date.now() + (first + 1) * DAY)}.`;
    top = rim({ number: n ? String(n) : '', seed: 5 + new Date().getDate() % 7, tall: n ? Math.round(Math.max(innerHeight < 480 ? 134 : 172, Math.min(262, innerHeight * .29))) : 92 }); signs = ridges(nav);
    const words = el('div.cut-words', { class: items.length ? 'beside' : '', style: items.length ? { top: top.style.height.replace(/px/, '') * .34 + 'px', height: top.style.height.replace(/px/, '') * .60 + 'px' } : null }, el('h1.cut', { class: all.length ? '' : 'whole', 'aria-label': items.length ? `${NUM[n] ?? n} ${says}` : says }, all.length ? says : says.replace('. ', '.\n')), items.length ? el('p', null, time ? (rest ? `The other ${rest === 1 ? 'one waits' : rest + ' wait'}.` : 'All of them.') : `About ${count(all0, 'minute')}.`) : below && el('p.lead', null, below)); const place = () => { if (items.length) words.style.left = Math.min(top.wide + 18, top.clientWidth - 150) + 'px'; }; top.ondrawn = place;
    friend = items.length ? null : guest(all); const times = [5, 15].filter(t => t < all0 && fits(items, t).length < items.length), lead = list[0];
    edge = el('section.leaf', { class: lead ? dye(lead) : 'p0' }, top, words, el('div.inner', null,
      items.length ? [button(n === 1 ? 'Unfold it' : 'Unfold the first', () => visit(list.map(i => i.id), nav), { kind: 'main' }),
        times.length ? el('div.chips', { role: 'radiogroup', 'aria-label': 'How much time do you have?' }, [...times, 0].map(t => el('button.chip', { type: 'button', role: 'radio', 'aria-checked': String(time === t), onclick: () => { time = t; play('crease'); draw(); } }, t ? `${t} minutes` : 'All of them'))) : null, el('ul.rows', null, list.map(i => row(i, nav, undefined, false, asked(i)))), waiting ? el('p.quiet', null, count(waiting, 'more is', 'more are') + ' waiting and will come over the next days. ', el('button.text', { type: 'button', onclick: () => { more += Math.min(waiting, 5); store.tell('more'); } }, 'Let them in now')) : null]
        : [friend && el('a.guest', { href: '#/item/' + friend.id, class: dye(friend), onclick: e => { e.preventDefault(); nav.go('item/' + friend.id); } }, el('small', null, 'Look who dropped by'), el('b.own', null, short(ownWords(friend), 190)), el('small', null, (friend.kind === 'note' ? '' : nameOf(friend) + '. ') + wrote(friend))), button(all.length ? 'Save something new' : 'Save the first thing', () => catchIt(), { kind: 'main', sign: 'plus' }), all.length ? [soon(next, nav), first >= 0 && store.prefs.call < 0 && el('ul.sets', null, el('li', null, el('button.set', { type: 'button', onclick: callMe }, icon('bell'), el('span.what', null, el('b', null, 'Shall it call you?'), el('small', null, 'Once a day, so that you do not have to remember it yourself')))))] : el('p.quiet', null, matchMedia('(pointer: fine)').matches ? 'Paste or drop anything onto this page: a link, a picture, a file.' : 'You can also share to Revisitly from other apps.')]));
    node.replaceChildren(el('header.sky', null, el('p.when', null, new Intl.DateTimeFormat(undefined, { weekday: 'long', day: 'numeric', month: 'long' }).format()), all.length ? el('button.climb', { type: 'button', 'aria-label': 'Climb up and see when everything returns', onclick: () => nav.go('above') }, icon('peak'), 'Climb up') : null, wide() ? null : signs), edge); if (all.length) pullable(node.firstChild, edge, nav); if (wide()) { document.getElementById('signs')?.remove(); signs.id = 'signs'; document.getElementById('stage').before(signs); } requestAnimationFrame(place);
  };
  draw(); onPicture(() => signs?.isConnected && signs.place(signs.id ? 0 : signs.parentElement.offsetHeight - (list.length ? 62 : 0)));
  return { node, redraw: draw, leave: () => { onPicture(null); if (signs.id) signs.remove(); }, perch: () => { if (!top?.isConnected) return []; const r = top.getBoundingClientRect(), n = Math.min((friend ? [friend] : list).length, 5), s = wide() ? 74 : 62, w = r.width - 56; return (friend ? [friend] : list).slice(0, n).map((i, k) => { const x = 28 + s * .4 + (n > 1 ? k * (w - s * .8) / (n - 1) : w * .3); return { id: i.id, x: r.x + x, y: r.y + top.crest(x) + 2, size: s }; }); } };
}
const short = (t, n) => t.length > n ? t.slice(0, n).replace(/\s\S*$/, '') + ' …' : t;
/** Who comes next, day by day. */
function soon(days, nav) { const out = []; for (let k = 0; k < days.length && out.length < 5; k++) for (const i of days[k]) { if (out.length < 5) out.push([k + 1, i]); } return out.length ? el('section.block', null, el('h2', null, 'On their way'), el('ul.rows', null, out.map(([d, i]) => row(i, nav, 'returns ' + inDays(d, Date.now() + d * DAY))))) : null; }
