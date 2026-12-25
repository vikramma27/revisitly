// The front page is one night and one day. Scrolling is the clock: evening, night, dawn, a flight over the ridges, the paper, the next morning.
import { World, loadWorld, crestAt } from './world/world.js';
import { mix, clamp, smooth, easeInOut, skyAt, mixRgb, hex, qMul, qAxis, qFly, qMix, Follow } from './world/math.js';
import { HELD, FLY } from './world/flock.js';
import { rim } from './app/rim.js';
import { paint, voices } from './app/cover.js';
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
const line = (T, x) => { let k = 0; while (k < T.length - 2 && T[k + 1][0] < x) k++; const [a, b] = [T[k], T[k + 1]]; return mix(a[1], b[1], clamp((x - a[0]) / (b[0] - a[0]))); };
/** Scrolled screens and moments of the film: where little happens it runs faster. */
const WARP = [[0, 0], [.6, .6], [.85, 1.3], [6.6, 7.35], [7, 8.3]];
const HOURS = [[0, 18.15], [.9, 19.3], [1.5, 21.6], [2.1, 27], [3.2, 27.6], [4.1, 30.7], [4.9, 32.4], [6.6, 37.2], [8.2, 40.6]], Z = [15, 25, 41, 66, 104];
// s, z, height, horizon (tall, wide)
const CAMERA = [[0, 2, 3.8, .74, .80], [1.2, 0, 3.6, .56, .62], [3.4, 0, 3.5, .52, .58], [4.4, 1, 4.2, .58, .62], [4.9, 0, 5, .54, .56], [5.5, -9, 6.6, .50, .5], [6.05, -19, 8.4, .5, .5], [6.6, -34, 12, .5, .5], [7.15, -57, 19, .5, .5], [7.75, -92, 30, .56, .56], [8.2, -108, 36, .7, .7]];

let world, files, S = new Follow(0, 7), hero = null, T = 0, phase = '', asked = 0, circle = 0; const film = $('#film'), beats = all('.beat'), signs = all('.ridges b'), thought = $('#thought'), rims = {}, box = n => (typeof n === 'string' ? $(n) : n).getBoundingClientRect();
const now = () => { const r = box(film), v = innerHeight; return line(WARP, clamp(-r.top / (r.height - v)) * 7); };

function ink(hour) {
  const h = ((hour % 24) + 24) % 24, s = skyAt(files.sky, h), up = mixRgb(s.mid, s.zenith, smooth(.12, .78, .33)), L = up.map(v => v <= .04 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4).reduce((a, v, k) => a + v * [.2126, .7152, .0722][k], 0), dark = (L + .05) / .0635 > 1.05 / (L + .05);
  root.style.setProperty('--on-sky', dark ? '#10211F' : '#F7FBF9'); root.style.setProperty('--sky-glow', dark ? 'rgb(255 255 255 / .4)' : 'rgb(4 20 24 / .5)'); $('meta[name=theme-color]').content = hex(up);
}
let inkAt = 99; function sky(hour, jump) { world.setHour(((hour % 24) + 24) % 24, jump, true); if (jump) ink(inkAt = hour); }
/** What time it is at this point of the page. Every window onto the world has its own hours; between them lies paper. */
function hour() { const v = innerHeight; if (phase === 'film') return along(HOURS, S.x)[0]; if (phase === 'noon') return 9.4; if (phase === 'evening') { const r = box('#leave'); return 15.4 + 1.1 * clamp(-r.top / (r.height - v)) + 2.4 * climb() + 2.6 * clamp(1 - box(rims.zero).top / v); } return 27.4 + 3.9 * dawn(); }
const dawn = () => smooth(0, 1, (innerHeight * 1.02 - box('#zero').bottom) / innerHeight);

/** What is known well colours the land, fold by fold, while the camera climbs until everybody can be seen where they wait. */
const OWN = Array.from({ length: 150 }, (_, k) => [[0, 3, 1, 4, 2, 5, 3, 6, 0, 1, 7][k * 7 % 11], .6 + k * 13 % 10 / 25]), yours = $('#yours'), tag = $('#flag'), folds = $('#folds'), climb = () => { const r = box(yours), v = innerHeight; return still ? +(r.top < v * .6) : clamp((-r.top - v * .5) / Math.max(1, r.height - v * 1.5)); /* first the paper above it has to go */ }; let owned = -1;
function colour(n) { if (!world || Math.abs(n - owned) < .02 && n !== 0 || n === owned) return; owned = n; const k = Math.floor(n), l = OWN.slice(0, k); if (n > k) l.push([OWN[k][0], OWN[k][1] * (n - k)]); world.setMine(l); folds.textContent = k < 1 ? '' : k === 1 ? 'One already.' : `${k} already.`; }
function rows() { const from = innerWidth >= 900 ? .05 : .06, r = [[], [], [], [], []], map = new Map(), px = []; for (const b of BIRDS) r[b.group].push(b.id); r.forEach((l, k) => { const gap = (1 - 2 * from) / Math.max(l.length, 3); l.forEach((id, n) => map.set(id, [k, from + gap * (n + .5)])); px.push(Math.max(15, Math.min([64, 50, 40, 32, 26][k], gap * innerWidth * 1.7))); }); return { map, px }; }
function ascend(jump) {
  const t = climb(), e = easeInOut(clamp((t - .06) / .56)), c = world.cam, text = $('#yours .words'), wide = innerWidth >= 900, [, y, z] = world.places.above.eye, low = Math.min(.66, text.offsetHeight / innerHeight + .15), say = text.lastElementChild.children; colour(OWN.length * clamp((t - .05) / .78) ** 2.2); text.style.visibility = still || box(yours).top <= 1 ? '' : 'hidden'; // until then the paper above has not covered their place
  for (const [f, v] of [[c.x, 0], [c.yaw, 0], [c.y, mix(4, y, e)], [c.z, mix(0, z, e)], [c.horizon, mix(clamp(low + .1, .6, .74), Math.max(wide ? .31 : .34, low), e)]]) { f.speed = 9; if (jump) f.jump(v); else f.to = v; }
  if (!still) { say[0].style.opacity = (1 - smooth(.50, .56, t)).toFixed(3); say[1].style.opacity = smooth(.55, .62, t).toFixed(3); }
  const up = e > .3; if (up !== !!world.sitting) { const b = world.flock.birds.find(b => b.id === 'swift'); if (b && up) { b.hidden = false; b.fold = 1; if (b.mode === HELD) b.mode = FLY; if (b.p[2] > -8) b.p = [...world.flock.centres[0]]; } world.place = world.places[up ? 'above' : 'today']; world.sitDown(up ? rows() : null); } const shown = up && t > .84 && box(rims.zero).top > innerHeight * .9; if (shown === tag.hidden) { tag.hidden = !shown; world.point(shown ? 'swift' : null); }
  if (shown) { const p = world.where('swift'); if (p) { const x = clamp(p.x - tag.offsetWidth * .3, 10, innerWidth - tag.offsetWidth - 10); tag.style.transform = `translate(${x.toFixed(1)}px,${(p.y - p.r - tag.offsetHeight - 14).toFixed(1)}px)`; tag.style.setProperty('--foot-x', clamp(p.x - x, 10, tag.offsetWidth - 12).toFixed(1) + 'px'); } }
}
/** One moment of the film. */
function scene(dt) {
  T += dt; const wide = innerWidth >= 900, s = S.x, tall = world.h, c = world.cam;
  if (phase === 'wake') return around(dt); if (phase === 'evening') return ascend(); if (phase !== 'film') return; { const [z, y, a, b] = along(CAMERA, s); c.z.to = z; c.y.to = y; c.horizon.to = wide ? b : a; c.x.to = 0; c.yaw.to = Math.sin(s * 1.1) * .03 * smooth(4.6, 5.4, s); for (const f of [c.x, c.y, c.z, c.yaw, c.horizon]) f.speed = 9; }
  const flock = world.flock.birds, half = Math.tan(world.fov / 2), breadth = half * Math.min(world.aspect, 1.25), face = world.cardPose({ x: 0, y: 0, w: 100, h: 100 }).q, ease = 1 - Math.exp(-dt * 7);
  // In the night saved things fall and are lost. In the morning the same ones fold and rise.
  for (const d of KINDS) { const b = flock.find(b => b.id === d.id); if (!b) continue; const k = +d.id.slice(1), D = 15.5 + (k * 37 % 50) / 11, r = clamp((s - 3.3 - k * .045) / .95), seen = s > 1.25 && s < 4.75; if (!seen || r >= 1) { if (b.mode === HELD) { b.mode = FLY; b.fold = 1; b.hidden = !seen && s < 2; b.v = [0, 1, -2]; } if (s > 4) b.hidden = false; continue; }
    const from = b.mode !== HELD; b.mode = HELD; b.spot = b.roost = null; b.hidden = false; const long = 6.4, t = T * .9 + k * 2.17, fall = (t % long) / (long * .86), x0 = ((k * 5 % 9) / 8 - .5) * 1.7, u = (k * 53 % 100) / 100, sway = Math.sin(t * 1.7 + u * 9), y = mix(1.3, -.62, Math.min(fall, 1.1)) * half * D, back = r > 0 ? r : 0;
    const rise = easeInOut(clamp(back * 1.5)), up = mix(y, (.30 + (u - .5) * .7) * half * D, rise), side = (wide ? x0 * .42 + .66 : x0) * breadth * D * .9 + sway * 1.2 * (1 - rise), go = clamp((back - .62) / .38), to = world.flock.centres[b.group % 5], base = world.at(world.w / 2, tall / 2, D);
    const p = base.map((v, n) => mix(v + world.up[n] * up + world.right[n] * side, to[n], go * go * (3 - 2 * go))); if (from || !back && Math.abs(b.p[1] - p[1]) > 5) b.p = p; else b.p = b.p.map((v, n) => mix(v, p[n], back ? ease : 1));
    b.fold = smooth(.08, .6, back); const loose = qMul(qAxis(...world.back, sway * .34 + (u - .5) * .5), qMul(qAxis(...world.right, -.35 + Math.cos(t * 1.7 + u * 9) * .42), face)), dir = go > 0 ? to.map((v, n) => v - b.p[n]) : [world.right[0] * (x0 > 0 ? -1 : 1), .5, -.7]; b.q = qMix(b.q, qMix(loose, qFly(...dir, Math.sin(T + k) * .3), smooth(.2, .6, back)), from ? 1 : back ? ease : 1); b.scale = mix(.62 * D / 8, b.size, smooth(.3, 1, back)); b.shade = 0; if (b.fold > .9) { b.fold = 1; world.flock.wings(b, dt, .8); } else { b.flap = .16; b.tip = 0; }
  }
  // The visitor's own page: folded by scrolling, crease by crease, and back again.
  const swift = flock.find(b => b.id === 'swift'), f = clamp((s - .10) / 1.05); if (swift) {
    if (f > 0 && f < 1 && !hero) { const r = thought.getBoundingClientRect(); hero = { kind: 'fold', rect: { x: r.x, y: r.y, w: r.width, h: r.height }, bird: swift, t: 0, from: { p: swift.p, q: swift.q, s: swift.scale, rest: 0 }, rate: 0, fixed: true, crease: -1, how: 'soar', done() { world.heroes = world.heroes.filter(h => h !== hero); hero = null; swift.shade = 0; swift.flap4 = null; swift.long = 0; swift.fold = 1; swift.mode = FLY; } }; swift.mode = HELD; swift.spot = swift.roost = null; swift.hidden = false; world.heroes.push(hero); }
    if (hero) { if (f <= 0) { hero.done(); swift.hidden = true; } else hero.t = f * 1.9; }
    if (!f) swift.hidden = true; thought.style.visibility = f > 0 ? 'hidden' : ''; thought.style.rotate = (-2 * (1 - smooth(0, .09, s))).toFixed(2) + 'deg';
    // From dawn on it leads the way, seen from the side. At the end it draws the paper up behind it.
    const edge = box('#things').top; if (!hero && s > 3.9 && edge > tall * .3) { const pull = 1 - smooth(tall * .8, tall * 1.12, edge), sway = s * 2.2 + T * .3, x = mix(world.w * (wide ? .64 : .5) + Math.sin(sway) * world.w * .1, world.w * .5, pull), y = mix(tall * (.35 + Math.sin(s * 3.1) * .03), Math.min(edge - tall * .04, tall * .8), pull), p = world.at(x, y, 12), was = swift.p; swift.hidden = false; if (swift.mode !== HELD) { swift.mode = HELD; swift.spot = swift.roost = null; } swift.p = was.map((v, n) => mix(v, p[n], 1 - Math.exp(-dt * mix(3.4, 9, pull)))); const lean = Math.cos(sway) * .35, to = [world.right[0] * .95, .24 + pull * .9, -.62]; swift.q = qMix(swift.q, qFly(...to, -.12 - lean), ease); swift.scale = mix(swift.scale, wide ? .86 : .74, ease); swift.fold = 1; world.flock.wings(swift, dt, .8); world.wake(.3); }
    else if (!hero && f >= 1 && swift.mode === HELD) { swift.mode = FLY; swift.v = [2, 5, -4]; }
  }
}
/** The next morning: once around the sun, then it comes. The page may be scrolled meanwhile: it lands where the card is. */
let live = null, sun = null; const place = n => { const r = box(n); return { x: r.x, y: r.y, w: r.width, h: r.height }; };
function around(dt) {
  if (live) Object.assign(live, place('#ask'));
  if (!circle) return; const b = world.flock.birds.find(b => b.id === 'swift'), t = (circle += dt) / 2.7, w = world.w, h = world.h; if (!sun) { const e = world.eye, q = world.project(e.map((v, n) => v + world.sun[n] * 90)); sun = q && q[0] > 0 && q[0] < w ? [q[0], clamp(q[1], h * .16, h * .4)] : [w * .6, h * .26]; b.p = world.at(-w * .1, h * .4, 40); }
  const way = u => { const a = Math.PI * (1.05 + 1.85 * u), r = Math.min(w * .30, h * .24) * (1 - .25 * u); return world.at(sun[0] + Math.cos(a) * r, sun[1] - Math.sin(a) * r * .62, mix(36, 15, easeInOut(u))); }, u = clamp(t), p = way(u), q = way(u + .03), ease = 1 - Math.exp(-dt * 6);
  b.mode = HELD; b.hidden = false; b.fold = 1; b.spot = b.roost = null; b.p = b.p.map((v, n) => mix(v, p[n], 1 - Math.exp(-dt * 8))); b.q = qMix(b.q, qFly(q[0] - p[0], q[1] - p[1], q[2] - p[2], .35), ease); b.scale = mix(1.5, .8, u); world.flock.wings(b, dt, .75); world.wake(.4); if (t >= 1) { circle = 0; landed?.(); }
}
let landed = null; const comeRound = () => new Promise(ok => { landed = ok; sun = null; circle = .001; world.stir(); world.wake(1); });
/** The words that belong to the moment. */
function words() {
  const s = S.x; for (const b of beats) { const [a, z] = b.at, first = a === 0, v = (first ? 1 : smooth(a, a + .16, s)) * (1 - smooth(z - (first ? .3 : .14), z, s)); b.classList.toggle('on', v > .01); b.style.opacity = v.toFixed(3); b.style.translate = `0 ${((first ? 0 : 1 - smooth(a, a + .24, s)) * 40 - smooth(z - (first ? .3 : .2), z, s) * 60).toFixed(1)}px`; }
  signs.forEach((b, k) => { const left = Z[k] + world.eye[2], [x, y] = face(k), p = s > 4.5 && left > 2 ? world.project([x, y, -Z[k]]) : null, v = p ? smooth(4.5, 4.9, s) * smooth(3, 7, left) * (1 - smooth(k ? (Z[k] - Z[k - 1]) * 1.25 : 40, (k ? Z[k] - Z[k - 1] : 40) * 1.7, left)) : 0; b.style.opacity = v.toFixed(3); if (v > .005) { const size = Math.max(most() / (b.offsetWidth || 1) * 10 / left, innerWidth < 900 ? .2 : .26); /* never too small to read */ b.style.transform = `translate(${(p[0] - b.offsetWidth / 2).toFixed(1)}px, ${p[1].toFixed(1)}px) scale(${size.toFixed(4)})`; } if (left > 0 && left < 9 && s > 4.8 && !b.lit) { b.lit = true; world.flash(k); } else if (left > 14) b.lit = false; });
}
/** How wide a name is at ten steps. It is cut into the face of its ridge: so high that no letter reaches over the crest. */
const most = () => world.w * (world.aspect < 1 ? .56 : .34), faces = new Map(); let facesFor = '';
function face(k) { const key = world.w + '/' + world.h; if (key !== facesFor) { faces.clear(); facesFor = key; } if (!faces.has(k)) { const half = most() * 10 / (world.h / 2 / Math.tan(world.fov / 2)) / 2; const room = Math.max(.1, 6.7 * Math.tan(world.fov / 2) * world.aspect - half); let best = [0, -99]; for (let x = -room; x <= room; x += room / 7) { let low = 99; for (let q = -4; q <= 4; q++) low = Math.min(low, crestAt(k, x + q / 4 * half * 1.04)); if (low > best[1]) best = [x, low]; } best[1] -= half * .10; faces.set(k, best); } return faces.get(k); }

/** What may lie under the name and the button at the top: sheets of paper, and words. */
const sheets = all('.card, #after, #own, .get .btn'), spoken = all('.says h1, .says p, .line, .foot > *'), reach = document.createRange();
/** Which part of the page is on the screen decides who works. Where only paper is seen, nothing is drawn. */
const VIEW = { noon: [3.8, 2, .62], evening: [4, 0, .6], wake: [4, 0, .6] };
function where() {
  const v = innerHeight, things = box('#things'), five = box(rims.five), leave = box('#leave'), zero = box(rims.zero), night = box('#zero'), next = things.top > -120 ? 'film' : things.bottom < v + 70 && five.bottom > -20 ? 'noon' : leave.top < v + 30 && zero.bottom > 0 ? 'evening' : night.bottom < v + 90 ? 'wake' : '', bar = $('.top');
  const paper = things.top + 30 < 34 && things.bottom > 60 || five.top + 30 < 34 && box(still ? '#leave' : '#leave .inner').bottom > 60, dark = zero.bottom < 60 && night.bottom > 60; bar.classList.toggle('on-paper', paper); bar.classList.toggle('on-dark', dark); const words = box('#morning h2'); const under = !paper && !dark && sheets.some(n => { const r = box(n); return r.height && r.top < 58 && r.bottom > 12 && getComputedStyle(n).visibility !== 'hidden'; }); bar.classList.toggle('over', under); bar.classList.toggle('shy', things.top < 90 && night.bottom > 0 || words.top < 66 && words.bottom > 0 || under || still && !paper && !dark && spoken.some(n => { reach.selectNodeContents(n); const r = reach.getBoundingClientRect(); return r.top < 60 && r.bottom > 8; }));
  if (!world) return; if (next !== phase) { phase = next; if (next) enter(next); }
  if (next === 'wake') { const c = world.cam; c.horizon.to = box('#morning').bottom < v * 1.6 ? .97 : .60; if (!still) $('.wake h2').style.opacity = (1 - smooth(.02, .13, night.bottom / v)).toFixed(3); }
  if (!still) world.perch(next === 'noon' && five.top < v * .92 ? seats(five) : []); if (next) world.start(); else world.stop();
}
/** Five of them land on the edge of the paper; the others fly on. */
function seats(r) { const w = Math.min(r.width, 1240) - 56, from = (r.width - w) / 2, s = innerWidth >= 900 ? 92 : 62; return [0, 2, 4, 6, 7].map((k, n) => { const x = from + s * .4 + n * (w - s * .8) / 4; return { id: 'k' + k, x: r.x + x, y: r.y + rims.five.crest(x) + 2, size: s }; }); }
function enter(name) {
  if (name !== 'evening') { if (world.sitting) { world.place = world.places.today; world.sitDown(null); world.point(null); } tag.hidden = true; colour(name === 'wake' ? OWN.length : 0); }
  if (name === 'film') { if (!still) { S.jump(now()); sky(hour(), true); } return world.stir(); }
  hero?.done(); circle = 0; for (const b of world.flock.birds) if (b.mode === HELD && !world.heroes.some(h => h.bird === b)) { b.mode = FLY; b.fold = 1; b.hidden = false; b.shade = 0; b.v = [0, 2, -4]; }
  const c = world.cam, [y, z, horizon] = VIEW[name]; for (const [f, x] of [[c.x, 0], [c.y, y], [c.z, z], [c.yaw, 0], [c.horizon, horizon]]) { f.speed = 2.2; f.jump(x); } sky(hour(), true); if (name === 'evening') ascend(true); world.stir();
}
const turn3 = (n, deg, axis = 'X') => n.style.transform = `rotate${axis}(${deg.toFixed(2)}deg)`, part = (t, a, b) => easeInOut(clamp((t - a) / (b - a)));
/** Paper that moves with the scrolling: the strip of kinds, the one sheet, the notice with its strips. */
function pages() {
  const v = innerHeight, wide = innerWidth >= 900, strip = box('#strip'); if (strip.top < v && strip.bottom > 0) { const L = all('#strip li'), W = Math.max(150, Math.min(wide ? 380 : 360, innerWidth * .78, v - $('#strip .head').offsetHeight - 160)), t = -strip.top / (strip.height - v), open = part(t, -.16, .08), a = mix(82, wide ? 7 : 5, open) * Math.PI / 180, step = W * Math.cos(a), total = step * L.length;
    const q = clamp((t - .1) / .86) * (L.length - 1), i = Math.floor(q), run = wide ? innerWidth * .06 - Math.max(0, total + innerWidth * .12 - innerWidth) * part(t, .12, .96) : (innerWidth - W) / 2 - (i + part(q - i, .3, .7)) * step, x0 = mix(innerWidth / 2 - total / 2, run, clamp(open * 1.3 - .3)); L[0].parentNode.style.setProperty('--w', W + 'px'); L.forEach((n, k) => { n.style.transform = k % 2 ? `translateX(${(x0 + (k + 1) * step - W).toFixed(1)}px) rotateY(${(-a * 180 / Math.PI).toFixed(2)}deg)` : `translateX(${(x0 + k * step).toFixed(1)}px) rotateY(${(a * 180 / Math.PI).toFixed(2)}deg)`; }); }
  const sheet = box('#sheet'); if (sheet.top < v && sheet.bottom > 0 && one.node) { const raw = -sheet.top / (sheet.height - v), t = clamp(raw), come = clamp((raw + .2) / .2), flip = part(t, .20, .38), fold = clamp((t - .56) / .22), g = fold < .5 ? fold * 2 : 2 - fold * 2, low = come < 1 ? 1 - part(come, .4, 1) : part(g, 0, .62), high = come < 1 ? 1 - part(come, 0, .6) : part(g, .36, 1);
    const front = flip < 1 ? 0 : fold < .5 ? 1 : 2, back = flip > 0 && flip < 1; if (one.front !== front) { one.front = front; one.fronts.forEach(l => l.forEach((m, k) => m.classList.toggle('on', k === front))); } if (one.back !== back) { one.back = back; one.backs.forEach(m => m.classList.toggle('on', back)); one.thirds.forEach(n => n.b.classList.toggle('over', !back)); }
    turn3(one.turn, back ? flip * 180 : 0, 'Y'); turn3(one.thirds[2], low * 178.5); turn3(one.thirds[0], high * -177); one.under.style.transform = `scale(${Math.max(.03, Math.abs(Math.cos((back ? flip : 0) * Math.PI))).toFixed(3)}, ${(1 - (low + high) * .333).toFixed(3)})`; one.under.style.transformOrigin = `50% ${high > low ? 60 : 50}%`; const turning = back ? Math.sin(flip * Math.PI) * .32 : 0;
    one.thirds.forEach((n, k) => { const f = k === 2 ? low : k === 0 ? high : Math.max(low, high) * .5; n.dark.style.opacity = (turning + Math.sin(Math.min(f, .5) * Math.PI) * .34).toFixed(3); n.dark2.style.opacity = (turning * .7 + (k !== 1 ? (1 - f) * .3 : 0)).toFixed(3); });
    all('#sheet .text').forEach((n, k) => { const [a, b, c, d] = [[-.2, -.06, .25, .30], [.29, .34, .60, .65], [.64, .69, 2, 3]][k], o = smooth(a, b, raw) * (1 - smooth(c, d, raw)); n.style.opacity = o.toFixed(3); n.style.visibility = o > .01 ? 'visible' : 'hidden'; n.style.translate = `0 ${((1 - smooth(a, b, raw)) * 34 - smooth(c, d, raw) * 34).toFixed(1)}px`; }); }
  const leave = box('#leave'); if (leave.top < v && leave.bottom > 0) { const t = clamp((-leave.top / (leave.height - v) - .06) / .86) * 7.2; all('.without li').forEach((n, k) => { const at = [3, 1, 4, 0, 5, 2][k], p = clamp((t - at) / 2.2), side = k % 2 ? 1 : -1, off = easeInOut(clamp(p / .34)), u = clamp((p - .30) / .70), sway = Math.sin(u * 7 + k) * u; n.style.transformOrigin = side > 0 ? '100% 0' : '0 0'; n.style.zIndex = off > 0 ? 2 : 1; n.style.visibility = p >= 1 ? 'hidden' : ''; n.style.transform = p ? `translate(${(sway * 46 - side * u * 30).toFixed(1)}px, ${(off * 7 + u * u * v * 1.05).toFixed(1)}px) rotate(${(side * (off * 8 + u * 34)).toFixed(2)}deg) perspective(900px) rotateX(${(Math.sin(u * 8) * 52).toFixed(1)}deg)` : 'none'; }); }
}

// ---- the next morning: the page asks its visitor, exactly as the app would
const card = $('.card'), days = (g, n = Date.now()) => Math.round((memory('swift', n - DAY, [[n, g]]).due - n) / DAY);
async function wake() {
  if (asked) return; asked = 1; const swift = world?.flock.birds.find(b => b.id === 'swift'); let r; if (swift && !still) { SWIFT.i = { ...SWIFT.i, title: 'Where does a swift sleep?' }; world.forget('swift'); swift.group = 0; await comeRound(); r = box('#ask'); if (phase === 'wake' && r.top > -r.height * .3 && r.top < innerHeight * .7) { live = place('#ask'); await world.unfold('swift', live); live = null; } swift.hidden = true; } card.classList.add('here'); where();
}
$('#show').onclick = () => { $('#answer').hidden = false; $('#show').hidden = true; $('#how').hidden = false; $('#how button').focus({ preventScroll: true }); };
all('#how button').forEach(b => b.onclick = async () => {
  const g = +b.dataset.g, n = days(g), r = box('#ask'), bird = world?.flock.birds.find(b => b.id === 'swift'), told = $('#after'), tell = () => { told.classList.add('on'); where(); }; told.textContent = n === 1 ? 'Then it comes back tomorrow. That is the whole idea.' : `Then it comes back in\u00a0${n}\u00a0days. That is the whole idea.`; card.classList.remove('here'); card.style.display = 'none'; if (!bird || still) return tell();
  bird.group = n > 1 ? 1 : 0; bird.hidden = false; setTimeout(tell, 1500); await world.fold({ x: r.x, y: r.y, w: r.width, h: r.height }, 'swift', { how: { 1: 'drop', 2: 'waver', 3: 'soar' }[g] }); world.flash(bird.group);
});

// ---- the visitor's own first one: it is folded here and lands in the app. It goes from this page to that one inside the browser, nowhere else.
const own = $('#own'), area = $('textarea', own), send = $('button', own); area.oninput = () => { area.style.height = 'auto'; area.style.height = Math.min(area.scrollHeight + 2, innerHeight * .4) + 'px'; };
send.onclick = async () => {
  const text = area.value.trim(); if (!text || own.gone) return area.focus(); own.gone = true; try { sessionStorage.setItem('revisitly-first', text); } catch { location.href = 'app/?text=' + encodeURIComponent(text); return; }
  if (world && !still) { const link = /^https?:\/\/\S+$/.test(text), r = box(own), s = Math.min(r.width, r.height); byId.set('own', { id: 'own', paper: 0, L: {}, i: makeItem({ id: 'own', kind: link ? 'link' : 'note', url: link ? text : '', title: link ? '' : text.slice(0, 200) }) }); world.setBirds([...BIRDS, { id: 'own', paper: 0, presence: 1, group: 0 }]); own.style.visibility = 'hidden'; await Promise.race([world.fold({ x: r.x, y: r.y, w: r.width, h: Math.max(r.height, s) }, 'own', { how: 'soar' }), new Promise(ok => setTimeout(ok, 2600))]); }
  location.href = 'app/';
};
const BIRDS = [{ id: 'swift', paper: 3, presence: 1, group: 0 }, ...KINDS.map((d, k) => ({ id: d.id, paper: d.paper, presence: 1, group: k % 5 })), ...Array.from({ length: 44 }, (_, k) => ({ id: 'b' + k, paper: k * 5 % 8, presence: 1 - k % 4 * .12, group: k < 3 ? 0 : k < 9 ? 1 : k < 18 ? 2 : k < 30 ? 3 : 4 }))];

// ---- everything in its place
function build() {
  $('#strip ol').append(...KINDS.map(d => { const li = document.createElement('li'), t = document.createElement('div'), b = document.createElement('b'), a = document.createElement('span'), c = drawn(d, 560); c.setAttribute('aria-hidden', 'true'); b.textContent = d.name; a.textContent = d.about; t.append(b, a); li.append(c, t); return li; })); $('#things').prepend(rim({ seed: 11, tall: 110 })); $('#minutes').prepend(rims.five = rim({ number: '5', seed: 4, tall: Math.round(innerHeight * .62) })); $('#zero').prepend(rims.zero = rim({ number: '0', seed: 8, tall: Math.round(innerHeight * .62) })); const mine = drawn(SWIFT, 700); mine.setAttribute('aria-hidden', 'true'); thought.prepend(mine);
  let at = Date.now(); const log = [], out = []; for (let k = 0; k < 5; k++) { const due = memory('swift', at, log).due; out.push(Math.round((due - (log.at(-1)?.[0] ?? at)) / DAY)); log.push([due, 3]); } $('#days').textContent = `First ${out[0]} day, then ${out.slice(1, -1).join(', ')} and\u00a0${out.at(-1)}\u00a0days.`; signs.forEach((b, k) => { const n = document.createElement('small'); n.textContent = out[k] === 1 ? '1 day' : out[k] + ' days'; b.append(n); });
  if (!still) { // the one sheet: three thirds with hinges, each with a front and a back
    const div = c => { const n = document.createElement('div'); n.className = c; return n; }, shots = all('#sheet article > img'), layer = k => { const i = shots[k].cloneNode(); i.alt = ''; i.loading = 'eager'; i.decoding = 'async'; return i; }, node = div('one'), under = div('under'), turn = div('turn'); one.fronts = []; one.backs = [];
    one.thirds = [0, 1, 2].map(k => { const n = div('third t' + k), f = div('face'), b = div('face behind over'), l = [layer(0), layer(1), layer(2)], m = layer(1); n.dark = document.createElement('i'); n.dark2 = document.createElement('i'); f.append(...l, n.dark); b.append(m, n.dark2); n.b = b; n.append(f, b); one.fronts.push(l); one.backs.push(m); return n; }); turn.append(one.thirds[1], one.thirds[0], one.thirds[2]); node.append(under, turn); node.setAttribute('aria-hidden', 'true'); $('#sheet .hold').append(node); Object.assign(one, { node, under, turn });
  }
}
const one = {}, ahead = new Map();
async function main() {
  for (const b of beats) b.at = b.dataset.at.split(' ').map(Number); if (!still) root.classList.add('moving'); await voices(); build(); fetch('config.json').then(r => r.json()).then(c => { if (c.googleOrigins?.includes(location.origin)) all('[data-google]').forEach(n => n.hidden = false); }).catch(() => {});
  if (/Android/.test(navigator.userAgent)) { const a = $('.hero [data-apk]'); a.href = $('.get [data-apk]').href; }
  try {
    files = await loadWorld('world/'); const PLACE = { today: { eye: [0, 3.8, 2], yaw: 0, horizon: innerWidth >= 900 ? .8 : .74 }, above: { eye: innerWidth >= 900 || innerHeight < 760 ? [0, 8.8, 6] : [0, 9.8, 2], yaw: 0, horizon: .34 } }; world = new World($('#world'), files, { still, places: PLACE, front: $('#front'), density: 2 }); world.printer = (id, size, long) => { const d = byId.get(id), key = id + size + !long, had = ahead.get(key); if (had) { ahead.delete(key); return had; } return d ? drawn(d, size, !long) : null; }; world.size(); world.hourNow.speed = 5; sky(18.15, true);
    world.setBirds(BIRDS);
  } catch (e) { console.warn('Without the moving world:', e.message); world = null; root.classList.remove('moving'); $('#world').remove(); $('#front').remove(); }
  /** Without movement each part of the story is a picture of its own. */
  const PICTURE = [[18.15, 2, 3.8, .74, .8], [23, 0, 3.6, .56, .62], [2.5, 0, 3.5, .54, .6], [6.8, 1, 4.2, .58, .62], [11.5, -9, 6.6, .5, .5]]; let picture = -1;
  const look = () => { where(); if (!still) pages(); else if (world && phase === 'film') { const at = beats.findIndex(b => box(b).bottom > innerHeight * .26), k = at < 0 ? beats.length - 1 : at; if (k !== picture) { picture = k; beats.forEach((b, n) => b.matches('p') && (b.style.visibility = n === k ? '' : 'hidden')); const [h, z, y, a, b] = PICTURE[k], c = world.cam; sky(h, true); c.z.to = z; c.y.to = y; c.horizon.to = innerWidth >= 900 ? b : a; world.dirty = true; } } else { picture = -1; if (world && phase) sky(hour(), true); if (world && phase === 'evening') ascend(true); } if (still && world) world.dirty = true; world?.stir(); if (phase === 'evening') world?.wake(.5); }; addEventListener('scroll', look, { passive: true }); addEventListener('resize', () => { if (world) { world.size(); world.gather(); world.dirty = true; } look(); });
  if (world) { const step = dt => { if (phase === 'film') { S.to = now(); S.step(dt); } if (phase) sky(hour()); scene(dt); if (phase === 'film' && !S.resting) world.wake(.5); }; if (!still) { S.jump(now()); world.actor = step; world.onframe = () => { if (Math.abs(world.hourNow.x - inkAt) > .12) ink(inkAt = world.hourNow.x); if (phase === 'film') words(); }; words(); } world.start(); document.addEventListener('visibilitychange', () => document.hidden ? world.stop() : where()); addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { world.stir(); world.tilt(e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1); } }, { passive: true }); }
  if (world && !still) { // what will be needed soon is drawn while somebody reads the first words
    const list = [[SWIFT, world.frontBirds?.size], [SWIFT, world.birds.size], ...KINDS.map(d => [d, world.birds.size])].filter(x => x[1]), idle = self.requestIdleCallback ?? (f => setTimeout(f, 60)), next = () => { const x = list.shift(); if (!x || asked) return; ahead.set(x[0].id + x[1] + true, drawn(x[0], x[1], true)); idle(next); }; idle(next);
  }
  look(); new IntersectionObserver((l, o) => { if (l.some(e => e.isIntersecting)) { o.disconnect(); wake(); } }, { threshold: .85 }).observe($('#ask')); root.classList.add('ready');
}
main();
