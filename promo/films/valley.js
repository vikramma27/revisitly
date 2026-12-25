// The trailer: a deep voice, a night full of paper, silence, a sunrise, a flight over five ridges.
import { land, caption, endCard, W, H, smooth, lin, clamp, mix, inOut, vignette, HELD } from '../kit.js'; import { along, HOURS } from '../../web/film.js';
/** Which moment of the landscape film stands at which second; s0..s4 are the spoken lines. */
const way = L => [[0, 1.02], [L[0].end, 2.05], [L[1].t + .25, 2.2], [L[1].end, 2.95], [L[2].t, 3.35], [wordAt(L, 2, -1), 4.42], [L[2].end + .5, 4.95], [L[3].t + .3, 5.35], [L[3].end + .6, 7.7], [L[4].t, 8.75], [L[4].end + 3, 9.15]];
import { wordAt } from '../kit.js';
export default {
  gaps: [.5, .55, 1.0, 1.1, 1.15], secs: L => L.at(-1).end + 2.6,
  sound(m, L, voice) {
    const [a, b, c, d, e] = L, end = e.end + 2.6, sun = wordAt(L, 2, -1); m.wind(0, b.end + .3, { gain: .34, hz: 380, wild: .8 }); for (let k = 0; k < 46; k++) m.slide(.6 + k * .075 * (1 - k / 160), .16, { gain: .12 + k * .004, pan: Math.sin(k * 2.4), tone: .8 + k % 5 * .12 });
    m.pad(0, b.end + .6, [38, 45, 50, 53], { gain: .30, bright: .7, swell: 1.5, out: .25 }); m.boom(.05, { gain: .8 }); m.boom(b.t - .05, { gain: .7 }); m.riser(b.t, b.end - b.t + .1, { gain: .45 }); m.boom(b.end + .15, { gain: 1.1, long: 3 });
    m.piano(c.t - .3, 62, { gain: .5 }); m.piano(c.t + .7, 69, { gain: .4 }); m.riser(sun - 1.1, 1.1, { gain: .5 }); m.boom(sun, { gain: 1.2, long: 3 }); m.wings(sun + .1, 14, { rate: 11, gain: .6, fade: .92 }); m.pad(sun - .1, end - sun + .1, [38, 50, 57, 62, 66, 69], { gain: .55, bright: 1.7, swell: .5, out: 1.6 });
    const bar = .62; for (let t = d.t - .1, k = 0; t < e.t - .3; t += bar, k++) { m.kick(t, { gain: .55 + k * .02 }); if (k % 2) m.slap(t, { gain: .28 }); [62, 66, 69, 74].forEach((n, i) => m.pluck(t + i * bar / 4, n + (k % 4 === 3 ? 2 : 0), { gain: .20, pan: i / 2 - .7, bright: .7 })); m.bass(t, bar * .9, [38, 38, 43, 45][k >> 1 & 3], { gain: .32 }); }
    const s = way(L), when = v => { let k = 0; while (k < s.length - 2 && s[k + 1][1] < v) k++; return s[k][0] + (s[k + 1][0] - s[k][0]) * (v - s[k][1]) / (s[k + 1][1] - s[k][1]); }; for (const v of [5.75, 6.2, 6.7, 7.3, 7.95]) m.whoosh(when(v) - .45, .8, { gain: .7, top: 2200 }); m.riser(e.t - 1.4, 1.35, { gain: .5 }); m.boom(e.t - .05, { gain: 1.1, long: 3 }); [62, 69, 74, 78].forEach((n, i) => m.piano(e.t + i * .09, n, { gain: .4 })); voice(m, L, { room: .12 });
  },
  async setup(S) { const w = S.world = await land({ hour: 21.6, crowd: 330, birds: 40 }); S.way = way(S.L); w.play(true); S.lead = w.flock.birds.find(b => b.id === 'b0'); w.actor = dt => { const s = S.s; w.hour(along(HOURS, s)[0]); w.move(dt, s, S.lead); }; S.s = 1.02; w.jumped = false; },
  step(S, t) { const T = S.way; let k = 0; while (k < T.length - 2 && T[k + 1][0] < t) k++; const [a, x] = T[k], [b, y] = T[k + 1]; S.s = x + (y - x) * clamp((t - a) / (b - a)); const l = S.lead; if (S.s > 4.5 && l.mode !== HELD) { l.mode = HELD; l.p = S.world.at(W * .5, H * .5, 9); } },
  draw(S, t, x, y) { vignette(x, .30); const [a, b, c, d, e] = S.L; caption(y, t, S.said ??= S.L.slice(0, 4), { how: 'cut', px: 47, y: 690, most: 15 }); endCard(y, t, e.t, { y: 700, px: 100, small: 32, ink: '#FCFCFA', side: '#B4401F', line2: 'It’s free. For good.' }); const dark = 1 - smooth(0, .5, t); if (dark) { y.fillStyle = `rgba(5,14,17,${dark})`; y.fillRect(0, 0, W, H); } },
};
