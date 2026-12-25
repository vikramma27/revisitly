// Words: reading what was shared, tidy addresses, key words, a guess for the topic, a question from a note, forgiving search.
// No model is needed for any of this. The same in Kotlin: core/Text.kt.
const JUNK = /^(utm_\w+|fbclid|gclid|dclid|msclkid|igshid|igsh|si|mc_cid|mc_eid|_hs\w+|vero_\w+|ref_src|ref_url|spm|s_cid|yclid|share_id|feature)$/i;
const STOP = new Set(('a about above after again all also am an and any are as at be because been before being below between both but by can could did do does doing down during each few for from further get gets got had has have having he her here hers him his how however i if in into is it its itself just let like made make many may me more most much must my new no nor not now of off on once one only or other our out over own per s same she should so some such t than that the their them then there these they this those through to too under until up us use used using very via was way we were what when where which while who whom why will with without would you your yours com www http https html php').split(' '));
export const fold = s => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
export const words = s => fold(s).match(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu) ?? [];
const strong = s => words(s).filter(w => w.length > 2 && !STOP.has(w) && !/^\d+$/.test(w));

/** Any shared text: takes out the first address and what else was said. */
export function shared(text) {
  const m = (text ?? '').match(/https?:\/\/[^\s<>"]+/i) ?? (text ?? '').trim().match(/^(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:\/[^\s<>"]*)?$/i);
  if (!m) return { url: '', rest: (text ?? '').trim() };
  let raw = m[0]; const tail = raw.match(/[).,;:!?'\]]+$/); if (tail && !(raw.includes('(') && tail[0].startsWith(')'))) raw = raw.slice(0, -tail[0].length);
  return { url: cleanUrl(/^https?:/i.test(raw) ? raw : 'https://' + raw), rest: text.replace(m[0], ' ').replace(/\s+/g, ' ').replace(/^[\s\-–|:"“”]+|[\s\-–|:"“”]+$/g, '') };
}
export function cleanUrl(url) {
  try { const u = new URL(url.trim()); if (!/^https?:$/.test(u.protocol)) return ''; const keep = [...u.searchParams].filter(([k]) => !JUNK.test(k)); const q = keep.map(([k, v]) => encodeURIComponent(k) + (v ? '=' + encodeURIComponent(v) : '')).join('&'); return u.origin + u.pathname + (q ? '?' + q : '') + (u.hash.length > 1 && !/^#(:~:|xtor|utm)/.test(u.hash) ? u.hash : ''); } catch { return ''; }
}
/** Two addresses of the same page have the same key. */
export const pageKey = url => { const v = videoId(url); return v ? 'yt:' + v : cleanUrl(url).replace(/^https?:\/\/(www\.|m\.|mobile\.)?/, '').replace(/#.*$/, '').replace(/\/$/, '').toLowerCase(); };
export const site = url => { try { return new URL(url).hostname.replace(/^(www|m|mobile)\./, ''); } catch { return ''; } };
export function videoId(url) { const m = (url ?? '').match(/^https?:\/\/(?:www\.|m\.|music\.)?(?:youtube\.com\/(?:watch\?(?:[^#]*&)?v=|shorts\/|live\/|embed\/)|youtu\.be\/)([\w-]{11})/); return m ? m[1] : ''; }
/** What it is, for its sign and its words: video, pdf, code, talk, page. */
export function sort(item) { if (item.kind !== 'link') return item.kind; const u = item.url; return videoId(u) || /vimeo\.com|ted\.com\/talks/.test(u) ? 'video' : /\.pdf($|[?#])/i.test(u) || /arxiv\.org\/pdf/.test(u) ? 'pdf' : /open\.spotify\.com|podcasts\.|soundcloud\.com/.test(u) ? 'audio' : 'page'; }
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
  const key = keywords(note + ' ' + title, 12), inTitle = new Set(strong(title)); let best = null;
  for (const s of parts) { const ws = strong(s); const w = key.find(k => ws.includes(k) && !inTitle.has(k)) ?? key.find(k => ws.includes(k)); if (!w) continue; const score = ws.filter(x => key.includes(x)).length / Math.sqrt(ws.length); if (!best || score > best.score + 1e-9) best = { s, w, score }; }
  if (!best) return null; const found = best.s.match(/[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu).find(x => fold(x) === best.w);
  return { ask: best.s.replace(found, '_____'), answer: found };
}

function near(a, b, max) { // letters wrong, missing, too many or swapped
  if (Math.abs(a.length - b.length) > max) return false; let p2 = null, p = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) { const c = [i]; let low = i; for (let j = 1; j <= b.length; j++) { c[j] = Math.min(p[j] + 1, c[j - 1] + 1, p[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) c[j] = Math.min(c[j], p2[j - 2] + 1); if (c[j] < low) low = c[j]; } if (low > max) return false; p2 = p; p = c; }
  return p[b.length] <= max;
}
/** Every word has to be found somewhere; small slips of the finger are forgiven. extra(id): more text of a thing (a kept copy of the page). */
export function search(query, items, topicName, extra) {
  const q = words(query); if (!q.length) return [];
  return items.map(i => {
    const fields = [[i.title, 5], [i.tags.join(' '), 4], [topicName(i.topic), 3], [i.note + ' ' + i.ask + ' ' + i.answer, 2], [i.gist, 2], [site(i.url) + ' ' + i.file, 2], [extra?.(i.id) ?? '', 1]].map(([s, k]) => [words(s), k]); let sum = 0;
    for (const w of q) { let best = 0; for (const [ws, k] of fields) for (const x of ws) { const m = x === w ? 1 : x.startsWith(w) ? .85 : w.length > 2 && x.includes(w) ? .55 : w.length > 3 && near(w, x.length > w.length + 1 ? x.slice(0, w.length) : x, w.length > 7 ? 2 : 1) ? .35 : 0; if (m * k > best) best = m * k; } if (!best) return null; sum += best; }
    return { i, score: sum / q.length };
  }).filter(Boolean).sort((a, b) => b.score - a.score || b.i.at - a.i.at).map(x => x.i);
}
