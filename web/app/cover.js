// The face of every saved thing: a square of paper that shows what it is. The same picture is used in lists, on the
// page, and printed on the bird that is folded from it. The same in Kotlin: ui/Cover.kt.
import { sort, endOf, clockOf, placeOf } from '../core/kinds.js';
import { site } from '../core/text.js';
import { hash } from '../core/schedule.js';
import { bare, colName } from '../core/unpack.js';

export const SHEET = ['#EE5434', '#F6AE22', '#86AD3E', '#17A39D', '#3F78EA', '#C9487F', '#FFA9B4', '#7F97A3'];
export const INK = '#10211F', PAPER = '#FCFCFA';
/** What is written on each of these papers: dark, but light on cobalt and mulberry. */
export const ON = [INK, INK, INK, INK, PAPER, PAPER, INK, INK];
/** The three voices, as in base.css. */
export const CUT = 'Cut, Own, serif', OWN = 'Own, serif', PLAIN = 'Plain, system-ui, sans-serif';
/** What is painted stays as it was painted. So the letters must be here first; nobody waits longer than four seconds for them. */
export const voices = () => Promise.race([Promise.all(['640 20px Own', '900 20px Cut', '440 20px Plain', '520 20px Plain', '640 20px Plain'].map(f => document.fonts.load(f))), new Promise(ok => setTimeout(ok, 4000))]).catch(() => {});
const FONT = OWN, num = h => h[0] === '#' ? [1, 3, 5].map(k => parseInt(h.slice(k, k + 2), 16)) : h.match(/\d+/g).map(Number);
export const tint = (a, b, t) => { const [x, y] = [num(a), num(b)]; return `rgb(${x.map((c, k) => Math.round(c + (y[k] - c) * t)).join()})`; };

// A word between these two signs is folded away: a flap of the topic's paper lies on it.
const HIDE = '\u0001', SHOW = '\u0002', plain = t => t.replace(/[\u0001\u0002]/g, ''), wide = (x, t) => x.measureText(plain(t)).width;
/** Breaks words into lines of at most w. Very long words are cut. */
export function wrap(x, text, w, most = 99) {
  const out = []; for (const para of text.split('\n')) { let line = ''; for (let word of para.split(/\s+/).filter(Boolean)) { if (line && wide(x, line + ' ' + word) > w) { out.push(line); line = ''; } while (wide(x, word) > w && word.length > 1) { let n = word.length - 1; while (n > 1 && x.measureText(word.slice(0, n)).width > w) n--; out.push(word.slice(0, n)); word = word.slice(n); if (out.length > most) return out; } line = line ? line + ' ' + word : word; if (out.length > most) return out; } if (line) out.push(line); } return out;
}
/** The largest letters with which the text fits its place. Returns where it ends. */
export function fit(x, text, left, top, w, h, max, min, { weight = 640, lead = 1.04, ink = INK, up, right } = {}) {
  let z = max, lines; const words = plain(text).split(/\s+/); for (;;) { x.font = `${weight} ${z}px ${FONT}`; x.letterSpacing = (weight > 560 ? -.01 : -.002) * z + 'px'; lines = wrap(x, text, w); if (lines.length * z * lead <= h && words.every(t => x.measureText(t).width <= w) && !(z > min * 1.2 && lines.some((l, k) => k && !text.includes(' ' + l) && !text.includes('\n' + l) && l.length < 4)) || z <= min) break; z = Math.max(min, z * .93); }
  const room = Math.max(1, Math.floor(h / (z * lead))); if (lines.length > room) { lines = lines.slice(0, room); lines[room - 1] = lines[room - 1].replace(/[\s,.;:]*$/, '') + ' …'; }
  x.fillStyle = ink; x.textBaseline = 'alphabetic'; x.textAlign = right ? 'right' : 'left'; const from = up ? top + h - lines.length * z * lead : top; lines.forEach((l, k) => { const y = from + z * (.8 + k * lead), a = l.indexOf(HIDE), b = l.indexOf(SHOW); if (a < 0 || b < a) return x.fillText(plain(l), right ? left + w : left, y); const X = left + wide(x, l.slice(0, a)), word = l.slice(a + 1, b), W = wide(x, word); x.fillText(l.slice(0, a), left, y); x.fillText(l.slice(b + 1), X + W, y); x.flap = [X - z * .06, y - z * .84, W + z * .12, z * 1.12]; if (x.open) { x.fillStyle = tint(x.dye, INK, .3); x.fillText(word, X, y); x.fillStyle = ink; } else { flap(x, ...x.flap, x.dye); x.fillStyle = ink; } }); x.textAlign = 'left'; x.letterSpacing = '0px'; return from + lines.length * z * lead;
}
/** A picture that fills its place; faces are more often above the middle. */
/** high: which part of a picture that is too tall is shown. Of a screenshot of a phone it is the upper part. */
export function fill(x, img, left, top, w, h, high = img.height > img.width * 1.7 ? .06 : .42) { const k = Math.max(w / img.width, h / img.height), sw = w / k, sh = h / k; x.drawImage(img, (img.width - sw) / 2, (img.height - sh) * high, sw, sh, left, top, w, h); }
const poly = (x, pts, ink) => { x.fillStyle = ink; x.beginPath(); pts.forEach(([a, b], k) => k ? x.lineTo(a, b) : x.moveTo(a, b)); x.closePath(); x.fill(); };

/** A small piece of paper folded down over a word, its corner cut. */
export function flap(x, left, top, w, h, dye) {
  const c = h * .28; x.save(); x.shadowColor = 'rgba(8,24,24,.4)'; x.shadowBlur = h * .16; x.shadowOffsetY = h * .05; poly(x, [[left, top], [left + w, top], [left + w, top + h - c], [left + w - c, top + h], [left, top + h]], dye); x.restore();
  poly(x, [[left, top], [left + w * .56, top], [left + w * .4, top + h], [left, top + h]], 'rgba(255,255,255,.13)'); poly(x, [[left + w, top + h - c], [left + w - c, top + h], [left + w - c, top + h - c]], tint(dye, '#FFFFFF', .45)); x.fillStyle = 'rgba(255,255,255,.5)'; x.fillRect(left, top, w, Math.max(1, h * .025));
}
/** The first letter of a title that says something: 'The Mill' is an M. */
export const initial = t => (t.trim().replace(/^(a|an|the|der|die|das|el|la|los|las|le|les|un|una)\s+(?=\S)/i, '').match(/[\p{L}\p{N}]/u)?.[0] ?? '').toUpperCase();
/** How the bare paper was folded once: pleats, slanted pleats, a fan, or nested roofs. So things of one place are siblings, not copies. */
export function pleated(x, s, n, dye) {
  const light = ON[SHEET.indexOf(dye)] === PAPER, lit = tint(dye, '#FFFFFF', light ? .03 : .13), dark = tint(dye, INK, light ? .15 : .07); x.save(); x.beginPath(); x.rect(0, 0, s, s); x.clip();
  if (n < 2) { x.translate(s / 2, s / 2); x.rotate(n * Math.PI / 9); for (let k = -6; k < 6; k++) { x.fillStyle = k & 1 ? lit : dark; x.fillRect(k * s / 7, -s, s / 7 + .5, 2 * s); } }
  else if (n === 2) for (let k = 0; k < 10; k++) { const a = -k * Math.PI / 20, b = -(k + 1) * Math.PI / 20; poly(x, [[0, s], [Math.cos(a) * 2 * s, s + Math.sin(a) * 2 * s], [Math.cos(b) * 2 * s, s + Math.sin(b) * 2 * s]], k & 1 ? lit : dark); }
  else for (let k = 9; k >= 0; k--) { const y = (k - 2) * s / 6; for (const [side, ink] of [[0, k & 1 ? lit : dark], [1, k & 1 ? dark : lit]]) poly(x, [[s / 2, y], [side * s, y + s * .3], [side * s, y + s * .3 + s / 6], [s / 2, y + s / 6]], ink); }
  x.restore();
}
/** Sheets lying on top of each other, the uppermost drawn by `f(x, w, h)`. */
function pile(x, s, left, top, w, h, f) {
  for (const [d, t] of [[.045, .30], [.022, .16]]) { x.save(); x.translate(left + s * d, top + s * d * .55); x.fillStyle = tint(PAPER, INK, t); x.fillRect(0, 0, w, h); x.restore(); }
  x.save(); x.shadowColor = 'rgba(8,24,24,.34)'; x.shadowBlur = s * .05; x.shadowOffsetY = s * .02; x.fillStyle = PAPER; x.fillRect(left, top, w, h); x.restore(); x.save(); x.beginPath(); x.rect(left, top, w, h); x.clip(); x.translate(left, top); f(w, h); x.restore();
}
/** Writing seen from afar: strokes as long as the words. */
function strokes(x, left, top, w, h, text, ink, most = 5) { const z = h / most, words = text.split(/\s+/).filter(Boolean); x.font = `600 ${z * .8}px ${FONT}`; const L = wrap(x, words.join(' ') || 'nothing yet', w, most).slice(0, most); x.fillStyle = ink; L.forEach((l, k) => x.fillRect(left, top + k * z, Math.max(z, Math.min(w, x.measureText(l).width)), z * .42)); }
function lines(x, w, h, L, title) { // a page of writing
  let y = h * .07; const m = w * .09; if (title) y = fit(x, title, m, y, w - 2 * m, h * .3, w * .1, w * .05) + h * .03; x.font = `430 ${w * .042}px ${FONT}`; x.fillStyle = tint(INK, PAPER, .22);
  for (const t of L) { for (const l of wrap(x, t, w - 2 * m, 30)) { if (y > h) return; x.fillText(l, m, y + w * .04); y += w * .06; } y += w * .025; }
}
/** One slide of a presentation. pictures: a map from src to a picture that can be drawn. */
export function slide(x, s, w, h, ink = '#000000', pictures) {
  x.fillStyle = s.bg; x.fillRect(0, 0, w, h);
  for (const o of s.items) { const X = o.x * w, Y = o.y * h, W = o.w * w, H = o.h * h; if (o.fill) { x.fillStyle = o.fill; x.fillRect(X, Y, W, H); }
    if (o.src) { const p = pictures?.get(o.src); if (p) x.drawImage(p, X, Y, W, H); continue; }
    if (o.cells) { const n = Math.max(...o.cells.map(r => r.length)), rh = H / o.cells.length; o.cells.forEach((r, k) => { x.fillStyle = k ? k % 2 ? 'rgba(16,33,31,.05)' : 'rgba(16,33,31,.10)' : 'rgba(16,33,31,.82)'; x.fillRect(X, Y + k * rh, W, rh); r.forEach((c, q) => { x.font = `${k ? 430 : 640} ${Math.min(rh * .5, h * .045)}px ${FONT}`; x.fillStyle = k ? ink : PAPER; x.fillText(c, X + W / n * q + w * .012, Y + (k + .66) * rh, W / n - w * .02); }); }); continue; }
    let k = 1, L; const lay = () => { let y = 0; L = []; for (const p of o.ps ?? []) { const z = p.z * h * k, dent = (p.d ?? 0) * h * .05 + (p.bu ? z * .9 : 0); x.font = `${p.b ? 700 : 430} ${z}px ${FONT}`; for (const [q, l] of wrap(x, p.t, W - dent - w * .02).entries()) { L.push({ l, y: y + z * .92, z, p, dent, first: !q }); y += z * 1.18; } y += z * .16; } return y; }; let tall = lay(); if (tall > H && H > h * .05) { k = Math.max(.45, H / tall); tall = lay(); k = Math.max(.4, k * Math.min(1, H / tall)); tall = lay(); }
    const top = Y + (o.v === 'c' ? Math.max(0, (H - tall) / 2) : o.v === 'b' ? Math.max(0, H - tall) : 0); for (const { l, y, z, p, dent, first } of L) { x.font = `${p.b ? 700 : 430} ${z}px ${FONT}`; x.fillStyle = p.ink ?? ink; x.textAlign = p.al === 'c' ? 'center' : p.al === 'r' ? 'right' : 'left'; x.fillText(l, p.al === 'c' ? X + W / 2 : p.al === 'r' ? X + W - w * .01 : X + dent + w * .01, top + y); if (p.bu && first && !p.al) { x.textAlign = 'left'; x.fillRect(X + dent - z * .62 + w * .01, top + y - z * .4, z * .2, z * .2); } } x.textAlign = 'left'; }
}
/** The first corner of a table, with the letters and numbers around it. */
function grid(x, w, h, g, dye) {
  const rh = h / 9.4, first = w * .11, cw = w * .30; x.fillStyle = PAPER; x.fillRect(0, 0, w, h); x.fillStyle = tint(PAPER, INK, .07); x.fillRect(0, 0, w, rh); x.fillRect(0, 0, first, h); x.fillStyle = dye; x.fillRect(first, rh, w, rh);
  for (let r = 0; r < 9; r++) for (let c = 0; c < 4; c++) { const t = g.rows[r]?.[c]; if (t == null || t === '') continue; x.font = `${r ? 440 : 660} ${rh * .43}px ${PLAIN}`; x.fillStyle = INK; const right = r && /^[^a-z]*\d[^a-z]*$/i.test(t); x.textAlign = right ? 'right' : 'left'; x.save(); x.beginPath(); x.rect(first + c * cw, 0, cw - 3, h); x.clip(); x.fillText(t, right ? first + (c + 1) * cw - cw * .08 : first + c * cw + cw * .07, rh * (r + 1.66)); x.restore(); }
  x.textAlign = 'center'; x.font = `520 ${rh * .36}px ${PLAIN}`; x.fillStyle = tint(INK, PAPER, .38); for (let c = 0; c < 4; c++) x.fillText(colName(c), first + (c + .5) * cw, rh * .64); for (let r = 0; r < 9; r++) x.fillText(r + 1, first / 2, rh * (r + 1.63)); x.textAlign = 'left';
  x.fillStyle = 'rgba(16,33,31,.13)'; for (let r = 1; r < 10; r++) x.fillRect(0, r * rh, w, Math.max(1, w / 500)); for (let c = 0; c < 4; c++) x.fillRect(first + c * cw, 0, Math.max(1, w / 500), h);
}
/** A recording: paper folded as deep as the sound. at: how much has been heard (0 to 1). */
export function pleats(x, w, h, wave, dye, { at = -1, night } = {}) {
  const n = wave?.length || 48, s = w / n, mid = h / 2; for (let k = 0; k < n; k++) { const a = Math.max(.05, wave ? wave[k] / 255 : .18 + .62 * Math.abs(Math.sin(k * .55) * Math.cos(k * .23))) * h * .48, X = k * s, on = at < 0 || (k + .5) / n <= at, light = on ? tint(dye, '#FFFFFF', .22) : night ? '#35565E' : '#D9E1DC', dark = on ? tint(dye, INK, .26) : night ? '#27454C' : '#C3CFC9'; poly(x, [[X, mid - a * .62], [X + s / 2, mid - a], [X + s / 2, mid + a], [X, mid + a * .62]], light); poly(x, [[X + s / 2, mid - a], [X + s, mid - a * .62], [X + s, mid + a * .62], [X + s / 2, mid + a]], dark); }
}
/** Holes along both edges, as in a film. through: the light of the sky falls in. */
function holes(x, s, through, ink = PAPER) { x.save(); if (through) x.globalCompositeOperation = 'destination-out'; x.fillStyle = through ? '#000' : ink; for (let k = 0; k < 8; k++) for (const X of [s * .022, s * .918]) x.fillRect(X, s * (.034 + k * .125), s * .06, s * .058); x.restore(); }

/** Paints the cover of thing i into a square of s. L: what is known about it (looks.js), img: its picture, paper: 0 to 7, through: real holes. */
export function paint(x, s, i, L = {}, { img, paper = 7, through, bare: plainly,  least = 0, open, tall = 1, stage } = {}) {
  const mute = plainly || stage, on = ON[paper & 7], kind = L?.pages && sort(i) === 'page' ? 'pdf' : sort(i), dye = SHEET[paper & 7], deep = tint(dye, INK, .16), pale = tint(dye, '#FFFFFF', .24), title = (i.title || i.note || L?.title || site(i.url) || i.file || '').trim(), m = s * .085; L ??= {}; x.dye = dye; x.open = open; x.save(); x.beginPath(); x.rect(0, 0, s, s); x.clip(); x.fillStyle = dye; x.fillRect(0, 0, s, s); const min = z => Math.max(z, least) * s; if (!img && kind !== 'thought') creases(x, s, i);
  const giant = (t, z = 1.1) => { x.fillStyle = deep; if (mute && !stage) { x.font = `900 ${s * (t === '“' ? 1.5 : .86)}px ${CUT}`; x.textAlign = 'center'; x.fillText(t, s / 2, s * (t === '“' ? 1.24 : .8)); } else { x.font = `900 ${s * z}px ${CUT}`; x.textAlign = 'right'; x.fillText(t, s * 1.04, s * 1.03); } x.textAlign = 'left'; }, foot = (t, ink = on) => { if (stage || mute && s < 300) return; x.font = `600 ${s * .052}px ${PLAIN}`; x.fillStyle = ink; x.fillText(t, m, s - m, s - 2 * m); };
  if (kind === 'thought') { x.fillStyle = PAPER; x.fillRect(0, 0, s, s); creases(x, s, i); if (mute) strokes(x, m * 1.3, m * 1.7, s * .72, s * .62, title, tint(dye, INK, .45)); else { const t = s * tall, q = tall > .75 ? t * .2 : m; /* so much of the sheet is seen: the words stay inside it */ fit(x, title, m, m, s - 2 * m, tall > .75 ? t - q - s * .04 : t - m * 1.6, s * .19, min(tall > .75 ? .062 : .046)); poly(x, [[s, t - q], [s, t], [s - q, t]], dye); poly(x, [[s, t - q], [s - q, t], [s - q * .95, t - q * .95]], pale); } }
  else if (kind === 'video') { if (img) { x.fillStyle = INK; x.fillRect(0, 0, s, s); x.save(); x.beginPath(); x.rect(s * .1, 0, s * .8, s); x.clip(); fill(x, img, s * .1, 0, s * .8, s); x.restore(); } else { x.fillStyle = deep; x.fillRect(0, 0, s * .1, s); x.fillRect(s * .9, 0, s * .1, s); if (mute) poly(x, [[s * .32, s * .2], [s * .8, s * .5], [s * .32, s * .8]], deep); else { poly(x, [[s * .56, s * .56], [s * .86, s * .74], [s * .56, s * .92]], deep); fit(x, title, s * .15, m, s * .7, s * .52, s * .13, min(.055), { ink: on }); } } holes(x, s, through, img ? PAPER : pale); if (L.secs) { x.font = `640 ${s * .06}px ${PLAIN}`; const t = clockOf(L.secs), w = x.measureText(t).width; x.fillStyle = INK; x.fillRect(s * .9 - w - s * .06, s * .9, w + s * .06, s * .1); x.fillStyle = PAPER; x.fillText(t, s * .87 - w, s * .97); } }
  else if (kind === 'audio') { if (img) { fill(x, img, 0, 0, s, s); x.fillStyle = 'rgba(16,33,31,.35)'; x.fillRect(0, 0, s, s); } else if (!mute) fit(x, title, m, m, s - 2 * m, s * .34, s * .11, min(.055), { ink: on }); x.save(); x.translate(0, s * (mute && !img ? .14 : .5)); pleats(x, s, s * (mute && !img ? .7 : .46), L.wave, img ? PAPER : tint(dye, INK, .24)); x.restore(); if (L.secs) { x.font = `640 ${s * .055}px ${PLAIN}`; x.fillStyle = img ? PAPER : on; x.textAlign = 'right'; x.fillText(clockOf(L.secs), s - m, s * (mute && !img ? .94 : .5)); x.textAlign = 'left'; } }
  else if (kind === 'table') { if (L.grid) grid(x, s, s, L.grid, dye); else { grid(x, s, s, { rows: [] }, dye); if (!mute) fit(x, title, s * .15, s * .28, s * .76, s * .5, s * .12, min(.06)); } }
  else if (kind === 'pdf' || kind === 'words' || kind === 'text') { giant('', 1); const w = s * .74, h = img ? w * Math.min(1.5, img.height / img.width) : w * 1.3; pile(x, s, s * .12, s * .1, w, h, (w, h) => { if (img) x.drawImage(img, 0, 0, w, h); else if (mute && !L.lines) strokes(x, w * .1, h * .12, w * .8, h * .5, title + ' ' + title, tint(INK, PAPER, .55), 6); else lines(x, w, h, L.lines ?? ['. . .'], mute || L.lines && L.lines[0]?.startsWith(title.slice(0, 12)) ? '' : title); }); }
  else if (kind === 'slides') { const r = L.ratio || 4 / 3, w = s * .8, h = w / r; pile(x, s, s * .08, (s - h) * .42, w, h, (w, h) => { if (img) x.drawImage(img, 0, 0, w, h); else if (mute) strokes(x, w * .1, h * .2, w * .7, h * .6, title, tint(INK, PAPER, .55), 4); else fit(x, title, w * .08, h * .2, w * .84, h * .6, w * .1, min(.05)); }); }
  else if (kind === 'book') { x.fillStyle = deep; x.fillRect(0, 0, s, s); const h = s * .86, w = img ? Math.min(s * .8, h * img.width / img.height) : h * .66, X = (s - w) / 2, Y = s * .07; x.save(); x.shadowColor = 'rgba(8,24,24,.45)'; x.shadowBlur = s * .06; x.shadowOffsetX = s * .02; x.fillStyle = dye; x.fillRect(X, Y, w, h); x.restore(); if (img) x.drawImage(img, X, Y, w, h); else if (mute) { x.font = `900 ${w * .8}px ${CUT}`; x.fillStyle = deep; x.textAlign = 'center'; x.fillText((title.match(/[\p{L}\p{N}]/u)?.[0] ?? 'B').toUpperCase(), X + w * .54, Y + h * .66); x.textAlign = 'left'; } else { fit(x, title, X + w * .16, Y + h * .08, w * .74, h * .6, w * .17, min(.055), { ink: on }); if (i.by || L.by) fit(x, i.by || L.by, X + w * .16, Y + h * .78, w * .74, h * .14, w * .075, w * .05, { weight: 480, ink: on }); } x.fillStyle = 'rgba(16,33,31,.16)'; x.fillRect(X, Y, w * .07, h); }
  else if (img) fill(x, img, 0, 0, s, s, kind === 'picture' ? .5 : .3);
  else if (kind === 'picture') { poly(x, [[0, s * .82], [s * .3, s * .5], [s * .52, s * .74], [s * .7, s * .58], [s, s * .84], [s, s], [0, s]], deep); x.fillStyle = pale; x.beginPath(); x.arc(s * .72, s * .3, s * .1, 0, 7); x.fill(); foot(title); }
  else if (kind === 'file') { giant('', 1); fit(x, '.' + (endOf(i.file) || 'file'), m, s * .3, s - 2 * m, s * .4, s * .36, s * .1, { ink: on }); if (!mute) foot(title); }
  else { const who = placeOf(i.url) || site(i.url); pleated(x, s, hash(i.id) % 4, dye); creases(x, s, i); giant(kind === 'post' ? '“' : initial(title) || initial(who) || 'R', kind === 'post' ? 1.9 : 1.14); if (!mute) fit(x, title, m, m, s - 2 * m, s * .62, s * .135, min(.055), { ink: on }); foot(who); }
  x.restore();
}
/** Every visit leaves a crease that stays: paper remembers. It lies in the bare paper, under the words, never across a picture. */
function creases(x, s, i) { const seen = i.log.filter(e => e[1] > 0).slice(-14); seen.forEach((e, k) => { const h = hash(i.id + k), a = (h % 628) / 100, d = ((h >>> 10) % 100 / 100 - .5) * s * .7, c = Math.cos(a), n = Math.sin(a), X = s / 2 + c * d, Y = s / 2 + n * d; for (const [o, ink] of [[0, 'rgba(8,24,24,.10)'], [s * .006, 'rgba(255,255,255,.20)']]) { x.strokeStyle = ink; x.lineWidth = Math.max(1, s * .006); x.beginPath(); x.moveTo(X + c * o - n * s * 2, Y + n * o + c * s * 2); x.lineTo(X + c * o + n * s * 2, Y + n * o - c * s * 2); x.stroke(); } }); }
/** What stands under the cover on a page that is longer than wide. */
export function under(x, w, top, h, i, { night } = {}) { x.fillStyle = night ? '#0F252A' : PAPER; x.fillRect(0, top, w, h - top); const ink = night ? '#EDF5F2' : INK, m = w * .064; if (i.cue) return void fit(x, i.cue, m, top + w * .145, w - 2 * m, h - top - w * .2, w * .049, w * .044, { ink, weight: 430, lead: 1.4 }); const y = i.kind === 'note' ? top + w * .06 : fit(x, i.title || i.note, m, top + w * .06, w - 2 * m, w * .3, w * .082, w * .05, { ink }); /* a thought already stands on its cover */ const t = i.ask || (i.kind === 'note' || i.log.some(e => e[1] > 0) ? '' : i.note); if (t && t !== i.title) fit(x, bare(t), m, y + w * .03, w - 2 * m, h - y - w * .1, w * .046, w * .044, { ink, weight: 430, lead: 1.4 }); }
