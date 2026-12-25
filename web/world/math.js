// Small helpers for the world. The Android app has the same ones in Kotlin (world/Math.kt).
export const clamp = (x, a = 0, b = 1) => x < a ? a : x > b ? b : x;
export const mix = (a, b, t) => a + (b - a) * t;
export const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
export const easeOut = t => 1 - (1 - t) ** 3;
export const easeIn = t => t * t * t;
export const easeInOut = t => t < .5 ? 4 * t * t * t : 1 - (-2 * t + 2) ** 3 / 2;
export const TAU = Math.PI * 2;

/** The same numbers for the same seed, on the phone and in the browser. */
export function seeded(seed) { let s = seed >>> 0; return () => { s = (s + 0x6D2B79F5) >>> 0; let t = s; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }

/** A number that follows its goal like a weight on a spring: critically damped, may be given a new goal at any time. */
export class Follow {
  constructor(x = 0, speed = 3) { this.x = this.to = x; this.v = 0; this.speed = speed; }
  step(dt) { const w = this.speed, e = Math.exp(-w * dt), d = this.x - this.to, k = (this.v + w * d) * dt; this.x = this.to + (d + k) * e; this.v = (this.v - w * k) * e; return this.x; }
  jump(x) { this.x = this.to = x; this.v = 0; }
  get resting() { return Math.abs(this.x - this.to) < 1e-3 && Math.abs(this.v) < 1e-3; }
}

export const len = (x, y, z) => Math.hypot(x, y, z);
export function qMul(a, b) { return [a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1], a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0], a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3], a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]]; }
export function qAxis(x, y, z, a) { const s = Math.sin(a / 2); return [x * s, y * s, z * s, Math.cos(a / 2)]; }
export function qMix(a, b, t) { // short way round, normalised
  const d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3], s = d < 0 ? -1 : 1;
  const q = [0, 1, 2, 3].map(i => a[i] * (1 - t) + b[i] * s * t), l = Math.hypot(...q) || 1;
  return q.map(x => x / l);
}
/** From three directions: where the bird's own x, y and z point to. */
export function qBasis(x, y, z) {
  const m = [x[0], x[1], x[2], y[0], y[1], y[2], z[0], z[1], z[2]], t = m[0] + m[4] + m[8]; let q;
  if (t > 0) { const s = Math.sqrt(t + 1) * 2; q = [(m[5] - m[7]) / s, (m[6] - m[2]) / s, (m[1] - m[3]) / s, s / 4]; }
  else if (m[0] > m[4] && m[0] > m[8]) { const s = Math.sqrt(1 + m[0] - m[4] - m[8]) * 2; q = [s / 4, (m[3] + m[1]) / s, (m[6] + m[2]) / s, (m[5] - m[7]) / s]; }
  else if (m[4] > m[8]) { const s = Math.sqrt(1 + m[4] - m[0] - m[8]) * 2; q = [(m[3] + m[1]) / s, s / 4, (m[7] + m[5]) / s, (m[6] - m[2]) / s]; }
  else { const s = Math.sqrt(1 + m[8] - m[0] - m[4]) * 2; q = [(m[6] + m[2]) / s, (m[7] + m[5]) / s, s / 4, (m[1] - m[3]) / s]; }
  return q;
}
/** Flying along (x, y, z), leaning by `roll` into the curve. */
export function qFly(x, y, z, roll) {
  const l = len(x, y, z) || 1; const f = [x / l, y / l, z / l];
  let r = [f[2], 0, -f[0]]; const rl = Math.hypot(r[0], r[2]) || 1; r = [r[0] / rl, 0, r[2] / rl];
  const u = [f[1] * r[2] - f[2] * r[1], f[2] * r[0] - f[0] * r[2], f[0] * r[1] - f[1] * r[0]];
  const c = Math.cos(roll), s = Math.sin(roll);
  return qBasis([0, 1, 2].map(i => r[i] * c + u[i] * s), [0, 1, 2].map(i => u[i] * c - r[i] * s), f);
}

export const rgb = hex => [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16) / 255);
const lin = c => c ** 2.2, vis = c => Math.max(c, 0) ** (1 / 2.2);
export const mixRgb = (a, b, t) => a.map((c, i) => vis(mix(lin(c), lin(b[i]), t)));
export const hex = c => '#' + c.map(x => Math.round(clamp(x) * 255).toString(16).padStart(2, '0')).join('');

/** The light at an hour of the day (0 to 24), between the two nearest keys. */
export function skyAt(sky, hour) {
  const k = sky.keys, h = ((hour % 24) + 24) % 24; let i = k.length - 1; for (let j = 0; j < k.length; j++) if (k[j].hour <= h) i = j;
  const a = k[i], b = k[(i + 1) % k.length], span = ((b.hour - a.hour + 24) % 24) || 24, t = smooth(0, 1, ((h - a.hour + 24) % 24) / span), out = {};
  for (const n of ['zenith', 'mid', 'horizon', 'haze', 'far', 'near', 'light', 'ambient']) out[n] = mixRgb(rgb(a[n]), rgb(b[n]), t);
  if (a.moon !== b.moon) { // sun and moon never slide into each other: one sets, the other rises
    const first = t < .5, s = first ? a : b, u = first ? t * 2 : (1 - t) * 2;
    out.sun = [s.sun[0], mix(s.sun[1], -.16, u)]; out.moon = s.moon; out.glow = mix(s.glow, .3, u);
  } else { out.sun = [mix(a.sun[0], b.sun[0], t), mix(a.sun[1], b.sun[1], t)]; out.moon = a.moon; out.glow = mix(a.glow, b.glow, t); }
  return out;
}
/** Is the page dark at this hour? The words follow the sky. */
export const isNight = hour => { const h = ((hour % 24) + 24) % 24; return h < 5.6 || h >= 18.6; };
