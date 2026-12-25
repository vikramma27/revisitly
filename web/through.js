// The way through the 5: while the camera flies through the number, its paper is drawn anew for every picture, so that its edges stay sharp at any size.
import { crestLine, pleats } from './app/rim.js';
import { CUT } from './app/cover.js';
import { smooth } from './world/math.js';
const PAPER = '#FCFCFA', TEAR = [[1, .34], [.91, .62], [.83, .38], [.72, .88], [.60, .48], [.49, .78], [.37, .40], [.27, .96], [.16, .52], [.08, .74], [0, .40]];
/** The widest place of the 5 is where one flies through: [across, down, how wide], in parts of its size. Looked for once. */
let widest = null;
function hole() {
  if (widest) return widest; const W = 150, H = 200, x = document.createElement('canvas').getContext('2d', { willReadFrequently: true }); x.canvas.width = W; x.canvas.height = H; x.font = `900 160px ${CUT}`; x.fillText('5', 12, 176);
  const a = x.getImageData(0, 0, W, H).data, d = new Float32Array(W * H).map((_, k) => a[k * 4 + 3] > 127 ? 1e4 : 0), near = (k, l) => { for (const [o, c] of l) d[k] = Math.min(d[k], d[k + o] + c); }; let best = 0, at = 0;
  for (let k = W + 1; k < W * H; k++) if (d[k]) near(k, [[-1, 1], [-W, 1], [-W - 1, 1.41], [-W + 1, 1.41]]); for (let k = W * H - W - 2; k > 0; k--) if (d[k]) { near(k, [[1, 1], [W, 1], [W + 1, 1.41], [W - 1, 1.41]]); if (d[k] > best) { best = d[k]; at = k; } }
  return best ? widest = [(at % W - 12) / 160, (Math.floor(at / W) - 176) / 160, best / 160] : [.2, -.2, .06];
}
export class Through {
  constructor(page, rim) { this.page = page; this.rim = rim; this.c = document.createElement('canvas'); this.c.id = 'through'; this.c.setAttribute('aria-hidden', 'true'); this.c.hidden = true; page.after(this.c); this.soft = document.createElement('canvas'); this.p = 0; }
  /** Where each word of the paper stands, taken from the page itself. */
  words() {
    const o = this.page.getBoundingClientRect(), l = [], r = document.createRange(), x = this.c.getContext('2d'); for (const n of this.page.querySelectorAll('h2, p')) { const s = getComputedStyle(n), font = `${s.fontWeight} ${s.fontSize} ${s.fontFamily}`, space = s.letterSpacing === 'normal' ? '0px' : s.letterSpacing; x.font = font; const up = x.measureText('H').fontBoundingBoxAscent, t = n.firstChild; for (const m of t.data.matchAll(/\S+/g)) { r.setStart(t, m.index); r.setEnd(t, m.index + m[0].length); const b = r.getBoundingClientRect(); l.push({ t: m[0], x: b.left - o.left, y: b.top - o.top + up + (b.height - up - x.measureText('H').fontBoundingBoxDescent) / 2, font, space, ink: s.color }); } } return l;
  }
  /** p: 0 the paper stands still and is read, 1 one is through. top: where it is held. */
  draw(p, top) {
    const { page, c } = this, w = innerWidth, v = innerHeight, on = p > 0 && p < 1 && !!this.rim.cut; if (this.p === p && this.key === w + '/' + v + '/' + top) return; const first = this.p <= 0 || this.key !== w + '/' + v + '/' + top; this.p = p; this.key = w + '/' + v + '/' + top;
    c.hidden = !on; page.style.opacity = on || p >= 1 ? 0 : ''; if (!on) { if (c.width > 1) c.width = c.height = this.soft.width = this.soft.height = 1; this.said = null; return; }
    if (first || !this.said) { this.said = this.words(); this.high = page.offsetHeight; }
    const k = Math.min(devicePixelRatio || 1, w < 900 ? 1.75 : 2), W = Math.round(w * k), H = Math.round(v * k), x = c.getContext('2d'); if (c.width !== W || c.height !== H) { c.width = W; c.height = H; }
    const [X, Y, z] = this.rim.cut, [a, b, d] = hole(), cx = X + a * z, cy = Y + b * z, far = Math.hypot(w, v) / 2 / (d * z) * 1.12, S = Math.exp(Math.log(far) * p ** 1.5), e = smooth(0, .62, p), dx = Math.min((w / 2 - cx) * e, cx * (S - 1)), dy = (v / 2 - top - cy) * e, tx = cx + dx - cx * S, ty = top + cy + dy - cy * S, h = this.rim.clientHeight, line = this.rim.line ?? crestLine(w, 4), low = this.high;
    this.scale = S; x.setTransform(1, 0, 0, 1, 0, 0); x.globalCompositeOperation = 'source-over'; x.clearRect(0, 0, W, H); x.setTransform(k * S, 0, 0, k * S, k * tx, k * ty);
    x.fillStyle = PAPER; x.beginPath(); line.forEach(([q, y], i) => x.lineTo(i === 0 ? -w : i === line.length - 1 ? w * 2 : q, y)); x.lineTo(w * 2, low - 70 + 70 * .34); for (const [q, y] of TEAR) x.lineTo(q * w, low - 70 + 70 * y); x.lineTo(-w, low - 70 + 28); x.closePath(); x.fill();
    if (S < 4) { pleats(x, line, w, h, false); x.strokeStyle = 'rgba(255,255,255,.95)'; x.lineWidth = 1.4; x.beginPath(); line.forEach(([q, y], i) => i ? x.lineTo(q, y + .5) : x.moveTo(q, y + .5)); x.stroke(); }
    for (const t of this.said) { if ((t.x * S + tx) > w || (t.y * S + ty) - 90 * S > v) continue; x.font = t.font; x.letterSpacing = t.space; x.fillStyle = t.ink; x.fillText(t.t, t.x, t.y); }
    x.font = `900 ${z}px ${CUT}`; x.letterSpacing = '0px'; x.strokeStyle = '#fff'; x.lineWidth = 2.6; x.lineJoin = 'bevel'; x.strokeText('5', X, Y + .8); x.globalCompositeOperation = 'destination-out'; x.fillStyle = '#000'; x.fillText('5', X, Y);
    // the shadow of the paper on what lies behind it: drawn small, so that it is soft and costs little
    const f = 5, n = this.soft, sw = Math.ceil(w / f), sh = Math.ceil(v / f), deep = Math.min(S, 7); if (n.width !== sw || n.height !== sh) { n.width = sw; n.height = sh; }
    x.setTransform(1, 0, 0, 1, 0, 0); x.globalCompositeOperation = 'destination-over'; this.inner(x, k, S, tx, ty, X, Y, z, deep);
    x.globalCompositeOperation = 'source-over';
  }
  /** Paper all around with the number cut out, thrown as a shadow into the number. */
  inner(x, k, S, tx, ty, X, Y, z, deep) {
    const f = 5, n = this.soft, g = n.getContext('2d'), sw = n.width, sh = n.height; g.setTransform(1, 0, 0, 1, 0, 0); g.shadowColor = 'transparent'; g.globalCompositeOperation = 'source-over'; g.clearRect(0, 0, sw, sh); g.fillStyle = 'rgba(2,16,20,.62)'; g.fillRect(0, 0, sw, sh); g.globalCompositeOperation = 'destination-out'; g.fillStyle = '#000'; g.setTransform(S / f, 0, 0, S / f, (tx + 2 * deep) / f, (ty + 9 * deep) / f); g.font = `900 ${z}px ${CUT}`; g.filter = `blur(${(8 * deep / f).toFixed(2)}px)`; g.fillText('5', X, Y); g.filter = 'none';
    x.save(); x.setTransform(k * S, 0, 0, k * S, k * tx, k * ty); x.font = `900 ${z}px ${CUT}`; const m = x.measureText('5'); x.beginPath(); x.rect(X - 4, Y - m.actualBoundingBoxAscent - 4, m.width + 8, m.actualBoundingBoxAscent + m.actualBoundingBoxDescent + 8); x.clip(); x.setTransform(1, 0, 0, 1, 0, 0); x.imageSmoothingQuality = 'high'; x.drawImage(n, 0, 0, sw * f * k, sh * f * k); x.restore();
  }
}
