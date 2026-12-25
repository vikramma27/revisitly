// Words: reading what was shared, tidy addresses, key words, a guess for the topic, a question from a note, forgiving search.
// No model is needed for any of this. The same in Kotlin: core/Text.kt.
const JUNK = /^(utm_\w+|fbclid|gclid|dclid|msclkid|igshid|igsh|si|mc_cid|mc_eid|_hs\w+|vero_\w+|ref_src|ref_url|spm|s_cid|yclid|share_id|feature)$/i;
const STOP = new Set(('a about above after again all also am an and any are as at be because been before being below between both but by can could did do does doing down during each few for from further get gets got had has have having he her here hers him his how however i if in into is it its itself just let like made make many may me more most much must my new no nor not now of off on once one only or other our out over own per s same she should so some such t than that the their them then there these they this those through to too under until up us use used using very via was way we were what when where which while who whom why will with without would you your yours com www http https html php').split(' '));
export const fold = s => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
export const words = s => fold(s).match(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu) ?? [];
const strong = s => words(s).filter(w => w.length > 2 && !STOP.has(w) && !/^\d+$/.test(w));

const FILE = /^(?!www\.|.*\.com\.)[^/]+\.(js|ts|jsx|tsx|css|html?|json|xml|csv|tsv|txt|md|pdf|docx?|xlsx?|pptx?|odt|ods|odp|epub|zip|rar|png|jpe?g|gif|webp|svg|heic|mp3|m4a|wav|ogg|mp4|mov|mkv|webm|exe|apk|py|java|kt|cpp|php|rb|sql|log|ini|yml|yaml)$/i; // a name of a file, not an address
/** Any shared text: takes out the first address and what else was said. */
export function shared(text) {
  const bare = (text ?? '').trim(), m = (text ?? '').match(/https?:\/\/[^\s<>"]+/i) ?? (FILE.test(bare) ? null : bare.match(/^(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:\/[^\s<>"]*)?$/i));
  if (!m) return { url: '', rest: (text ?? '').trim() };
  let raw = m[0]; const tail = raw.match(/[).,;:!?'\]]+$/); if (tail && !(raw.includes('(') && tail[0].startsWith(')'))) raw = raw.slice(0, -tail[0].length);
  return { url: cleanUrl(/^https?:/i.test(raw) ? raw : 'https://' + raw), rest: text.replace(m[0], ' ').replace(/\s+/g, ' ').replace(/^[\s\-–|:"“”]+|[\s\-–|:"“”]+$/g, '') };
}
export function cleanUrl(url) {
  try { const u = new URL(url.trim()); if (!/^https?:$/.test(u.protocol)) return ''; const keep = [...u.searchParams].filter(([k]) => !JUNK.test(k)); const q = keep.map(([k, v]) => encodeURIComponent(k) + (v ? '=' + encodeURIComponent(v) : '')).join('&'); return u.origin + u.pathname + (q ? '?' + q : '') + (u.hash.length > 1 && !/^#(:~:|xtor|utm)/.test(u.hash) ? u.hash : ''); } catch { return ''; }
}
/** Two addresses of the same page have the same key. Capitals in a path can mean another page, and so can what follows #/ or #!. */
export const pageKey = url => { const v = videoId(url); return v ? 'yt:' + v : cleanUrl(url).replace(/^https?:\/\/(www\.|m\.|mobile\.)?/, '').replace(/#(?![!/]).*$/, '').replace(/\/$/, ''); };
export const site = url => { try { return new URL(url).hostname.replace(/^(www|m|mobile)\./, ''); } catch { return ''; } };
export function videoId(url) { const m = (url ?? '').match(/^https?:\/\/(?:www\.|m\.|music\.)?(?:youtube\.com\/(?:watch\?(?:[^#]*&)?v=|shorts\/|live\/|embed\/)|youtu\.be\/)([\w-]{11})/); return m ? m[1] : ''; }
export function titleFrom(url) {
  try { const u = new URL(url), last = decodeURIComponent(u.pathname.split('/').filter(Boolean).pop() ?? '').replace(/\.\w{2,5}$/, '').replace(/[-_+]+/g, ' ').trim(); if (last.length < 4 || !/\p{L}{3}/u.test(last) || (/\d/.test(last) && !/ /.test(last))) return site(url); return last[0].toUpperCase() + last.slice(1); } catch { return ''; }
}

export function keywords(text, n = 4) {
  const count = new Map(), first = new Map(), all = strong(text); all.forEach((w, i) => { count.set(w, (count.get(w) ?? 0) + 1); if (!first.has(w)) first.set(w, i); });
  return [...count].map(([w, c]) => [w, c * (1 + Math.min(w.length, 12) / 12) - first.get(w) / (all.length || 1) * .5]).sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? -1 : 1)).slice(0, n).map(x => x[0]);
}
/** The topic whose things use the same words. '' when none fits well. */
export function guessTopic(text, topics, items) {
  const mine = new Set(strong(text)); if (!mine.size) return '';
  const bags = topics.map(t => { const b = new Map(); const add = (s, k) => { for (const w of new Set(strong(s))) b.set(w, (b.get(w) ?? 0) + k); }; add(t.name, 4); for (const i of items) if (i.topic === t.id) add([i.title, i.tags.join(' '), i.gist, site(i.url)].join(' '), 1); return b; });
  let best = '', top = 0;
  topics.forEach((t, k) => { let s = 0; for (const w of mine) { const c = bags[k].get(w); if (!c) continue; const known = bags.filter(b => b.has(w)).length; s += Math.min(c, 4) * Math.log(1 + topics.length / known); } s /= Math.sqrt(mine.size); if (s > top + 1e-9) { top = s; best = t.id; } });
  return top >= .55 ? best : '';
}
/** A question from the person's own words: the key word of the best sentence is left out. null when there is too little. */
export function questionFrom(note, title = '') {
  const parts = (note ?? '').replace(/\s+/g, ' ').match(/[^.!?。]+[.!?。]?/g)?.map(s => s.trim()).filter(s => { const n = s.split(' ').length; return n >= 5 && n <= 40; }) ?? []; if (!parts.length) return null;
  const key = keywords(note + ' ' + title, 24).filter(w => !DULL.has(w)).slice(0, 12), inTitle = new Set(strong(title)); let best = null;
  for (const s of parts) { const ws = strong(s); const w = key.find(k => ws.includes(k) && !inTitle.has(k)) ?? key.find(k => ws.includes(k)); if (!w) continue; const score = ws.filter(x => key.includes(x)).length / Math.sqrt(ws.length); if (!best || score > best.score + 1e-9) best = { s, w, score }; }
  if (!best) return null; const found = best.s.match(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu).find(x => fold(x) === best.w);
  return { ask: best.s.replace(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu, x => fold(x) === best.w ? '_____' : x), answer: found }; // everywhere, or the sentence would give it away
}
/** Is a question that a small language model wrote no good for something called [title]? It repeats the title, or a longer answer stands mostly in the question already. A short answer may: "A steel bridge or a stone one?" */
export function amiss({ ask, answer }, title = '') {
  const bag = s => strong(s).filter(w => !DULL.has(w)), a = bag(ask), b = bag(answer), old = b.filter(x => a.some(y => x === y || Math.min(x.length, y.length) > 3 && (x.startsWith(y) || y.startsWith(x)))).length;
  return words(ask).join(' ') === words(title).join(' ') || b.length > 3 && old * 2 > b.length;
}

const DULL = new Set('behind under over without within stay stays stayed keep keeps kept goes come comes take takes took put puts use used uses using need needs want wants very really always never often sometimes every different same thing things way ways until while also into onto upon there their they them these those which where whose right better well something anything nothing everything someone anyone everyone somebody anybody everybody nobody none somewhere anywhere everywhere nowhere somehow anyway another others else instead maybe perhaps almost quite rather enough even ever yet still though although actually already usually simply mostly together around away back little lot lots several various bit ones cannot getting give gives given going gone done seem seems become becomes became happen happens said says tell tells know knows known think thinks look looks means try tries myself yourself himself herself ourselves themselves don doesn didn isn aren wasn weren won wouldn couldn shouldn hasn haven hadn'.split(' '));
/** The word of a thought that is folded away when it comes back, another one each time: [from, to]. null: there is too little to ask about. */
export function gap(text, turn = 0) {
  const all = [...text.matchAll(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu)].map((m, k) => ({ a: m.index, b: m.index + m[0].length, w: fold(m[0]), k })); if (all.length < 3) return null; const count = new Map(); for (const x of all) count.set(x.w, (count.get(x.w) ?? 0) + 1);
  for (const x of all) x.v = (/^[0-9]+$/.test(x.w) ? 1.6 : x.w.length > 2 && !STOP.has(x.w) && !DULL.has(x.w) ? Math.min(x.w.length, 12) / 12 + .25 * x.k / all.length : 0) * (count.get(x.w) > 1 ? 0 : 1) * (x.a > 140 ? .2 : 1); // a word that is there twice would give itself away; on a small sheet the end of a long thought may not be seen
  const good = all.filter(x => x.v > 0).sort((p, q) => q.v - p.v || p.k - q.k); if (!good.length) return null; const g = good[turn % Math.min(3, good.length)]; return [g.a, g.b];
}
function near(a, b, max) { // letters wrong, missing, too many or swapped
  if (Math.abs(a.length - b.length) > max) return false; let p2 = null, p = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) { const c = [i]; let low = i; for (let j = 1; j <= b.length; j++) { c[j] = Math.min(p[j] + 1, c[j - 1] + 1, p[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) c[j] = Math.min(c[j], p2[j - 2] + 1); if (c[j] < low) low = c[j]; } if (low > max) return false; p2 = p; p = c; }
  return p[b.length] <= max;
}
/** Every word has to be found somewhere; small slips of the finger are forgiven. extra(id): more text of a thing (a kept copy of the page). */
/** Every word of a long text once, one on each line: what `search` looks through instead of the text. */
export const bag = text => { const all = new Set(); for (let a = 0; a < text.length;) { let b = Math.min(text.length, a + 8192); while (b < text.length && b > a + 4096 && !/\s/.test(text[b])) b--; for (const w of words(text.slice(a, b))) all.add(w); a = b; } return [...all].join('\n'); };
/** Chinese, Japanese and Korean writing: there one or two signs are a word, and no gaps stand between words. */
const dense = w => /[\u1100-\u11ff\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af\uf900-\ufaff]/.test(w);
const letters = (s, a, b) => { let m = 0; for (let i = a; i < b; i++) m |= 1 << (s.charCodeAt(i) & 31); return m; }, bits = n => { let k = 0; while (n) { n &= n - 1; k++; } return k; };
/** How well a word is met by the words of a bag. Slips of the finger are looked for only when nothing better is known. */
function within(w, b, known) {
  if (!b) return 0; let top = 0;
  for (let k = b.indexOf(w); k >= 0; k = b.indexOf(w, k + 1)) { const e = k + w.length; if (!k || b[k - 1] === '\n') { if (e === b.length || b[e] === '\n') return 1; top = .85; } else if ((w.length > 2 || dense(w)) && top < .55) top = .55; }
  if (top || known >= .35 || w.length < 4) return top; const most = w.length > 7 ? 2 : 1, mine = letters(w, 0, w.length);
  for (let a = 0; a < b.length;) { let e = b.indexOf('\n', a); if (e < 0) e = b.length; const z = e - a > w.length + 1 ? a + w.length : e; if (z - a >= w.length - most && bits(mine ^ letters(b, a, z)) <= 2 * most && near(w, b.slice(a, z), most)) return .35; a = e + 1; } return 0;
}
export function search(query, items, topicName, extra, keep, inside) {
  const q = words(query); if (!q.length) return [];
  return items.map(i => {
    if (keep && !keep(i)) return null; const fields = [[i.title, 5], [i.tags.join(' '), 4], [topicName(i.topic), 3], [i.note + ' ' + i.ask + ' ' + i.answer, 2], [i.gist, 2], [site(i.url) + ' ' + i.file + ' ' + (i.by ?? ''), 2], [(i.marks ?? []).filter(m => !m[3]).map(m => m[2]).join(' '), 2], [(i.text ?? '') + ' ' + (extra?.(i.id) ?? ''), 1]].map(([s, k]) => [words(s), k]); let sum = 0;
    for (const w of q) { let best = 0; for (const [ws, k] of fields) for (const x of ws) { const m = x === w ? 1 : x.startsWith(w) ? .85 : (w.length > 2 || dense(w)) && x.includes(w) ? .55 : w.length > 3 && near(w, x.length > w.length + 1 ? x.slice(0, w.length) : x, w.length > 7 ? 2 : 1) ? .35 : 0; if (m * k > best) best = m * k; } if (best < 1 && inside) best = Math.max(best, within(w, inside(i.id), best)); if (!best) return null; sum += best; }
    return { i, score: sum / q.length };
  }).filter(Boolean).sort((a, b) => b.score - a.score || b.i.at - a.i.at).map(x => x.i);
}

const KINDS = { video: 'video videos film films clip clips', pdf: 'pdf pdfs', picture: 'picture pictures photo photos image images screenshot screenshots', audio: 'audio recording recordings podcast podcasts song songs voice', table: 'spreadsheet spreadsheets excel table tables xlsx csv', words: 'document documents docx', slides: 'presentation presentations slides powerpoint pptx', book: 'book books epub', thought: 'thought thoughts note notes', page: 'page pages article articles link links website', post: 'post posts' };
const KIND = new Map(Object.entries(KINDS).flatMap(([k, l]) => l.split(' ').map(w => [w, k]))), MONTH = 'january february march april may june july august september october november december'.split(' '), FILL = new Set('from in about the a an i saved that my with of on by some something kept which was were is'.split(' '));
/** Understands "the video from last week about loops": { q: 'loops', kind: 'video', from, to }. null: plain words. `d(year, month, day)` gives the time of a local day's start. */
export function wish(query, now, d = (y, m, k) => new Date(y, m, k).getTime()) {
  const w = words(query), out = { q: '', kind: '', from: 0, to: 0 }, used = new Set(), t = new Date(now), y = t.getFullYear(), m = t.getMonth(), k = t.getDate(), wd = (t.getDay() + 6) % 7; const span = (a, b, ...at) => { if (out.to) return; out.from = a; out.to = b; at.forEach(x => used.add(x)); };
  w.forEach((x, i) => { const next = w[i + 1]; if (used.has(i)) return; if (!out.kind && KIND.has(x)) { out.kind = KIND.get(x); used.add(i); } else if (x === 'today') span(d(y, m, k), d(y, m, k + 1), i); else if (x === 'yesterday') span(d(y, m, k - 1), d(y, m, k), i);
    else if ((x === 'this' || x === 'last') && /^(week|month|year)$/.test(next ?? '')) { const o = x === 'last' ? 1 : 0; if (next === 'week') span(d(y, m, k - wd - 7 * o), d(y, m, k - wd - 7 * o + 7), i, i + 1); else if (next === 'month') span(d(y, m - o, 1), d(y, m - o + 1, 1), i, i + 1); else span(d(y - o, 0, 1), d(y - o + 1, 0, 1), i, i + 1); }
    else if (MONTH.includes(x) && (x !== 'may' && x !== 'march' || i === w.length - 1 || /^(in|from|last|since)$/.test(w[i - 1] ?? '') || /^20\d\d$/.test(next ?? ''))) { const n = MONTH.indexOf(x), yy = /^20\d\d$/.test(next ?? '') ? +next : n > m ? y - 1 : y; span(d(yy, n, 1), d(yy, n + 1, 1), i, ...(/^20\d\d$/.test(next ?? '') ? [i + 1] : []), ...(w[i - 1] === 'last' ? [i - 1] : [])); } else if (/^20\d\d$/.test(x) && /^(in|from)$/.test(w[i - 1] ?? '')) span(d(+x, 0, 1), d(+x + 1, 0, 1), i); });
  if (!used.size) return null; out.q = w.filter((x, i) => !used.has(i) && !FILL.has(x)).join(' '); return out;
}
/** Minutes it takes to read so many words. */
export const minutes = text => Math.max(1, Math.round(words(text).length / 230));
