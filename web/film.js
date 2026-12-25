// The film of the front page: a poster that stands up like a pop-up book, a night full of paper, a stop, a sunrise, a chase over five ridges, one great bird.
// Scrolling is the projector: `s` says where the film is. What moves by itself (wind, wings, light) runs on time, so nothing ever stands still while somebody reads.
import { World, RIDGES, crestAt, programs } from './world/world.js';
import { Bird, HELD } from './world/flock.js';
import { clamp, mix, smooth, easeInOut, easeOut, seeded, TAU, qMul } from './world/math.js';

const EYE = 3.4, C = Math.cos, N = Math.sin;
/** Between the lines of a table: [[s, a, b, …], …] at s. */
export const along = (T, s) => { let k = 0; while (k < T.length - 2 && T[k + 1][0] < s) k++; const a = T[k], b = T[k + 1], t = smooth(0, 1, (s - a[0]) / (b[0] - a[0])); return a.slice(1).map((v, i) => mix(v, b[i + 1], t)); };
/** A smooth curve through points, without corners and without swinging over: [[x, y], …]. */
const curve = P => { const n = P.length, d = P.map((p, k) => k < n - 1 ? (P[k + 1][1] - p[1]) / (P[k + 1][0] - p[0]) : 0), m = P.map((p, k) => k === 0 ? d[0] : k === n - 1 ? d[n - 2] : (d[k - 1] + d[k]) / 2);
  return x => { if (x <= P[0][0]) return P[0][1] + (x - P[0][0]) * m[0]; if (x >= P[n - 1][0]) return P[n - 1][1] + (x - P[n - 1][0]) * m[n - 1]; let k = 0; while (P[k + 1][0] < x) k++; const h = P[k + 1][0] - P[k][0], t = (x - P[k][0]) / h, a = t * t, b = a * t; return (2 * b - 3 * a + 1) * P[k][1] + (b - 2 * a + t) * h * m[k] + (3 * a - 2 * b) * P[k + 1][1] + (b - a) * h * m[k + 1]; }; };
const back = t => { t = clamp(t) - 1; return 1 + t * t * (2.4 * t + 1.4); }; // paper that stands up goes a little too far

export const END = 10.1;
/** How far one scrolls (left) for each moment (right): where nothing is left, and where the page is folded, the film runs slower. */
const REEL = [[0, 0], [2.85, 2.85], [3.2, 3.05], [4.1, 3.95], [5.4, 4.55], [10.95, END]], line = (T, x, a, b) => { let k = 0; while (k < T.length - 2 && T[k + 1][a] < x) k++; const p = T[k], q = T[k + 1]; return p[b] + (q[b] - p[b]) * (x - p[a]) / (q[a] - p[a]); };
/** The moment of the film at a part of the way (0–1), and the other way round. */
export const momentAt = u => line(REEL, u * REEL.at(-1)[0], 0, 1), partAt = s => line(REEL, s, 1, 0) / REEL.at(-1)[0];
/** The hour at each moment: dusk, night, sunrise, one whole day in flight, and the next sunrise. */
export const HOURS = [[0, 18.85], [.55, 19.15], [1.15, 21.6], [2.2, 24], [3.3, 26.4], [3.95, 28.2], [4.5, 30.15], [4.9, 30.7], [5.35, 31.5], [5.95, 33.4], [6.4, 37], [6.95, 41.4], [7.45, 43], [7.75, 45.4], [8.15, 50], [8.55, 53.9], [9.3, 54.4], [10.1, 55.4]];
// s, z, height, horizon (tall, wide), zoom
const STAND = [[0, 3.4, 3.9, .63, .70, 1], [.55, 1.8, 3.8, .62, .69, 1], [1.15, .6, 3.6, .57, .63, 1], [2.1, 0, 3.6, .60, .66, .94], [3, -.6, 3.6, .62, .68, .84], [3.35, -.4, 3.6, .60, .64, .96], [4, -.6, 3.6, .60, .64, 1], [4.7, -.2, 3.8, .62, .68, 1], [5.2, 0, 3.8, .62, .66, 1]];
/** How far along the way (metres) the chase is. */
const REACH = [[5.2, 0], [5.6, 6], [5.95, 15], [6.4, 25], [6.95, 41], [7.5, 66], [8.15, 104], [8.6, 117], [10.1, 122]], FAR = curve(REACH);
/** How strong the wind is. */
const WIND = [[0, .2], [1.1, .3], [1.9, .9], [2.3, 1.5], [2.95, .05], [4.3, .05], [4.6, .5], [10.1, .5]];
const SHOTS = [[5.26, 6.12], [5.84, 6.52], [6.26, 7.04], [6.82, 7.6], [7.36, 8.25]]; // from when to when the name of each ridge stands

const PLUS = `
//@ stars.vert
uniform float uSize; out float vT;
void main(){ float k = float(gl_VertexID) + 1., a = (hash(vec2(k * .37, 1.7)) - .5) * 3.2, e = pow(hash(vec2(k * .53, 8.3)), 1.25) * 1.2 + .06, big = pow(hash(vec2(k * .71, 3.1)), 7.);
  vT = (.35 + .65 * big) * (.72 + .28 * sin(uTime * (.6 + hash(vec2(k * .19, 5.)) * 1.8) + k)); vec4 p = uView * vec4(uEye + vec3(sin(a) * cos(e), sin(e), -cos(a) * cos(e)) * 380., 1.); gl_Position = vec4(p.xy, p.w * .99997, p.w); gl_PointSize = uSize * (1.1 + 2.4 * big); }
//@ stars.frag
in float vT; uniform float uNight; out vec4 o;
void main(){ float r = length(gl_PointCoord - .5) * 2.; o = vec4(vec3(.93, 1., .97) * vT * uNight * smoothstep(1., .25, r), 0.); }
//@ rays.vert
uniform mat4 uUnview; out vec3 vDir;
void main(){ vec2 p = vec2(gl_VertexID == 1 ? 3. : -1., gl_VertexID == 2 ? 3. : -1.); vec4 w = uUnview * vec4(p, 1., 1.); vDir = w.xyz / w.w - uEye; gl_Position = vec4(p, 0., 1.); }
//@ rays.frag
in vec3 vDir; uniform float uRays; out vec4 o;
void main(){ vec3 d = normalize(vDir), r = normalize(cross(vec3(0., 1., 0.), uSunDir)), u = cross(uSunDir, r); float x = dot(d, r), y = dot(d, u), g = atan(y, x), a = acos(clamp(dot(d, uSunDir), -1., 1.));
  float s = noise(vec2(g * 5. + 40., uTime * .10)) * .6 + noise(vec2(g * 13. + 90., uTime * .16 + 7.)) * .4; s = smoothstep(.42, .74, s);
  o = vec4(uLight * (s * .34 * exp(-a * 2.1) * smoothstep(.05, .16, a) + .10 * exp(-a * 3.4)) * uRays, 0.); }
//@ sign.vert
uniform vec4 uBox;    // left, foot, width, height (metres)
uniform vec4 uCut;    // its part of the print: left, top, right, bottom
uniform vec4 uPose;   // where it stands (z), how far it lies on its back, how thick the paper is, how far it is sunk
uniform float uStep; // how many of seven sheets lie between two that are drawn
out vec2 vUv, vIn; out vec3 vW; flat out float vLayer;
void main(){ vec2 q = vec2(gl_VertexID & 1, gl_VertexID >> 1); float k = float(gl_InstanceID) * uStep, a = uPose.y, y = q.y * uBox.w;
  vW = vec3(uBox.x + q.x * uBox.z, uBox.y - uPose.w + y * cos(a) - k * uPose.z * sin(a), uPose.x - y * sin(a) - k * uPose.z * cos(a)); vIn = q; vLayer = k; vUv = vec2(mix(uCut.x, uCut.z, q.x), mix(uCut.w, uCut.y, q.y)); gl_Position = uView * vec4(vW, 1.); }
//@ sign.frag
in vec2 vUv, vIn; in vec3 vW; flat in float vLayer;
uniform sampler2D uPrint; uniform vec3 uTint; uniform float uMist, uCrease, uShine, uLamp; out vec4 o;
void main(){ float t = texture(uPrint, vUv).r, w = max(fwidth(t), .004), a = clamp((t - .5) / w + .5, 0., 1.); if (a < .02) discard;
  vec2 px = 1.6 / vec2(textureSize(uPrint, 0)); float above = texture(uPrint, vUv - vec2(px.x * .6, px.y * 1.6)).r, below = texture(uPrint, vUv + vec2(px.x * .6, px.y * 1.6)).r;
  vec3 lamp = mix(vec3(1.), uLight, uLamp); vec3 c = uTint * lamp * mix(1., .90, uMoon);
  c *= 1. - uCrease * (.10 * step(0., vIn.x - .52 + (vIn.y - .5) * .30) + .13 * (1. - vIn.y));                       // one fold across each letter
  if (vLayer > .01) c *= mix(vec3(.58, .46, .43), vec3(.36, .30, .34), min(vLayer / 6., 1.));                                 // the cut side of the paper
  else c += uShine * (clamp(t - above, 0., 1.) * .5 - clamp(t - below, 0., 1.) * .16);
  c += tooth(vW.xy * .06) * .05; float dist = length(vW - uEye); c = mix(c, uHaze, uMist * (1. - exp(-dist * .008)));
  o = vec4(grain(c, gl_FragCoord.xy), a); }`;
/** The mountains of the front page can lie flat and stand up. The app has them always standing, so this is added here only. */
const popUp = g => g.replace('void main(){ vW = aPos;', () => `uniform float uDown[5]; void main(){ int K = int(aDepth.x * 4. + .5); float F[5] = float[5](${RIDGES.map(R => (EYE + R.z * (R.line - .16)).toFixed(3)).join(', ')}), Y = aPos.y - F[K], A = uDown[K]; vec3 P = vec3(aPos.x, F[K] + Y * cos(A), aPos.z - Y * sin(A)); vW = P;`).replace(/(gl_Position = uView \* vec4\()aPos(, 1\.\); }\s*\/\/@ ridge\.frag)/, '$1P$2') + PLUS;

export class Film extends World {
  constructor(canvas, files, o) {
    super(canvas, { ...files, glsl: popUp(files.glsl) }, o); this.wind = 0; this.intro = o.still ? 9 : 0; this.s = 0; this.crowd = []; this.signs = []; this.rays = 0; this.q0 = [0, 0, 0, 1]; this.scenery = gl => this.stage(gl);
  }
  build() { super.build(); const gl = this.gl, make = programs(gl, this.files.glsl); this.P = { stars: make('stars'), rays: make('rays'), sign: make('sign') }; this.solid = null; if (this.signs?.length) this.cut(); }

  // ---- letters and clouds, cut out of paper
  /** A print with one channel: where there is paper. */
  print(c, wrap) { const gl = this.gl, t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1); gl.texImage2D(gl.TEXTURE_2D, 0, gl.R8, gl.RED, gl.UNSIGNED_BYTE, c); gl.generateMipmap(gl.TEXTURE_2D); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, wrap ? gl.REPEAT : gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE); return t; }
  /** One line of letters: how tall and wide they are (in heights of a capital), and where each one lies on the print. */
  letters(text) {
    this.fonts ??= new Map(); if (this.fonts.has(text)) return this.fonts.get(text); const c = document.createElement('canvas'), g = c.getContext('2d'), F = 300, font = `850 ${F}px Cut, serif`, pad = 14; g.font = font; const m = g.measureText(text), cap = g.measureText('H').actualBoundingBoxAscent, k = Math.min(1, 2032 / (m.width + pad * 2)); c.width = Math.ceil((m.width + pad * 2) * k); c.height = Math.ceil((cap + pad * 2) * k);
    g.fillStyle = '#000'; g.fillRect(0, 0, c.width, c.height); g.scale(k, k); g.font = font; g.fillStyle = '#fff'; g.fillText(text, pad, pad + cap); const all = [], W = c.width / k, H = cap + pad * 2; for (let i = 0; i < text.length; i++) { if (text[i] === ' ') continue; const a = pad + g.measureText(text.slice(0, i)).width, b = pad + g.measureText(text.slice(0, i + 1)).width; all.push({ x: (a - pad) / cap, w: (b - a) / cap, u0: a / W, u1: b / W }); }
    const out = { tex: this.print(c), all, wide: m.width / cap, tall: (cap + pad) / cap, v0: 0, v1: (pad + cap) / H }; this.fonts.set(text, out); return out;
  }
  /** Clouds: a row of rounds with a flat foot, as one would cut them. */
  cloud(k) {
    this.clouds ??= []; if (this.clouds[k]) return this.clouds[k]; const rnd = seeded(300 + k * 17), c = document.createElement('canvas'), g = c.getContext('2d'), band = k > 2; c.width = band ? 1024 : 512; c.height = 256; g.fillStyle = '#000'; g.fillRect(0, 0, c.width, c.height); g.fillStyle = '#fff'; const n = band ? 13 : 6, w = c.width;
    for (let i = 0; i < n; i++) { const u = band ? i / n : (i + .5) / n, high = band ? .35 + rnd() * .5 : N(u * Math.PI) ** .8 * (.55 + rnd() * .45), r = (band ? .085 : .10) * w * (.75 + high * .55), x = band ? u * w + r * .3 : mix(.16, .84, u) * w, y = band ? 250 - high * 150 : 214 - high * 96; for (const q of band ? [-w, 0, w] : [0]) { g.beginPath(); g.arc(x + q, y, r, 0, TAU); g.fill(); g.fillRect(x + q - r, y, r * 2, 256); } }
    if (!band) { g.fillStyle = '#000'; g.fillRect(0, 214, w, 42); } return this.clouds[k] = this.print(c, band);
  }
  /** What stands where depends on the window. */
  cut() {
    for (const t of [...(this.fonts?.values() ?? [])].map(x => x.tex).concat(this.clouds ?? [])) this.gl.deleteTexture(t); this.fonts = this.clouds = null; const wide = this.w >= 900 || this.w > this.h * 1.1, c = this.cam, was = Object.values(c).map(f => [f, f.x, f.to, f.v]), aspect = this.aspect; this.wide = wide; this.key = this.w + '/' + this.h; this.signs = []; const gl = this.gl, one = document.createElement('canvas'); one.width = one.height = 4; const g = one.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, 4, 4); this.solid = this.print(one);
    // The way through the mountains: through the gap in each ridge, right and left in turn, close over the crest.
    const gaps = [1.4, -2.4, 3.6, -5.2, 5.4], points = RIDGES.map((R, k) => { let best = [0, 1e9]; const reach = R.z * .05 + .9; for (let x = gaps[k] - reach; x <= gaps[k] + reach; x += reach / 9) { let top = -99; for (let q = -5; q <= 5; q++) top = Math.max(top, crestAt(k, x + q * (.24 + R.z * .006))); if (top < best[1]) best = [x, top]; } return best; });
    const name = ['TOMORROW', 'THIS WEEK', 'THIS MONTH', 'THIS SEASON', 'LATER'], step = [16, 10, 16, 25, 38], rise = [], HOT = [.95, .30, .17];
    name.forEach((text, k) => { // the name stands on the crest, above it when it comes back; on a narrow window every word has its own line
      const R = RIDGES[k], tan = Math.tan((aspect < 1 ? .86 : .66) / 2), d = Math.max(9, step[k] * .74), room = 2 * tan * d, n = this.days?.[k], rows = [...(wide ? [text] : text.split(' ')).map(t => [t, 1]).reverse(), ...(n ? [[n === 1 ? '1 DAY' : n + ' DAYS', wide ? .62 : .80]] : [])]; let foot = 0, top0 = 0;
      rows.forEach(([t, share], q) => { const L = this.letters(t), cap = Math.min(room * (wide ? .19 : .115), room * aspect * (wide ? .46 : .66) / Math.max(L.wide, wide ? 0 : 3.4)) * share, half = L.wide * cap / 2; if (!q) { let top = -99; for (let i = -12; i <= 12; i++) top = Math.max(top, crestAt(k, points[k][0] + i / 12 * half)); foot = top - cap * .10; top0 = foot; } this.signs.push({ L, k, x: points[k][0] - half, y: foot, z: -R.z * 1.05 - .5, cap, shot: SHOTS[k], mist: .16, order: q * 2, tint: q === rows.length - 1 && n ? HOT : null }); foot += cap * 1.22; }); rise.push(top0); });
    const way = RIDGES.map((R, k) => [R.z, points[k][0], Math.max(points[k][1] + 1 + R.z * .012, rise[k] + .75 + R.z * .012)]), X = [[0, 0]], Y = [[0, 3.8]]; way.forEach(([z, x, y], k) => { X.push([z, x]); Y.push([z, y]); const n = way[k + 1]; if (n) { const m = (z + n[0]) / 2; X.push([m, mix(x, n[1], .5)]); Y.push([m, mix(y, n[2], .34)]); } }); X.push([117, 1.5], [150, 0]); Y.push([117, way[4][2] + 5], [150, way[4][2] + 6]); this.px = curve(X); this.py = curve(Y);
    // The poster: every line is placed as it is to be seen, at the depth where it stands.
    const lay = (s, list, view) => { const p = view ?? along(STAND, s); [[c.x, 0], [c.y, p[1]], [c.z, p[0]], [c.yaw, 0], [c.horizon, wide ? p[3] : p[2]], [c.zoom, 1], [c.roll, 0]].forEach(([f, v]) => f.jump(v)); const time = this.time, slide = this.slide.x; this.time = 0; this.slide.x = 0; this.look(); this.time = time; this.slide.x = slide;
      for (const { text, x, y, px, z, ...more } of list) { const L = this.letters(text), ray = this.at(x, y, 1).map((v, i) => v - this.eye[i]), t = (z - this.eye[2]) / ray[2], m = 2 * Math.tan(this.fov / 2) * t / this.h, cap = px * m, P = ray.map((v, i) => this.eye[i] + v * t); this.signs.push({ L, k: -1, x: P[0] - L.wide * cap / 2, y: P[1], z, cap, foot: cap * 1.4, mist: .1, ...more }); } };
    const W = this.w, H = this.h, block = (texts, share, high, top) => { const tall = texts.map(t => W * share / this.letters(t).wide), gap = .20, k = Math.min(1, high / (tall.reduce((a, x) => a + x, 0) * (1 + gap))); let y = top; return texts.map((text, i) => { const px = tall[i] * k; y += px; const line = { text, x: W / 2, y, px }; y += px * gap; return line; }); };
    if (wide) lay(0, block(['WHAT YOU SAVE', 'COMES BACK.'], .84, H * (H < 500 ? .36 : .46), Math.max(H < 500 ? 62 : 82, H * .115)).map((l, k) => ({ ...l, z: [-86, -21][k], shot: [-1, .84 - k * .1], order: k * 8, mist: .03 })));
    else lay(0, block(['WHAT YOU', 'SAVE', 'COMES', 'BACK.'], .86, H * .44, Math.max(80, H * .10)).map((l, k) => ({ ...l, z: [-110, -86, -52, -21][k], shot: [-1, .86 - k * .04], order: k * 4, mist: .03 })));
    lay(4.75, wide ? block(['UNTIL NOW.'], .78, H * .3, H * .22).map(l => ({ ...l, z: -36, shot: [4.4, 5.36], tint: HOT, mist: .02 })) : block(['UNTIL', 'NOW.'], .84, H * .36, H * .15).map((l, k) => ({ ...l, z: [-60, -36][k], shot: [4.4 + k * .1, 5.36], tint: HOT, mist: .02 })));
    const last = wide ? block(['UNTIL TOMORROW.'], .80, H * .3, H * .20) : block(['UNTIL', 'TOMORROW.'], .86, H * .34, H * .16); lay(0, last.map((l, k) => ({ ...l, z: last.length > 1 ? [-60, -36][k] : -36, shot: [20.35 + k * .12, 99], tint: HOT, mist: .02 })), [0, 4, .62, .62]);
    was.forEach(([f, x, to, v]) => { f.x = x; f.to = to; f.v = v; }); this.look();
    // Clouds along the way, and a sea of them where the land ends.
    const rnd = seeded(77); this.air = []; for (let d = 19, k = 0; d < 116; d += 4 + d * .035, k++) { const side = k % 2 ? 1 : -1, big = 3.2 + d * .07 + rnd() * 3; this.air.push({ t: k % 3, x: this.px(d) + side * (big * .62 + 1.4 + rnd() * 3 + (d > 68 && d < 108 ? 7 : 0)), y: this.py(d) + (rnd() - .55) * 3.4 + .6, z: -d, w: big, h: big * .5, slow: (.12 + rnd() * .2) * side }); }
    const deck = this.py(117) - 4.6; for (let k = 0; k < 9; k++) { const z = 121 + k * 9 + k * k * 2.6; this.air.push({ sea: k, t: 3 + k % 2, x: -260, y: deck - 7 + k * .62, z: -z, w: 520, h: 8.5 + k * .5, turns: 520 / (34 + k * 3), slow: (k % 2 ? 1 : -1) * (.5 - k * .03) }); }
  }
  /** How far this letter stands up: 0 it lies, 1 it stands. */
  stands(g, i, n) {
    const s = this.s, [from, to] = g.shot, late = (i + (from > 4.99 ? g.order ?? 0 : 0)) / Math.max(n, 6); let u = from < 0 ? back((this.intro - .95 - (g.order + i) * .055) / .7) : back((s - from - late * .16) / .22); const down = clamp((s - to + .20 - late * .10) / .16); return u * (1 - down * down);
  }
  stage(gl) {
    const { stars, rays, sign } = this.P, night = this.light.moon * smooth(.3, .62, 1 - this.light.glow * .45); if (!this.acting && !this.bye) return;
    if (night > .02) { gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE); gl.depthMask(false); gl.bindVertexArray(this.empty); const u = this.use(stars); gl.uniform1f(u.uNight, night); gl.uniform1f(u.uSize, this.canvas.width / this.w * 1.25); gl.drawArrays(gl.POINTS, 0, 420); gl.disable(gl.BLEND); gl.depthMask(true); }
    if (this.rays > .01) { gl.disable(gl.DEPTH_TEST); gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE); const u = this.use(rays); gl.bindVertexArray(this.empty); gl.uniformMatrix4fv(u.uUnview, false, this.un); gl.uniform1f(u.uRays, this.rays); gl.drawArrays(gl.TRIANGLES, 0, 3); gl.disable(gl.BLEND); gl.enable(gl.DEPTH_TEST); }
    const u = this.use(sign), L = this.light, near = this.eye[2] + 1; gl.bindVertexArray(this.empty); gl.activeTexture(gl.TEXTURE0); gl.uniform1i(u.uPrint, 0); gl.enable(gl.SAMPLE_ALPHA_TO_COVERAGE);
    gl.uniform1f(u.uCrease, 1); gl.uniform1f(u.uShine, 1);
    for (const g of this.signs) { if (g.z > near || this.s > g.shot[1] + .1 || g.shot[0] > 0 && this.s < g.shot[0] || g.shot[0] < 0 && !this.acting) continue; const n = g.L.all.length, th = g.cap * .028; gl.uniform1f(u.uMist, g.mist); gl.uniform1f(u.uLamp, g.k < 0 ? .16 : .34); gl.uniform3fv(u.uTint, g.tint ?? [1.04, 1.03, 1.0]); gl.bindTexture(gl.TEXTURE_2D, g.L.tex); let most = 0; const falls = this.s > g.shot[1] - .22, sheets = Math.round(clamp(th * 6 * this.h / (this.eye[2] - g.z) * (falls ? .6 : .22), 7, falls ? 48 : 20)); gl.uniform1f(u.uStep, 6 / (sheets - 1));
      g.L.all.forEach((l, i) => { const e = this.stands(g, i, n); most = Math.max(most, e); if (e < .02) return; gl.uniform4f(u.uBox, g.x + l.x * g.cap, g.y, l.w * g.cap, g.L.tall * g.cap); gl.uniform4f(u.uCut, l.u0, g.L.v0, l.u1, g.L.v1); gl.uniform4f(u.uPose, g.z, (1 - e) * 1.56, th, 0); gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, sheets); }); }
    // clouds
    const s = this.s, sea = smooth(7.5, 8.3, s), way = smooth(4.9, 5.4, s); if (way > 0 && this.acting) { gl.uniform1f(u.uStep, 1); gl.uniform1f(u.uCrease, 0); gl.uniform1f(u.uShine, .5); gl.uniform1f(u.uLamp, .8); const T = this.time;
      for (const c of this.air) { const v = c.sea != null ? sea : way; if (v < .01 || c.z > near || c.z < this.eye[2] - (c.sea != null ? 300 : 70)) continue; const far = c.sea != null ? c.sea / 8 : .45, pale = L.horizon.map((x, i) => mix(mix(x, 1, .52), L.haze[i], far * .55)); gl.uniform3fv(u.uTint, pale); gl.uniform1f(u.uMist, c.sea != null ? .35 + far * .5 : .8); gl.bindTexture(gl.TEXTURE_2D, this.cloud(c.t));
        const gone = c.sea != null ? 0 : 1 - smooth(5, 17, this.eye[2] - c.z), x = c.x + (c.sea != null ? 0 : c.slow * T + Math.sign(c.slow) * gone * gone * c.w * 1.1), o = c.sea != null ? c.slow * T * .02 : 0; gl.uniform4f(u.uBox, x, c.y - (1 - v) * 14, c.w, c.h); gl.uniform4f(u.uCut, o, 0, o + (c.turns ?? 1), 1); gl.uniform4f(u.uPose, c.z, 0, .05 + c.w * (c.sea != null ? .0004 : .012), 0); gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, 2); } }
    gl.disable(gl.SAMPLE_ALPHA_TO_COVERAGE);
  }

  // ---- everybody who plays in it
  /** Hundreds of sheets. They are birds of the same flock, only moved by the film. */
  cast(n, prints) {
    const rnd = seeded(5), j = this.files.bird, P = j.points, F = []; for (const side of [1, -1]) for (const f of j.facets) { const c = [...f].map(k => P[k].bird), a = c[1].map((v, i) => v - c[0][i]), b = c[2].map((v, i) => v - c[0][i]); F.push({ f: [...f], side, area: Math.hypot(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]) ** .8 }); } let sum = 0; for (const f of F) sum = f.sum = sum + f.area;
    this.crowd = Array.from({ length: n }, (_, k) => { const b = new Bird('c' + k, k * 5 % 8, rnd); b.mode = HELD; b.many = true; b.hidden = true; b.print = k % 10 < 7 ? prints[k * 7 % prints.length] : null; const own = b.print ? 1 : .6, K = k % 3, deep = [-19.6, -32, -52][K], wx = (rnd() * 2 - 1) * [7, 11, 18][K], pick = rnd() * sum, f = F.find(f => f.sum >= pick) ?? F[0]; let v = rnd(), w = rnd(); if (v + w > 1) { v = 1 - v; w = 1 - w; } b.c = { own: b.paper, part: P[f.f[0]].wing > 0 || P[f.f[1]].wing > 0 || P[f.f[2]].wing > 0 ? f.side > 0 ? 0 : 1 : k % 3 ? 5 : 0, u: Array.from({ length: 9 }, rnd), f, v, w, born: 1.0 + 1.45 * (k / n) ** .55, open: (.55 + rnd() ** 2 * .75) * own, low: [wx, crestAt(K, wx * [15, 25, 41][K] / -deep) - 3.4 - rnd() * 2, deep] }; return b; });
  }
  get acting() { return this.playing && !this.still; }
  /** What only scrolling moves may stay half done: that is not being busy. */
  get busy() { return this.heroes.some(h => h.kind !== 'come' && !h.fixed) || this.time < (this.awake ?? 3) || !this.cam.x.resting || !this.cam.horizon.resting || !this.slide.resting; }
  /** Nobody scrolls: the wind dies down, everything hangs in the air, and then nothing is drawn any more. */
  step(dt) {
    const crowded = this.acting && this.s > .95; this.alone = crowded && !this.busy ? (this.alone ?? 0) + dt : 0; const to = this.alone > 9 ? 0 : 1; this.calm = (this.calm ?? 1) + (to - (this.calm ?? 1)) * (1 - Math.exp(-dt * (to ? 4 : 1.1)));
    super.step(dt * this.calm); if (!to && this.calm < .012) { this.asleep = true; this.looks = 5; this.nap = 0; }
  }
  stir() { this.alone = 0; if (this.calm < .4) this.calm = .4; super.stir(); }
  play(on) { if (this.playing === on) return; this.playing = on; const B = this.flock.birds.filter(b => !b.many); this.flock.birds = on && !this.still ? [...B, ...this.crowd] : B; if (!on) { for (const b of B) b.hidden = false; this.cam.roll.jump(0); this.cam.zoom.jump(1); this.rays = 0; this.flat(0); } }
  flat(v) { const { p, u } = this.ridge, a = Array.isArray(v) ? v : [v, v, v, v, v]; if (!u['uDown[0]']) return; this.gl.useProgram(p); this.gl.uniform1fv(u['uDown[0]'], a); }
  /** Where the great bird is, and how its wings stand. */
  great() {
    const s = this.s, T = this.time, e = this.eye, turn = smooth(8.8, 9.4, s), out = clamp((s - 9.28) / .66), near = out * out, d = mix(64, 7, near), ahead = this.at(this.w * .5, this.h * (this.wide ? .43 : .35), 1).map((v, i) => v - e[i]), S = this.sun.map((v, i) => mix(v, ahead[i], this.wide ? .80 : .62)), G = e.map((v, i) => mix(v + S[i] * d, v + [0, 1.4, -d][i], near)); G[0] += N(T * .21) * 2; G[1] += N(T * 1.5) * .8;
    const beat = N(T * 1.5) * .34 + .20, tip = N(T * 1.5 - 1.1) * .34, yaw = mix(Math.PI + 1.0, Math.PI + .12, turn) + N(T * .17) * .10, pitch = mix(.10, .22, turn), roll = mix(-.16, 0, near) + N(T * .3) * .04; return { G, scale: this.wide ? 12 : 9.6, beat, tip, yaw, pitch, roll };
  }
  /** One moment. dt in seconds; lead: the bird that is followed. */
  move(dt, s, lead) {
    this.s = s; const c = this.cam, T = this.time, wide = this.wide, fly = smooth(5.15, 5.6, s), D = Math.max(0, FAR(s)), [z, y, tall, broad, zoom] = along(STAND, Math.min(s, 5.2)), wind = along(WIND, s)[0], storm = smooth(1.9, 2.9, s) * (1 - smooth(3, 3.3, s)); this.intro += dt * (s > .05 ? 3 : 1); this.wind += dt * wind * (s < 1 ? 1 : 1.0);
    // --- the camera
    const L = 11 + D * .10, x0 = this.px(D), y0 = this.py(D), x1 = this.px(D + L), y1 = this.py(D + L), tan = Math.tan((this.aspect < 1 ? .86 : .66) / 2), bend = Math.atan2(this.px(D + L * 1.5) - x1, L * .5) - Math.atan2(this.px(D + 2) - x0, 2), last = smooth(8.0, 8.7, s), aim = Math.atan2(-(x1 - x0), L) * .85 * (1 - last);
    const set = (f, v, k = 9) => { f.speed = k; f.to = v; }; set(c.x, x0 * fly); set(c.y, mix(y, y0, fly) + N(T * .9) * .12 * storm); set(c.z, mix(z, -D, fly)); set(c.zoom, mix(mix(zoom, .90, smooth(5.3, 6, s) * (1 - last)), 1, last));
    set(c.yaw, aim * fly + N(T * .43) * .07 * storm); set(c.roll, clamp(-bend * .55, -.24, .24) * fly * (1 - last) + N(T * .61) * .075 * storm, 5); const climb = mix(.50, .46, fly) + (y1 - y0) / L / (2 * tan) + (wide ? .06 : .02); set(c.horizon, mix(wide ? broad : tall, mix(clamp(climb, .34, .84), wide ? .66 : .62, last), fly), 7);
    this.flat(RIDGES.map((_, k) => (1 - back((this.intro - .1 - k * .16) / .85)) * 1.5)); if (this.intro < 5) this.sunk.jump(1 - easeOut(clamp((this.intro - .7) / 1.9)));
    this.rays = .55 * smooth(1.2, 2.6, this.intro) * (1 - smooth(.5, .9, s)) + smooth(4.2, 4.7, s) * (1 - smooth(5.3, 5.8, s)) * 1.05 + smooth(8.35, 8.8, s) * .95;
    for (const b of this.flock.birds) if (!b.many && b !== lead && b.mode !== HELD) b.hidden = s > .8 + (b.mood % 10) * .03 && s < 4.8;
    // --- the sheets
    const eye = this.eye ?? [0, 3.6, 0], face = this.cardPose({ x: 0, y: 0, w: 100, h: 100 }).q, wildly = smooth(1.7, 2.8, s), W = this.wind, G = s > 7.9 ? this.great() : null, ease = 1 - Math.exp(-dt * 7), corners = G && this.wings3(G);
    for (const b of this.crowd) {
      const C0 = b.c, u = C0.u, born = clamp((s - C0.born) / .3); b.hidden = born <= 0; if (b.hidden) continue; const p = b.p;
      // in the storm
      const r = mix(3.2, 26, Math.sqrt(u[0])), a = u[1] * TAU + W * 1.7 / (1 + r * .085); let x = C(a) * r * (wide ? 1.2 : .72), z = -20 + N(a) * r, y = 2.7 + 15.5 * u[2] + N(W * 1.1 + u[3] * 9) * .9; y += smooth(-17, -5, z) * 2.2; const start = easeOut(born); if (start < 1) { x = mix((u[1] - .5) * 7, x, start); y = mix(-1.5, y, start); z = mix(-5, z, start); }
      if (s < 4.4) { const ex = x - eye[0], ey = y - eye[1], ez = z - eye[2], d = Math.hypot(ex, ey, ez); if (d < 4.6) { const k = 4.6 / (d || 1); x = eye[0] + ex * k; y = eye[1] + ey * k; z = eye[2] + ez * k; } }
      const V = C0.low, sink = clamp((s - 2.16 - u[5] * .34) / .46); if (sink > 0) { const e = sink * sink * (3 - 2 * sink), sway = N(sink * 9 + u[7] * 9) * (1 - sink) * 1.6; x = mix(x, V[0] * (wide ? 1 : .55), e) + sway; y = mix(y, V[1], sink * sink); z = mix(z, V[2], e); }
      const at = 4.36 + clamp((Math.hypot(V[0] * .7, V[2]) - 19) / 38) * .26 + u[6] * .06, open = G ? 1 - clamp((s - 9.5 - u[6] * .3) / .28) : 1, F = clamp((s - at - .05) / .24) * open, R = easeInOut(clamp((s - at) / .66)); let yaw = 0, pitch = 0, roll = 0, size = C0.open * start; if (sink >= 1 && R <= 0) { b.hidden = true; continue; }
      if (R > 0) { // they rise in one great turn around the sun
        const few = u[6] < .10, q = few ? mix(10, 15, u[4]) : mix(10, 30, u[4]), h = u[1] * TAU + T * (.20 + .10 * u[5]) + s * .9, X = few ? (u[3] < .5 ? -1 : 1) * (wide ? 8 + u[4] * 5 : 3.2 + u[4] * 2) + C(h) * 1.6 : C(h) * q * (wide ? 1.5 : .72), Y = (few ? 3.5 : 7) + u[2] * (few ? 8 : 19) + N(T * .7 + u[3] * 9) * .7, Z = few ? -17 + N(h) * 4 : -70 + N(h) * q; x = mix(x, X, R); y = mix(y, Y, R) + N(R * Math.PI) * 5; z = mix(z, Z, R); yaw = Math.atan2(-N(h), C(h)); pitch = mix(.7, .08, R); roll = .35; }
      const Q = easeInOut(clamp((s - 5.05 - u[6] * .4) / .6)); if (Q > 0) { // they fly along
        const ahead = 9.5 + 56 * u[0] ** 1.4 + N(T * .23 + u[3] * 20) * 1.6, d = D + ahead, spread = .35 + ahead * .034, X = this.px(d) + (u[4] < .5 ? -1 : 1) * (1.9 + 11 * u[5]) * spread * (wide ? 1.35 : .8) + N(T * .5 + u[7] * 9) * .5, Y = this.py(d) + (.3 + 6.4 * u[2]) * spread + N(T * .8 + u[8] * 9) * .4, way = Math.atan2(this.px(d + 3) - this.px(d), -3); x = mix(x, X, Q); y = mix(y, Y, Q); z = mix(z, -d, Q); let turn = way - yaw; turn -= Math.round(turn / TAU) * TAU; yaw += turn * Q; pitch = mix(pitch, .18 + C(T * .8 + u[8] * 9) * .1, Q); roll = mix(roll, N(T * .5 + u[7] * 9) * .4, Q); }
      const J = G ? easeInOut(clamp((s - 8.12 - u[6] * .28) / .5)) : 0; if (J > 0) { // and together they are one
        const [A, B, E] = C0.f.f.map(n => corners[C0.f.side > 0 ? 0 : 1][n]), i1 = C0.v, i2 = C0.w, i0 = 1 - i1 - i2; x = mix(x, A[0] * i0 + B[0] * i1 + E[0] * i2, J); y = mix(y, A[1] * i0 + B[1] * i1 + E[1] * i2, J); z = mix(z, A[2] * i0 + B[2] * i1 + E[2] * i2, J); let turn = Math.PI + G.yaw - yaw; turn -= Math.round(turn / TAU) * TAU; yaw += turn * J; pitch = mix(pitch, G.pitch + (u[7] - .5) * .3, J); roll = mix(roll, G.roll + (u[8] - .5) * .5, J); }
      p[0] = x; p[1] = y; p[2] = z; b.fold = F >= 1 ? 1 : smooth(0, 1, F) * .999; b.scale = mix(size, mix(b.size * (u[6] < .10 ? 1.3 : 2.4), mix(b.size * 1.15, (wide ? .78 : .46) * (.8 + u[3] * .4), J), Q), smooth(.2, 1, F)); b.rest = 0; b.paper = J > .45 ? C0.part : C0.own;
      if (F < 1) { const amp = mix(.30, 2.6, wildly) * (z > -13 ? .4 : 1) * (s > 9 ? .3 : 1), t = W * (1.1 + u[5] * 1.3); euler(this.q0, N(t + u[6] * 9) * amp, N(t * .83 + u[7] * 9) * amp, N(t * .71 + u[8] * 9) * amp * .8); const loose = qMul(face, this.q0); if (F <= 0) { b.q[0] = loose[0]; b.q[1] = loose[1]; b.q[2] = loose[2]; b.q[3] = loose[3]; b.flap = .16; b.tip = 0; } else { heading(this.q0, yaw, pitch, roll); near4(b.q, loose, this.q0, smooth(.1, .9, F)); } }
      else { heading(this.q0, yaw, pitch, roll); near4(b.q, b.q, this.q0, ease); this.flock.wings(b, dt, R < .8 ? .95 : J > .5 ? .55 : .42 + u[4] * .3); }
    }
    if (lead && s > 4.55 && lead.mode === HELD && !this.heroes.length) { // it leads the way
      const d = D + (wide ? 5.6 : 6.6) + N(T * .6) * .5, mid = c.x.x - N(c.yaw.x) * (d - D), tx = mix(this.px(d), mid, wide ? .55 : .85) + N(T * .47 + D * .06) * (wide ? 1.15 : .34), ty = this.py(d) + (wide ? .95 : .85) + (wide ? 1.0 : 1.25) * smooth(7.0, 7.4, s) + N(T * 1.1) * .16, go = [tx, ty, mix(-1, 0, fly) - d]; const J = G ? easeInOut(clamp((s - 8.1) / .6)) : 0; if (J) for (let i = 0; i < 3; i++) go[i] = mix(go[i], G.G[i] + [0, 4.5, 8][i], J); const k = 1 - Math.exp(-dt * mix(4, 12, smooth(4.8, 5.4, s))); for (let i = 0; i < 3; i++) lead.p[i] += (go[i] - lead.p[i]) * k;
      heading(this.q0, mix(Math.atan2(this.px(d + 2) - this.px(d), -2), Math.PI + (G?.yaw ?? 0), J), mix(.66, .16, J) + (this.py(d + 2) - this.py(d)) * .3, -this.cam.roll.x * 2.2 - C(T * .47 + D * .06) * .42); near4(lead.q, lead.q, this.q0, 1 - Math.exp(-dt * 5)); lead.scale += (mix(wide ? .84 : .50, 1.2, J) - lead.scale) * k; lead.fold = 1; lead.rest = 0; lead.hidden = false; this.flock.wings(lead, dt, .66);
    }
  }
  /** The corners of the great bird, its wings beating as those of the small ones do. */
  wings3(g) {
    const j = this.files.bird, [hx, hy] = j.hinge, [tx, ty] = j.tip, turn = (x, y, a) => [x * C(a) - y * N(a), x * N(a) + y * C(a)]; heading(this.q0, Math.PI + g.yaw, g.pitch, g.roll); const q = this.q0;
    return [1, -1].map(side => Object.fromEntries(Object.entries(j.points).map(([n, p]) => { let [x, y, z] = p.bird; if (p.wing > 0) { if (p.wing > 1) { const t = turn(x - tx, y - ty, g.tip); x = t[0] + tx; y = t[1] + ty; } const t = turn(x - hx, y - hy, g.beat); x = t[0] + hx; y = t[1] + hy; } const v = [x * side * g.scale, y * g.scale, z * g.scale], c = [q[1] * v[2] - q[2] * v[1] + q[3] * v[0], q[2] * v[0] - q[0] * v[2] + q[3] * v[1], q[0] * v[1] - q[1] * v[0] + q[3] * v[2]]; return [n, [g.G[0] + v[0] + 2 * (q[1] * c[2] - q[2] * c[1]), g.G[1] + v[1] + 2 * (q[2] * c[0] - q[0] * c[2]), g.G[2] + v[2] + 2 * (q[0] * c[1] - q[1] * c[0])]]; })));
  }
  size() { super.size(); if (!this.still && this.key !== this.w + '/' + this.h && this.w > 1 && document.fonts.status !== 'loading') this.cut(); }
}
/** Turned by yaw, then pitch, then roll. Written into `o`: hundreds of these are needed for each picture. */
function euler(o, yaw, pitch, roll) { const a = C(yaw / 2), b = N(yaw / 2), c = C(pitch / 2), d = N(pitch / 2), e = C(roll / 2), f = N(roll / 2); o[0] = a * d * e + b * c * f; o[1] = b * c * e - a * d * f; o[2] = a * c * f - b * d * e; o[3] = a * c * e + b * d * f; }
/** A bird that looks to `yaw` (0: towards us, π: away), climbing by `pitch`, leaning by `roll`. */
function heading(o, yaw, pitch, roll) { euler(o, yaw, -pitch, roll); }
/** A part of the way from a to b, the short way round. */
function near4(o, a, b, t) { const s = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3] < 0 ? -t : t, k = 1 - t, x = a[0] * k + b[0] * s, y = a[1] * k + b[1] * s, z = a[2] * k + b[2] * s, w = a[3] * k + b[3] * s, l = Math.hypot(x, y, z, w) || 1; o[0] = x / l; o[1] = y / l; o[2] = z / l; o[3] = w / l; }
