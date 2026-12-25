// The first minute: dawn, one page, one bird. Nothing to read first; it is done, not explained.
import { store } from './store.js';
import { el, button, icon, grow, quiet, inDays } from './ui.js';
import { world, light, hold, sameBirds } from './scene.js';
import { play } from './sound.js';
import { shared, titleFrom } from '../core/text.js';
import { sync } from './sync.js';
import { DAY } from '../core/schedule.js';
const wait = ms => new Promise(r => setTimeout(r, quiet() ? Math.min(ms, 30) : ms));

export function start(_, nav) {
  const node = el('main'), box = el('div.scene'); let id = null, left = false; node.append(box); hold(true); light(4.9, true); setTimeout(() => left || light(6.5), 500);
  const swap = async (...kids) => { box.classList.add('gone'); await wait(box.childElementCount ? 320 : 0); box.replaceChildren(...kids); box.classList.remove('gone'); await wait(20); };
  const end = () => { hold(false); store.pref({ started: true }); light(); nav.go('today', { replace: true }); };
  const one = () => swap(el('h1.cut', null, 'Everything you save ', el('em', null, 'comes back.')), el('p.lead', null, 'Revisitly folds it into a bird, lets it fly, and calls it home just before you would forget it.'), button('Show me', two, { kind: 'main' }), button('I know my way around', end, { kind: 'text' }));
  async function two() {
    play('tap'); world.go('visit', { speed: 1.7 }); const area = el('textarea', { rows: 3, placeholder: 'A link, or a thought in your own words', 'aria-label': 'One thing you would like to remember', oninput: () => { grow(area); go.disabled = !area.value.trim(); } }), go = button('Fold it', () => fold(area.value, page), { kind: 'main', disabled: true });
    const page = el('div.first-page', null, el('label', null, el('span.cut', null, 'What is one thing you would like to remember?'), area), go); await swap(page, button('Skip', three, { kind: 'text' })); if (matchMedia('(pointer: fine)').matches) area.focus({ preventScroll: true });
  }
  async function fold(text, page) {
    const s = shared(text), t = store.addTopic('My first topic', 0), line = text.trim().split('\n')[0], i = store.addItem(s.url ? { topic: t.id, kind: 'link', url: s.url, title: s.rest || titleFrom(s.url) } : { topic: t.id, kind: 'note', title: line.slice(0, 90), note: text.trim().length > line.length || line.length > 90 ? text.trim() : '' }); id = i.id; sameBirds(); const r = page.getBoundingClientRect(); page.classList.add('emptied'); play('fold'); setTimeout(() => play('wings'), 800); await wait(170); page.style.visibility = 'hidden';
    const fly = world.fold({ x: r.x, y: r.y, w: r.width, h: r.height }, id, { time: 2.3 }); await wait(500); swap(el('h1.cut.high', null, 'There it goes.')); await Promise.race([fly, wait(2300)]); await wait(300); await swap(el('h1.cut', null, 'It will be back ', el('em', null, 'tomorrow.')), el('p.lead', null, 'Tell it how well you remembered, and it knows how far it may fly next time: days, then weeks, then months.'), button('Good', three, { kind: 'main' }));
  }
  async function three() {
    world.go('today', { speed: 1.6 }); const can = await sync.load(); if (!can) return end();
    await swap(el('h1.cut', null, 'One library on ', el('em', null, 'all your devices?')), el('p.lead', null, 'It is kept in a hidden folder of your own Google Drive. Nobody else can see it, we neither.'), button('Continue with Google', async () => { if (await sync.signIn()) end(); }, { kind: 'main' }), button('Only in this browser', end, { kind: 'text' }));
  }
  one(); return { node, place: 'dawn', leave: () => { left = true; hold(false); } };
}
