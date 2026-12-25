// What stands on the screen, painted once more: a page folds exactly as it was left, and lies there exactly as it unfolded.
import { wrap } from './cover.js';

/** Pages the world may take a picture of, by the id of their thing. */
export const faces = new Map();
const split = (s, at) => { const out = []; let deep = 0, one = ''; for (const c of s) { if (c === '(') deep++; if (c === ')') deep--; if (c === at && !deep) { if (one.trim()) out.push(one.trim()); one = ''; } else one += c; } if (one.trim()) out.push(one.trim()); return out; };
const inside = s => s.slice(s.indexOf('(') + 1, s.lastIndexOf(')'));
/** '100%', '12px', 'calc(100% - 13px)' in px, of a side that is so long. */
const px = (s, of) => { let n = 0; for (const [, sign, v, u] of s.matchAll(/([+-]?)\s*([\d.]+)(px|%)/g)) n += (sign === '-' ? -1 : 1) * v * (u === '%' ? of / 100 : 1); return n; };
const TO = { 'to top': 0, 'to right': 90, 'to bottom': 180, 'to left': 270 };

function gradient(x, text, r) {
  const p = split(inside(text), ','), a = (/deg$/.test(p[0]) ? parseFloat(p.shift()) : TO[p[0]] != null ? TO[p.shift()] : 180) * Math.PI / 180, sx = Math.sin(a), sy = -Math.cos(a), L = Math.abs(r.width * sx) + Math.abs(r.height * sy), X = r.x + r.width / 2, Y = r.y + r.height / 2, g = x.createLinearGradient(X - sx * L / 2, Y - sy * L / 2, X + sx * L / 2, Y + sy * L / 2);
  const stops = p.map(s => { const q = split(s, ' '); return [q[0], q[1] ? px(q[1], L) / L : null]; }); stops[0][1] ??= 0; stops.at(-1)[1] ??= 1;
  stops.forEach((s, k) => { if (s[1] == null) { let z = k; while (stops[z][1] == null) z++; s[1] = stops[k - 1][1] + (stops[z][1] - stops[k - 1][1]) / (z - k + 1); } g.addColorStop(Math.min(1, Math.max(0, s[1])), s[0]); }); return g;
}
/** Paints `node` with all that is in it into a square of `size`; a page that is longer than wide is squeezed into it. */
export function photo(node, size) {
  const R = node.getBoundingClientRect(), c = document.createElement('canvas'), x = c.getContext('2d'); c.width = c.height = size; if (!R.width || !R.height) return c; x.scale(size / R.width, size / R.height); x.translate(-R.x, -R.y);
  const pen = s => { x.font = `${s.fontWeight} ${s.fontSize} ${s.fontFamily}`; x.letterSpacing = s.letterSpacing === 'normal' ? '0px' : s.letterSpacing; x.fillStyle = s.color; x.textAlign = 'left'; x.textBaseline = 'alphabetic'; };
  const words = (n, s) => { const t = n.data, reach = document.createRange(); pen(s); const up = x.measureText('H').fontBoundingBoxAscent; for (const m of t.matchAll(/\S+/g)) { reach.setStart(n, m.index); reach.setEnd(n, m.index + m[0].length); const rs = reach.getClientRects(); if (!rs.length) continue; if (rs.length === 1) { x.fillText(m[0], rs[0].x, rs[0].y + up); continue; } for (let k = 0; k < m[0].length; k++) { reach.setStart(n, m.index + k); reach.setEnd(n, m.index + k + 1); const q = reach.getClientRects()[0]; if (q) x.fillText(m[0][k], q.x, q.y + up); } } };
  const walk = n => {
    const s = getComputedStyle(n), r = n.getBoundingClientRect(); if (s.display === 'none' || s.opacity === '0' || s.position === 'fixed' && n !== node || n.classList.contains('sr') || !r.width || !r.height) return; x.save(); x.globalAlpha *= +s.opacity;
    if (s.clipPath.startsWith('polygon')) { x.beginPath(); for (const p of split(inside(s.clipPath), ',')) { const [a, b] = split(p, ' '); x.lineTo(r.x + px(a, r.width), r.y + px(b, r.height)); } x.closePath(); x.clip(); } else if (s.overflow !== 'visible') { x.beginPath(); x.rect(r.x, r.y, r.width, r.height); x.clip(); }
    x.fillStyle = s.backgroundColor; x.fillRect(r.x, r.y, r.width, r.height); if (s.backgroundImage !== 'none') for (const g of split(s.backgroundImage, ',').reverse()) if (g.startsWith('linear')) try { x.fillStyle = gradient(x, g, r); x.fillRect(r.x, r.y, r.width, r.height); } catch {}
    const line = parseFloat(s.borderBottomWidth); if (line) { x.fillStyle = s.borderBottomColor; x.fillRect(r.x, r.bottom - line, r.width, line); }
    if (n instanceof HTMLCanvasElement || n instanceof HTMLImageElement || n instanceof HTMLVideoElement) { const w = n.videoWidth ?? n.naturalWidth ?? n.width, h = n.videoHeight ?? n.naturalHeight ?? n.height; if (w && h) { const k = s.objectFit === 'cover' ? Math.max(r.width / w, r.height / h) : s.objectFit === 'contain' ? Math.min(r.width / w, r.height / h) : 0, W = k ? w * k : r.width, H = k ? h * k : r.height, [a = '50%', b = '50%'] = s.objectPosition.split(' '); x.beginPath(); x.rect(r.x, r.y, r.width, r.height); x.clip(); try { x.drawImage(n, r.x + px(a, r.width - W), r.y + px(b, r.height - H), W, H); } catch {} } }
    else if (n instanceof SVGSVGElement) { const [, , w, h] = n.viewBox.baseVal ? [0, 0, n.viewBox.baseVal.width, n.viewBox.baseVal.height] : [0, 0, 24, 24]; x.translate(r.x, r.y); x.scale(r.width / w, r.height / h); for (const p of n.querySelectorAll('path')) { const q = getComputedStyle(p), d = new Path2D(p.getAttribute('d')); if (q.fill !== 'none') { x.fillStyle = q.fill; x.fill(d); } if (q.stroke !== 'none') { x.strokeStyle = q.stroke; x.lineWidth = parseFloat(q.strokeWidth); x.lineCap = q.strokeLinecap; x.lineJoin = q.strokeLinejoin; x.stroke(d); } } }
    else if (n instanceof HTMLTextAreaElement || n instanceof HTMLInputElement) { const t = n.value || n.placeholder, left = r.x + parseFloat(s.paddingLeft), z = parseFloat(s.lineHeight) || parseFloat(s.fontSize) * 1.4; pen(s); if (!n.value) x.globalAlpha *= .7; wrap(x, t, r.width - parseFloat(s.paddingLeft) - parseFloat(s.paddingRight), 40).forEach((l, k) => x.fillText(l, left, r.y + parseFloat(s.paddingTop) + z * (k + .72))); }
    else for (const k of n.childNodes) k.nodeType === 3 ? words(k, s) : k.nodeType === 1 && walk(k);
    x.restore();
  }; walk(node); return c;
}
