// Bringing a library along: bookmarks of any browser (HTML), lists of Pocket, Raindrop or Instapaper (CSV), plain lists of links, our own files.
import { empty, makeItem, makeTopic, read, topicsOf, newId } from './library.js';
import { cleanUrl, pageKey, titleFrom, fold } from './text.js';

const sign = n => n > 0 && n < 0x110000 ? String.fromCodePoint(n) : null; // one bad sign must not stop a whole list
const un = s => s.replace(/<[^>]*>/g, '').replace(/&(#x?[\da-f]+|\w+);/gi, (m, e) => e[0] === '#' ? sign(e[1] === 'x' || e[1] === 'X' ? parseInt(e.slice(2), 16) : +e.slice(1)) ?? m : ({ amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ' })[e] ?? m).trim();
export function csv(text) { const rows = []; let row = [], cell = '', q = false; for (let i = 0; i < text.length; i++) { const c = text[i]; if (q) { if (c === '"') { if (text[i + 1] === '"') { cell += '"'; i++; } else q = false; } else cell += c; } else if (c === '"') q = true; else if (c === ',') { row.push(cell); cell = ''; } else if (c === '\n' || c === '\r') { if (c === '\r' && text[i + 1] === '\n') i++; row.push(cell); cell = ''; if (row.some(Boolean)) rows.push(row); row = []; } else cell += c; } row.push(cell); if (row.some(Boolean)) rows.push(row); return rows; }

/** Gives [{ url, title, note, tags, at, topic (name) }] or a whole library. */
export function parse(text) {
  const t = text.replace(/^\uFEFF/, '').trim();
  if (t[0] === '{') { try { const lib = read(JSON.parse(t)); return lib ? { lib } : { links: [] }; } catch { return { links: [] }; } }
  if (/<a\s/i.test(t)) {
    const links = [], path = []; for (const m of t.matchAll(/<h3[^>]*>([\s\S]*?)<\/h3>|<a\s([^>]*)>([\s\S]*?)<\/a>|<\/dl>/gi)) {
      if (m[1] !== undefined) path.push(un(m[1])); else if (m[2] === undefined) path.pop();
      else { const a = k => un(m[2].match(new RegExp(k + '\\s*=\\s*"([^"]*)"', 'i'))?.[1] ?? ''), url = cleanUrl(a('href')); if (url) links.push({ url, title: un(m[3]), at: (+(a('add_date') || a('time_added'))) * 1000 || 0, tags: a('tags').split(',').map(x => x.trim()).filter(Boolean), topic: path.filter(p => !/^(bookmarks?( bar| toolbar| menu)?|other bookmarks|favou?rites( bar)?|mobile bookmarks|unread|read archive)$/i.test(p)).pop() ?? '' }); }
    } return { links };
  }
  const rows = csv(t), head = rows[0]?.map(x => x.trim().toLowerCase()) ?? [], col = (...n) => head.findIndex(h => n.includes(h)), u = col('url', 'link', 'href');
  if (rows.length > 1 && u >= 0) {
    const ti = col('title', 'name'), g = col('tags'), f = col('folder', 'collection', 'list'), n = col('note', 'notes', 'excerpt', 'selection', 'description'), d = col('time_added', 'created', 'timestamp', 'date');
    return { links: rows.slice(1).map(r => ({ url: cleanUrl(r[u] ?? ''), title: (r[ti] ?? '').trim(), note: (r[n] ?? '').trim(), tags: (r[g] ?? '').split(/[|,]/).map(x => x.trim()).filter(Boolean), topic: (r[f] ?? '').replace(/^(unread|archive|unsorted)$/i, '').split('/').pop().trim(), at: /^\d{9,10}$/.test(r[d] ?? '') ? r[d] * 1000 : Date.parse(r[d] ?? '') || 0 })).filter(x => x.url) };
  }
  return { links: [...t.matchAll(/https?:\/\/[^\s<>"]+/gi)].map(m => ({ url: cleanUrl(m[0].replace(/[).,;]+$/, '')), title: '', tags: [], at: 0, topic: '' })).filter(x => x.url) };
}

/** Adds links to a library. Known pages are skipped; they return spread over the coming weeks, not all tomorrow. */
export function add(lib, links, now = Date.now(), fallback = 'Brought along') {
  const have = new Set(Object.values(lib.items).filter(i => !i.del && i.url).map(i => pageKey(i.url))), names = new Map(topicsOf(lib).map(t => [fold(t.name), t.id])), out = { ...lib, topics: { ...lib.topics }, items: { ...lib.items } }; let added = 0, skipped = 0;
  for (const l of links) {
    const k = pageKey(l.url); if (!k || have.has(k)) { skipped++; continue; } have.add(k);
    const name = (l.topic || fallback).slice(0, 60); let id = names.get(fold(name)); if (!id) { const t = makeTopic(name, names.size % 8, now + names.size); id = t.id; out.topics[id] = t; names.set(fold(name), id); }
    const at = l.at > 0 && l.at < now ? l.at : now, it = makeItem({ id: newId(now + added), at, topic: id, title: l.title || titleFrom(l.url), url: l.url, note: l.note ?? '', tags: (l.tags ?? []).slice(0, 20), returnAt: now + (1 + Math.floor(added / 3)) * 86400000, t: { returnAt: now } }); out.items[it.id] = it; added++;
  }
  return { lib: out, added, skipped };
}
