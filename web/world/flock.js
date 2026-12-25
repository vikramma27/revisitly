// How the birds move. Every bird is one saved thing. The same rules in Kotlin: world/Flock.kt.
import { clamp, mix, smooth, easeOut, easeInOut, TAU, qFly, qMix, qMul, qAxis, len } from './math.js';

export const FLY = 0, LAND = 1, REST = 2, HELD = 3;
const CELL = 3.2;

export class Bird {
  constructor(id, paper, rnd) {
    this.id = id; this.paper = paper; this.group = 0; this.presence = 1; this.seen = 0;   // presence: how clearly it is remembered
    this.p = [0, 0, 0]; this.v = [0, 0, 0]; this.q = [0, 0, 0, 1];
    this.size = .36 * (.86 + rnd() * .3); this.scale = this.size; this.fold = 1; this.rest = 0;
    this.phase = rnd() * TAU; this.beat = 9.5 + rnd() * 3; this.amp = .5; this.lean = 0; this.mood = rnd() * 100;
    this.mode = FLY; this.spot = this.roost = null; this.long = 0; this.wait = 0; this.near = 0; this.nearTo = 0; this.flap = 0; this.tip = 0;
  }
}

/** Slow turning air: the same everywhere for everyone, so that neighbours drift together. */
function air(x, y, z, t, out) {
  out[0] = Math.sin(y * .31 + t * .37) + Math.cos(z * .23 - t * .29) * .8;
  out[1] = (Math.sin(z * .27 + t * .33) + Math.cos(x * .35 + t * .41)) * .55;
  out[2] = Math.sin(x * .29 - t * .31) + Math.cos(y * .25 + t * .23) * .8;
}

export class Flock {
  constructor(rnd) { this.rnd = rnd; this.birds = []; this.time = 0; this.centres = [[0, 9, -30]]; this.spreads = [5]; this.spread = 5; this.pace = 5; this.scare = null; this.floor = 1.5; this.w = [0, 0, 0]; /* where words stand no bird flies: roof is the steepest look up from the eye */ this.eye = [0, 3.9, 0]; this.roof = 9; }

  /** One centre for each group, moving slowly so that the flock keeps turning. */
  step(dt) {
    this.time += dt; const t = this.time, grid = new Map(), B = this.birds, a = this.w;
    for (const b of B) if (b.mode === FLY) { const k = (Math.floor(b.p[0] / CELL) + 512) * 1048576 + (Math.floor(b.p[1] / CELL) + 512) * 1024 + Math.floor(b.p[2] / CELL) + 512; const g = grid.get(k); g ? g.push(b) : grid.set(k, [b]); }
    for (const b of B) {
      if (b.mode === HELD) continue;
      b.near += (b.nearTo - b.near) * (1 - Math.exp(-dt * 2.2));
      if (b.mode === FLY) this.fly(b, dt, t, grid, a); else this.land(b, dt, t);
    }
    if (this.scare && (this.scare.left -= dt) <= 0) this.scare = null;
  }

  fly(b, dt, t, grid, a) {
    const g1 = b.group % this.centres.length, c = this.centres[g1], k = b.group * 2.1 + (b.mood % 7) * .12, S = this.spreads[g1];
    const wing = b.size * 1.7, under = z => this.eye[1] + this.roof * (this.eye[2] - z) - wing; // the highest a bird may fly there, its raised wings counted
    const gx = c[0] + Math.sin(t * .23 + k) * S * .9, gz = c[2] + Math.cos(t * .19 + k) * S * .8, gy = Math.min(c[1] + Math.sin(t * .31 + k * 1.7) * S * .28, under(gz) - .5);
    let ax = 0, ay = 0, az = 0;
    const dx = gx - b.p[0], dy = gy - b.p[1], dz = gz - b.p[2], d = len(dx, dy, dz) || 1, pull = smooth(S * .25, S * 1.3, d) * 3.4 + smooth(S * 2, S * 6, d) * 9;
    ax += dx / d * pull; ay += dy / d * pull * 1.2; az += dz / d * pull;
    // Neighbours: keep apart, look where they look.
    const cx = Math.floor(b.p[0] / CELL) + 512, cy = Math.floor(b.p[1] / CELL) + 512, cz = Math.floor(b.p[2] / CELL) + 512; let n = 0, vx = 0, vy = 0, vz = 0;
    for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) for (let m = -1; m <= 1; m++) {
      const g = grid.get((cx + i) * 1048576 + (cy + j) * 1024 + cz + m); if (!g) continue;
      for (const o of g) { if (o === b || n > 14) continue; const x = b.p[0] - o.p[0], y = b.p[1] - o.p[1], z = b.p[2] - o.p[2], r = x * x + y * y + z * z; if (r > 9) continue; const f = r < 2.4 ? 3.6 / (r + .25) : 0; ax += x * f; ay += y * f; az += z * f; if (o.group === b.group) { vx += o.v[0]; vy += o.v[1]; vz += o.v[2]; n++; } }
    }
    if (n) { ax += (vx / n - b.v[0]) * 1.1; ay += (vy / n - b.v[1]) * 1.1; az += (vz / n - b.v[2]) * 1.1; }
    air(b.p[0], b.p[1], b.p[2], t, a); ax += a[0] * 1.5; ay += a[1] * 1.3; az += a[2] * 1.5;
    const top = under(b.p[2]), low = Math.min(c[1] - S * .3 - .5, top - 1); if (b.p[1] < low) ay += (low - b.p[1]) * 5; if (b.p[1] > top) ay -= (b.p[1] - top) * 9;
    if (this.scare) { const s = this.scare, x = b.p[0] - s.p[0], y = b.p[1] - s.p[1], z = (b.p[2] - s.p[2]) * .4, r = len(x, y, z) || 1; if (r < s.r) { const f = (1 - r / s.r) * 46 * s.left; ax += x / r * f; ay += y / r * f; az += z / r * f; } }
    b.v[0] += ax * dt; b.v[1] += ay * dt; b.v[2] += az * dt;
    const sp = len(...b.v) || 1, want = this.pace * (1 + .18 * Math.sin(b.mood)), f = mix(1, clamp(sp, want * .7, want * (this.scare ? 2.1 : 1.35)) / sp, 1 - Math.exp(-dt * 5));
    b.v[0] *= f; b.v[1] *= f; b.v[2] *= f; if (b.p[1] > top && !this.scare) b.v[1] = Math.min(b.v[1], (top - b.p[1]) * 3);
    b.p[0] += b.v[0] * dt; b.p[1] += b.v[1] * dt; b.p[2] += b.v[2] * dt;
    // Lean into the curve; beat when climbing, glide when sinking.
    const side = (ax * b.v[2] - az * b.v[0]) / (sp || 1);
    b.lean += (clamp(side * .16, -1, 1) - b.lean) * (1 - Math.exp(-dt * 4));
    b.q = qMix(b.q, qFly(b.v[0], b.v[1] * .8, b.v[2], -b.lean), 1 - Math.exp(-dt * 8));
    const work = clamp(.34 + b.v[1] * .13 + Math.sin(t * .7 + b.mood) * .3, .07, .72);
    this.wings(b, dt, work); b.rest = Math.max(0, b.rest - dt * 3);
    b.scale += (b.size - b.scale) * (1 - Math.exp(-dt * 1.6));
  }

  wings(b, dt, work) {
    b.amp += (work - b.amp) * (1 - Math.exp(-dt * 3.5)); b.phase += dt * b.beat * (.55 + b.amp * .75);
    b.flap = Math.sin(b.phase) * b.amp * 1.25 + .16; b.tip = Math.sin(b.phase - 1.1) * b.amp * 1.1 - .05;
  }

  /** Coming down to a spot: fast at first, then slower, wings spread wide just before the feet touch. */
  land(b, dt, t) {
    const s = b.spot ?? b.roost; if (!s) { b.mode = FLY; return; }
    if (s.leave >= 0 && (s.leave -= dt) <= 0) { b.roost = null; b.mode = FLY; b.v = [(this.rnd() - .5) * 4, 4.5, (this.rnd() - .5) * 3]; return; }
    if (b.wait > 0) { b.wait -= dt; b.p[0] += b.v[0] * dt; b.p[1] += b.v[1] * dt; b.p[2] += b.v[2] * dt; this.wings(b, dt, .5); return; }
    const dx = s.p[0] - b.p[0], dy = s.p[1] - b.p[1], dz = s.p[2] - b.p[2], d = len(dx, dy, dz);
    b.scale += (s.size - b.scale) * (1 - Math.exp(-dt * 2.6));
    if (b.mode === LAND) {
      const high = smooth(0, 6, d) * 1.6, want = Math.min(15, d * 2.6 + .5), k = 1 - Math.exp(-dt * 5.5);
      b.v[0] += (dx / (d || 1) * want - b.v[0]) * k; b.v[1] += ((dy + high) / (d || 1) * want - b.v[1]) * k; b.v[2] += (dz / (d || 1) * want - b.v[2]) * k;
      b.p[0] += b.v[0] * dt; b.p[1] += b.v[1] * dt; b.p[2] += b.v[2] * dt;
      const q = d > 1.6 ? qFly(b.v[0], b.v[1] * .5, b.v[2], 0) : s.q;
      b.q = qMix(b.q, q, 1 - Math.exp(-dt * 5)); this.wings(b, dt, d < 3 ? .95 : .5);
      b.rest = Math.max(b.rest - dt, smooth(.7, 0, d));
      if (d < .05) { b.mode = REST; b.v = [0, 0, 0]; b.since = t; }
      return;
    }
    // Sitting: it follows its spot (the page may move), and now and then it looks about or settles its wings.
    const k = 1 - Math.exp(-dt * 16); b.p[0] += dx * k; b.p[1] += dy * k; b.p[2] += dz * k;
    b.rest += (1 - b.rest) * (1 - Math.exp(-dt * 6));
    const u = (t * .22 + b.mood) % 1, look = Math.sin(Math.floor(t * .22 + b.mood) * 12.9) * .5, hop = u < .07 ? Math.sin(u / .07 * Math.PI) : 0;
    b.q = qMix(b.q, qMul(qAxis(0, 1, 0, look * smooth(0, .1, u)), s.q), 1 - Math.exp(-dt * 7));
    b.flap = 0; b.rest = Math.min(b.rest, 1 - hop * .3); b.p[1] += hop * .05 * s.size;
  }
}
