// What is known about a thing apart from what the person wrote: its picture, its length, its first lines, its words.
// Worked out once on this device and kept here; it can be made again at any time, so it does not travel.
import { files, looks, copies, words as kept, store } from './store.js';
import { sort, canOpen, endOf } from '../core/kinds.js';
import { change } from '../core/library.js';
import { videoId, minutes, site, gap } from '../core/text.js';
import { unpack, readText, wordsOf, bare, fromHtml } from '../core/unpack.js';
import { paint, slide, under, wrap } from './cover.js';

const known = new Map(), busy = new Map(), pictures = new Map(), heard = new Set();
export const onLook = f => { heard.add(f); return () => heard.delete(f); };
const tell = id => heard.forEach(f => f(id));

/** What is known right now; asks for more in the background. */
export function look(id) { if (known.has(id)) return known.get(id); known.set(id, null); const i = store.lib.items[id]; if (i) queue(() => looks.get(id).then(async L => { if (!L || L.v !== 1 || (L.again && Date.now() > L.again)) L = await gather(i).catch(() => L); if (L) { known.set(id, L); tell(id); } }).catch(() => {})); return null; }
// Two at a time: a library with a thousand things must not make the device hot.
const line = []; let running = 0; function queue(f) { line.push(f); next(); } function next() { while (running < 2 && line.length) { running++; line.pop()().finally(() => { running--; next(); }); } }
/** Everything that is needed to show it is at hand. */
export const ready = id => lookNow(id).then(L => pictureOf(id, L)).catch(() => null);
export async function lookNow(id) { const L = known.get(id); if (L) return L; const s = await looks.get(id).catch(() => null); if (s?.v === 1) { known.set(id, s); return s; } const i = store.lib.items[id]; return i ? gather(i) : null; }

/** The picture of a thing, ready to be drawn. The last forty stay in memory. */
export async function pictureOf(id, L = known.get(id)) { if (!L?.cover) return null; let p = pictures.get(id); if (p) { pictures.delete(id); pictures.set(id, p); return p; } p = createImageBitmap(L.cover).catch(() => null); pictures.set(id, p); if (pictures.size > 40) { const [old] = pictures.keys(); pictures.get(old).then(b => b?.close()); pictures.delete(old); } return p; }
export function forget(id) { known.delete(id); pictures.delete(id); tell(id); }
export async function drop(id) { known.delete(id); pictures.delete(id); await Promise.all([looks.drop(id), copies.drop(id), kept.drop(id)]).catch(() => {}); }
/** What was deleted more than `days` ago gives its room back: the words, the file and everything that was made from it. */
export async function clearOut(days = 30) {
  const now = Date.now(), gone = i => i.del && now - i.del >= days * 864e5; if (!days) { const items = { ...store.lib.items }; for (const i of Object.values(items)) if (i.del && (i.title || i.note)) items[i.id] = { ...change(i, { title: '', url: '', note: '', ask: '', answer: '', gist: '', tags: [], file: '', by: '', text: '' }, now), marks: [], older: [] }; store.set({ ...store.lib, items }); await store.flush(); }
  for (const box of [files, looks, copies, kept]) for (const id of await box.ids().catch(() => [])) { const i = store.lib.items[id]; if (i && gone(i)) { await box.drop(id).catch(() => {}); known.delete(id); pictures.delete(id); } }
}
/** Gives what was found before saving (in the sheet) to the saved thing. */
/** So many letters of one file are searched: about 700 closely written pages. */
const MOST = 2e6;
export async function adopt(id, L) { if (!L) return; const { text, copy, ...rest } = L; known.set(id, rest); await looks.put(id, rest); if (text) await kept.put(id, text.slice(0, MOST)); if (copy) await copies.put(id, copy); tell(id); }

/** Finds out about a thing. blob: its file, when it is not saved yet. */
export async function gather(i, blob, { store: keep = true } = {}) {
  if (busy.has(i.id)) return busy.get(i.id); const job = (async () => {
    let L = { v: 1 }; try { L = { v: 1, ...(i.kind === 'file' ? await ofFile(blob ?? await files.get(i.id), i) : i.kind === 'link' ? await ofLink(i) : { text: '' }) }; } catch (e) { L.why = e?.message; if (i.kind === 'link') L.again = Date.now() + 864e5; }
    if (keep) { await adopt(i.id, L); const now = store.item(i.id), more = {}; if (now) { const mins = L.secs ? Math.max(1, Math.round(L.secs / 60)) : L.text ? minutes(L.text) : L.pages ? L.pages * 2 : 0; if (mins && !now.mins) more.mins = Math.min(mins, 600); if (L.by && !now.by) more.by = L.by.slice(0, 120); if (L.about && !now.gist) more.gist = L.about.slice(0, 600); if (Object.keys(more).length) store.edit(i.id, more); } } return L;
  })().finally(() => busy.delete(i.id)); busy.set(i.id, job); return job;
}

// ---- pictures
const canvas = (w, h) => { const c = document.createElement('canvas'); c.width = Math.max(1, Math.round(w)); c.height = Math.max(1, Math.round(h)); return [c, c.getContext('2d')]; };
const pack = c => new Promise(ok => c.toBlob(ok, 'image/webp', .84));
async function shrink(src, most = 960) { const b = src instanceof Blob ? await createImageBitmap(src) : src, w = b.width ?? b.videoWidth, h = b.height ?? b.videoHeight, k = Math.min(1, most / Math.max(w, h)), [c, x] = canvas(w * k, h * k); x.fillStyle = '#FCFCFA'; x.fillRect(0, 0, c.width, c.height); x.drawImage(b, 0, 0, c.width, c.height); b.close?.(); return { cover: await pack(c), cw: c.width, ch: c.height }; }
const fetched = async (url, ms = 12000) => { const r = await fetch(url, { signal: AbortSignal.timeout(ms), credentials: 'omit' }); if (!r.ok) throw new Error('Not there: ' + r.status); return r; };
async function pictureFrom(...urls) { for (const u of urls) { if (!u) continue; try { const b = await (await fetched(u)).blob(); const p = await shrink(b); if (p.cw > 130) return p; } catch {} } return {}; }

// ---- files
async function ofFile(blob, i) {
  if (!blob) return { away: true }; const kind = sort(i);
  if (kind === 'picture') return shrink(blob);
  if (kind === 'video') return film(blob); if (kind === 'audio') return sound(blob);
  if (kind === 'pdf') return pdf(await blob.arrayBuffer());
  if (!canOpen(i.file) || blob.size > 8e7) return {};
  const d = await unpack(new Uint8Array(await blob.arrayBuffer()), i.file);
  if (d.sheet) { const s = await d.sheet(0), parts = []; let n = 0, cut = false; for (let k = 0; k < d.sheets.length && !cut; k++) { const t = k ? await d.sheet(k) : s; for (const r of t.rows) { const l = (r ?? []).filter(Boolean).join(' '); if (!l) continue; if ((n += l.length + 1) > MOST) { cut = true; break; } parts.push(l); } } return { ...(cut ? { cut } : {}), grid: { rows: Array.from({ length: Math.min(9, s.rows.length) }, (_, r) => (s.rows[r] ?? []).slice(0, 4).map(c => c ?? '')) }, sheets: d.sheets.length, rows: s.rows.length, cols: s.cols, text: parts.join('\n'), title: d.title, by: d.by }; }
  if (d.slides) { const [c, x] = canvas(960, 960 / d.ratio), p = await slidePictures(d, d.slides[0]); slide(x, d.slides[0], c.width, c.height, d.ink, p); return { cover: await pack(c), cw: c.width, ch: c.height, ratio: d.ratio, pages: d.slides.length, title: d.title, by: d.by, text: d.slides.map(s => s.items.flatMap(o => o.ps ? o.ps.map(p => p.t) : o.cells ? o.cells.flat() : []).join('\n')).join('\n\n') }; }
  const text = wordsOf(d.blocks), first = d.blocks.filter(b => b.t).slice(0, 14).map(b => bare(b.t).slice(0, 260)), out = { lines: first, text, title: d.title, by: d.by, chapters: d.chapters?.length };
  if (d.cover && d.box) { const b = await d.box.bytes(d.cover); if (b) Object.assign(out, await shrink(new Blob([b])).catch(() => ({}))); } return out;
}
export async function slidePictures(d, s) { const m = new Map(); for (const o of s.items) if (o.src && !m.has(o.src)) { const b = await d.box.bytes(o.src); if (b) m.set(o.src, await createImageBitmap(new Blob([b], endOf(o.src) === 'svg' ? { type: 'image/svg+xml' } : {})).catch(() => null)); } return m; }
function film(blob) { return new Promise((ok, no) => { const v = document.createElement('video'), url = URL.createObjectURL(blob), end = f => { clearTimeout(t); URL.revokeObjectURL(url); v.removeAttribute('src'); f(); }, t = setTimeout(() => end(() => no(new Error('This video cannot be shown here.'))), 15000); v.muted = true; v.playsInline = true; v.preload = 'auto'; v.onerror = () => end(() => no(new Error('This browser cannot play this kind of video.'))); v.onloadeddata = () => { v.currentTime = Math.min(v.duration * .12 || 0, 8); }; v.onseeked = async () => { const secs = v.duration, p = v.videoWidth ? await shrink(v).catch(() => ({})) : {}; end(() => ok({ ...p, secs: Number.isFinite(secs) ? secs : 0 })); }; v.src = url; }); }
/** 48 numbers: how loud each part is. */
export async function sound(blob) { if (blob.size > 6e7) return {}; const c = new OfflineAudioContext(1, 1, 22050), b = await c.decodeAudioData(await blob.arrayBuffer()), d = b.getChannelData(0), n = 48, out = new Float32Array(n), step = Math.floor(d.length / n) || 1; let top = 1e-6; for (let k = 0; k < n; k++) { let s = 0, m = 0; for (let q = k * step; q < (k + 1) * step && q < d.length; q += 7) { s += d[q] * d[q]; m++; } out[k] = Math.sqrt(s / (m || 1)); top = Math.max(top, out[k]); } return { secs: b.duration, wave: Array.from(out, v => Math.round(Math.sqrt(v / top) * 255)) }; }

let reader; export function pdfReader() { return reader ??= import('../lib/pdf/pdf.js').then(m => { m.GlobalWorkerOptions.workerSrc = new URL('../lib/pdf/pdf.worker.js', import.meta.url).href; return m; }); }
export async function openPdf(data) { const m = await pdfReader(), base = new URL('../lib/pdf/', import.meta.url).href; return m.getDocument({ data, standardFontDataUrl: base + 'fonts/', cMapUrl: base + 'cmaps/', cMapPacked: true, useWasm: false, enableXfa: false, isEvalSupported: false }).promise; }
export async function pageOf(doc, n, width) { const p = await doc.getPage(n), v = p.getViewport({ scale: 1 }), [c, x] = canvas(width, width * v.height / v.width); x.fillStyle = '#fff'; x.fillRect(0, 0, c.width, c.height); await p.render({ canvasContext: x, canvas: c, viewport: p.getViewport({ scale: width / v.width }) }).promise; p.cleanup(); return c; }
/** Programs often write a placeholder where the author belongs. */
const person = s => { s = String(s ?? '').trim(); return /^(\(?anonymous\)?|unknown|unspecified|user|admin(istrator)?|owner|author|default|root|test|microsoft.*|windows.*|hp|dell|lenovo|python-docx|openpyxl|apache poi)$/i.test(s) || /[\\@]/.test(s) ? '' : s.slice(0, 120); };
async function pdf(data) { const d = await openPdf(data), c = await pageOf(d, 1, 760), meta = await d.getMetadata().catch(() => null), parts = []; let n = 0; for (let k = 1; k <= d.numPages && n < MOST; k++) { const t = (await (await d.getPage(k)).getTextContent()).items.map(x => x.str + (x.hasEOL ? '\n' : '')).join(''); parts.push(t); n += t.length; } const out = { ...(parts.length < d.numPages ? { cut: true } : {}), cover: await pack(c), cw: c.width, ch: c.height, pages: d.numPages, text: parts.join('\n\f'), title: meta?.info?.Title?.trim() || '', by: person(meta?.info?.Author) }; d.loadingTask.destroy(); return out; }

// ---- addresses. A page in a browser may only read from places that allow it; these do, without a key and without cost.
const json = async u => (await fetched(u)).json(), enc = encodeURIComponent;
async function ofLink(i) {
  const u = i.url, yt = videoId(u); let m;
  if (yt) { const o = await json(`https://www.youtube.com/oembed?format=json&url=${enc('https://www.youtube.com/watch?v=' + yt)}`); return { title: o.title, by: o.author_name, ...await pictureFrom(`https://i.ytimg.com/vi/${yt}/maxresdefault.jpg`, `https://i.ytimg.com/vi/${yt}/hqdefault.jpg`) }; }
  if (/^https?:\/\/(www\.|player\.)?vimeo\.com\//.test(u)) { const o = await json('https://vimeo.com/api/oembed.json?width=960&url=' + enc(u)); return { title: o.title, by: o.author_name, secs: o.duration, about: bare(o.description ?? '').slice(0, 400), ...await pictureFrom(o.thumbnail_url) }; }
  if (/^https?:\/\/open\.spotify\.com\//.test(u)) { const o = await json('https://open.spotify.com/oembed?url=' + enc(u)); return { title: o.title, by: 'Spotify', ...await pictureFrom(o.thumbnail_url) }; }
  if (/^https?:\/\/(www\.|m\.)?soundcloud\.com\//.test(u)) { const o = await json('https://soundcloud.com/oembed?format=json&url=' + enc(u)); return { title: o.title, by: o.author_name, ...await pictureFrom(o.thumbnail_url) }; }
  if (m = /^https?:\/\/([a-z-]+)\.(?:m\.)?wikipedia\.org\/wiki\/([^?#]+)/.exec(u)) { const base = `https://${m[1]}.wikipedia.org/api/rest_v1/page/`, s = await json(base + 'summary/' + m[2]), html = await fetched(base + 'html/' + m[2]).then(r => r.text()).catch(() => ''), blocks = html ? clean(fromHtml(html).blocks) : []; return { title: s.title, by: 'Wikipedia', about: s.extract, lines: [s.extract], ...await pictureFrom(s.originalimage?.source?.includes('/thumb/') ? s.originalimage.source : s.thumbnail?.source?.replace(/\/\d+px-/, '/960px-'), s.thumbnail?.source), text: wordsOf(blocks), copy: blocks.length ? { blocks, title: s.title, by: 'Wikipedia' } : null }; }
  if (m = /^https?:\/\/github\.com\/([\w.-]+)\/([\w.-]+)/.exec(u)) { const r = await json(`https://api.github.com/repos/${m[1]}/${m[2]}`), md = await fetch(`https://api.github.com/repos/${m[1]}/${m[2]}/readme`, { headers: { accept: 'application/vnd.github.html' }, signal: AbortSignal.timeout(12000) }).then(r => r.ok ? r.text() : '').catch(() => ''), blocks = md ? fromHtml(md).blocks : []; return { title: r.name, by: r.owner?.login, about: r.description ?? '', lines: [r.description ?? '', ...blocks.filter(b => b.t).slice(0, 8).map(b => bare(b.t))], text: wordsOf(blocks), copy: blocks.length ? { blocks, title: r.full_name, by: 'GitHub' } : null, ...await pictureFrom(`https://opengraph.githubassets.com/1/${m[1]}/${m[2]}`) }; }
  if (m = /^https?:\/\/arxiv\.org\/(?:abs|pdf)\/([\w./-]+?)(?:\.pdf)?(?:[?#].*)?$/.exec(u)) return pdf(await (await fetched('https://arxiv.org/pdf/' + m[1], 40000)).arrayBuffer());
  if (/^https:\/\/(upload\.wikimedia\.org)\//.test(u) && sort(i) === 'picture') return pictureFrom(u);
  return {};
}
const clean = b => b.filter(x => x.k !== 'img').map(x => x.t ? { ...x, t: x.t.replace(/\[(\d+|[a-z]|note \d+|citation needed|edit)\]/g, '') } : x);
/** A page handed over by the save button in the bookmarks. */
export function fromPage({ html, title, by, about, picture }) { const { blocks } = fromHtml(html), text = wordsOf(blocks), L = { v: 1, title, by, about, text, lines: blocks.filter(b => b.t).slice(0, 10).map(b => bare(b.t).slice(0, 260)), copy: text.length > 300 ? { blocks, title, by } : null }; return picture ? shrink(picture).then(p => ({ ...L, ...p }), () => L) : Promise.resolve(L); }

// ---- covers on the page
/** A canvas with the cover of i. It paints itself again when more is known. */
/** bare: its title stands beside it, so the cover does not say it again. least: how small letters may get (part of the size). */
/** What a thing looks like while it is asked about: a word may be folded away. By id; only during a revisit. */
export const veil = new Map();
/** A thought does not come back whole. Its question stands there, or one word of it is folded away. */
export const veiled = i => { if (i.kind !== 'note') return null; if (i.ask) return { ...i, title: i.ask, cue: 'Say it to yourself first.' }; const g = gap(i.title, i.log.length); return g && { ...i, title: i.title.slice(0, g[0]) + '\u0001' + i.title.slice(...g) + '\u0002' + i.title.slice(g[1]), cue: 'One word is folded away.' }; };
/** `as`: painted like this, whatever the library says. `open`: the folded word is shown. */
export function cover(i, size, { bare, least, as, open, tall, stage } = {}) { const c = document.createElement('canvas'); c.className = 'cover'; c.setAttribute('aria-hidden', 'true'); c.dataset.look = i.id; c.how = { bare, least, as, open, tall, stage }; c.again = tall => { c.how.tall = tall; return draw(c, i); }; const k = Math.min(devicePixelRatio || 1, 2); c.width = c.height = Math.round(size * k); c.ready = draw(c, i); return c; }
async function draw(c, i) { const L = look(i.id), now = c.how.as ?? store.lib.items[i.id] ?? i, paper = store.lib.topics[now.topic]?.paper ?? 7; const x = c.getContext('2d'); if (!L?.cover || !pictures.has(i.id)) paint(x, c.width, now, L ?? {}, { ...c.how, paper }); if (L?.cover) { const img = await pictureOf(i.id, L); if (img) paint(x, c.width, now, L, { ...c.how, paper, img }); } c.flap = x.flap?.map(v => v / c.width); }
onLook(id => document.querySelectorAll(`canvas[data-look="${CSS.escape(id)}"]`).forEach(c => { const i = store.lib.items[id]; if (i) draw(c, i); }));
/** What is printed on the bird: the cover, and below it the rest of the page when it is unfolded. */
export async function print(id, size, long = 0) { const i = size > 300 && veil.get(id) || store.lib.items[id]; if (!i) return null; const L = long ? await lookNow(id).catch(() => null) : look(id); const img = await pictureOf(id, L), [c, x] = canvas(size, size), paper = store.lib.topics[i.topic]?.paper ?? 7; const down = 1 + Math.max(long, 0) / 2, over = 1 + Math.max(-long, 0) / 2, night = document.documentElement.classList.contains('night'); x.scale(1 / over, 1 / down); paint(x, size, i, L ?? {}, { img, paper, through: !long }); if (long > 0) under(x, size, size, size * down, i, { night }); if (long < 0) { x.translate(size, 0); under(x, size * (over - 1), 0, size, i, { night }); } return c; }
