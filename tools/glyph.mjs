// Draws the paper bird flat, from the same corners the 3D world uses: for the logo, the small signs in lists, the app icon and notifications.
//   node tools/glyph.mjs   writes web/world/glyph.js, web/icons/*.svg and the Android drawings
import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { qFly, qAxis, qMul, mix, rgb, hex, clamp } from '../web/world/math.js';
import { birdMesh } from '../web/world/world.js';
const j = JSON.parse(await readFile(new URL('../web/world/bird.json', import.meta.url), 'utf8')), M = birdMesh(j);
const turn = (q, v) => { const [x, y, z, w] = q, c = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], u = [x, y, z], t = c(u, v).map((k, i) => k + w * v[i]); return c(u, t).map((k, i) => v[i] + 2 * k); };
const rot = (x, y, a) => [x * Math.cos(a) - y * Math.sin(a), x * Math.sin(a) + y * Math.cos(a)];
/** pose: { q, flap, tip, rest }. Gives [{ p: [[x,y]*3], shade }] from back to front, fitted into a box. */
export function facets({ q, flap = 0, tip = 0, rest = 0 }, box = 24, pad = 1) {
  const F = []; for (let i = 0; i < M.length; i += 27) {
    const P = [0, 1, 2].map(k => { const o = i + k * 9, wing = M[o + 2], side = Math.sign(M[o + 3]); let x = Math.abs(M[o + 3]), y = M[o + 4], z = M[o + 5]; if (x < 1e-5) x = 0;
      if (wing > .5) { if (wing > 1.5) { const r = rot(x - j.tip[0], y - j.tip[1], tip * (1 - rest) + rest * .12); x = r[0] + j.tip[0]; y = r[1] + j.tip[1]; } const r = rot(x - j.hinge[0], y - j.hinge[1], flap * (1 - rest) + rest * 1.12); x = r[0] + j.hinge[0]; y = r[1] + j.hinge[1]; z -= rest * .2 * wing; }
      return turn(q, [x * side, y, z]); });
    const u = P[1].map((v, k) => v - P[0][k]), v = P[2].map((w, k) => w - P[0][k]); let n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]; const l = Math.hypot(...n) || 1; n = n.map(x => x / l); const front = n[2] > 0; if (!front) n = n.map(x => -x);
    F.push({ P, d: (P[0][2] + P[1][2] + P[2][2]) / 3, lit: clamp(n[0] * -.35 + n[1] * .75 + n[2] * .5, -1, 1), front });
  }
  F.sort((a, b) => a.d - b.d); const X = F.flatMap(f => f.P.map(p => p[0])), Y = F.flatMap(f => f.P.map(p => -p[1])), x0 = Math.min(...X), x1 = Math.max(...X), y0 = Math.min(...Y), y1 = Math.max(...Y), s = (box - pad * 2) / Math.max(x1 - x0, y1 - y0);
  return F.map(f => ({ p: f.P.map(p => [(p[0] - (x0 + x1) / 2) * s + box / 2, (-p[1] - (y0 + y1) / 2) * s + box / 2]), shade: f.lit * .5 + .5, front: f.front }));
}
export const SIT = { q: qMul(qAxis(1, 0, 0, .12), qFly(1, 0, .42, 0)), rest: 1 };
export const FLYING = { q: qMul(qAxis(1, 0, 0, .3), qFly(1, .22, .5, .15)), flap: .62, tip: .2 };
const area = p => Math.abs((p[1][0] - p[0][0]) * (p[2][1] - p[0][1]) - (p[2][0] - p[0][0]) * (p[1][1] - p[0][1])) / 2;
const d = (p, n = 1) => 'M' + p.map(c => c.map(v => +v.toFixed(n)).join(' ')).join('L') + 'Z';
const tone = (paper, f) => { const c = rgb(paper), k = f.shade, base = f.front ? c : [c[0] * .84, c[1] * .62, c[2] * .62]; return hex(base.map(x => clamp(k < .55 ? x * mix(.58, 1, k / .55) : mix(x, 1, (k - .55) * .55)))); };
const svg = (fs, paper, box, more = '') => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${box} ${box}">${more}${fs.filter(f => area(f.p) > .02 * (box / 24) ** 2).map(f => { const c = tone(paper, f); return `<path fill="${c}" stroke="${c}" stroke-width="${box / 220}" stroke-linejoin="round" d="${d(f.p, 1)}"/>`; }).join('')}</svg>`;

if (process.argv[1]?.endsWith('glyph.mjs')) {
  const at = p => new URL('../' + p, import.meta.url); await mkdir(at('web/icons/'), { recursive: true });
  const small = pose => { const g = [[], [], []]; for (const f of facets(pose, 24, .6)) if (area(f.p) > .12) g[f.shade < .42 ? 0 : f.shade < .72 ? 1 : 2].push(f); return facets(pose, 24, .6).filter(f => area(f.p) > .12).map(f => [f.shade < .42 ? 0 : f.shade < .72 || !f.front ? 1 : 2, d(f.p)]); };
  await writeFile(at('web/world/glyph.js'), `// Made by tools/glyph.mjs from bird.json: [tone 0 dark, 1 plain, 2 light; path] in a 24 x 24 box.\nexport const SIT = ${JSON.stringify(small(SIT))};\nexport const FLYING = ${JSON.stringify(small(FLYING))};\n`);
  await writeFile(at('web/icons/bird.svg'), svg(facets(FLYING, 240, 6), '#EE5434', 240));
  const ground = r => `<defs><linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0E3A47"/><stop offset=".62" stop-color="#3F8088"/><stop offset="1" stop-color="#FFC98A"/></linearGradient><clipPath id="c"><rect width="240" height="240" rx="${r}"/></clipPath></defs><g clip-path="url(#c)"><rect width="240" height="240" fill="url(#s)"/><circle cx="120" cy="196" r="118" fill="#FFE2B0" opacity=".1"/><circle cx="120" cy="196" r="86" fill="#FFE2B0" opacity=".16"/><circle cx="120" cy="196" r="54" fill="#FFF3DC" opacity=".95"/><path d="M0 196L46 170L92 198L150 172L206 202L240 184V240H0Z" fill="#1D4B4C"/><path d="M46 170L92 198L60 240L20 240Z" fill="#2B5F5C"/><path d="M150 172L206 202L176 240L128 240Z" fill="#26585A"/><path d="M0 218L70 204L140 226L240 208V240H0Z" fill="#0C2A2F"/></g>`;
  const on = (r, k) => { const fs = facets(FLYING, 240, 6).map(f => ({ ...f, p: f.p.map(([x, y]) => [(x - 120) * k + 120, (y - 120) * k + 104]) })); return svg(fs, '#F4583A', 240, ground(r)); };
  await writeFile(at('web/icons/icon.svg'), on(54, .8)); await writeFile(at('web/icons/maskable.svg'), on(0, .62));
  // Android: the launcher icon's front layer, the one-colour one, and the sign for notifications and list rows.
  const res = 'android/app/src/main/res/drawable/'; await mkdir(at(res), { recursive: true });
  const vec = (paths, size, box) => `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="${size}dp" android:height="${size}dp" android:viewportWidth="${box}" android:viewportHeight="${box}">\n${paths.join('\n')}\n</vector>\n`;
  const path = (c, p, n = 1) => `    <path android:fillColor="${c}" android:pathData="${d(p, n)}" android:strokeColor="${c}" android:strokeWidth="0.25" android:strokeLineJoin="round"/>`;
  const icon = facets(FLYING, 108, 0).map(f => ({ ...f, p: f.p.map(([x, y]) => [(x - 54) * .56 + 54, (y - 54) * .56 + 50]) })).filter(f => area(f.p) > .05);
  await writeFile(at(res + 'ic_launcher_foreground.xml'), vec(icon.map(f => path(tone('#F4583A', f), f.p, 2)), 108, 108));
  await writeFile(at(res + 'ic_launcher_mono.xml'), vec(icon.map(f => path('#FFFFFF', f.p, 2)), 108, 108));
  await writeFile(at(res + 'ic_bird.xml'), vec(facets(FLYING, 24, .8).filter(f => area(f.p) > .1).map(f => path('#FFFFFF', f.p, 2)), 24, 24));
  for (const [n, pose] of [['bird_sit', SIT], ['bird_fly', FLYING]]) await writeFile(at(res + n + '.xml'), vec(facets(pose, 24, .6).filter(f => area(f.p) > .12).map(f => path(['#7A7A7A', '#B4B4B4', '#E6E6E6'][f.shade < .42 ? 0 : f.shade < .72 || !f.front ? 1 : 2], f.p, 2)), 24, 24));
  await writeFile(at(res + 'ic_launcher_background.xml'), `<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" android:width="108dp" android:height="108dp" android:viewportWidth="240" android:viewportHeight="240">
    <path android:pathData="M0 0H240V240H0Z"><aapt:attr name="android:fillColor"><gradient android:startX="120" android:startY="0" android:endX="120" android:endY="240" android:type="linear"><item android:offset="0" android:color="#0E3A47"/><item android:offset="0.62" android:color="#3F8088"/><item android:offset="1" android:color="#FFC98A"/></gradient></aapt:attr></path>
    <path android:fillColor="#1AFFE2B0" android:pathData="M38 176a82 82 0 1 0 164 0a82 82 0 1 0 -164 0Z"/>
    <path android:fillColor="#29FFE2B0" android:pathData="M60 176a60 60 0 1 0 120 0a60 60 0 1 0 -120 0Z"/>
    <path android:fillColor="#F2FFF3DC" android:pathData="M82 176a38 38 0 1 0 76 0a38 38 0 1 0 -76 0Z"/>
    <path android:fillColor="#1D4B4C" android:pathData="M0 176L52 158L96 182L150 160L206 184L240 170V240H0Z"/>
    <path android:fillColor="#2B5F5C" android:pathData="M52 158L96 182L70 240L20 240Z"/>
    <path android:fillColor="#0C2A2F" android:pathData="M0 200L70 188L140 206L240 190V240H0Z"/>
</vector>
`);
}
