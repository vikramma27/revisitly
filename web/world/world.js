// The world behind Revisitly: one landscape, one camera that never cuts, one bird for each saved thing.
// WebGL 2, no libraries. The Android app draws the same world from the same three files (bird.json, sky.json, world.glsl).
import { clamp, mix, smooth, easeInOut, TAU, seeded, Follow, len, qMix, qMul, qAxis, qBasis, qFly, skyAt, rgb } from './math.js';
import { Flock, Bird, FLY, LAND, REST, HELD } from './flock.js';

/** The land is the time that lies ahead: five ridges of folded paper. line: where the ridge begins as seen from the eye, rise: how high its peaks go (both per metre of distance). */
export const RIDGES = [{ z: 15, line: -.085, rise: .075, name: 'tomorrow' }, { z: 25, line: -.052, rise: .088, name: 'this week' }, { z: 41, line: -.012, rise: .094, name: 'this month' }, { z: 66, line: .03, rise: .102, name: 'this season' }, { z: 104, line: .07, rise: .118, name: 'later' }];
const EYE = 3.4;
/** Where the camera stands on each page. horizon: how far down the picture the horizon lies (0 top, 1 bottom). */
export const PLACES = {
  dawn:    { eye: [0, 3.6, 5],     yaw: 0,    horizon: .66 },
  today:   { eye: [0, 3.9, -1],    yaw: 0,    horizon: .24 },
  library: { eye: [4.5, 4.4, -2],  yaw: -.10, horizon: .25 },
  topic:   { eye: [-4, 5, -4],     yaw: .10,  horizon: .24 },
  item:    { eye: [-6, 6, -6],     yaw: .15,  horizon: .22 },
  search:  { eye: [1, 5.4, -3],    yaw: .02,  horizon: .27 },
  you:     { eye: [-3, 6.6, 1],    yaw: .06,  horizon: .30 },
  above:   { eye: [0, 9.8, 2],     yaw: 0,    horizon: .33 },
};
const FAR = 400, REACH = 9; // REACH: how far from the eye birds sit and pages unfold

export async function loadWorld(base) {
  const [bird, sky, glsl] = await Promise.all([fetch(base + 'bird.json').then(r => r.json()), fetch(base + 'sky.json').then(r => r.json()), fetch(base + 'world.glsl').then(r => r.text())]);
  return { bird, sky, glsl };
}
export function programs(gl, glsl) {
  const parts = Object.fromEntries(glsl.split(/^\/\/@ /m).slice(1).map(s => { const n = s.indexOf('\n'); return [s.slice(0, n).trim(), s.slice(n + 1)]; }));
  return name => {
    const p = gl.createProgram();
    for (const [kind, ext] of [[gl.VERTEX_SHADER, 'vert'], [gl.FRAGMENT_SHADER, 'frag']]) { const s = gl.createShader(kind); gl.shaderSource(s, parts.common + parts[`${name}.${ext}`]); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS) && !gl.isContextLost()) throw new Error(name + '.' + ext + ': ' + gl.getShaderInfoLog(s)); gl.attachShader(p, s); }
    gl.linkProgram(p); const u = {}; for (let i = 0, n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i < n; i++) { const a = gl.getActiveUniform(p, i); u[a.name] = gl.getUniformLocation(p, a.name); }
    return { p, u };
  };
}
const STRIDE = 18, MAX = 900;
/** Draws paper birds and the pages they are made of. The world has one, the layer in front of the pages another. A bird that is one of `many` shares its `print` with others and is drawn together with them, also while it is an open sheet. */
class Birds {
  constructor(gl, make, files, layers, size) {
    this.gl = gl; this.files = files; this.bird = make('bird'); const mesh = birdMesh(files.bird); this.count = mesh.length / 9;
    this.vao = gl.createVertexArray(); gl.bindVertexArray(this.vao); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, mesh, gl.STATIC_DRAW);
    [[0, 3, 0], [1, 3, 12], [2, 3, 24]].forEach(([i, n, o]) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, 36, o); });
    this.data = new Float32Array(MAX * STRIDE); this.buffer = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer); gl.bufferData(gl.ARRAY_BUFFER, this.data.byteLength, gl.DYNAMIC_DRAW);
    [[3, 4, 0], [4, 4, 4], [5, 4, 8], [6, 4, 12], [7, 2, 16]].forEach(([i, n, o]) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, STRIDE * 4, o * 4); gl.vertexAttribDivisor(i, 1); }); gl.bindVertexArray(null);
    // Prints: what is on the paper. A few layers, the one used longest ago gives way.
    this.size = size; this.slots = Array.from({ length: layers }, () => ({ id: null, sign: '', used: 0 })); this.tick = 0; this.tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); gl.texStorage3D(gl.TEXTURE_2D_ARRAY, Math.floor(Math.log2(size)) + 1, gl.RGBA8, size, size, layers);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE); const any = gl.getExtension('EXT_texture_filter_anisotropic'); if (any) gl.texParameterf(gl.TEXTURE_2D_ARRAY, any.TEXTURE_MAX_ANISOTROPY_EXT, 4);
  }
  /** Which layer holds the print of this thing. Loads it when it is not there; -1 while there is none. A print that was seen a moment ago is never pushed out, or many birds would do that to each other all the time. */
  layer(id, printer, long = 0, must = false) {
    const s = this.slots.find(s => s.id === id); this.tick++; if (s) { s.used = this.tick; s.round = this.round; return s.ready ? this.slots.indexOf(s) : -1; } if (!printer) return -1;
    const free = this.slots.reduce((a, b) => b.used < a.used ? b : a); if (free.id && !must && (free.round ?? -9) > this.round - 3) return -1; free.round = this.round; free.id = id; free.used = this.tick; free.ready = false;
    const got = printer(id, this.size, long); const lay = c => { if (free.id !== id) return; if (!c) { free.none = true; return; } this.lay(this.slots.indexOf(free), c); free.ready = true; }; got?.then ? got.then(lay, () => {}) : lay(got); return free.ready ? this.slots.indexOf(free) : -1;
  }
  lay(k, c) { const gl = this.gl; gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false); gl.texSubImage3D(gl.TEXTURE_2D_ARRAY, 0, 0, 0, k, this.size, this.size, 1, gl.RGBA, gl.UNSIGNED_BYTE, c); gl.generateMipmap(gl.TEXTURE_2D_ARRAY); }
  /** A thing looks different now (its picture has come, its title was changed). */
  forget(id) { for (const s of this.slots) if (s.id === id) { s.id = null; s.used = 0; s.ready = false; } }
  draw(list, set, w, printer) {
    const gl = this.gl, { u, p } = this.bird, D = this.data, pages = []; let n = 0; if (!list.length) return; this.round = (this.round ?? 0) + 1; gl.bindVertexArray(this.vao); gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer); set(this.bird); gl.useProgram(p);
    gl.activeTexture(gl.TEXTURE0); gl.uniform1i(u.uPrints, 0); gl.uniform1f(u.uFace, 1); gl.uniform2fv(u.uHinge, this.files.bird.hinge); gl.uniform2fv(u.uTip, this.files.bird.tip); gl.uniform3fv(u.uSheetInk, w.sheetInk); gl.uniform4f(u.uFlap, 0, 0, 0, 0); gl.uniform4f(u.uPlane, 0, 0, 0, 0); gl.uniform3fv(u.uBack, w.back);
    for (const b of list) { if (b.hidden) continue; if (b.fold < 1 && !b.many) { pages.push(b); continue; } w.put(D, n++, b, b.many ? b.print ? this.layer(b.print, printer) : -1 : this.wants(b, w) ? this.layer(b.id, printer, b.long) : -1); if (n >= MAX) break; }
    gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); if (n) { gl.bufferSubData(gl.ARRAY_BUFFER, 0, D, 0, n * STRIDE); gl.drawArraysInstanced(gl.TRIANGLES, 0, this.count, n); }
    for (const b of pages) { const k = this.layer(b.id, printer, b.long, true); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); w.put(D, 0, b, k); gl.uniform4f(u.uFlap, ...(b.flap4 ?? [0, 0, 0, 0])); gl.bufferSubData(gl.ARRAY_BUFFER, 0, D, 0, STRIDE); gl.drawArraysInstanced(gl.TRIANGLES, 0, this.count, 1); }
    return pages;
  }
  wants(b, w) { return b.spot || b.mode === HELD || b.near > .3 || (b.p[2] - w.eye[2]) > -22; }
  /** The shadow a page and its bird throw on the page behind them. */
  shadow(list, set, w) {
    const gl = this.gl, { u, p } = this.bird, D = this.data; gl.bindVertexArray(this.vao); gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer); set(this.bird); gl.useProgram(p); gl.uniform2fv(u.uHinge, this.files.bird.hinge); gl.uniform2fv(u.uTip, this.files.bird.tip); gl.uniform3fv(u.uBack, w.back);
    for (const b of list) { if (b.hidden || !(b.shade > .01)) continue; w.put(D, 0, b, -1); D[15] = b.shade; gl.uniform4f(u.uFlap, ...(b.flap4 ?? [0, 0, 0, 0])); gl.bufferSubData(gl.ARRAY_BUFFER, 0, D, 0, STRIDE); for (let k = 0; k < 7; k++) { gl.uniform4f(u.uPlane, REACH * 1.012, .05 + k * .03 + (k % 2) * .02, -.24 - k * .035 + (k % 3) * .02, .028); gl.drawArraysInstanced(gl.TRIANGLES, 0, this.count, 1); } }
  }
}

export class World {
  /** front: a second, clear canvas over the pages. Only what is being folded or unfolded is drawn there. */
  constructor(canvas, files, { still = false, places = PLACES, density = 2, seed = 7, front = null } = {}) {
    this.canvas = canvas; this.front = front; this.printer = null; this.call = -1; this.lit = new Float32Array(5); /* the paper that lies under a bird being folded, { x, y, w, h } or nothing: only there it throws a shadow */ this.under = null; this.patience = 14; this.files = files; this.places = places; this.density = density; this.still = still;
    const gl = this.gl = canvas.getContext('webgl2', { antialias: true, alpha: false, powerPreference: 'low-power' });
    if (!gl) throw new Error('no webgl2');
    this.rnd = seeded(seed); this.flock = new Flock(seeded(seed + 1)); this.time = 0;
    const p = places.today ?? Object.values(places)[0];
    this.cam = { x: new Follow(p.eye[0], 2.3), y: new Follow(p.eye[1], 2.3), z: new Follow(p.eye[2], 2.3), yaw: new Follow(p.yaw, 2.3), horizon: new Follow(p.horizon, 2.6), zoom: new Follow(1, 2.3), roll: new Follow(0, 4) }; /* what else stands in the land: drawn after the mountains, before the birds */ this.scenery = null;
    this.tiltX = new Follow(0, 4); this.tiltY = new Follow(0, 4); this.slide = new Follow(0, 9); this.sunk = new Follow(0, 5);
    this.place = p; this.hour = 12; this.hourNow = new Follow(12, 1.6); this.light = skyAt(files.sky, 12);
    this.heroes = []; this.offset = 0; this.onframe = null; this.running = false; this.dirty = true; this.slow = 0; this.sharp = 1;
    this.build(); canvas.addEventListener('webglcontextlost', e => { e.preventDefault(); this.lost = true; }); canvas.addEventListener('webglcontextrestored', () => { this.lost = false; this.build(); this.dirty = true; });
    front?.addEventListener('webglcontextlost', e => { e.preventDefault(); this.frontLost = true; for (const h of [...this.heroes]) h.done(); }); front?.addEventListener('webglcontextrestored', () => { this.frontLost = false; this.buildFront(); });
  }

  // ---- drawing things that never change
  build() {
    const gl = this.gl, make = programs(gl, this.files.glsl); this.sky = make('sky'); this.ridge = make('ridge'); this.birds = new Birds(gl, make, this.files, 20, 256);
    this.empty = gl.createVertexArray();
    // The land: folded paper, five sheets deep.
    const land = ridgeMesh(); this.landCount = land.length / 10;
    this.landVao = gl.createVertexArray(); gl.bindVertexArray(this.landVao); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, land, gl.STATIC_DRAW);
    [[0, 3, 0], [1, 4, 12], [2, 3, 28]].forEach(([i, n, o]) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, 40, o); });
    this.own = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, this.own); gl.bufferData(gl.ARRAY_BUFFER, this.landCount * 4, gl.DYNAMIC_DRAW); gl.enableVertexAttribArray(3); gl.vertexAttribPointer(3, 4, gl.UNSIGNED_BYTE, true, 4, 0); this.pleats = pleatOrder(land); this.mine = null; this.setMine(this.roots ?? []);
    gl.bindVertexArray(null); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); gl.disable(gl.CULL_FACE); this.buildFront();
    this.papers = this.files.sky.papers.map(p => rgb(p.sheet)); this.sheetInk = [.99, .99, .98];
  }

  buildFront() { if (!this.front) return; const gl = this.frontGl = this.front.getContext('webgl2', { antialias: true, alpha: true, premultipliedAlpha: true, powerPreference: 'low-power' }); if (!gl) { this.front = null; return; } this.frontBirds = new Birds(gl, programs(gl, this.files.glsl), this.files, 6, 1024); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL); }
  /** A thing looks different now: its print is made anew. */
  forget(id) { this.birds.forget(id); this.frontBirds?.forget(id); this.dirty = true; }

  /** What is known well colours one fold of the mountains each: [[paper, how deep], ...]. Written once, it costs nothing afterwards. */
  setMine(list) {
    this.roots = list; const key = list.join(';'), gl = this.gl; if (this.lost || key === this.mine) return; this.mine = key; const out = new Uint8Array(this.landCount * 4).fill(255);
    list.slice(-this.pleats.length).forEach(([paper, deep], k) => { const c = this.papers?.[paper] ?? rgb(this.files.sky.papers[paper].sheet), at = this.pleats[k]; for (let v = at; v < at + 6; v++) out.set([c[0] * 255, c[1] * 255, c[2] * 255, 255 - deep * 255], v * 4); });
    gl.bindBuffer(gl.ARRAY_BUFFER, this.own); gl.bufferSubData(gl.ARRAY_BUFFER, 0, out); this.dirty = true;
  }

  // ---- what the app tells the world
  get aspect() { return this.w / this.h || .5; }
  get fov() { return (this.aspect < 1 ? .86 : .66) / this.cam.zoom.x; }
  /** The day runs forward to that hour, not back through the night; only a small step may go back. either: whichever way is shorter. */
  /** One whole day passes, from this hour to the same hour. */
  wholeDay() { if (this.still) return; this.hourNow.to += 24; this.hourNow.speed = 1.3; this.dirty = true; }
  setHour(h, now, either) { if (now || this.still) { this.hourNow.jump(h); } else { const d = (((h - this.hourNow.to) % 24) + 24) % 24; this.hourNow.to += d > (either ? 12 : 20) ? d - 24 : d; if (!either) this.hourNow.speed = Math.abs(this.hourNow.to - this.hourNow.x) > 3 ? 2.6 : 1.6; } this.dirty = true; }
  /** clear: down to there (px) words stand in the sky; the mountains begin below them. floor: where a bar begins (px); the nearest ridge stands free above it. */
  go(name, { now = false, speed = 2.3, clear = 0, floor = 0 } = {}) {
    let p = this.places[name] ?? this.place; const c = this.cam, half = this.h / 2 / Math.tan((this.aspect < 1 ? .86 : .66) / (p.zoom ?? 1) / 2), near = RIDGES[0]; this.here = name; this.clear = clear; this.floor = floor;
    const top = y => Math.max(...RIDGES.map(R => (EYE + R.z * (R.line + R.rise) - y) / (R.z + p.eye[2]))), at = y => clear ? Math.max(p.horizon, Math.min(.66, (clear + top(y) * half) / this.h)) : p.horizon;
    let y = p.eye[1]; if (floor) while (y > 6.4 && at(y) * this.h + (y - EYE - near.z * (near.line + .6 * near.rise)) / (near.z + p.eye[2]) * half > floor - this.h * .15) y -= .1; // the eye sinks until the nearest ridge stands free above the bar
    const horizon = at(y); if (y !== p.eye[1]) p = { ...p, eye: [p.eye[0], y, p.eye[2]] }; this.place = p; this.flock.eye = p.eye; this.flock.roof = clear ? Math.max(.12, (horizon * this.h - clear) / half) : 9;
    for (const [f, v] of [[c.x, p.eye[0]], [c.y, p.eye[1]], [c.z, p.eye[2]], [c.yaw, p.yaw], [c.horizon, horizon], [c.zoom, p.zoom ?? 1]]) { f.speed = speed; now || this.still ? f.jump(v) : f.to = v; }
    this.level = horizon; this.gather(); this.dirty = true; this.stir(); if (this.sitting) this.roost(); if (!now) this.wake();
  }
  /** On the way from here to another place: u from 0 (here) to 1 (there). */
  lean(name, u) { const a = this.place, b = this.places[name], c = this.cam; if (!b || this.still) return; for (const [f, v] of [[c.x, mix(a.eye[0], b.eye[0], u)], [c.y, mix(a.eye[1], b.eye[1], u)], [c.z, mix(a.eye[2], b.eye[2], u)], [c.horizon, mix(this.level ?? a.horizon, b.horizon, u)]]) { f.speed = 9; f.to = v; } this.stir(); this.wake(.6); }
  /** Every ridge has its own flock above it: the near ones are large and few, the far ones a mist of small wings. */
  gather() {
    const half = Math.tan((this.aspect < 1 ? .86 : .66) / 2) * this.aspect; this.flock.centres = RIDGES.map((R, k) => { const x = [.42, -.36, .34, -.3, .2][k] * half * R.z + this.offset * half * 2 * R.z; return [x, EYE + R.z * (R.line + R.rise * [1.25, 1.3, 1.25, 1.2, 1.15][k]), -R.z + 1.5]; });
    this.flock.spreads = RIDGES.map(R => Math.max(1.5, half * R.z * .42)); this.flock.spread = this.flock.spreads[1];
  }
  /** Where a ridge can be spoken of: a place on its slope, in pixels. */
  sign(k, at) { if (!this.m) this.look(); const R = RIDGES[k], tan = Math.tan(this.fov / 2), d = R.z + this.eye[2], x = this.eye[0] + ((at * 2 - 1) * tan * this.aspect) * d - Math.sin(this.cam.yaw.x) * d, y = crestAt(k, x); const p = this.project([x, y, -R.z]); return p && { x: p[0], y: p[1] }; }
  /** One bird for each: { id, paper, presence, group }. New ones join from far away, missing ones leave. */
  setBirds(list, { from } = {}) {
    const old = new Map(this.flock.birds.map(b => [b.id, b])), max = this.max ?? 420, rnd = this.rnd;
    this.flock.birds = list.slice(0, max).map(it => {
      let b = old.get(it.id);
      if (!b) { b = new Bird(it.id, it.paper, rnd); const g = (it.group ?? 0) % this.flock.centres.length, c = this.flock.centres[g], s = this.flock.spreads[g]; const k = from ?? .5; b.p = [c[0] + (rnd() - .5) * s * 3 * k, c[1] + (rnd() - .3) * s * k, c[2] + (rnd() - .5) * s * 3 * k]; b.v = [(rnd() - .5) * 6, 0, (rnd() - .5) * 6]; }
      b.paper = it.paper; b.presence = it.presence ?? 1; b.group = it.group ?? 0; return b;
    });
    for (const h of this.heroes) if (!this.flock.birds.includes(h.bird)) this.flock.birds.push(h.bird);
    this.dirty = true;
  }
  /** Birds that have come back sit down at these places of the screen: [{ id, x, y, size (px) }]. All others fly. */
  perch(list) {
    const sign = this.still ? list.map(s => s.id + (s.x | 0) + ',' + (s.y | 0)).join() : ''; if (this.still && sign === this.sat && !this.dirty) return; this.sat = sign;
    const want = new Map(list.map((s, i) => [s.id, { ...s, i }])); let moved = false;
    for (const b of this.flock.birds) {
      const s = want.get(b.id);
      if (s && b.mode !== HELD) {
        const turn = (s.i % 2 ? 1 : -1) * (1.05 + (s.i * .37 % .5));
        const o = b.spot; if (!o || Math.abs(o.x - s.x) > .3 || Math.abs(o.y - s.y) > .3 || o.px !== (s.size ?? 62)) moved = true;
        b.roost = null; if (!b.spot) { b.mode = LAND; b.wait = this.still ? 0 : s.i * .28; }
        b.spot = { ...b.spot, x: s.x, y: s.y, px: s.size ?? 62, turn, p: b.spot?.p ?? [0, 0, 0], q: b.spot?.q ?? [0, 0, 0, 1], size: b.spot?.size ?? .5 };
      } else if (!s && b.spot && b.mode !== HELD) { moved = true; b.spot = null; b.mode = FLY; b.v = [(this.rnd() - .5) * 5, 5.5, -5]; }
    }
    if (moved || this.still) this.dirty = true;
  }
  /** Search: the ones that match come close, the others drift back. null: nothing is searched. */
  focus(ids) { this.stir(); const s = ids && new Set(ids); for (const b of this.flock.birds) b.nearTo = !s ? 0 : s.has(b.id) ? 1 : -1; this.dirty = true; }
  startle(x, y, r = 7) { this.stir(); this.flock.scare = { p: this.at(x, y, 27), r, left: .8 }; }
  /** Somebody has the sun in the hand, on the dial of the hour: the one in the sky is down behind the ridges meanwhile. */
  set sunDown(on) { this.sunk.to = on ? 1 : 0; this.dirty = true; this.wake(2); }
  tilt(x, y) { this.tiltX.to = clamp(x, -1, 1); this.tiltY.to = clamp(y, -1, 1); }
  scroll(px) { this.slide.to = px; this.dirty = true; }
  /** Everybody sits down on the ridge of their return: { map: id → [ridge, 0 to 1 across], px: how large on each ridge }. null: they are free again. */
  sitDown(seats) {
    if (seats) { this.sitting = seats; this.roost(); this.wake(.5); return; } if (!this.sitting) return; this.sitting = null; this.roosting = true; this.stir();
    if (this.still) for (const b of this.flock.birds) if (b.roost) { b.roost = null; b.mode = FLY; b.scale = b.size; b.rest = 0; }
  }
  /** This one is spoken of: it grows a little, and its ridge is lit. */
  point(id) { const was = this.pointed; if (was?.roost && was.sat) was.roost.size = was.sat; const b = this.pointed = id ? this.flock.birds.find(b => b.id === id) : null; if (b?.roost) { b.sat = b.roost.size; b.roost.size *= 1.55; if (this.still) b.scale = b.roost.size; } if (this.still && was && was !== b && was.roost) was.scale = was.sat; this.call = b ? b.group % 5 : -1; this.asleep = false; this.dirty = true; this.wake(.7); }
  /** Where it is on the screen, and how large (px). */
  where(id) { const b = this.flock.birds.find(b => b.id === id), s = b && this.project(b.p); return s ? { x: s[0], y: s[1], r: b.scale / s[2] / Math.tan(this.fov / 2) * this.h / 2 } : null; }
  /** A place on the crest of ridge k that no nearer mountain hides, as near to `at` (0 to 1 across) as there is one. */
  seat(k, at) {
    const P = this.place, tan = Math.tan((this.aspect < 1 ? .86 : .66) / (P.zoom ?? 1) / 2) * this.aspect, d = RIDGES[k].z + P.eye[2], [ex, ey, ez] = P.eye; let first;
    for (const o of [0, .012, -.012, .026, -.026, .044, -.044, .066, -.066]) { const x = ex + ((at + o) * 2 - 1) * tan * d - Math.sin(P.yaw) * d, [y, z] = crest(k, x); first ??= [x, y, z]; let free = true; for (let j = 0; j < k && free; j++) { const u = (RIDGES[j].z + ez) / d; free = crestAt(j, ex + (x - ex) * u) < ey + (y - ey) * u; } if (free) return [x, y, z]; } return first;
  }
  /** Which bird is under the finger. */
  pick(x, y, reach = 34) { let best = null, d = reach; for (const b of this.flock.birds) { const s = this.project(b.p); if (!s) continue; const r = Math.hypot(s[0] - x, s[1] - y) - (b.spot ? 14 : 0); if (r < d) { d = r; best = b; } } return best?.id ?? null; }

  // ---- the page that becomes a bird, and the bird that becomes a page
  /** Folds the page at `rect` (px) into the bird `id` and lets it go. Resolves when the bird is free. how: 'drop' (it was gone), 'waver' (hazy), 'soar' (clear), 'off'. onstep(k): crease k is being made, 6: the first wing beat. */
  fold(rect, id, o = {}) { return this.act('fold', rect, id, o); }
  /** The bird `id` comes and unfolds into a page exactly at `rect`. Resolves when the page lies flat. */
  unfold(id, rect, o = {}) { return this.act('unfold', rect, id, o); }
  /** A finger folds the page: to(k, x, y): 0 lies flat, 1 is a bird, pulled so many px. go(how): lets it fly. back(): smooths it out again. */
  grab(rect, id, o = {}) {
    if (this.still || this.lost) return null; const end = this.act('fold', rect, id, { ...o, held: 0, off: [0, 0], pull: [0, 0] }), h = this.heroes.at(-1); if (h?.bird.id !== id) return null;
    return { to: (k, x, y) => { h.held = clamp(k); h.pull = [x, y]; this.wake(); }, go: how => { h.how = how; h.held = null; h.rate = 1.3; this.wake(); return end; }, back: () => { h.held = 0; h.pull = [0, 0]; h.home = true; this.wake(); return end; } };
  }
  act(kind, rect, id, o) {
    const b = this.flock.birds.find(b => b.id === id); if (!b || this.lost) return Promise.resolve(); this.heroes.find(h => h.bird === b)?.done();
    if (this.still) { if (kind === 'fold') { b.mode = FLY; b.spot = null; b.hidden = false; b.fold = 1; } this.dirty = true; return Promise.resolve(); }
    this.frontBirds?.forget(id); const from = { p: [...b.p], q: [...b.q], s: b.scale, rest: b.rest }; b.mode = HELD; b.spot = b.roost = null; const f = this.cardPose(rect).flap; b.long = this.front ? f[1] || -f[0] : 0; b.hidden = false;
    return new Promise(ok => { const h = { kind, rect, bird: b, t: 0, from, rate: 1, crease: -1, ...o, done: () => { if (!this.heroes.includes(h)) return; this.heroes = this.heroes.filter(x => x !== h); b.shade = 0; b.flap4 = null; b.long = 0; if (h.kind === 'fold') { b.fold = 1; b.mode = FLY; b.presence = h.presence ?? b.presence; } else { b.fold = 0; b.scale = this.cardPose(rect).s; b.hidden = true; } ok(); } }; this.heroes.push(h); this.wake(); });
  }
  /** The end of a visit: these birds rise, cross the sky side by side, and come down on the ridges of their days. x, y: where they cross (px). onland(ridge): the first one is there. */
  parade(ids, x, y, onland) {
    const list = ids.map(id => this.flock.birds.find(b => b.id === id)).filter(Boolean).slice(0, 12), D = 14, u = this.w * .13, seen = new Set(); if (this.still || !list.length) { for (const b of list) if (!seen.has(b.group)) { seen.add(b.group); onland?.(b.group); } return; }
    const all = list.map((b, k) => { const row = Math.ceil(k / 2), side = k % 2 ? 1 : -1, dx = -row * Math.min(74, this.w * .13), dy = side * row * Math.min(22, this.h * .024) + row * 3, c = this.flock.centres[b.group % this.flock.centres.length]; b.mode = HELD; b.hidden = false; b.fold = 1; b.spot = b.roost = null; b.rest = 0; return { b, t: -row * .05, from: [...b.p], size: b.scale, a: [x - 2 * u + dx, y + 26 + dy], z: [x + 2 * u + dx, y - 10 + dy], to: [c[0], c[1], c[2]] }; });
    const curve = (p, q, r, s, t) => p.map((_, i) => .5 * (2 * q[i] + (r[i] - p[i]) * t + (2 * p[i] - 5 * q[i] + 4 * r[i] - s[i]) * t * t + (3 * q[i] - p[i] - 3 * r[i] + s[i]) * t ** 3)); let left = all.length;
    const way = (o, t) => { const A = this.at(...o.a, D), Z = this.at(...o.z, D), low = o.from.map((v, i) => 2 * v - A[i]), end = o.to.map((v, i) => 2 * v - Z[i]); return t < 1 ? curve(low, o.from, A, Z, t) : t < 2 ? curve(o.from, A, Z, o.to, t - 1) : curve(A, Z, o.to, end, t - 2); };
    this.actor = dt => { for (const o of all) { if (o.done) continue; o.t += dt; const t = clamp(o.t / 1.15, 0, 3), b = o.b, p = way(o, t), q = way(o, Math.min(t + .03, 3)), s = mix(o.size, .36, smooth(0, 1, t)); b.p = p; if (t < 2.97) b.q = qMix(b.q, qFly(q[0] - p[0], q[1] - p[1], q[2] - p[2], Math.sin(t * 2 + o.a[1]) * .22), 1 - Math.exp(-dt * 7)); b.scale = mix(s, b.size, smooth(2, 3, t)); this.flock.wings(b, dt, t < .9 ? .85 : t < 2.1 ? .5 : .3); if (t >= 2.72 && !seen.has(b.group)) { seen.add(b.group); this.flash(b.group % 5); onland?.(b.group); } if (t >= 3) { o.done = true; b.mode = FLY; b.v = [0, -.5, -2]; if (!--left) this.actor = null; } } this.wake(1); }; this.wake(4);
  }
  /** Somebody touched the screen: what is under way ends quickly. */
  hurry() { this.stir(); for (const h of this.heroes) if (h.kind === 'fold' || h.t > .25) h.rate = 3.4; }
  /** The bird of a page that is not shown any more goes back to its flock. */
  release(id) { const b = this.flock.birds.find(b => b.id === id); if (!b) return; const h = this.heroes.find(h => h.bird === b); if (h) { if (h.kind === 'fold') return; h.done(); } if (b.mode === HELD || b.hidden) { b.fold = 1; b.scale = b.size; b.mode = FLY; b.hidden = false; b.shade = 0; b.flap4 = null; b.long = 0; const c = this.flock.centres[b.group % this.flock.centres.length]; b.p = [...c]; b.v = [0, 1, -1]; } }

  /** The page as a sheet in the world: the square part of it, and how much longer it is than that. */
  cardPose(rect) {
    const m = Math.min(rect.w, rect.h), p = this.at(rect.x + m / 2, rect.y + m / 2, REACH), s = m / this.h * Math.tan(this.fov / 2) * REACH, R = this.right, U = this.up, k = Math.SQRT1_2;
    return { p, q: qBasis(R.map((r, i) => (U[i] - r) * k), this.back, R.map((r, i) => (r + U[i]) * k)), s: s / k, flap: [(rect.w - m) / m * 2, (rect.h - m) / m * 2] };
  }
  /** Seen from the side, its back a little towards us, and how far away one holds it. */
  profile() { const U = this.up, B = this.back; return facing(this.right.map((r, i) => r * .86 - B[i] * .5 + U[i] * .12), [0, 1, 2].map(i => U[i] * .84 + B[i] * .54)); }
  get arm() { return REACH - 1.6; }
  /** How large a bird may be that is folded before the eyes: it never outgrows the window. */
  inHand() { return .35 * Math.min(this.w, this.h * .62) / this.h * 2 * Math.tan(this.fov / 2) * (REACH - 1.6); }
  heroStep(h, dt) {
    if (h.move) return h.move(dt);
    const b = h.bird, c = this.cardPose(h.rect), long = c.flap[0] + c.flap[1] > .02; b.hidden = false;
    if (h.held == null) h.t += dt * h.rate; else { const k = 1 - Math.exp(-dt * (h.home ? 13 : 24)); h.t += (h.held * ((long ? .24 : .06) + .66) - h.t) * k; h.off = h.off.map((v, q) => v + (h.pull[q] - v) * k); if (h.home && h.t < .012) { h.kind = 'unfold'; return h.done(); } }
    if (h.kind === 'fold') { // seconds: 0 the page lifts, .13 its lower part turns behind, .18-.72 six creases, stillness, .84 one deep wing beat, then away
      const t = h.t, T0 = long ? .24 : .06, F = clamp((t - T0) / .58), beat = T0 + .70, fly = beat + .06, len1 = { drop: 1.0, waver: 1.25, soar: 1.05 }[h.how] ?? 1.1, u = clamp((t - fly) / len1), go = u < .5 ? 2 * u * u * .9 + u * .1 : 1 - (2 - 2 * u) ** 2 / 2;
      const crease = t < .02 ? -1 : t < T0 ? 0 : F < .3 ? 1 : F < .5 ? 2 : F < .72 ? 3 : F < 1 ? 4 : t < beat ? 5 : 6; if (crease !== h.crease) { h.crease = crease; h.onstep?.(crease); }
      const end = this.flock.centres[b.group % this.flock.centres.length], held = this.at(h.rect.x + h.rect.w / 2, Math.min(h.rect.y + h.rect.h * .42, this.h * .62), REACH - 1.6), up = easeInOut(clamp(t / (fly * .9)));
      const inPx = 2 * Math.tan(this.fov / 2) * (REACH - 1.6) / this.h, [ox, oy] = h.off ?? [0, 0]; const S = [0, 1, 2].map(i => mix(c.p[i], held[i], up) + (this.right[i] * ox - this.up[i] * oy) * inPx * up); const wave = h.how === 'waver' ? Math.sin(u * 13) * .8 * Math.sin(u * Math.PI) : 0, high = h.how === 'drop' ? -1.3 * Math.sin(clamp(u / .55) * Math.PI) : h.how === 'soar' ? 1.7 * Math.sin(u * Math.PI) : 1.0 * Math.sin(u * Math.PI);
      const at = v => [0, 1, 2].map(i => mix(S[i], end[i], v)); b.p = at(go).map((x, i) => x + this.up[i] * (high * Math.min(1, 1.4 - go * .8)) + this.right[i] * (wave * 1.6 + Math.sin(u * 3.1) * .9 * (1 - go)));
      const dir = [0, 1, 2].map(i => end[i] - S[i] + this.up[i] * (h.how === 'drop' ? -3 : 2) * Math.cos(u * 2.6)), l = len(...dir) || 1;
      // While it is folded it turns to show its profile, then it looks where it flies.
      const R = this.right, U = this.up, B = this.back, side = facing(R.map((r, i) => r * .86 - B[i] * .5 + U[i] * .12), [0, 1, 2].map(i => U[i] * .84 + B[i] * .54)), nose = dir.map(x => x / l), away = qFly(nose[0], nose[1], nose[2], Math.sin(u * 5 + 1) * .4 + wave * .5);
      b.q = qMix(qMix(c.q, side, smooth(.16, .92, F)), away, smooth(0, .3, u)); b.fold = F * .999 + (F >= 1 ? .001 : 0); b.scale = mix(mix(c.s, Math.min(c.s * .62, this.inHand()), smooth(.2, 1, F)), b.size, easeInOut(clamp(u / .8))); b.rest = 0;
      b.flap4 = long ? [...c.flap, turned(clamp(t / .25)), 1] : null; b.shade = t < fly + .5 ? smooth(0, .12, t) * (1 - smooth(.1, .5, u)) : 0;
      const first = clamp((t - beat) / .2); const raised = (h.raise ?? 0) * smooth(.72, 1, F); if (t < beat) { b.flap = .16 + raised; b.tip = -.05 + raised * .3; } else if (first < 1) { b.flap = .16 + raised * (1 - first) + Math.sin(first * TAU) * -1.0; b.tip = Math.sin(first * TAU - .9) * .5; b.phase = 0; b.amp = .8; } else this.flock.wings(b, dt, h.how === 'drop' ? .95 : .72);
      b.v = nose.map(x => x * 6); if (u >= 1) h.done();
    } else {
      const T = 1.02, t = clamp(h.t / T), g = easeInOut(clamp(t / .58)), F = 1 - clamp((t - .30) / .50), f = F; const crease = F >= 1 ? -1 : F > .74 ? 0 : F > .5 ? 1 : F > .3 ? 2 : F > 0 ? 3 : 4; if (crease !== h.crease) { h.crease = crease; h.onstep?.(crease); }
      const arc = Math.sin(g * Math.PI); b.p = [0, 1, 2].map(i => mix(h.from.p[i], c.p[i], g) + this.up[i] * arc * .7 + this.back[i] * arc * .5);
      const R = this.right, U = this.up, B = this.back, side = facing(R.map((r, i) => r * .86 - B[i] * .5 + U[i] * .12), [0, 1, 2].map(i => U[i] * .84 + B[i] * .54));
      b.q = qMix(qMix(h.from.q, side, smooth(.05, .4, t)), c.q, smooth(.36, .9, t)); b.scale = mix(h.from.s, c.s, easeInOut(clamp((t - .06) / .8))); b.fold = Math.min(f, .9999); b.rest = h.from.rest * (1 - smooth(0, .2, t)); b.shade = smooth(.1, .4, t) * (1 - smooth(.9, 1, t));
      b.flap4 = long ? [...c.flap, 1 - turned(clamp((t - .80) / .20)), 1] : null; this.flock.wings(b, dt, .9); const w = 1 - smooth(.2, .4, t); b.flap = mix(.16, b.flap, w); b.tip = mix(-.05, b.tip, w);
      if (t >= 1) { b.fold = 0; h.done(); }
    }
  }

  // ---- the camera
  look() {
    const c = this.cam, tan = Math.tan(this.fov / 2), sl = this.slide.x / (this.h || 1), drift = this.still ? 0 : Math.sin(this.time * .11) * .12;
    const eye = this.eye = [c.x.x + drift + this.tiltX.x * .55, c.y.x + sl * 5 + (this.still ? 0 : Math.sin(this.time * .17) * .06) - this.tiltY.x * .25, c.z.x];
    const hor = c.horizon.x - sl * .55, yaw = c.yaw.x + this.tiltX.x * .025, pitch = -Math.atan((1 - 2 * hor) * tan), cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
    const f = [-sy * cp, sp, -cy * cp], r = this.right = [cy, 0, -sy], u = this.up = [r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]], b = this.back = [-f[0], -f[1], -f[2]];
    if (c.roll.x) { const o = Math.cos(c.roll.x), n = Math.sin(c.roll.x); for (let i = 0; i < 3; i++) { const x = r[i], y = u[i]; r[i] = x * o + y * n; u[i] = y * o - x * n; } } // it leans into a curve
    const A = 1 / (tan * this.aspect), Y = 1 / tan, n = .5, C = -(FAR + n) / (FAR - n), D = -2 * FAR * n / (FAR - n), t = [-(r[0] * eye[0] + r[1] * eye[1] + r[2] * eye[2]), -(u[0] * eye[0] + u[1] * eye[1] + u[2] * eye[2]), -(b[0] * eye[0] + b[1] * eye[1] + b[2] * eye[2])];
    const m = this.m = new Float32Array(16);
    for (let i = 0; i < 3; i++) { m[i * 4] = A * r[i]; m[i * 4 + 1] = Y * u[i]; m[i * 4 + 2] = C * b[i]; m[i * 4 + 3] = -b[i]; }
    m[12] = A * t[0]; m[13] = Y * t[1]; m[14] = C * t[2] + D; m[15] = -t[2];
    // Back from the picture into the world, for the sky (a point on the far side is enough).
    const q = this.un = new Float32Array(16), w = 1 / FAR; const X = 1 / A, Q = 1 / Y;
    for (let i = 0; i < 3; i++) { q[i] = X * r[i]; q[4 + i] = Q * u[i]; q[12 + i] = -b[i] + eye[i] * w; } q[15] = w;
    const s = this.light.sun, az = s[0] * (this.aspect < 1 ? .62 : 1.5), el = mix(s[1], -.2, this.sunk.x), ce = Math.cos(el); this.sun = [Math.sin(az) * ce, Math.sin(el), -Math.cos(az) * ce];
  }
  at(x, y, d) { const tan = Math.tan(this.fov / 2), nx = (x / this.w * 2 - 1) * tan * this.aspect * d, ny = (1 - y / this.h * 2) * tan * d; return [0, 1, 2].map(i => this.eye[i] + this.right[i] * nx + this.up[i] * ny - this.back[i] * d); }
  project(p) { const m = this.m, w = m[3] * p[0] + m[7] * p[1] + m[11] * p[2] + m[15]; if (w < .1) return null; return [((m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12]) / w * .5 + .5) * this.w, (.5 - (m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13]) / w * .5) * this.h, w]; }

  // ---- the clock
  size() {
    const c = this.canvas, w = c.clientWidth || 1, h = c.clientHeight || 1, k = Math.min(devicePixelRatio || 1, this.density) * this.sharp, W = Math.round(w * k), H = Math.round(h * k);
    if (c.width !== W || c.height !== H) { c.width = W; c.height = H; this.dirty = true; }
    if (this.w !== w || this.h !== h) { this.w = w; this.h = h; this.gather(); this.look(); this.dirty = true; }
  }
  start() { if (this.running) return; this.running = true; this.last = 0; const f = now => { if (!this.running) return; this.raf = 0; this.tick(now); if (this.raf || this.doze) return; if (this.resting) this.doze = setTimeout(this.again, this.still ? 120 : 250); else this.raf = requestAnimationFrame(f); };
    this.again = () => { clearTimeout(this.doze); this.doze = 0; if (this.running && !this.raf) this.raf = requestAnimationFrame(f); }; this.raf = requestAnimationFrame(f); }
  /** Nothing moves: the screen is not asked for its next picture, somebody only looks in now and then. Whatever changes something calls at once. */
  get resting() { return !this.changed && (this.still || this.asleep && (this.looks > 4 || this.nap < 6.5)); }
  get dirty() { return this.changed; } set dirty(v) { this.changed = v; if (v && this.doze) this.again(); }
  stop() { this.running = false; cancelAnimationFrame(this.raf); clearTimeout(this.doze); this.raf = this.doze = 0; }
  wake(s = 2.5) { this.awake = Math.max(this.awake ?? 0, this.time + s); if (this.doze) this.again?.(); }
  /** Somebody is here: touches, scrolls, types. The flock takes off again. */
  stir() { this.lastTouch = this.time; if (this.doze) this.again(); if (this.asleep) { this.asleep = false; this.last = 0; } if (this.roosting && !this.sitting) { this.roosting = false; for (const b of this.flock.birds) if (b.roost) b.roost.leave = this.rnd() * 1.6; } }
  /** Nobody has touched anything for a while: they come down on the ridges, one after the other. */
  roost() {
this.roosting = true; const tan = Math.tan(this.fov / 2) * this.aspect, sit = this.sitting, m = sit?.map ?? this.order;
    for (const b of this.flock.birds) {
      if (sit ? b.mode === HELD || b.spot : b.mode !== FLY || b.near > .05) continue; const own = m?.get(b.id); if (sit && !own) continue;
      const k = own ? own[0] : b.group % RIDGES.length, d = RIDGES[k].z + this.eye[2]; let x, y, z; if (own) [x, y, z] = this.seat(k, own[1]); else { x = clamp(b.p[0] + (this.rnd() - .5) * d * tan * .5, this.eye[0] - d * tan * .92, this.eye[0] + d * tan * .92); [y, z] = crest(k, x); } const a = (this.rnd() < .5 ? 1 : -1) * (1.2 + this.rnd() * .7);
      const size = sit ? sit.px[k] / this.h * 2 * Math.tan((this.aspect < 1 ? .86 : .66) / 2) * (RIDGES[k].z + this.place.eye[2]) * .5 : b.size * (1 + k * .12); b.roost = { p: [x, y + size * .1, z], q: qAxis(0, 1, 0, a), size, leave: -1 }; if (this.still) { b.p = [...b.roost.p]; b.q = b.roost.q; b.scale = size; b.rest = 1; b.mode = REST; b.wait = 0; continue; } if (sit && b.mode === REST) continue; b.wait = this.rnd() * (sit ? .5 : 3.2); b.mode = LAND;
    }
  }
  get busy() { return this.heroes.length > 0 || this.time < (this.awake ?? 3) || !this.cam.x.resting || !this.cam.horizon.resting || !this.slide.resting; }
  tick(now) {
    if (this.lost) return; const ms = this.last ? now - this.last : 34;
    if (this.still) { this.last = now; this.size(); this.onframe?.(this); if (this.dirty) { this.settle(); this.draw(); this.dirty = false; } return; }
    if (this.asleep) { if (this.looks > 4 && !this.dirty) { this.last = now; return; } if (this.nap < 6.5) { this.nap += ms / 1000; this.last = now; return; } if (ms >= 48) this.nap += ms / 1000; if (this.nap > 8) { this.nap = 0; this.looks++; } }    // everybody sits: a still picture. Five times somebody looks about, then nothing is drawn any more.
    if (!this.busy && ms < (this.asleep ? 48 : 30)) return;                       // quiet: thirty pictures a second are enough
    this.last = now; this.size();
    if (ms < 200) { this.slow = mix(this.slow, ms > 26 && this.busy ? 1 : 0, .03); if (this.slow > .7 && this.sharp > .5) { this.sharp = Math.max(.5, this.sharp - .17); this.slow = .2; } }
    this.step(Math.min(ms / 1000, .05)); this.draw(); this.dirty = false; this.onframe?.(this); this.drawn = (this.drawn ?? 0) + 1;
    if (!this.busy && this.time - (this.lastTouch ?? 0) > (this.sitting ? 2 : this.patience)) { if (!this.roosting) this.roost(); else if (!this.asleep && this.flock.birds.every(b => b.hidden || b.mode === REST)) { this.asleep = true; this.nap = this.looks = 0; } }
  }
  /** Without movement: everything is simply in its place. */
  settle() {
    for (const f of [...Object.values(this.cam), this.slide, this.hourNow, this.sunk]) f.jump(f.to); this.tiltX.jump(0); this.tiltY.jump(0); this.light = skyAt(this.files.sky, this.hourNow.x); this.look();
    if (!this.settled) { this.settled = true; for (let i = 0; i < 160; i++) this.flock.step(.05); }
    for (let k = 0; k < 5; k++) this.lit[k] = k === this.call ? .85 : 0; this.spots(); for (const b of this.flock.birds) if (b.spot) { b.mode = REST; b.wait = 0; b.p = [...b.spot.p]; b.q = b.spot.q; b.scale = b.spot.size; b.rest = 1; b.flap = 0; } b_near(this.flock.birds);
  }
  /** Ridge k lights up and slowly goes out again. */
  flash(k) { this.lit[k] = 1; this.wake(1.6); }
  step(dt) {
    this.time += dt; for (let k = 0; k < 5; k++) { const to = k === this.call ? .85 : 0; this.lit[k] += (to - this.lit[k]) * (1 - Math.exp(-dt * (to > this.lit[k] ? 9 : 2.4))); } for (const f of [...Object.values(this.cam), this.tiltX, this.tiltY, this.slide, this.hourNow, this.sunk]) f.step(dt);
    if (!this.skyFor || Math.abs(this.skyFor - this.hourNow.x) > .002) { this.skyFor = this.hourNow.x; this.light = skyAt(this.files.sky, this.hourNow.x); }
    this.look(); this.spots(); this.flock.step(dt); for (const h of [...this.heroes]) this.heroStep(h, dt); this.actor?.(dt);
  }
  spots() {
    for (const b of this.flock.birds) if (b.spot) { const s = b.spot, k = s.px / this.h * Math.tan(this.fov / 2) * 2 * REACH; s.size = k * .62; s.p = this.at(s.x, s.y - s.px * .11, REACH); const a = s.turn, c = Math.cos(a), n = Math.sin(a), R = this.right, B = this.back; s.q = qBasis([0, 1, 2].map(i => R[i] * c + B[i] * n), this.up, [0, 1, 2].map(i => -R[i] * n + B[i] * c)); }
  }
  use({ p, u }, gl = this.gl) { const L = this.light; gl.useProgram(p); gl.uniformMatrix4fv(u.uView, false, this.m); gl.uniform3fv(u.uEye, this.eye); gl.uniform3fv(u.uSunDir, this.sun); for (const n of ['zenith', 'mid', 'horizon', 'haze', 'far', 'near', 'light', 'ambient']) { const k = 'u' + n[0].toUpperCase() + n.slice(1); if (u[k]) gl.uniform3fv(u[k], L[n]); } gl.uniform1f(u.uGlow, L.glow); gl.uniform1f(u.uMoon, L.moon); gl.uniform1f(u.uTime, this.time); gl.uniform1f(u.uGrain, .022); return u; }
  draw() {
    const gl = this.gl, c = this.canvas; gl.viewport(0, 0, c.width, c.height); gl.clear(gl.DEPTH_BUFFER_BIT); const held = this.front && !this.frontLost ? this.heroes.map(h => h.bird) : [];
    gl.disable(gl.DEPTH_TEST); gl.bindVertexArray(this.empty); gl.uniformMatrix4fv(this.use(this.sky).uUnview, false, this.un); gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.enable(gl.DEPTH_TEST); gl.bindVertexArray(this.landVao); gl.uniform1fv(this.use(this.ridge)['uLit[0]'], this.lit); gl.drawArrays(gl.TRIANGLES, 0, this.landCount); this.scenery?.(gl);
    this.birds.draw(held.length ? this.flock.birds.filter(b => !held.includes(b)) : this.flock.birds, p => this.use(p), this, this.printer); if (this.front && !this.frontLost) this.drawFront(held);
  }
  /** What is being folded is drawn over everything: over the page, the title, the bar. The rest of the time this layer is empty. */
  drawFront(held) {
    const f = this.front, gl = this.frontGl; if (!held.length) { if (this.frontOn) { this.frontOn = false; f.style.visibility = 'hidden'; } return; }
    if (f.width !== this.canvas.width || f.height !== this.canvas.height) { f.width = this.canvas.width; f.height = this.canvas.height; } if (!this.frontOn) { this.frontOn = true; f.style.visibility = 'visible'; }
    gl.viewport(0, 0, f.width, f.height); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT); const set = p => this.use(p, gl);
    gl.disable(gl.DEPTH_TEST); gl.enable(gl.BLEND); gl.blendFuncSeparate(gl.ZERO, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA); const on = this.under?.(), k = f.width / this.w; if (on) { gl.enable(gl.SCISSOR_TEST); gl.scissor(Math.round(on.x * k), Math.round((this.h - on.y - on.h) * k), Math.max(0, Math.round(on.w * k)), Math.max(0, Math.round(on.h * k))); this.frontBirds.shadow(held, set, this); gl.disable(gl.SCISSOR_TEST); } gl.disable(gl.BLEND); gl.enable(gl.DEPTH_TEST); this.frontBirds.draw(held, set, this, this.printer);
  }
  put(D, n, b, layer = -1) {
    const o = n * STRIDE, near = b.near, k = near > 0 && !b.spot ? near * .45 : 0; // the searched ones come towards the eye
    D[o] = mix(b.p[0], this.eye[0] - this.back[0] * 13, k); D[o + 1] = mix(b.p[1], this.eye[1] - this.back[1] * 13 + 1.6, k); D[o + 2] = mix(b.p[2], this.eye[2] - this.back[2] * 13, k);
    D[o + 3] = b.scale; D.set(b.q, o + 4); D[o + 8] = b.fold; D[o + 9] = b.flap; D[o + 10] = b.tip; D[o + 11] = b.rest;
    D.set(this.papers[b.paper % 8], o + 12); D[o + 15] = clamp(b.spot || b.mode === HELD ? 1 : mix(.42, 1, b.presence) + Math.min(near, 0) * .75); D[o + 16] = layer; D[o + 17] = b.long;
  }
}
/** Looking along z, with its back towards `up`. */
const unit = v => { const l = len(...v) || 1; return v.map(x => x / l); }, facing = (z, up) => { z = unit(z); const x = unit(cross(up, z)); return qBasis(x, cross(z, x), z); };
const turned = t => t * t * (3 - 2 * t);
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
  for (const [o, x] of [[0, -1], [1, -1], [1, 1], [0, -1], [1, 1], [0, 1]]) out.push(o, 0, 9, x, 0, 0, 1, 1, 1); // the flap of a long page
  return new Float32Array(out);
}

/** The mountains of ridge k: { x, z, w half width, a where the top is, h height, fold: number of pleats, r their small irregularities }. */
const HILLS = RIDGES.map((R, k) => { const rnd = seeded(41 + k * 29), out = [], reach = R.z * 1.9 + 20; for (let x = -reach; x < reach;) { const w = R.z * (.105 + rnd() * .075), n = 8 + Math.floor(rnd() * 4) * 2; out.push({ x, z: -R.z + (out.length % 3 - 1) * R.z * .05 + rnd() * R.z * .015, w, a: (rnd() - .5) * .44, h: .45 + rnd() * .55, n, r: Array.from({ length: n + 1 }, () => rnd()) }); x += w * (.82 + rnd() * .42); } return out; });
const height = (m, s) => { const d = s < m.a ? (m.a - s) / (1 + m.a) : (s - m.a) / (1 - m.a); return m.h * (1 - d) ** 1.34; };
/** The highest paper of ridge k at x: [height, how deep it stands]. */
export function crest(k, x) { const R = RIDGES[k]; let top = 0, z = -R.z; for (const m of HILLS[k]) { const s = (x - m.x) / m.w; if (s > -1 && s < 1) { const h = height(m, s); if (h > top) { top = h; z = m.z; } } } return [EYE + R.z * (R.line + R.rise * top), z]; }
export const crestAt = (k, x) => crest(k, x)[0];
/** The folds that can be seen, from the middle of the nearest mountains outwards and into the distance: the first vertex of each. */
export function pleatOrder(land) {
  const out = []; for (let v = 0; v < land.length / 10; v += 6) { const o = v * 10, k = Math.round(land[o + 7] * (RIDGES.length - 1)), x = (land[o] + land[o + 10]) / 2, y = Math.max(land[o + 1], land[o + 11]), [top] = crest(k, x), w = Math.abs(land[o + 10] - land[o]); if (y < top - RIDGES[k].z * .006 || w < RIDGES[k].z * .012) continue; out.push([k, Math.abs(x / RIDGES[k].z - .06), v]); }
  return out.sort((a, b) => a[0] * .14 + a[1] - b[0] * .14 - b[1]).map(x => x[2]);
}
/** Mountains of paper folded like fans: every pleat runs from the crest down to the foot. */
export function ridgeMesh() {
  const all = []; RIDGES.forEach((R, k) => { const back = k / (RIDGES.length - 1); for (const m of HILLS[k]) {
    const top0 = Math.round((m.a + 1) / 2 * m.n), P = m.r.map((r, i) => { const s = i === top0 ? m.a : i < top0 ? mix(-1, m.a, (i + (i ? (r - .5) * .3 : 0)) / top0) : mix(m.a, 1, (i - top0 + (i < m.n ? (r - .5) * .3 : 0)) / (m.n - top0)), zig = i % 2 ? 1 : -1, top = EYE + R.z * (R.line + R.rise * (height(m, s) + (i % 2 ? .012 : -.012) * (i && i < m.n && i !== top0 ? 1 : 0))), deep = R.z * (k ? .3 : 1.3), low = k ? 1.55 : 2.6; return { a: [m.x + s * m.w, top, m.z + zig * m.w * .05], b: [m.x + (m.a + (s - m.a) * low) * m.w, EYE + R.z * R.line - deep, m.z + zig * m.w * .17 + deep * .1] }; });
    const out = []; for (let i = 0; i < m.n; i++) { const { a, b } = P[i], { a: c, b: d } = P[i + 1]; const u = c.map((x, q) => x - a[q]), v = b.map((x, q) => x - a[q]); let N = cross(v, u); const l = len(...N) || 1; N = N.map(x => x / l); if (N[2] < 0) N = N.map(x => -x); const shade = m.r[i] - .5; for (const [p, down, side] of [[a, 0, 0], [c, 0, 1], [b, 1, 0], [c, 0, 1], [d, 1, 1], [b, 1, 0]]) out.push(...p, ...N, shade, back, down, side); }
    all.push({ z: m.z, out }); } });
  all.sort((a, b) => a.z - b.z); return new Float32Array(all.flatMap(x => x.out));
}
