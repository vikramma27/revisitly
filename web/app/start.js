// The first minute. Night: things that were saved fall and are lost. Dawn: they fold, rise and come back. Then the first bird.
import { store } from './store.js';
import { el, button, icon, grow, quiet, inDays } from './ui.js';
import { world, light, hold, sameBirds, onPicture } from './scene.js';
import { play } from './sound.js';
import { sync } from './sync.js';
import { keep } from './catch.js';
import { paint } from './cover.js';
import { print } from './looks.js';
import { makeItem } from '../core/library.js';
import { clamp, mix, smooth, easeInOut, qMul, qAxis, qFly, qMix, TAU } from '../world/math.js';
import { HELD, FLY } from '../world/flock.js';
const wait = ms => new Promise(r => setTimeout(r, quiet() ? Math.min(ms, 30) : ms));

const wave = Array.from({ length: 48 }, (_, k) => 60 + 150 * Math.abs(Math.sin(k * .5) * Math.cos(k * .17)));
/** Nine things as anybody saves them. Only their covers exist. */
const THINGS = [['link', { url: 'https://youtu.be/xxxxxxxxxxx', title: 'How to fold a crane' }, { secs: 754 }, 0], ['file', { file: 'budget.xlsx', title: 'Budget' }, { grid: { rows: [['Month', 'Rent', 'Food'], ['January', '840', '312'], ['February', '840', '298'], ['March', '855', '340'], ['April', '855', '305'], ['May', '855', '321'], ['June', '855', '290'], ['July', '870', '333']] } }, 3], ['note', { title: 'Water the lemon tree less in winter' }, {}, 1], ['file', { file: 'manual.pdf', title: 'The manual' }, { pages: 24, lines: ['Before you begin, read all of it once.', 'Keep it near the machine, not in a drawer.', 'Most trouble starts with a dry bearing.', 'Listen: a good machine has one voice.'] }, 4], ['file', { file: 'voice.m4a', title: 'Grandmother explains the dough' }, { secs: 212, wave }, 5], ['file', { file: 'hills.jpg', title: 'Hills' }, {}, 2], ['link', { url: 'https://example.org', title: 'Why we forget, and what to do about it' }, {}, 6], ['file', { file: 'talk.pptx', title: 'Ten minutes on tides' }, { ratio: 1.5 }, 7], ['note', { title: 'Ser is what it is. Estar is how it is now.' }, {}, 0]];

/** What was written on the front page. It is taken once. */
export function brought() { try { const t = sessionStorage.getItem('revisitly-first'); sessionStorage.removeItem('revisitly-first'); return t?.trim().slice(0, 4000) ?? ''; } catch { return ''; } }

export function start(_, nav) {
  const node = el('main'), box = el('div.scene'); let id = null, left = false, act = 0, T = 0, skip = null; node.append(box); hold(true); light(3.4, true);
  const demo = world.none ? [] : THINGS.map(([kind, o, L, paper], k) => ({ id: 'demo' + k, paper, L, i: makeItem({ id: 'demo' + k, kind, ...o }) })), byId = new Map(demo.map(d => [d.id, d]));
  if (demo.length) world.printer = (id, size, long) => { const d = byId.get(id); if (!d) return print(id, size, long); const c = document.createElement('canvas'); c.width = c.height = size; paint(c.getContext('2d'), size, d.i, d.L, { paper: d.paper, through: !long }); return c; };
  const flock = () => world.none ? [] : world.flock.birds.filter(b => byId.has(b.id));
  function stage() { if (world.none || quiet()) return; world.setBirds(demo.map((d, k) => ({ id: d.id, paper: d.paper, presence: 1, group: k % 5 }))); flock().forEach((b, k) => { b.mode = HELD; b.fold = 0; b.k = k; b.hidden = true; b.d = 16.6 + (k * 37 % 50) / 12; b.x = ((k * 5 % 9) / 8 - .5) * 1.5; b.r = (k * 53 % 100) / 100; }); world.actor = move; }
  /** Falling paper swings; when the light comes it folds in the air and beats its wings. */
  function move(dt) { T += dt; const half = Math.tan(world.fov / 2), wide = half * Math.min(world.aspect, 1.1); for (const b of flock()) { if (b.mode !== HELD) continue; const k = b.k, D = b.d, up = v => world.at(world.w / 2, world.h / 2, D).map((p, n) => p + world.up[n] * v), side = v => world.right.map(r => r * v), face = world.cardPose({ x: 0, y: 0, w: 100, h: 100 }).q;
      if (act <= 1) { const t = T - k * .5, fall = t / 3.7; b.hidden = t < 0 || fall > 1.1; if (b.hidden) continue; const sway = Math.sin(t * 1.7 + b.r * 9), y = mix(1.25, -.42, fall) * half * D + Math.abs(Math.cos(t * 1.7 + b.r * 9)) * .5, x = b.x * wide * D * .82 + sway * 1.3; b.p = up(y).map((p, n) => p + side(x)[n]); b.q = qMul(qAxis(...world.back, sway * .34 + (b.r - .5) * .5), qMul(qAxis(...world.right, -.35 + Math.cos(t * 1.7 + b.r * 9) * .42), face)); b.scale = .62 * (D / 8); b.fold = 0; b.shade = 0; b.lastX = x; b.lastY = y; }
      else { const t = T - k * .20, rise = easeInOut(clamp(t / 2.1)), F = smooth(.15, .95, t / 1.6), go = clamp((t - 1.7) / 1.8), c = world.flock.centres[b.group]; b.hidden = t < 0; if (b.hidden) continue; const a = up(mix(-.42, .42 + (b.r - .5) * .62, rise) * half * D), x = side(b.x * wide * D * mix(.6, .84, rise)), from = a.map((p, n) => p + x[n]); b.fold = F >= 1 ? 1 : F; b.p = from.map((p, n) => mix(p, c[n], go * go * (3 - 2 * go))); const dir = go > 0 ? c.map((v, n) => v - from[n] + world.up[n] * 4 * (1 - go)) : [world.right[0] * (b.x > 0 ? -1 : 1), .6, -.6]; b.q = qMix(face, qFly(...dir, Math.sin(t * 2 + k) * .3), smooth(.2, .85, t / 1.6)); b.scale = mix(.62 * (D / 8), b.size, smooth(.3, 1, go)); if (F > .9) world.flock.wings(b, dt, .8); else { b.flap = .16; b.tip = 0; } if (go >= 1) { b.mode = FLY; b.fold = 1; b.scale = b.size; b.v = [0, 1, -2]; } } }
    world.wake(1); }
  const show = async (...kids) => { box.classList.add('gone'); await wait(box.childElementCount ? 300 : 0); if (left) return; box.replaceChildren(...kids); box.classList.remove('gone'); };
  /** Waits, unless somebody taps to go on. */
  const beat = ms => Promise.race([new Promise(r => setTimeout(r, ms)), // words need their time, also without movement
     new Promise(r => skip = r)]);
  const end = () => { left = true; hold(false); store.pref({ started: true }); light(); nav.go('today', { replace: true }); };
  const line = t => el('h1.cut', null, t);
  async function one() {
    stage(); await wait(500); await show(line('You save things to keep them.'), el('button.text.skip', { type: 'button', onclick: end }, 'Skip')); await beat(2900); if (left) return;
    await show(line('And never see them again.'), el('button.text.skip', { type: 'button', onclick: end }, 'Skip')); await beat(3000); if (left) return;
    act = 2; T = 0; light(6.7); play('open'); setTimeout(() => left || play('wings'), 1300); await show(); await wait(700); if (left) return;
    await show(line(el('span', null, 'Here, everything ', el('em', null, 'comes back.'))), el('p.lead', null, 'Whatever you save folds into a paper bird, flies off, and returns just before you would forget it.'), button('Let one fly', two, { kind: 'main' }), button('I know my way around', end, { kind: 'text' })); if (quiet()) sameBirds();
  }
  node.addEventListener('pointerdown', e => { if (!e.target.closest('button,textarea,input')) skip?.(); });
  async function two() {
    skip?.(); play('tap'); world.go('today', { speed: 1.5 }); let blob = null; const area = el('textarea', { rows: 2, placeholder: 'A link, or a thought in your own words', 'aria-label': 'One thing you would like to remember', oninput: () => { grow(area); go.disabled = !area.value.trim(); } }), go = button('Fold it', () => fold(area.value, blob, page), { kind: 'main', disabled: true });
    const pick = el('input', { type: 'file', class: 'sr', tabindex: -1, 'aria-hidden': 'true', onchange: () => { blob = pick.files[0]; if (!blob) return; area.hidden = true; named.textContent = blob.name; named.hidden = false; go.disabled = false; go.focus(); } }), named = el('p.named', { hidden: true });
    const page = el('div.first-page.p0', null, el('label', null, el('span.cut', null, 'What is one thing you would like to remember?'), area), named, el('div.row-of', null, go, button('A photo or a file', () => pick.click(), { sign: 'file' })), pick); await show(page, button('Later', three, { kind: 'text' })); if (matchMedia('(pointer: fine)').matches) area.focus({ preventScroll: true });
  }
  async function fold(text, blob, page) {
    const t = store.addTopic('My first topic', 0), i = await keep({ text, blob, topic: t.id }); id = i.id; if (!world.none) world.setBirds([...flock().map(b => ({ id: b.id, paper: b.paper, group: b.group, presence: 1 })), { id, paper: 0, group: 0, presence: 1 }]);
    const r = page.getBoundingClientRect(); box.classList.add('flying'); page.style.visibility = 'hidden'; const fly = world.fold({ x: r.x, y: r.y, w: r.width, h: Math.max(r.height, r.width * 1.2) }, id, { how: 'soar', onstep: k => { if (k >= 0 && k < 5) play('crease'); if (k === 6) play('wings'); } });
    await Promise.race([fly, wait(2600)]); await wait(250); play('clear'); world.go('start', { speed: 1.2 }); box.classList.remove('flying'); await show(line(el('span', null, 'It will be back ', el('em', null, 'tomorrow.'))), el('p.lead', null, 'Then you say how well you remembered. The better you did, the farther it may fly: over the next ridge, to next week, next month, next season.'), button('Good', three, { kind: 'main' }));
  }
  /** Somebody wrote the first thing on the front page: it is folded already and only has to land. */
  async function arrive(text) {
    left = false; act = 2; light(6.7, true); if (!world.none) world.go('start', { now: true }); const t = store.addTopic('My first topic', 0), i = await keep({ text, topic: t.id }); id = i.id; if (!world.none) { world.setBirds([{ id, paper: 0, group: 0, presence: 1 }]); world.flash(0); }
    await show(line(el('span', null, 'It will be back ', el('em', null, 'tomorrow.'))), el('p.lead', null, 'Then you say how well you remembered. The better you did, the farther it may fly: over the next ridge, to next week, next month, next season.'), button('Good', three, { kind: 'main' }));
  }
  async function three() {
    const can = await sync.load(); if (!can) return end();
    await show(line(el('span', null, 'One library on ', el('em', null, 'all your devices?'))), el('p.lead', null, 'It is kept in a hidden folder of your own Google Drive. Nobody else can see it, we neither.'), button('Continue with Google', async () => { if (await sync.signIn()) end(); }, { kind: 'main' }), button('Only in this browser', end, { kind: 'text' }));
  }
  const given = brought(); given ? arrive(given) : one(); return { node, place: 'start', leave: () => { left = true; hold(false); if (!world.none) { world.actor = null; world.printer = (id, size, long) => print(id, size, long); } sameBirds(); } };
}
