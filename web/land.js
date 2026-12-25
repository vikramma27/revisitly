// The front page is one night and one day. Scrolling is the clock: evening, night, dawn, a flight over the ridges, the paper, the next morning.
import { World, loadWorld, crestAt } from './world/world.js';
import { mix, clamp, smooth, easeInOut, isNight, skyAt, mixRgb, hex, qMul, qAxis, qFly, qMix, Follow } from './world/math.js';
import { HELD, FLY } from './world/flock.js';
import { rim } from './app/rim.js';
import { paint } from './app/cover.js';
import { makeItem } from './core/library.js';
import { memory, DAY } from './core/schedule.js';

const $ = (s, n = document) => n.querySelector(s), all = (s, n = document) => [...n.querySelectorAll(s)], root = document.documentElement, still = matchMedia('(prefers-reduced-motion: reduce)').matches;
const wave = Array.from({ length: 48 }, (_, k) => 60 + 150 * Math.abs(Math.sin(k * .5) * Math.cos(k * .17)));
/** What the strip shows and what falls in the night. The covers are drawn by the app's own code. */
const KINDS = [['A video', 'It opens at the second you marked.', { kind: 'link', url: 'https://youtu.be/xxxxxxxxxxx', title: 'How to fold a crane' }, { secs: 754 }, 0], ['A table', 'Excel, OpenDocument or CSV. Every cell can be found.', { kind: 'file', file: 'budget.xlsx', title: 'Budget' }, { grid: { rows: [['Month', 'Rent', 'Food'], ['January', '840', '312'], ['February', '840', '298'], ['March', '855', '340'], ['April', '855', '305'], ['May', '855', '321'], ['June', '855', '290'], ['July', '870', '333']] } }, 3],
  ['A thought', 'One line is enough.', { kind: 'note', title: 'Water the lemon tree less in winter' }, {}, 1], ['A PDF', 'Page by page, with the page you marked.', { kind: 'file', file: 'manual.pdf', title: 'The manual' }, { pages: 24, lines: ['Before you begin, read all of it once.', 'Keep it near the machine, not in a drawer.', 'Most trouble starts with a dry bearing.', 'Listen: a good machine has one voice.'] }, 4], ['A recording', 'Speak it now, hear it when it is due.', { kind: 'file', file: 'voice.m4a', title: 'Grandmother explains the dough' }, { secs: 212, wave }, 5],
  ['A web page', 'On Android with a copy that stays.', { kind: 'link', url: 'https://example.com/why-we-forget', title: 'Why we forget, and when' }, {}, 7], ['A book', 'EPUB, with your place kept.', { kind: 'file', file: 'birds.epub', title: 'A small book of birds' }, {}, 6], ['Slides', 'PowerPoint or OpenDocument.', { kind: 'file', file: 'loops.pptx', title: 'Expansion loops' }, { pages: 12 }, 2], ['A document', 'Word, OpenDocument, Markdown or text.', { kind: 'file', file: 'pipes.docx', title: 'Notes about pipes' }, { lines: ['A long pipe grows when it gets hot.', 'Leave it room, or it takes the room itself.'] }, 3]]
  .map(([name, about, o, L, paper], k) => ({ id: 'k' + k, name, about, L, paper, i: makeItem({ id: 'k' + k, ...o }) }));
const SWIFT = { id: 'swift', paper: 3, L: {}, i: makeItem({ id: 'swift', kind: 'note', title: 'A swift sleeps in the air.' }) }, byId = new Map([...KINDS, SWIFT].map(d => [d.id, d]));
const drawn = (d, size, through) => { const c = document.createElement('canvas'); c.width = c.height = size; paint(c.getContext('2d'), size, d.i, d.L, { paper: d.paper, through }); return c; };

/** Between the lines of a table: [[s, a, b, …], …] at s. */
const along = (T, s) => { let k = 0; while (k < T.length - 2 && T[k + 1][0] < s) k++; const a = T[k], b = T[k + 1], t = easeInOut(clamp((s - a[0]) / (b[0] - a[0]))); return a.slice(1).map((v, i) => mix(v, b[i + 1], t)); };
const HOURS = [[0, 18.15], [.9, 19.3], [1.5, 21.6], [2.1, 27], [3.2, 27.6], [4.1, 30.7], [4.9, 32.4], [6.6, 37.2], [8.2, 40.6]], Z = [15, 25, 41, 66, 104];
// s, z, height, horizon (tall, wide)
const CAMERA = [[0, 2, 3.8, .74, .80], [1.2, 0, 3.6, .56, .62], [3.4, 0, 3.5, .52, .58], [4.4, 1, 4.2, .58, .62], [4.9, 0, 5, .54, .56], [5.5, -9, 6.6, .50, .5], [6.05, -19, 8.4, .5, .5], [6.6, -34, 12, .5, .5], [7.15, -57, 19, .5, .5], [7.75, -92, 30, .56, .56], [8.2, -108, 36, .7, .7]];

let world, files, S = new Follow(0, 7), hero = null, T = 0, morning = false, asked = 0; const film = $('#film'), beats = all('.beat'), signs = all('.ridges b'), thought = $('#thought');
const far = () => { const r = film.getBoundingClientRect(), v = innerHeight; return clamp(-r.top / v, 0, r.height / v - 1); }, end = () => film.offsetHeight / innerHeight - 1;
/** Eight and a half screens of film, whatever height the section has. */
const now = () => far() / end() * 8.6;

function ink(hour) {
  const h = ((hour % 24) + 24) % 24, s = skyAt(files.sky, h), up = mixRgb(s.mid, s.zenith, smooth(.12, .78, .33)), L = up.map(v => v <= .04 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4).reduce((a, v, k) => a + v * [.2126, .7152, .0722][k], 0), dark = (L + .05) / .0635 > 1.05 / (L + .05) * .8;
  root.style.setProperty('--on-sky', dark ? '#10211F' : '#F7FBF9'); root.style.setProperty('--sky-glow', dark ? 'rgb(255 255 255 / .4)' : 'rgb(4 20 24 / .5)'); $('meta[name=theme-color]').content = hex(up);
}
let inkAt = 99; function sky(hour, jump) { world.setHour(((hour % 24) + 24) % 24, jump); if (jump) ink(hour); }

/** One moment of the film. */
function scene(dt) {
  T += S.x < 3.35 ? dt : 0; const wide = innerWidth >= 900, s = S.x, tall = world.h, c = world.cam;
  if (!morning) { const [z, y, a, b] = along(CAMERA, s); c.z.to = z; c.y.to = y; c.horizon.to = wide ? b : a; c.x.to = 0; c.yaw.to = Math.sin(s * 1.1) * .03 * smooth(4.6, 5.4, s); for (const f of [c.x, c.y, c.z, c.yaw, c.horizon]) f.speed = 9; }
  const flock = world.flock.birds, half = Math.tan(world.fov / 2), breadth = half * Math.min(world.aspect, 1.25), face = world.cardPose({ x: 0, y: 0, w: 100, h: 100 }).q, ease = 1 - Math.exp(-dt * 7);
  // In the night saved things fall and are lost. In the morning the same ones fold and rise.
  for (const d of KINDS) { const b = flock.find(b => b.id === d.id); if (!b || morning) continue; const k = +d.id.slice(1), D = 15.5 + (k * 37 % 50) / 11, r = clamp((s - 3.3 - k * .045) / .95), seen = s > 1.25 && s < 4.75; if (!seen || r >= 1) { if (b.mode === HELD) { b.mode = FLY; b.fold = 1; b.hidden = !seen && s < 2; b.v = [0, 1, -2]; } if (s > 4) b.hidden = false; continue; }
    const from = b.mode !== HELD; b.mode = HELD; b.spot = b.roost = null; b.hidden = false; const long = 6.4, t = T * .9 + k * 2.17, fall = (t % long) / (long * .86), x0 = ((k * 5 % 9) / 8 - .5) * 1.7, u = (k * 53 % 100) / 100, sway = Math.sin(t * 1.7 + u * 9), y = mix(1.3, -.62, Math.min(fall, 1.1)) * half * D, back = r > 0 ? r : 0;
    const rise = easeInOut(clamp(back * 1.5)), up = mix(y, (.30 + (u - .5) * .7) * half * D, rise), side = (wide ? x0 * .62 + .52 : x0) * breadth * D * .9 + sway * 1.2 * (1 - rise), go = clamp((back - .62) / .38), to = world.flock.centres[b.group % 5], base = world.at(world.w / 2, tall / 2, D);
    const p = base.map((v, n) => mix(v + world.up[n] * up + world.right[n] * side, to[n], go * go * (3 - 2 * go))); if (from || !back && Math.abs(b.p[1] - p[1]) > 5) b.p = p; else b.p = b.p.map((v, n) => mix(v, p[n], back ? ease : 1));
    b.fold = smooth(.08, .6, back); const loose = qMul(qAxis(...world.back, sway * .34 + (u - .5) * .5), qMul(qAxis(...world.right, -.35 + Math.cos(t * 1.7 + u * 9) * .42), face)), dir = go > 0 ? to.map((v, n) => v - b.p[n]) : [world.right[0] * (x0 > 0 ? -1 : 1), .5, -.7]; b.q = qMix(b.q, qMix(loose, qFly(...dir, Math.sin(T + k) * .3), smooth(.2, .6, back)), from ? 1 : back ? ease : 1); b.scale = mix(.62 * D / 8, b.size, smooth(.3, 1, back)); b.shade = 0; if (b.fold > .9) { b.fold = 1; world.flock.wings(b, dt, .8); } else { b.flap = .16; b.tip = 0; }
  }
  // The visitor's own page: folded by scrolling, crease by crease, and back again.
  const swift = flock.find(b => b.id === 'swift'), f = clamp((s - .10) / 1.05); if (swift && !morning) {
    if (f > 0 && f < 1 && !hero) { const r = thought.getBoundingClientRect(); hero = { kind: 'fold', rect: { x: r.x, y: r.y, w: r.width, h: r.height }, bird: swift, t: 0, from: { p: swift.p, q: swift.q, s: swift.scale, rest: 0 }, rate: 0, crease: -1, how: 'soar', done() { world.heroes = world.heroes.filter(h => h !== hero); hero = null; swift.shade = 0; swift.flap4 = null; swift.long = 0; swift.fold = 1; swift.mode = FLY; } }; swift.mode = HELD; swift.spot = swift.roost = null; swift.hidden = false; world.heroes.push(hero); }
    if (hero) { if (f <= 0) { hero.done(); swift.hidden = true; } else hero.t = f * 1.9; }
    if (!f) swift.hidden = true; thought.style.visibility = f > 0 ? 'hidden' : '';
    // From dawn on it leads the way.
    if (!hero && s > 3.9 && s < 8.45) { const x = world.w * (wide ? .64 : .5) + Math.sin(T * .3 + s * 2.2) * world.w * .1, y = tall * (.33 + Math.sin(s * 3.1) * .03), p = world.at(x, y, 12), was = swift.p; swift.hidden = false; if (swift.mode !== HELD) { swift.mode = HELD; swift.spot = swift.roost = null; } swift.p = was.map((v, n) => mix(v, p[n], 1 - Math.exp(-dt * 3.4))); const lean = Math.cos(s * 2.2 + T * .3) * .35; swift.q = qMix(swift.q, qFly(world.right[0] * lean * .8, .16, -1, -lean), ease); swift.scale = mix(swift.scale, .55, ease); swift.fold = 1; world.flock.wings(swift, dt, .8); world.wake(.3); }
    else if (!hero && f >= 1 && swift.mode === HELD) { swift.mode = FLY; swift.v = [0, 2, -5]; }
  }
}
/** The words that belong to the moment. */
function words() {
  const s = S.x; if (Math.abs(world.hourNow.x - inkAt) > .12) { inkAt = world.hourNow.x; ink(inkAt); } for (const b of beats) { const [a, z] = b.at, first = a === 0, v = (first ? 1 : smooth(a, a + .22, s)) * (1 - smooth(z - (first ? .3 : .22), z, s)); b.classList.toggle('on', v > .01); b.style.opacity = v.toFixed(3); b.style.translate = `0 ${((first ? 0 : 1 - smooth(a, a + .3, s)) * 40 - smooth(z - .3, z, s) * 60).toFixed(1)}px`; }
  signs.forEach((b, k) => { const e = -world.eye[2], d = Z[k] - (-e < 0 ? e : e), left = Z[k] + world.eye[2], p = s > 4.5 && left > 2 ? world.project([...PEAK[k], -Z[k]]) : null, v = p ? smooth(4.5, 4.9, s) * smooth(3, 7, left) * (1 - smooth(k ? (Z[k] - Z[k - 1]) * 1.25 : 40, (k ? Z[k] - Z[k - 1] : 40) * 1.7, left)) : 0; b.style.opacity = v.toFixed(3); if (v > .005) { const most = world.w * (world.aspect < 1 ? .86 : .5) / (b.offsetWidth || 1), size = most * clamp(10 / left, .16, 1); b.style.transform = `translate(${(clamp(p[0], world.w * .04 + b.offsetWidth * size / 2, world.w * .96 - b.offsetWidth * size / 2) - b.offsetWidth / 2).toFixed(1)}px, ${(p[1] - b.offsetHeight).toFixed(1)}px) scale(${size.toFixed(4)})`; } if (left > 0 && left < 9 && s > 4.8 && !b.lit) { b.lit = true; world.flash(k); } else if (left > 14) b.lit = false; });
}
/** The summit of each ridge that is nearest to the way: there its name stands. */
const PEAK = Z.map((z, k) => { let best = [0, -9]; for (let x = -z * .13; x <= z * .13; x += z * .01) { const y = crestAt(k, x); if (y > best[1]) best = [x, y]; } return best; });

/** Which part of the page is on the screen decides who works. */
let covered = false; function where() {
  const v = innerHeight, box = n => n.getBoundingClientRect(), things = box($('#things')), zero = box($('#zero')), wake = box($('#morning')), bar = $('.top'); covered = things.top < -140 && things.bottom > v + 80 || zero.top < -v * .7 && zero.bottom > v + 80; bar.classList.toggle('on-paper', things.top + 100 < 34 && things.bottom > 60); bar.classList.toggle('on-dark', zero.top + v * .55 < 34 && zero.bottom > 60);
  if (!world) return; const day = things.bottom > v * .55 ? 0 : zero.bottom > v * .6 ? 1 : 2; if (day !== where.day) { const was = where.day; where.day = day; morning = day > 0; if (day === 0) { if (was != null) world.setHour(10.5, true); } else { world.heroes.length || 0; for (const b of world.flock.birds) if (b.mode === HELD) { b.mode = FLY; b.fold = 1; b.hidden = false; } const c = world.cam; for (const [f, x] of [[c.x, 0], [c.y, 4], [c.z, 0], [c.yaw, 0], [c.horizon, day === 1 ? .60 : .60]]) { f.speed = 2.2; f.jump(x); } sky(day === 1 ? 20.6 : 7.2, true); } world.stir(); }
  if (day > 0) world.cam.horizon.to = day === 1 ? .60 : wake.bottom < v * 1.6 ? .97 : .60;
  if (covered) world.stop(); else world.start();
}
function pages() { // the strip of kinds unfolds, the screens unfold
  const v = innerHeight, strip = $('#strip').getBoundingClientRect(); if (strip.top < v && strip.bottom > 0) { const L = all('#strip li'), W = Math.min(340, innerWidth * .74), t = clamp(-strip.top / (strip.height - v)), open = easeInOut(clamp((t + .12) / .5)), a = mix(82, 7, open) * Math.PI / 180, step = W * Math.cos(a), total = step * L.length, x0 = mix(innerWidth / 2 - total / 2, innerWidth * .06, clamp(open * 1.3 - .3)), run = Math.max(0, total + innerWidth * .12 - innerWidth) * easeInOut(clamp((t - .3) / .66)); L[0].parentNode.style.setProperty('--w', W + 'px'); L.forEach((n, k) => { n.style.transform = k % 2 ? `translateX(${(x0 - run + (k + 1) * step - W).toFixed(1)}px) rotateY(${(-a * 180 / Math.PI).toFixed(2)}deg)` : `translateX(${(x0 - run + k * step).toFixed(1)}px) rotateY(${(a * 180 / Math.PI).toFixed(2)}deg)`; }); }
  for (const n of all('.sheet.split')) { const r = n.getBoundingClientRect(); if (r.top > v || r.bottom < 0) continue; const t = clamp((v * .98 - r.top) / (v * .62)), one = 1 - easeInOut(clamp(t * 1.5)), two = 1 - easeInOut(clamp(t * 1.5 - .5)); n.carry.style.transform = `rotateX(${(-172 * one).toFixed(2)}deg)`; n.three.style.transform = `rotateX(${(172 * two).toFixed(2)}deg)`; n.dark.style.opacity = (one * .5).toFixed(3); n.dark2.style.opacity = (two * .5).toFixed(3); }
}

// ---- the next morning: the page asks its visitor, exactly as the app would
const card = $('.card'), days = (g, n = Date.now()) => Math.round((memory('swift', n - DAY, [[n, g]]).due - n) / DAY);
async function wake() {
  if (asked) return; asked = 1; const swift = world?.flock.birds.find(b => b.id === 'swift'), r = $('#ask').getBoundingClientRect(); if (swift && !still) { swift.hidden = false; swift.group = 0; await world.unfold('swift', { x: r.x, y: r.y, w: r.width, h: r.height }); swift.hidden = true; } card.classList.add('here');
}
$('#show').onclick = () => { $('#answer').hidden = false; $('#show').hidden = true; $('#how').hidden = false; $('#how button').focus({ preventScroll: true }); };
all('#how button').forEach(b => b.onclick = async () => {
  const g = +b.dataset.g, n = days(g), r = $('#ask').getBoundingClientRect(), id = 'swift', bird = world?.flock.birds.find(b => b.id === id); $('#after').textContent = n === 1 ? 'Then it comes back tomorrow. That is the whole idea.' : `Then it comes back in ${n} days. That is the whole idea.`; card.classList.remove('here'); if (!still) $('#ask').style.visibility = 'hidden'; else card.style.display = 'none';
  if (bird && !still) { bird.group = n > 1 ? 1 : 0; bird.hidden = false; await world.fold({ x: r.x, y: r.y, w: r.width, h: r.height }, id, { how: { 1: 'drop', 2: 'waver', 3: 'soar' }[g] }); world.flash(bird.group); }
});

// ---- everything in its place
function build() {
  $('#strip ol').append(...KINDS.map(d => { const li = document.createElement('li'), t = document.createElement('div'), b = document.createElement('b'), a = document.createElement('span'), c = drawn(d, 560); c.setAttribute('aria-hidden', 'true'); b.textContent = d.name; a.textContent = d.about; t.append(b, a); li.append(c, t); return li; })); $('#things').prepend(rim({ seed: 11, tall: 110 })); $('#zero').prepend(rim({ number: '0', seed: 8, tall: Math.round(innerHeight * .62) }));
  let at = Date.now(); const log = [], out = []; for (let k = 0; k < 5; k++) { const due = memory('swift', at, log).due; out.push(Math.round((due - (log.at(-1)?.[0] ?? at)) / DAY)); log.push([due, 3]); } $('#days').textContent = `First ${out[0]} day, then ${out.slice(1, -1).join(', ')} and ${out.at(-1)} days.`;
  if (!still) for (const n of all('.sheet')) { const img = $('img', n), copy = c => { const d = document.createElement('div'), i = img.cloneNode(), s = document.createElement('i'); i.alt = ''; d.className = 'half ' + c; d.setAttribute('aria-hidden', 'true'); d.append(i, s); return [d, s]; }, carry = document.createElement('div'); carry.className = 'carry'; const [two, dark] = copy('two'), [three, dark2] = copy('three'); carry.append(two, three); n.append(carry); Object.assign(n, { carry, three, dark, dark2 }); n.classList.add('split'); }
}
async function main() {
  for (const b of beats) b.at = b.dataset.at.split(' ').map(Number); if (!still) root.classList.add('moving'); build(); fetch('config.json').then(r => r.json()).then(c => { if (c.googleOrigins?.includes(location.origin)) all('[data-google]').forEach(n => n.hidden = false); }).catch(() => {});
  if (/Android/.test(navigator.userAgent)) { const a = $('.hero [data-apk]'); a.href = $('.get [data-apk]').href; }
  try {
    files = await loadWorld('world/'); const PLACE = { today: { eye: [0, 3.8, 2], yaw: 0, horizon: innerWidth >= 900 ? .8 : .74 } }; world = new World($('#world'), files, { still, places: PLACE, front: $('#front'), density: 2 }); world.printer = (id, size, long) => { const d = byId.get(id); return d ? drawn(d, size, !long) : null; }; world.size(); world.hourNow.speed = 5; sky(18.15, true);
    world.setBirds([{ id: 'swift', paper: 3, presence: 1, group: 0 }, ...KINDS.map((d, k) => ({ id: d.id, paper: d.paper, presence: 1, group: k % 5 })), ...Array.from({ length: 44 }, (_, k) => ({ id: 'b' + k, paper: k * 5 % 8, presence: 1 - k % 4 * .12, group: k < 3 ? 0 : k < 9 ? 1 : k < 18 ? 2 : k < 30 ? 3 : 4 }))]);
  } catch (e) { console.warn('Without the moving world:', e.message); world = null; root.classList.remove('moving'); $('#world').remove(); $('#front').remove(); }
  /** Without movement each part of the story is a picture of its own. */
  const PICTURE = [[18.15, 2, 3.8, .74, .8], [23, 0, 3.6, .56, .62], [2.5, 0, 3.5, .54, .6], [6.8, 1, 4.2, .58, .62], [11.5, -9, 6.6, .5, .5]]; let picture = -1;
  const look = () => { where(); if (!still) pages(); else if (world && !morning) { const k = Math.max(0, beats.findIndex(b => b.getBoundingClientRect().bottom > innerHeight * .5)); if (k !== picture) { picture = k; const [h, z, y, a, b] = PICTURE[k], c = world.cam; sky(h, true); c.z.to = z; c.y.to = y; c.horizon.to = innerWidth >= 900 ? b : a; world.dirty = true; } } else picture = -1; if (still && world) world.dirty = true; world?.stir(); }; addEventListener('scroll', look, { passive: true }); addEventListener('resize', () => { if (world) { world.size(); world.gather(); world.dirty = true; } look(); });
  if (world) { const step = dt => { S.to = now(); S.step(dt); if (!morning) sky(along(HOURS, S.x)[0]); scene(dt); if (!S.resting) world.wake(.5); }; if (!still) { S.jump(now()); world.actor = step; world.onframe = () => { if (!morning) words(); }; words(); } world.start(); document.addEventListener('visibilitychange', () => document.hidden ? world.stop() : where()); addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { world.stir(); world.tilt(e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1); } }, { passive: true }); }
  look(); new IntersectionObserver((l, o) => { if (l.some(e => e.isIntersecting)) { o.disconnect(); wake(); } }, { threshold: .85 }).observe($('#ask')); root.classList.add('ready');
}
main();
