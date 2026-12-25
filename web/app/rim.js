// The upper edge of the page is the nearest ridge: the same folded paper as the mountains behind it. The same in Kotlin: ui/Rim.kt.
import { seeded } from '../world/math.js';
import { SHEET, CUT, tint } from './cover.js';
import { el } from './dom.js';
const all = new Set(); export const redrawRims = () => all.forEach(r => r.isConnected ? r.draw() : all.delete(r));
new MutationObserver(redrawRims).observe(document.documentElement, { attributes: true, attributeFilter: ['class'] });

/** The line of the crest over a width w: points [x, y], y 0 at the top. calm: lower peaks. */
export function crestLine(w, seed = 5, high = 40) { const rnd = seeded(seed * 977 + 13), tops = [], n = Math.max(2, Math.round(w / 190)); for (let k = 0; k < n; k++) tops.push([(k + .25 + rnd() * .5) / n * w, .55 + rnd() * .45, w / n * (.62 + rnd() * .3)]); const h = x => Math.max(...tops.map(([c, a, r]) => a * Math.max(0, 1 - Math.abs(x - c) / r) ** 1.25)), xs = [0, w]; for (const [c, , r] of tops) for (let q = -4; q <= 4; q++) xs.push(c + r * q / 4.6 + (q ? (rnd() - .5) * r * .06 : 0)); return xs.filter(x => x >= 0 && x <= w).sort((a, b) => a - b).filter((x, k, l) => !k || x - l[k - 1] > 7 || x === w).map(x => [x, 4 + high * (1 - h(x))]); }
export const at = (line, x) => { let k = 1; while (k < line.length - 1 && line[k][0] < x) k++; const [a, b] = [line[k - 1], line[k]]; return a[1] + (b[1] - a[1]) * Math.max(0, Math.min(1, (x - a[0]) / (b[0] - a[0] || 1))); };

/** The folds that run down from the crest. */
export function pleats(x, line, w, h, night) {
  const deep = Math.min(150, h - 8); for (let q = 1; q < line.length; q++) { const [a, b] = [line[q - 1], line[q]], dark = q % 2, g = x.createLinearGradient(0, Math.min(a[1], b[1]), 0, deep); const [r, s] = night ? dark ? ['0,0,0', .30] : ['150,205,205', .085] : dark ? ['20,52,56', .135] : ['255,255,255', .5]; g.addColorStop(0, `rgba(${r},${s})`); g.addColorStop(1, `rgba(${r},0)`); const lean = (X) => X + (X / w - .5) * deep * .3; x.fillStyle = g; x.beginPath(); x.moveTo(a[0], a[1]); x.lineTo(b[0], b[1]); x.lineTo(lean(b[0]), deep); x.lineTo(lean(a[0]), deep); x.fill(); if (q > 1) { const e = x.createLinearGradient(0, a[1], 0, deep * .9); e.addColorStop(0, night ? 'rgba(0,0,0,.4)' : 'rgba(20,52,56,.24)'); e.addColorStop(1, 'rgba(20,52,56,0)'); x.strokeStyle = e; x.lineWidth = .8; x.beginPath(); x.moveTo(a[0], a[1]); x.lineTo(lean(a[0]), deep * .9); x.stroke(); } }
}

/** tone: the back of a sheet, tinted by the paper of its topic. number: cut through the paper, so that the world shows behind it. back: the paper of a topic that lies behind. tall: height in px. */
export function rim({ number = '', back = -1, seed = 5, tall = 120, tone = -1 } = {}) {
  const c = el('canvas', { 'aria-hidden': 'true' }), node = el('div.rim', { style: { height: tall + 'px' } }, c); let line = [[0, 0], [1, 0]]; node.crest = x => at(line, x); node.wide = 0;
  node.draw = () => {
    const w = node.clientWidth, h = tall; if (!w) return; const k = Math.min(devicePixelRatio || 1, 2), night = !!node.closest('.night'), plain = night ? '#0F252A' : '#FCFCFA', paper = tone < 0 ? plain : tint(plain, SHEET[tone], .16), x = c.getContext('2d'); c.width = Math.round(w * k); c.height = Math.round((h + 24) * k); c.style.height = h + 24 + 'px'; x.scale(k, k); x.translate(0, 24); node.line = line = crestLine(w, seed);
    const shape = (l, dy, ink) => { x.fillStyle = ink; x.beginPath(); x.moveTo(-9, h + 9); l.forEach(([X, Y], q) => x.lineTo(q ? q === l.length - 1 ? w + 9 : X : -9, Y + dy)); x.lineTo(w + 9, h + 9); x.closePath(); x.fill(); };
    x.save(); x.shadowColor = 'rgba(4,20,24,.42)'; x.shadowBlur = 22 * k; x.shadowOffsetY = 5 * k; if (back >= 0) { shape(crestLine(w, seed + 3, 34), -13, SHEET[back]); x.shadowBlur = 10 * k; } shape(line, 0, paper); x.restore();
    pleats(x, line, w, h, night);
    x.strokeStyle = night ? 'rgba(178,226,226,.42)' : 'rgba(255,255,255,.95)'; x.lineWidth = 1.4; x.beginPath(); line.forEach(([X, Y], q) => q ? x.lineTo(X, Y + .5) : x.moveTo(X, Y + .5)); x.stroke();
    if (number) { // a number cut out with a knife: the world behind it shows through; at night a lamp stands there
      let z = h * 1.02; const font = () => { x.font = `900 ${z}px ${CUT}`; x.letterSpacing = -z * .045 + 'px'; }; font(); const most = w * (number.length > 1 ? .62 : .5); if (x.measureText(number).width > most) { z *= most / x.measureText(number).width; font(); } const X = 20, Y = h - 14, m = x.measureText(number), low = Math.max(...line.filter(p => p[0] > X - 60 && p[0] < X + m.width + 60).map(p => p[1]), at(line, X), at(line, X + m.width)) + 9; if (Y - m.actualBoundingBoxAscent < low) { z *= (Y - low) / m.actualBoundingBoxAscent; font(); } /* on a low sheet it stays below the crest */ node.wide = X + x.measureText(number).width; node.cut = [X, Y, z]; x.save(); x.strokeStyle = night ? 'rgba(255,220,170,.55)' : '#fff'; x.lineWidth = 2.6; x.lineJoin = 'bevel'; x.strokeText(number, X, Y + .8); x.globalCompositeOperation = 'destination-out'; x.fillStyle = '#000'; x.fillText(number, X, Y); x.restore();
      const t = document.createElement('canvas'); t.width = c.width; t.height = c.height; const y = t.getContext('2d'); y.scale(k, k); y.translate(0, 24); y.font = x.font; y.letterSpacing = x.letterSpacing; if (night) { const g = y.createLinearGradient(0, Y - z * .75, 0, Y); g.addColorStop(0, '#FFE3AE'); g.addColorStop(1, '#F39A56'); y.fillStyle = g; y.fillText(number, X, Y); }
      y.save(); y.setTransform(1, 0, 0, 1, 0, 0); y.shadowColor = night ? 'rgba(90,30,0,.55)' : 'rgba(2,16,20,.62)'; y.shadowBlur = 16 * k; y.shadowOffsetX = 2 * k; y.shadowOffsetY = 9 * k; y.drawImage(c, 0, 0); y.restore(); y.globalCompositeOperation = 'destination-in'; y.fillStyle = '#000'; y.fillText(number, X, Y); x.setTransform(1, 0, 0, 1, 0, 0); x.drawImage(t, 0, 0); x.scale(k, k); x.translate(0, 24); }
  };
  all.add(node); const eye = new ResizeObserver(() => { if (!node.isConnected) { all.delete(node); eye.disconnect(); c.width = c.height = 0; node.ondrawn = null; return; } node.draw(); node.ondrawn?.(); }); eye.observe(node); document.fonts?.ready.then(() => node.isConnected && node.draw()); return node;
}
/** The same crest as a cut for something else (a picture that reaches to the edge). */
export const cutPath = (w, seed, high = 34) => `polygon(${crestLine(w, seed, high).map(([x, y]) => `${(x / w * 100).toFixed(2)}% ${(y - 4).toFixed(1)}px`).join()}, 100% 100%, 0 100%)`;
