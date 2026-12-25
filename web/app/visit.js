// The heart of Revisitly: a bird lands, unfolds into its page, is looked at, folds up again and flies.
import { store } from './store.js';
import { el, icon, button, round, span, ago, say, inDays, grow, quiet, count, choose, topSheet } from './ui.js';
import { world, sitOn, sameBirds, wide } from './scene.js';
import { play } from './sound.js';
import { stateOf } from '../core/library.js';
import { ahead, DAY, LATER, GONE, HAZY, CLEAR } from '../core/schedule.js';
import { dye, why } from './today.js';
import { openThing, kindName } from './open.js';

let active = null; export const visiting = () => !!active;
const wait = ms => new Promise(r => setTimeout(r, quiet() ? Math.min(ms, 40) : ms));

/** Shows these things one after the other. `extra`: outside their turn (a whole topic before an exam). */
export async function visit(ids, nav, { extra } = {}) {
  if (active || !ids.length) return; const queue = ids.filter(id => store.item(id)); let at = 0, seen = 0, over = false, key = null; const results = [0, 0, 0, 0];
  const before = document.activeElement, stage = document.getElementById('stage'), bar = document.getElementById('bar');
  const place = el('div.place'), note = el('p.flown.cut', { 'aria-live': 'polite' }), left = el('span.left'), root = el('div.visit', { role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Revisit' }, el('header', null, left, round('close', 'Stop here', () => leave())), place, note);
  active = root; stage.inert = bar.inert = true; stage.classList.add('aside'); bar.classList.add('aside'); document.body.append(root); requestAnimationFrame(() => root.classList.add('on')); world.go('visit'); sameBirds(queue);
  const perch = () => { const r = place.getBoundingClientRect(); return queue.slice(at + 1, at + 6).map((id, k) => ({ id, x: r.x + r.width - 34 - k * 52, y: r.y + 1, size: 50 })); };
  sitOn(perch);
  const onkey = e => { if (topSheet()) return; if (e.key === 'Escape') { e.preventDefault(); leave(); } else if (!e.target.closest('textarea,input') && !e.ctrlKey && !e.metaKey) key?.(e); }; document.addEventListener('keydown', onkey);
  function leave() { if (over) return; over = true; document.removeEventListener('keydown', onkey); active = null; root.classList.remove('on'); root.classList.add('off'); setTimeout(() => root.remove(), 260); stage.inert = bar.inert = false; stage.classList.remove('aside'); bar.classList.remove('aside'); for (const id of queue) world.release(id); before?.isConnected && before.focus({ preventScroll: true }); nav.refresh ? nav.refresh() : 0; sameBirds(); store.tell('visited'); dispatchEvent(new PopStateEvent('popstate', { state: history.state })); }

  while (at < queue.length && !over) {
    const i = store.item(queue[at]); if (!i) { at++; continue; }
    left.textContent = queue.length - at === 1 ? 'The last one' : `${queue.length - at} to go`;
    const done = new Promise(ok => { const c = card(i, ok, extra); key = c.key; place.replaceChildren(c.node); c.node.style.visibility = 'hidden'; const r = c.node.getBoundingClientRect(), rect = { x: r.x, y: r.y, w: r.width, h: r.height };
      play('open'); world.unfold(i.id, rect).then(() => { if (over) return; c.node.style.visibility = ''; c.node.classList.add('here'); setTimeout(() => { const b = world.flock?.birds?.find(b => b.id === i.id); if (b && c.node.isConnected) b.hidden = true; }, 140); (c.node.querySelector('[data-first]') ?? c.node).focus({ preventScroll: true }); }); });
    const got = await done; key = null; if (over) break; const node = place.firstElementChild, r = node.getBoundingClientRect(), rect = { x: r.x, y: r.y, w: r.width, h: r.height }, now = Date.now();
    node.classList.add('done'); node.inert = true; const b = world.flock?.birds?.find(b => b.id === i.id); if (b) { b.hidden = false; b.card = [r.width / 2, r.height / 2]; }
    if (got === 'drop') { store.edit(i.id, { del: now }); say('Let go.', () => store.edit(i.id, { del: 0 })); note.textContent = ''; }
    else if (got === 'still') { store.edit(i.id, { still: true }); note.textContent = 'Kept. It stays here now.'; }
    else { results[got]++; seen++; store.answer(i.id, got, now); const m = stateOf(store.item(i.id)), n = Math.round((m.due - now) / DAY); note.textContent = 'Back ' + inDays(n, m.due); }
    await wait(110); node.style.visibility = 'hidden'; play(got === GONE ? 'gone' : got === HAZY ? 'hazy' : got === CLEAR ? 'clear' : 'tap'); play('fold'); setTimeout(() => play('wings'), 620); at++;
    const fly = world.fold(rect, i.id, { away: got === GONE || got === LATER ? .55 : 1 }); if (note.textContent) { note.classList.remove('go'); void note.offsetWidth; note.classList.add('go'); }
    await Promise.race([fly, wait(at < queue.length ? 880 : 1300)]); if (quiet()) await wait(900);
  }
  if (over) return; key = null; left.textContent = ''; sitOn(null); play('end'); world.go('dawn', { speed: 1.4 });
  const words = [results[3] && count(results[3], 'is clear', 'are clear'), results[2] && count(results[2], 'is hazy', 'are hazy'), results[1] && count(results[1], 'comes', 'come') + ' back soon', results[0] && results[0] + ' for later'].filter(Boolean).join(', ');
  place.replaceChildren(el('div.finish', null, el('h2.cut', null, seen ? 'All on their way.' : 'Done.'), words && el('p.lead', null, words + '.'), button('Back to today', leave, { kind: 'main' }))); place.querySelector('button').focus({ preventScroll: true });
}

/** One page with a front (what do you remember?) and a back (what you wrote). */
function card(i, ok, extra) {
  const t = store.lib.topics[i.topic], m = stateOf(i), fresh = i.kind !== 'note' && !i.opened && !m.visits; let answered = false; const end = g => { if (!answered) { answered = true; ok(g); } };
  const days = ahead(i.id, i.at, i.log, Date.now()), top = () => el('div.top', null, el('span.topic', null, t?.name ?? 'No topic'), el('span', null, why(i)));
  const more = round('more', 'More', async () => { const g = await choose('This page', [{ label: 'Not now', text: 'It comes back another day.', sign: 'clock', value: LATER }, { label: 'Keep it, but do not send it back', text: 'It stays in the library and never returns by itself.', sign: 'still', value: 'still' }, { label: 'Let it go', text: 'It moves to Recently deleted.', sign: 'trash', value: 'drop', bad: true }]); if (g !== undefined) end(g); });
  const answers = () => el('div.answers', { role: 'group', 'aria-label': 'How well did you remember it?' }, [[GONE, 'Gone'], [HAZY, 'Hazy'], [CLEAR, 'Clear']].map(([g, n], k) => el('button.answer.a' + g, { type: 'button', onclick: () => end(g) }, el('b', null, n), el('small', null, span(days[k])))));
  const open = i.kind !== 'note' && (i.url || i.file) ? button(i.kind === 'file' ? 'Open the file' : 'Open ' + kindName(i), () => { openThing(i); if (!i.opened) { store.edit(i.id, { opened: Date.now() }); if (fresh) turn(); } }, { kind: fresh ? 'main' : 'plain', sign: 'out', 'data-first': fresh }) : null;
  const inner = el('div.card-in'), node = el('article.card', { class: dye(i), tabindex: -1 }, inner); let turned = false;
  const front = el('div.face.front', null, el('div.top', null, el('span.topic', null, t?.name ?? 'No topic'), el('span', null, why(i)), more), el('div.middle', null, el('h2.cut', null, i.title || i.note.slice(0, 80) || i.url), fresh ? el('p.ask', null, 'You saved this and have not opened it yet. Is now a good moment?') : el('p.ask', null, i.ask || 'What do you still remember about it?')),
    el('div.foot', null, fresh ? [open, el('div.two', null, button('Not now', () => end(LATER)), button('I know it already', () => turn()))] : [button(i.ask ? 'Show the answer' : 'Turn it over', () => turn(), { kind: 'main', 'data-first': true })]));
  let backs; const back = () => { const n = store.item(i.id) ?? i, area = el('textarea.keep', { placeholder: 'What is worth keeping? One line is enough.', rows: 2, value: n.note, 'aria-label': 'Your note', oninput: e => { grow(e.target); store.edit(i.id, { note: e.target.value }); } }); setTimeout(() => grow(area)); return el('div.face.back', null, top(), el('div.middle.scroll', null, n.ask && n.answer && el('p.answer-text', null, n.answer), n.gist && el('p.gist', null, n.gist), n.note && n.note.length > 240 ? el('p.note', null, n.note) : area), el('div.foot', null, open && !fresh ? open : (i.url || i.file) && fresh ? el('button.text', { type: 'button', onclick: () => openThing(i) }, 'Open it again') : null, el('p.quiet', null, fresh ? 'How well do you know it now?' : 'How well did you remember it?'), answers())); };
  function turn() { if (turned) return; turned = true; play('open'); backs = back(); inner.append(backs); front.inert = true; requestAnimationFrame(() => { node.classList.add('turned'); setTimeout(() => backs.querySelector('.a3').focus({ preventScroll: true }), 60); }); }
  inner.append(front);
  return { node, key: e => { if (!turned && (e.key === ' ' || e.key === 'Enter') && !e.target.closest('button')) { e.preventDefault(); turn(); } else if (turned && '123'.includes(e.key)) { e.preventDefault(); end(+e.key); } } };
}
