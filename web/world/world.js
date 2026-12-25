// The world behind Revisitly: one landscape, one camera that never cuts, one bird for each saved thing.
// WebGL 2, no libraries. The Android app draws the same world from the same three files (bird.json, sky.json, world.glsl).
import { clamp, mix, smooth, easeInOut, easeOut, easeIn, TAU, seeded, Follow, len, qMix, qMul, qAxis, qBasis, skyAt, rgb } from './math.js';
import { Flock, Bird, FLY, LAND, REST, HELD } from './flock.js';

const RIDGES = [ // near to far: distance, lowest and highest crest, width of a facet
  { z: 15, low: -1.2, high: 1.5, step: 2.3, deep: 5 }, { z: 25, low: .4, high: 3.4, step: 3.1, deep: 7 }, { z: 41, low: 1.8, high: 6.6, step: 4.2, deep: 9 },
  { z: 66, low: 4.2, high: 11.5, step: 5.6, deep: 12 }, { z: 104, low: 7.5, high: 21, step: 7.4, deep: 17 },
];
/** Where the camera stands on each page. horizon: how far down the picture the horizon lies (0 top, 1 bottom). */
export const PLACES = {
  dawn:    { eye: [0, 3.2, 6],    yaw: 0,    horizon: .62, centre: [0, 10.5, -26],  spread: 1.0 },
  today:   { eye: [0, 3.4, 0],    yaw: 0,    horizon: .37, centre: [0, 9.2, -30],   spread: .95 },
  library: { shift: .22, eye: [5, 6.4, -3],   yaw: -.14, horizon: .25, centre: [9, 11, -34],    spread: 1.15 },
  topic:   { shift: .2, eye: [-6, 8.6, -9],  yaw: .16,  horizon: .31, centre: [-10.6, 12, -36], spread: .7 },
  item:    { eye: [-7.5, 9, -11], yaw: .2,   horizon: .2,  centre: [-14, 13.5, -40], spread: .9 },
  search:  { shift: .16, eye: [1, 9.5, -6],   yaw: .02,  horizon: .44, centre: [1, 13, -34],    spread: 1.1 },
  you:     { shift: .22, eye: [-3, 4.6, 3],   yaw: .1,   horizon: .28, centre: [-7, 10.5, -30], spread: 1.0 },
};
const FAR = 400, REACH = 9; // REACH: how far from the eye birds sit and pages unfold

export async function loadWorld(base) {
  const [bird, sky, glsl] = await Promise.all([fetch(base + 'bird.json').then(r => r.json()), fetch(base + 'sky.json').then(r => r.json()), fetch(base + 'world.glsl').then(r => r.text())]);
  return { bird, sky, glsl };
}

export class World {
  constructor(canvas, files, { still = false, places = PLACES, density = 2, seed = 7 } = {}) {
    this.canvas = canvas; this.files = files; this.places = places; this.density = density; this.still = still;
    const gl = this.gl = canvas.getContext('webgl2', { antialias: true, alpha: false, powerPreference: 'low-power' });
    if (!gl) throw new Error('no webgl2');
    this.rnd = seeded(seed); this.flock = new Flock(seeded(seed + 1)); this.time = 0;
    const p = places.today ?? Object.values(places)[0];
    this.cam = { x: new Follow(p.eye[0], 2.3), y: new Follow(p.eye[1], 2.3), z: new Follow(p.eye[2], 2.3), yaw: new Follow(p.yaw, 2.3), horizon: new Follow(p.horizon, 2.6), zoom: new Follow(1, 2.3) };
    this.tiltX = new Follow(0, 4); this.tiltY = new Follow(0, 4); this.slide = new Follow(0, 9);
    this.place = p; this.hour = 12; this.hourNow = new Follow(12, 1.6); this.light = skyAt(files.sky, 12);
    this.heroes = []; this.offset = 0; this.onframe = null; this.running = false; this.dirty = true; this.slow = 0; this.sharp = 1;
    this.build(); canvas.addEventListener('webglcontextlost', e => { e.preventDefault(); this.lost = true; }); canvas.addEventListener('webglcontextrestored', () => { this.lost = false; this.build(); this.dirty = true; });
  }

  // ---- drawing things that never change
  build() {
    const gl = this.gl, parts = Object.fromEntries(this.files.glsl.split(/^\/\/@ /m).slice(1).map(s => { const n = s.indexOf('\n'); return [s.slice(0, n).trim(), s.slice(n + 1)]; }));
    const program = name => {
      const p = gl.createProgram();
      for (const [kind, ext] of [[gl.VERTEX_SHADER, 'vert'], [gl.FRAGMENT_SHADER, 'frag']]) { const s = gl.createShader(kind); gl.shaderSource(s, parts.common + parts[`${name}.${ext}`]); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS) && !gl.isContextLost()) throw new Error(name + '.' + ext + ': ' + gl.getShaderInfoLog(s)); gl.attachShader(p, s); }
      gl.linkProgram(p); const u = {}; for (let i = 0, n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i < n; i++) { const a = gl.getActiveUniform(p, i); u[a.name] = gl.getUniformLocation(p, a.name); }
      return { p, u };
    };
    this.sky = program('sky'); this.ridge = program('ridge'); this.bird = program('bird');
    this.empty = gl.createVertexArray();
    // The land: folded paper, five sheets deep.
    const land = ridgeMesh(); this.landCount = land.length / 10;
    this.landVao = gl.createVertexArray(); gl.bindVertexArray(this.landVao); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, land, gl.STATIC_DRAW);
    [[0, 3, 0], [1, 4, 12], [2, 3, 28]].forEach(([i, n, o]) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, 40, o); });
    // The bird.
    const mesh = birdMesh(this.files.bird); this.birdCount = mesh.length / 9; this.MAX = 3000;
    this.birdVao = gl.createVertexArray(); gl.bindVertexArray(this.birdVao); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, mesh, gl.STATIC_DRAW);
    [[0, 3, 0], [1, 3, 12], [2, 3, 24]].forEach(([i, n, o]) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, 36, o); });
    this.data = new Float32Array(this.MAX * 16); this.buffer = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer); gl.bufferData(gl.ARRAY_BUFFER, this.data.byteLength, gl.DYNAMIC_DRAW);
    [3, 4, 5, 6].forEach((i, k) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, 4, gl.FLOAT, false, 64, k * 16); gl.vertexAttribDivisor(i, 1); });
    gl.bindVertexArray(null); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.disable(gl.CULL_FACE);
    this.papers = this.files.sky.papers.map(p => rgb(p.sheet)); this.sheetInk = [.99, .99, .98];
  }

  // ---- what the app tells the world
  get aspect() { return this.w / this.h || .5; }
  get fov() { return (this.aspect < 1 ? .86 : .66) / this.cam.zoom.x; }
  setHour(h, now) { if (now || this.still) { this.hourNow.jump(h); } else { let d = h - this.hourNow.x; d -= Math.round(d / 24) * 24; this.hourNow.to = this.hourNow.x + d; } this.dirty = true; }
  go(name, { now = false, speed = 2.3 } = {}) {
    const p = this.place = this.places[name] ?? this.place, c = this.cam;
    for (const [f, v] of [[c.x, p.eye[0]], [c.y, p.eye[1]], [c.z, p.eye[2]], [c.yaw, p.yaw], [c.horizon, p.horizon], [c.zoom, p.zoom ?? 1]]) { f.speed = speed; now || this.still ? f.jump(v) : f.to = v; }
    this.gather(); this.dirty = true;
  }
  gather() {
    // The flock keeps to the open sky: between the top of the picture and the horizon of this place.
    const p = this.place, tan = Math.tan((this.aspect < 1 ? .86 : .66) / 2), far = p.eye[2] - p.centre[2], half = tan * this.aspect * far, sky = p.horizon * 2 * tan * far, S = clamp(half * .62, 3.2, Math.max(3.6, sky * .85)) * p.spread, n = this.groups ?? 1, y = p.eye[1] + sky * (p.lift ?? .46);
    this.flock.spread = n > 1 ? S * .62 : S;
    this.flock.centres = Array.from({ length: n }, (_, i) => { const a = n > 1 ? i / n * TAU + .6 : 0, r = n > 1 ? 1 : 0; return [p.centre[0] + (this.offset + (this.aspect < 1 ? p.shift ?? 0 : 0)) * half * 2 + Math.cos(a) * r * half * .55, y + Math.sin(a * 2.3) * r * 1.8 + (i % 2) * r * .8, p.centre[2] + Math.sin(a) * r * 7]; });
  }
  /** One bird for each: { id, paper, presence, group }. New ones join from far away, missing ones leave. */
  setBirds(list, { from } = {}) {
    const old = new Map(this.flock.birds.map(b => [b.id, b])), max = this.max ?? 420, rnd = this.rnd;
    this.flock.birds = list.slice(0, max).map(it => {
      let b = old.get(it.id);
      if (!b) { b = new Bird(it.id, it.paper, rnd); const c = this.flock.centres[0], s = this.flock.spread; const k = from ?? 1; b.p = [c[0] + (rnd() - .5) * s * 3 * k, c[1] + (rnd() - .3) * s * k, c[2] + (rnd() - .5) * s * 3 * k]; b.v = [(rnd() - .5) * 6, 0, (rnd() - .5) * 6]; }
      b.paper = it.paper; b.presence = it.presence ?? 1; b.group = it.group ?? 0; return b;
    });
    for (const h of this.heroes) if (!this.flock.birds.includes(h.bird)) this.flock.birds.push(h.bird);
    this.dirty = true;
  }
  /** Birds that have come back sit down at these places of the screen: [{ id, x, y, size (px) }]. All others fly. */
  perch(list) {
    const sign = this.still ? list.map(s => s.id + (s.x | 0) + ',' + (s.y | 0)).join() : ''; if (this.still && sign === this.sat && !this.dirty) return; this.sat = sign;
    const want = new Map(list.map((s, i) => [s.id, { ...s, i }]));
    for (const b of this.flock.birds) {
      const s = want.get(b.id);
      if (s && b.mode !== HELD) {
        const turn = (s.i % 2 ? 1 : -1) * (1.05 + (s.i * .37 % .5));
        if (!b.spot) { b.mode = LAND; b.wait = this.still ? 0 : s.i * .28; }
        b.spot = { ...b.spot, x: s.x, y: s.y, px: s.size ?? 62, turn, p: b.spot?.p ?? [0, 0, 0], q: b.spot?.q ?? [0, 0, 0, 1], size: b.spot?.size ?? .5 };
      } else if (!s && b.spot && b.mode !== HELD) { b.spot = null; b.mode = FLY; b.v = [(this.rnd() - .5) * 5, 5.5, -5]; }
    }
    this.dirty = true;
  }
  /** Search: the ones that match come close, the others drift back. null: nothing is searched. */
  focus(ids) { const s = ids && new Set(ids); for (const b of this.flock.birds) b.nearTo = !s ? 0 : s.has(b.id) ? 1 : -1; this.dirty = true; }
  startle(x, y, r = 7) { this.flock.scare = { p: this.at(x, y, 27), r, left: .8 }; }
  tilt(x, y) { this.tiltX.to = clamp(x, -1, 1); this.tiltY.to = clamp(y, -1, 1); }
  scroll(px) { this.slide.to = px; this.dirty = true; }
  /** Which bird is under the finger. */
  pick(x, y, reach = 34) { let best = null, d = reach; for (const b of this.flock.birds) { const s = this.project(b.p); if (!s) continue; const r = Math.hypot(s[0] - x, s[1] - y) - (b.spot ? 14 : 0); if (r < d) { d = r; best = b; } } return best?.id ?? null; }

  // ---- the page that becomes a bird, and the bird that becomes a page
  /** Folds the page at `rect` (px) into the bird `id` and lets it go. Resolves when the bird is free. */
  fold(rect, id, { away = 1, hold = 0, time = 1.25 } = {}) { return this.act('fold', rect, id, { away, hold, time }); }
  /** The bird `id` comes and unfolds into a page exactly at `rect`. Resolves when the page lies flat. */
  unfold(id, rect, { time = 1.05 } = {}) { return this.act('unfold', rect, id, { time }); }
  act(kind, rect, id, o) {
    const b = this.flock.birds.find(b => b.id === id); if (!b || this.lost) return Promise.resolve(); this.heroes.find(h => h.bird === b)?.done();
    if (this.still) { if (kind === 'fold') { b.mode = FLY; b.spot = null; } this.dirty = true; return Promise.resolve(); }
    const from = { p: [...b.p], q: [...b.q], s: b.scale, rest: b.rest }; b.mode = HELD; b.spot = null;
    return new Promise(ok => { const h = { kind, rect, bird: b, t: 0, from, ...o, done: () => { if (kind === 'fold') { b.fold = 1; b.mode = FLY; } this.heroes = this.heroes.filter(x => x !== h); ok(); } }; this.heroes.push(h); this.wake(); });
  }
  /** Puts the flat page away when the app no longer needs it (it is hidden behind the real page anyway). */
  release(id) { const b = this.flock.birds.find(b => b.id === id); if (b && b.mode === HELD && !this.heroes.some(h => h.bird === b)) { b.fold = 1; b.scale = b.size; b.mode = FLY; const c = this.flock.centres[b.group % this.flock.centres.length]; b.p = [c[0], c[1] + 2, c[2] - 6]; b.hidden = false; } }

  cardPose(rect) {
    const p = this.at(rect.x + rect.w / 2, rect.y + rect.h / 2, REACH), hw = rect.w / this.h * Math.tan(this.fov / 2) * REACH;
    const R = this.right, U = this.up, k = Math.SQRT1_2, B = [-this.back[0], -this.back[1], -this.back[2]];
    return { p, q: qBasis(R.map((r, i) => (r - U[i]) * k), B, R.map((r, i) => (r + U[i]) * k)), s: hw / k, card: [rect.w / 2, rect.h / 2] };
  }
  heroStep(h, dt) {
    const b = h.bird, c = this.cardPose(h.rect); h.t += dt / h.time; b.card = c.card; b.hidden = false;
    if (h.kind === 'fold') {
      const t = Math.max(0, (h.t * h.time - h.hold) / h.time), f = easeInOut(clamp(t / .66)), u = clamp((t - .16) / .84), go = easeIn(u);
      const lift = Math.sin(clamp(t / .8) * Math.PI) * .5, end = this.flock.centres[b.group % this.flock.centres.length];
      const T = [mix(c.p[0], end[0], .42 * h.away), mix(c.p[1], end[1], .62), mix(c.p[2], end[2], .5 * h.away)];
      b.p = [0, 1, 2].map(i => mix(c.p[i], T[i], go) + this.up[i] * lift + this.right[i] * Math.sin(u * 3.1) * .7 * (1 - go));
      const dir = [T[0] - c.p[0], T[1] - c.p[1] + .6, T[2] - c.p[2]], l = len(...dir);
      const away = qBasis(this.right, cross(dir.map(x => x / l), this.right), dir.map(x => x / l));
      b.q = qMix(c.q, qMul(away, qAxis(0, 0, 1, Math.sin(u * 5) * .35)), smooth(.12, .74, t));
      b.fold = f; b.scale = mix(c.s, mix(1.25, b.size, go), smooth(.1, .75, t)); b.rest = 0;
      this.flock.wings(b, dt, .62); const w = smooth(.55, .8, t); b.flap *= w; b.tip *= w; b.v = dir.map(x => x / l * 9);
      if (t >= 1) h.done();
    } else {
      const t = clamp(h.t), g = easeInOut(clamp(t / .72)), f = 1 - easeInOut(clamp((t - .3) / .7));
      const arc = Math.sin(g * Math.PI);
      b.p = [0, 1, 2].map(i => mix(h.from.p[i], c.p[i], g) + this.up[i] * arc * .9 - this.back[i] * arc * -.6);
      b.q = qMix(h.from.q, c.q, smooth(.18, .86, t)); b.scale = mix(h.from.s, c.s, easeInOut(clamp((t - .08) / .84))); b.fold = f; b.rest = h.from.rest * (1 - smooth(0, .2, t));
      this.flock.wings(b, dt, .9); const w = 1 - smooth(.3, .6, t); b.flap *= w; b.tip *= w;
      if (t >= 1) { b.fold = 0; h.done(); }
    }
  }

  // ---- the camera
  look() {
    const c = this.cam, tan = Math.tan(this.fov / 2), sl = this.slide.x / (this.h || 1), drift = this.still ? 0 : Math.sin(this.time * .11) * .12;
    const eye = this.eye = [c.x.x + drift + this.tiltX.x * .55, c.y.x + sl * 5 + (this.still ? 0 : Math.sin(this.time * .17) * .06) - this.tiltY.x * .25, c.z.x];
    const hor = c.horizon.x - sl * .55, yaw = c.yaw.x + this.tiltX.x * .025, pitch = -Math.atan((1 - 2 * hor) * tan), cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
    const f = [-sy * cp, sp, -cy * cp], r = this.right = [cy, 0, -sy], u = this.up = [r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]], b = this.back = [-f[0], -f[1], -f[2]];
    const A = 1 / (tan * this.aspect), Y = 1 / tan, n = .5, C = -(FAR + n) / (FAR - n), D = -2 * FAR * n / (FAR - n), t = [-(r[0] * eye[0] + r[1] * eye[1] + r[2] * eye[2]), -(u[0] * eye[0] + u[1] * eye[1] + u[2] * eye[2]), -(b[0] * eye[0] + b[1] * eye[1] + b[2] * eye[2])];
    const m = this.m = new Float32Array(16);
    for (let i = 0; i < 3; i++) { m[i * 4] = A * r[i]; m[i * 4 + 1] = Y * u[i]; m[i * 4 + 2] = C * b[i]; m[i * 4 + 3] = -b[i]; }
    m[12] = A * t[0]; m[13] = Y * t[1]; m[14] = C * t[2] + D; m[15] = -t[2];
    // Back from the picture into the world, for the sky (a point on the far side is enough).
    const q = this.un = new Float32Array(16), w = 1 / FAR; const X = 1 / A, Q = 1 / Y;
    for (let i = 0; i < 3; i++) { q[i] = X * r[i]; q[4 + i] = Q * u[i]; q[12 + i] = -b[i] + eye[i] * w; } q[15] = w;
    const s = this.light.sun, az = s[0] * (this.aspect < 1 ? .62 : 1.5), el = s[1], ce = Math.cos(el); this.sun = [Math.sin(az) * ce, Math.sin(el), -Math.cos(az) * ce];
  }
  at(x, y, d) { const tan = Math.tan(this.fov / 2), nx = (x / this.w * 2 - 1) * tan * this.aspect * d, ny = (1 - y / this.h * 2) * tan * d; return [0, 1, 2].map(i => this.eye[i] + this.right[i] * nx + this.up[i] * ny - this.back[i] * d); }
  project(p) { const m = this.m, w = m[3] * p[0] + m[7] * p[1] + m[11] * p[2] + m[15]; if (w < .1) return null; return [((m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12]) / w * .5 + .5) * this.w, (.5 - (m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13]) / w * .5) * this.h, w]; }

  // ---- the clock
  size() {
    const c = this.canvas, w = c.clientWidth || 1, h = c.clientHeight || 1, k = Math.min(devicePixelRatio || 1, this.density) * this.sharp, W = Math.round(w * k), H = Math.round(h * k);
    if (c.width !== W || c.height !== H) { c.width = W; c.height = H; this.dirty = true; }
    if (this.w !== w || this.h !== h) { this.w = w; this.h = h; this.gather(); this.dirty = true; }
  }
  start() { if (this.running) return; this.running = true; this.last = 0; const f = now => { if (!this.running) return; this.raf = requestAnimationFrame(f); this.tick(now); }; this.raf = requestAnimationFrame(f); }
  stop() { this.running = false; cancelAnimationFrame(this.raf); }
  wake() { this.awake = this.time + 2.5; }
  get busy() { return this.heroes.length > 0 || this.time < (this.awake ?? 3) || !this.cam.x.resting || !this.cam.horizon.resting || !this.slide.resting; }
  tick(now) {
    if (this.lost) return; const ms = this.last ? now - this.last : 34;
    if (this.still) { this.last = now; this.size(); this.onframe?.(this); if (this.dirty) { this.settle(); this.draw(); this.dirty = false; } return; }
    if (!this.busy && ms < 30) return;                       // quiet: thirty pictures a second are enough
    this.last = now; this.size();
    if (ms < 200) { this.slow = mix(this.slow, ms > 26 && this.busy ? 1 : 0, .03); if (this.slow > .7 && this.sharp > .5) { this.sharp = Math.max(.5, this.sharp - .17); this.slow = .2; } }
    this.step(Math.min(ms / 1000, .05)); this.draw(); this.dirty = false; this.onframe?.(this);
  }
  /** Without movement: everything is simply in its place. */
  settle() {
    for (const f of [...Object.values(this.cam), this.slide, this.hourNow]) f.jump(f.to); this.tiltX.jump(0); this.tiltY.jump(0); this.light = skyAt(this.files.sky, this.hourNow.x); this.look();
    if (!this.settled) { this.settled = true; for (let i = 0; i < 160; i++) this.flock.step(.05); }
    this.spots(); for (const b of this.flock.birds) if (b.spot) { b.mode = REST; b.wait = 0; b.p = [...b.spot.p]; b.q = b.spot.q; b.scale = b.spot.size; b.rest = 1; b.flap = 0; } b_near(this.flock.birds);
  }
  step(dt) {
    this.time += dt; for (const f of [...Object.values(this.cam), this.tiltX, this.tiltY, this.slide, this.hourNow]) f.step(dt);
    if (!this.skyFor || Math.abs(this.skyFor - this.hourNow.x) > .002) { this.skyFor = this.hourNow.x; this.light = skyAt(this.files.sky, this.hourNow.x); }
    this.look(); this.spots(); this.flock.step(dt); for (const h of [...this.heroes]) this.heroStep(h, dt);
  }
  spots() {
    for (const b of this.flock.birds) if (b.spot) { const s = b.spot, k = s.px / this.h * Math.tan(this.fov / 2) * 2 * REACH; s.size = k * .62; s.p = this.at(s.x, s.y - s.px * .02, REACH); const a = s.turn, c = Math.cos(a), n = Math.sin(a), R = this.right, B = this.back; s.q = qBasis([0, 1, 2].map(i => R[i] * c + B[i] * n), this.up, [0, 1, 2].map(i => -R[i] * n + B[i] * c)); }
  }
  draw() {
    const gl = this.gl, L = this.light, c = this.canvas; gl.viewport(0, 0, c.width, c.height); gl.clear(gl.DEPTH_BUFFER_BIT);
    const use = ({ p, u }) => { gl.useProgram(p); gl.uniformMatrix4fv(u.uView, false, this.m); gl.uniform3fv(u.uEye, this.eye); gl.uniform3fv(u.uSunDir, this.sun); for (const n of ['zenith', 'mid', 'horizon', 'haze', 'far', 'near', 'light', 'ambient']) { const k = 'u' + n[0].toUpperCase() + n.slice(1); if (u[k]) gl.uniform3fv(u[k], L[n]); } gl.uniform1f(u.uGlow, L.glow); gl.uniform1f(u.uMoon, L.moon); gl.uniform1f(u.uTime, this.time); gl.uniform1f(u.uGrain, .022); return u; };
    gl.disable(gl.DEPTH_TEST); gl.bindVertexArray(this.empty); gl.uniformMatrix4fv(use(this.sky).uUnview, false, this.un); gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.enable(gl.DEPTH_TEST); gl.bindVertexArray(this.landVao); use(this.ridge); gl.drawArrays(gl.TRIANGLES, 0, this.landCount);
    const B = this.flock.birds, D = this.data; const pages = []; let n = 0;
    for (const b of B) { if (b.hidden) continue; if (b.fold < 1) { pages.push(b); continue; } this.put(D, n++, b); if (n >= this.MAX) break; }
    gl.bindVertexArray(this.birdVao); gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer); const u = use(this.bird);
    gl.uniform2fv(u.uHinge, this.files.bird.hinge); gl.uniform2fv(u.uTip, this.files.bird.tip); gl.uniform3fv(u.uSheetInk, this.sheetInk); gl.uniform2f(u.uCard, 0, 0);
    if (n) { gl.bufferSubData(gl.ARRAY_BUFFER, 0, D, 0, n * 16); gl.drawArraysInstanced(gl.TRIANGLES, 0, this.birdCount, n); }
    for (const page of pages) { this.put(D, 0, page); gl.uniform2f(u.uCard, ...(page.card ?? [0, 0])); gl.bufferSubData(gl.ARRAY_BUFFER, 0, D, 0, 16); gl.drawArraysInstanced(gl.TRIANGLES, 0, this.birdCount, 1); }
  }
  put(D, n, b) {
    const o = n * 16, near = b.near, k = near > 0 ? near * .45 : 0; // the searched ones come towards the eye
    D[o] = mix(b.p[0], this.eye[0] - this.back[0] * 13, k); D[o + 1] = mix(b.p[1], this.eye[1] - this.back[1] * 13 + 1.6, k); D[o + 2] = mix(b.p[2], this.eye[2] - this.back[2] * 13, k);
    D[o + 3] = b.scale; D.set(b.q, o + 4); D[o + 8] = b.fold; D[o + 9] = b.flap; D[o + 10] = b.tip; D[o + 11] = b.rest;
    D.set(this.papers[b.paper % 8], o + 12); D[o + 15] = clamp(b.spot || b.mode === HELD ? 1 : mix(.42, 1, b.presence) + Math.min(near, 0) * .75);
  }
}
const b_near = birds => { for (const b of birds) b.near = b.nearTo; };
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];

/** Corner by corner: place on the square (2), wing, place on the bird (3), distance to the three edges. */
export function birdMesh(j) {
  const out = [];
  for (const side of [1, -1]) for (const f of j.facets) {
    let c = [...f].map(n => j.points[n]); const s = c.map(p => p.sheet), area = (s[1][0] - s[0][0]) * (s[2][1] - s[0][1]) - (s[2][0] - s[0][0]) * (s[1][1] - s[0][1]);
    if (area * side > 0) c = [c[0], c[2], c[1]];                                   // seen from the coloured side, always the same way round
    c.forEach((p, i) => out.push(p.sheet[0] * side, p.sheet[1], p.wing, p.bird[0] === 0 ? side * 1e-6 : p.bird[0] * side, p.bird[1], p.bird[2], +(i === 0), +(i === 1), +(i === 2)));
  }
  return new Float32Array(out);
}

/** Mountains of folded paper: a crest line and three rows of creases below it. */
export function ridgeMesh() {
  const out = [];
  RIDGES.forEach((R, k) => {
    const rnd = seeded(90 + k * 17), half = R.z * 1.25 + 26, n = Math.ceil(half * 2 / R.step), back = k / (RIDGES.length - 1), rows = 4;
    const crest = x => { const a = x / R.z * 6.2 + k * 2.4; const h = .5 + .28 * Math.sin(a) + .2 * Math.sin(a * 2.3 + 1.3 + k) + .1 * Math.sin(a * 4.9 + k * 3); return mix(R.low, R.high, clamp(h, -.05, 1.1)); };
    const P = Array.from({ length: rows }, (_, r) => Array.from({ length: n + 1 }, (_, i) => {
      const x = -half + (i + (r % 2) * .5 + (rnd() - .5) * .62) * R.step, top = crest(x) + (rnd() - .35) * (R.high - R.low) * .2 * (r === 0), d = r / (rows - 1);
      return [x, top - R.deep * d * (.75 + rnd() * .5) - (r === rows - 1 ? 30 : 0), -R.z + d * R.step * 1.1 + (rnd() - .5) * R.step * .9 * (r > 0), d];
    }));
    const tri = (a, b, c) => { const u = b.map((x, i) => x - a[i]), v = c.map((x, i) => x - a[i]); let N = cross(u, v); const l = len(...N) || 1; N = N.map(x => x / l); if (N[2] < 0) N = N.map(x => -x); const s = rnd() - .5; for (const p of [a, b, c]) out.push(p[0], p[1], p[2], ...N, s, back, p[3], 0); };
    for (let r = 0; r < rows - 1; r++) for (let i = 0; i < n; i++) { const a = P[r][i], b = P[r][i + 1], c = P[r + 1][i], d = P[r + 1][i + 1]; if (r % 2) { tri(a, b, d); tri(a, d, c); } else { tri(a, b, c); tri(b, d, c); } }
  });
  // far ones first
  const per = [], F = new Float32Array(out), size = 30; for (let i = 0; i < F.length; i += size) per.push(F.subarray(i, i + size)); per.sort((a, b) => a[2] - b[2]);
  const S = new Float32Array(F.length); per.forEach((p, i) => S.set(p, i * size)); return S;
}
